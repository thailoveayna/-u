package com.example.data

import android.content.Context
import android.net.Uri
import android.util.Log
import com.example.model.AudioQuality
import com.example.model.DownloadStatus
import com.example.model.LyricWord
import com.example.model.LyricsLine
import com.example.model.LyricsState
import com.example.model.MoodCategory
import com.example.model.OfflineTrackRecord
import com.example.model.Track
import com.example.model.TrackSource
import com.example.player.AuraMediaCache
import com.example.ui.components.ArtworkUrlResolver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap

/**
 * Manages permanent app-scoped offline downloads inside `filesDir/offline_tracks`.
 *
 * Each downloaded track stores:
 * - Selected-quality audio file (`<safeId>.audio`)
 * - HD cover artwork thumbnail (`<safeId>.jpg`)
 * - Cached LRCLIB synced or plain lyrics (`<safeId>.lyrics.json`)
 * - Indexed metadata (`offline_index.json`)
 *
 * Zero storage permissions required (fully Play-policy compliant).
 */
class OfflineDownloadManager(
    context: Context
) {
    private val appContext = context.applicationContext
    private val indexLock = Any()

    private val _offlineTracks = MutableStateFlow<List<OfflineTrackRecord>>(emptyList())
    val offlineTracks: StateFlow<List<OfflineTrackRecord>> = _offlineTracks.asStateFlow()

    private val _downloadStates = MutableStateFlow<Map<String, DownloadStatus>>(emptyMap())
    val downloadStates: StateFlow<Map<String, DownloadStatus>> = _downloadStates.asStateFlow()

    private val _totalStorageBytes = MutableStateFlow(0L)
    val totalStorageBytes: StateFlow<Long> = _totalStorageBytes.asStateFlow()

    private val _isBulkPaused = MutableStateFlow(false)
    val isBulkPaused: StateFlow<Boolean> = _isBulkPaused.asStateFlow()

    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val activeTracks = ConcurrentHashMap<String, Track>()
    private val pausedTracks = ConcurrentHashMap<String, Track>()
    private val failedTracks = ConcurrentHashMap<String, Track>()

    companion object {
        private const val TAG = "OfflineDownloadManager"
        private const val OFFLINE_DIR_NAME = "offline_tracks"
        private const val INDEX_FILE_NAME = "offline_index.json"
        private const val MIN_VALID_AUDIO_BYTES = 24L * 1024L

        fun safeFileStem(trackId: String): String {
            val cleaned = trackId.replace(Regex("[^A-Za-z0-9_-]"), "_").take(84)
            return cleaned.ifBlank { "track_${trackId.hashCode().toUInt()}" }
        }

        fun getOfflineDir(context: Context): File {
            val dir = File(context.applicationContext.filesDir, OFFLINE_DIR_NAME)
            if (!dir.exists()) dir.mkdirs()
            return dir
        }

        /**
         * Fast 0ms disk lookup used by [com.example.player.AuraPlayerController] before touching
         * any streaming extractor or cache. Works completely offline.
         */
        fun getOfflineAudioFile(context: Context, trackId: String): File? {
            if (trackId.isBlank()) return null
            val file = File(getOfflineDir(context), "${safeFileStem(trackId)}.audio")
            return if (file.exists() && file.length() >= MIN_VALID_AUDIO_BYTES) file else null
        }

        /**
         * Fast 0ms disk lookup for locally saved cover artwork thumbnail.
         */
        fun getOfflineArtworkFile(context: Context, trackId: String): File? {
            if (trackId.isBlank()) return null
            val file = File(getOfflineDir(context), "${safeFileStem(trackId)}.jpg")
            return if (file.exists() && file.length() > 512L) file else null
        }

        /**
         * Fast 0ms disk lookup for cached LRCLIB synced/plain lyrics saved alongside offline tracks.
         */
        fun getOfflineLyricsState(context: Context, trackId: String): LyricsState? {
            if (trackId.isBlank()) return null
            val file = File(getOfflineDir(context), "${safeFileStem(trackId)}.lyrics.json")
            if (!file.exists() || file.length() < 8L) return null
            return runCatching {
                val obj = JSONObject(file.readText(Charsets.UTF_8))
                val type = obj.optString("type", "")
                val source = obj.optString("source", "LRCLIB (Offline)")
                when (type) {
                    "SYNCED" -> {
                        val arr = obj.optJSONArray("lines") ?: return null
                        val lines = ArrayList<LyricsLine>(arr.length())
                        for (i in 0 until arr.length()) {
                            val item = arr.optJSONObject(i) ?: continue
                            val text = item.optString("x", "").trim()
                            if (text.isNotEmpty()) {
                                val wArr = item.optJSONArray("w")
                                val words = if (wArr != null && wArr.length() > 0) {
                                    ArrayList<LyricWord>(wArr.length()).apply {
                                        for (wIdx in 0 until wArr.length()) {
                                            val wObj = wArr.optJSONObject(wIdx) ?: continue
                                            val wText = wObj.optString("x", "").trim()
                                            if (wText.isNotEmpty()) {
                                                add(
                                                    LyricWord(
                                                        text = wText,
                                                        startMs = wObj.optLong("s", 0L),
                                                        endMs = wObj.optLong("e", 0L)
                                                    )
                                                )
                                            }
                                        }
                                    }
                                } else {
                                    emptyList()
                                }
                                lines.add(
                                    LyricsLine(
                                        timeMs = item.optLong("t", 0L),
                                        text = text,
                                        endTimeMs = item.optLong("e", 0L),
                                        words = words,
                                        hasNativeWordSync = item.optBoolean("n", false)
                                    )
                                )
                            }
                        }
                        if (lines.isNotEmpty()) {
                            LyricsState.Synced(LyricsService.enrichWordTimings(lines), source)
                        } else {
                            null
                        }
                    }
                    "PLAIN" -> {
                        val plain = obj.optString("plain", "").trim()
                        if (plain.isNotEmpty()) LyricsState.Plain(plain, source) else null
                    }
                    else -> null
                }
            }.getOrNull()
        }
    }

    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    init {
        ioScope.launch {
            refreshFromDisk()
        }
    }

    fun refreshFromDisk() {
        val records = loadIndexRecords()
        _offlineTracks.value = records
        _downloadStates.update { existing ->
            val updated = HashMap<String, DownloadStatus>()
            // Preserve active Downloading states while hydrating Downloaded records
            existing.forEach { (id, st) ->
                if (st is DownloadStatus.Downloading) {
                    updated[id] = st
                }
            }
            records.forEach { rec ->
                updated[rec.track.id] = DownloadStatus.Downloaded(rec.fileSizeBytes)
            }
            updated
        }
        recalculateStorageSize()
    }

    fun isDownloaded(trackId: String): Boolean {
        return getOfflineAudioFile(appContext, trackId) != null
    }

    fun registerActiveDownloadJob(track: Track, job: Job) {
        activeJobs[track.id] = job
        activeTracks[track.id] = track
        pausedTracks.remove(track.id)
        failedTracks.remove(track.id)
        job.invokeOnCompletion {
            activeJobs.remove(track.id, job)
            activeTracks.remove(track.id)
        }
    }

    fun pauseAllDownloads(): Int {
        _isBulkPaused.value = true
        var pausedCount = 0
        val snapshot = activeTracks.toMap()
        snapshot.forEach { (id, track) ->
            pausedTracks[id] = track
            activeJobs.remove(id)?.cancel()
            setStatus(id, DownloadStatus.Idle)
            pausedCount++
        }
        return pausedCount
    }

    fun resumeAllDownloads(
        scope: CoroutineScope,
        youtubeService: YouTubeMusicService,
        lyricsService: LyricsService,
        preferredQuality: AudioQuality = AudioQuality.HIGH
    ): Int {
        _isBulkPaused.value = false
        val toResume = pausedTracks.values.toList()
        pausedTracks.clear()
        toResume.forEach { track ->
            val job = scope.launch(Dispatchers.IO) {
                downloadTrack(track, youtubeService, lyricsService, preferredQuality)
            }
            registerActiveDownloadJob(track, job)
        }
        return toResume.size
    }

    fun retryFailedDownloads(
        scope: CoroutineScope,
        youtubeService: YouTubeMusicService,
        lyricsService: LyricsService,
        preferredQuality: AudioQuality = AudioQuality.HIGH
    ): Int {
        _isBulkPaused.value = false
        val toRetry = failedTracks.values.toList()
        failedTracks.clear()
        toRetry.forEach { track ->
            val job = scope.launch(Dispatchers.IO) {
                downloadTrack(track, youtubeService, lyricsService, preferredQuality)
            }
            registerActiveDownloadJob(track, job)
        }
        return toRetry.size
    }

    fun failedCount(): Int = failedTracks.size

    fun pausedCount(): Int = pausedTracks.size

    /**
     * Downloads the audio stream at [preferredQuality], HD cover art thumbnail, and synced lyrics
     * for [track] into `filesDir/offline_tracks`.
     */
    suspend fun downloadTrack(
        track: Track,
        youtubeService: YouTubeMusicService,
        lyricsService: LyricsService,
        preferredQuality: AudioQuality = AudioQuality.HIGH
    ): Result<OfflineTrackRecord> = withContext(Dispatchers.IO) {
        if (track.sourceType == TrackSource.LOCAL) {
            return@withContext Result.failure(IllegalArgumentException("Local file is already stored on device"))
        }

        if (_isBulkPaused.value) {
            pausedTracks[track.id] = track
            setStatus(track.id, DownloadStatus.Idle)
            return@withContext Result.failure(IllegalStateException("Downloads are paused"))
        }

        val currentStatus = _downloadStates.value[track.id]
        if (currentStatus is DownloadStatus.Downloading) {
            return@withContext Result.failure(IllegalStateException("Already downloading"))
        }

        activeTracks[track.id] = track
        failedTracks.remove(track.id)
        pausedTracks.remove(track.id)
        setStatus(track.id, DownloadStatus.Downloading(0.04f))

        val dir = getOfflineDir(appContext)
        val stem = safeFileStem(track.id)
        val finalAudioFile = File(dir, "$stem.audio")
        val partAudioFile = File(dir, "$stem.${System.nanoTime()}.part")
        val artFile = File(dir, "$stem.jpg")
        val lyricsFile = File(dir, "$stem.lyrics.json")

        try {
            val (audioSaved, artSavedPath, lyricsCached) = coroutineScope {
                // Download cover art and LRCLIB lyrics concurrently alongside audio
                val artDeferred = async { downloadCoverArt(track, artFile) }
                val lyricsDeferred = async { cacheLyrics(track, lyricsService, lyricsFile) }

                val audioOk = downloadHighestQualityAudio(
                    track = track,
                    youtubeService = youtubeService,
                    preferredQuality = preferredQuality,
                    partFile = partAudioFile,
                    finalFile = finalAudioFile,
                    onProgress = { progress ->
                        setStatus(track.id, DownloadStatus.Downloading(progress.coerceIn(0.05f, 0.94f)))
                    }
                )

                val savedArtPath = artDeferred.await()
                val hasLyrics = lyricsDeferred.await()
                Triple(audioOk, savedArtPath, hasLyrics)
            }

            if (!audioSaved || !finalAudioFile.exists() || finalAudioFile.length() < MIN_VALID_AUDIO_BYTES) {
                runCatching { if (partAudioFile.exists()) partAudioFile.delete() }
                runCatching { if (finalAudioFile.exists()) finalAudioFile.delete() }
                failedTracks[track.id] = track
                setStatus(track.id, DownloadStatus.Failed("Audio stream unavailable"))
                return@withContext Result.failure(IllegalStateException("Audio download failed"))
            }

            val totalBytes = finalAudioFile.length() +
                (if (artFile.exists()) artFile.length() else 0L) +
                (if (lyricsFile.exists()) lyricsFile.length() else 0L)

            val offlineTrack = track.copy(
                thumbnailUrl = artSavedPath.ifBlank { track.thumbnailUrl }
            )
            val record = OfflineTrackRecord(
                track = offlineTrack,
                localAudioPath = finalAudioFile.absolutePath,
                localArtworkPath = artSavedPath,
                fileSizeBytes = totalBytes,
                downloadedAtMs = System.currentTimeMillis(),
                hasCachedLyrics = lyricsCached
            )

            upsertRecord(record)
            failedTracks.remove(track.id)
            setStatus(track.id, DownloadStatus.Downloaded(totalBytes))
            recalculateStorageSize()
            Log.d(TAG, "Offline download complete: ${track.title} (${totalBytes / 1024} KB, lyrics=$lyricsCached)")
            Result.success(record)
        } catch (e: CancellationException) {
            runCatching { if (partAudioFile.exists()) partAudioFile.delete() }
            setStatus(track.id, DownloadStatus.Idle)
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Offline download error for ${track.id}: ${e.message}")
            runCatching { if (partAudioFile.exists()) partAudioFile.delete() }
            failedTracks[track.id] = track
            setStatus(track.id, DownloadStatus.Failed(e.message ?: "Download failed"))
            Result.failure(e)
        } finally {
            activeTracks.remove(track.id)
        }
    }

    suspend fun removeOfflineTrack(trackId: String) = withContext(Dispatchers.IO) {
        val dir = getOfflineDir(appContext)
        val stem = safeFileStem(trackId)
        runCatching { File(dir, "$stem.audio").delete() }
        runCatching { File(dir, "$stem.jpg").delete() }
        runCatching { File(dir, "$stem.lyrics.json").delete() }

        synchronized(indexLock) {
            val updated = _offlineTracks.value.filterNot { it.track.id == trackId }
            _offlineTracks.value = updated
            persistIndexRecords(updated)
        }
        _downloadStates.update { it - trackId }
        recalculateStorageSize()
    }

    suspend fun clearAllOfflineDownloads(): Int = withContext(Dispatchers.IO) {
        val count = _offlineTracks.value.size
        val dir = getOfflineDir(appContext)
        runCatching {
            dir.listFiles()?.forEach { file ->
                runCatching { file.delete() }
            }
        }
        synchronized(indexLock) {
            _offlineTracks.value = emptyList()
            persistIndexRecords(emptyList())
        }
        _downloadStates.value = emptyMap()
        _totalStorageBytes.value = 0L
        count
    }

    private suspend fun downloadHighestQualityAudio(
        track: Track,
        youtubeService: YouTubeMusicService,
        preferredQuality: AudioQuality,
        partFile: File,
        finalFile: File,
        onProgress: (Float) -> Unit
    ): Boolean {
        // 0. If already 100% cached in ephemeral AuraMediaCache at preferred quality, copy immediately (0 bytes network!)
        val cachedTrack = AuraMediaCache.getCompletedTrackFile(appContext, track.id, preferredQuality)
        if (cachedTrack != null && cachedTrack.exists() && cachedTrack.length() >= MIN_VALID_AUDIO_BYTES) {
            onProgress(0.45f)
            cachedTrack.copyTo(partFile, overwrite = true)
            onProgress(0.92f)
            return commitAtomicFile(partFile, finalFile)
        }

        // Handle built-in Demo tracks locally
        if (track.sourceType == TrackSource.DEMO) {
            val demoUri = DemoCatalog.ensurePlayableDemoUri(appContext, track)
            val src = demoUri.path?.let(::File)
            if (src != null && src.exists()) {
                src.copyTo(partFile, overwrite = true)
                onProgress(0.92f)
                return commitAtomicFile(partFile, finalFile)
            }
            return false
        }

        // 1. Extract stream URLs at configured download quality
        onProgress(0.10f)
        val primaryCandidates = when (track.sourceType) {
            TrackSource.SOUNDCLOUD -> {
                val res = youtubeService.extractSoundCloudStream(track.streamUrl, preferredQuality)
                buildList {
                    res.streamUrl?.let(::add)
                    addAll(res.fallbackUrls)
                }
            }
            TrackSource.PIPED -> {
                val res = youtubeService.extractAudioStream(track.id, preferredQuality)
                buildList {
                    res.streamUrl?.let(::add)
                    addAll(res.fallbackUrls)
                }
            }
            else -> emptyList()
        }.filter { it.startsWith("http") && !it.contains(".m3u8", ignoreCase = true) }.distinct()

        for (url in primaryCandidates) {
            if (downloadUrlWithProgress(url, partFile, onProgress)) {
                if (commitAtomicFile(partFile, finalFile)) return true
            }
            runCatching { if (partFile.exists()) partFile.delete() }
        }

        // 2. Fallback to backup extractor (NewPipe / Piped / Invidious) for YouTube tracks
        if (track.sourceType == TrackSource.PIPED) {
            youtubeService.invalidateStreamCache(track.id)
            val backup = youtubeService.extractBackupAudioStream(track.id, AudioQuality.HIGH)
            val backupCandidates = buildList {
                backup.streamUrl?.let(::add)
                addAll(backup.fallbackUrls)
            }.filter { it.startsWith("http") && !it.contains(".m3u8", ignoreCase = true) }.distinct()

            for (url in backupCandidates) {
                if (downloadUrlWithProgress(url, partFile, onProgress)) {
                    if (commitAtomicFile(partFile, finalFile)) return true
                }
                runCatching { if (partFile.exists()) partFile.delete() }
            }
        }

        return false
    }

    private fun downloadUrlWithProgress(
        url: String,
        destFile: File,
        onProgress: (Float) -> Unit
    ): Boolean {
        val userAgent = AuraMediaCache.resolveUserAgentFor(url)
        val knownClen = runCatching {
            Uri.parse(url).getQueryParameter("clen")?.toLongOrNull()?.takeIf { it > 0L }
        }.getOrNull()

        val request = Request.Builder()
            .url(url)
            .header("User-Agent", userAgent)
            .header("Accept", "*/*")
            .header("Accept-Encoding", "identity")
            .build()

        return runCatching {
            AuraMediaCache.streamingOkHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use false
                val body = response.body ?: return@use false
                val expectedTotal = body.contentLength().takeIf { it > 0L } ?: knownClen ?: -1L
                var totalRead = 0L
                var lastReportedProgress = 0.12f
                val buffer = ByteArray(64 * 1024)

                FileOutputStream(destFile).use { out ->
                    body.byteStream().use { input ->
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            out.write(buffer, 0, read)
                            totalRead += read
                            if (expectedTotal > 0L) {
                                val pct = 0.12f + (0.80f * (totalRead.toFloat() / expectedTotal.toFloat()).coerceIn(0f, 1f))
                                if (pct - lastReportedProgress >= 0.03f) {
                                    lastReportedProgress = pct
                                    onProgress(pct)
                                }
                            }
                        }
                    }
                    out.flush()
                }

                if (totalRead < MIN_VALID_AUDIO_BYTES) return@use false
                if (expectedTotal > 0L && totalRead < (expectedTotal * 98L) / 100L) {
                    return@use false
                }
                onProgress(0.94f)
                true
            }
        }.getOrDefault(false)
    }

    private fun downloadCoverArt(track: Track, artFile: File): String {
        if (artFile.exists() && artFile.length() > 512L) return artFile.absolutePath
        val candidates = ArtworkUrlResolver.buildCandidateUrls(track, isHero = false)
            .filter { it.startsWith("http") }
        for (url in candidates) {
            val saved = runCatching {
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", AuraMediaCache.HTTP_USER_AGENT)
                    .get()
                    .build()
                AuraMediaCache.sharedOkHttpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use false
                    val bytes = resp.body?.bytes() ?: return@use false
                    if (bytes.size < 1024) return@use false
                    val tmp = File(artFile.parentFile, "${artFile.name}.tmp")
                    tmp.writeBytes(bytes)
                    commitAtomicFile(tmp, artFile)
                }
            }.getOrDefault(false)
            if (saved) return artFile.absolutePath
        }
        return ""
    }

    private suspend fun cacheLyrics(
        track: Track,
        lyricsService: LyricsService,
        lyricsFile: File
    ): Boolean {
        if (lyricsFile.exists() && lyricsFile.length() > 12L) return true
        val state = runCatching { lyricsService.fetchLyrics(track) }.getOrNull() ?: return false
        val json = when (state) {
            is LyricsState.Synced -> JSONObject().apply {
                put("type", "SYNCED")
                put("source", "${state.source} (Offline)")
                val arr = JSONArray()
                state.lines.forEach { line ->
                    val lineObj = JSONObject()
                        .put("t", line.timeMs)
                        .put("x", line.text)
                        .put("e", line.endTimeMs)
                        .put("n", line.hasNativeWordSync)
                    if (line.hasNativeWordSync && line.words.isNotEmpty()) {
                        val wArr = JSONArray()
                        line.words.forEach { w ->
                            wArr.put(
                                JSONObject()
                                    .put("x", w.text)
                                    .put("s", w.startMs)
                                    .put("e", w.endMs)
                            )
                        }
                        lineObj.put("w", wArr)
                    }
                    arr.put(lineObj)
                }
                put("lines", arr)
            }
            is LyricsState.Plain -> JSONObject().apply {
                put("type", "PLAIN")
                put("source", "${state.source} (Offline)")
                put("plain", state.text)
            }
            else -> return false
        }
        return runCatching {
            val tmp = File(lyricsFile.parentFile, "${lyricsFile.name}.tmp")
            tmp.writeText(json.toString(), Charsets.UTF_8)
            commitAtomicFile(tmp, lyricsFile)
        }.getOrDefault(false)
    }

    private fun commitAtomicFile(partFile: File, finalFile: File): Boolean {
        if (!partFile.exists()) return false
        if (finalFile.exists()) finalFile.delete()
        return partFile.renameTo(finalFile) || run {
            partFile.copyTo(finalFile, overwrite = true)
            partFile.delete()
            finalFile.exists()
        }
    }

    private fun setStatus(trackId: String, status: DownloadStatus) {
        _downloadStates.update { it + (trackId to status) }
    }

    private fun upsertRecord(record: OfflineTrackRecord) {
        synchronized(indexLock) {
            val updated = listOf(record) + _offlineTracks.value.filterNot { it.track.id == record.track.id }
            _offlineTracks.value = updated
            persistIndexRecords(updated)
        }
    }

    private fun recalculateStorageSize() {
        val dir = getOfflineDir(appContext)
        val total = dir.listFiles()?.filter { it.isFile && it.name != INDEX_FILE_NAME }?.sumOf { it.length() } ?: 0L
        _totalStorageBytes.value = total
    }

    private fun loadIndexRecords(): List<OfflineTrackRecord> {
        val indexFile = File(getOfflineDir(appContext), INDEX_FILE_NAME)
        if (!indexFile.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(indexFile.readText(Charsets.UTF_8))
            val valid = ArrayList<OfflineTrackRecord>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id", "")
                val title = obj.optString("title", "")
                val audioPath = obj.optString("audioPath", "")
                if (id.isBlank() || title.isBlank() || audioPath.isBlank()) continue
                val audioFile = File(audioPath)
                if (!audioFile.exists() || audioFile.length() < MIN_VALID_AUDIO_BYTES) continue
                val artPath = obj.optString("artPath", "").takeIf { it.isNotBlank() && File(it).exists() }.orEmpty()
                val track = Track(
                    id = id,
                    title = title,
                    artist = obj.optString("artist", "Unknown Artist"),
                    thumbnailUrl = artPath.ifBlank { obj.optString("thumb", "") },
                    durationSec = obj.optInt("dur", 0).coerceAtLeast(0),
                    sourceType = TrackSource.fromRaw(obj.optString("src", TrackSource.PIPED.name)),
                    streamUrl = obj.optString("url", ""),
                    moodTag = runCatching { MoodCategory.valueOf(obj.optString("mood", "ALL")) }.getOrDefault(MoodCategory.ALL),
                    streamCount = obj.optLong("views", 0L),
                    isOfficialChannel = obj.optBoolean("official", false)
                )
                valid.add(
                    OfflineTrackRecord(
                        track = track,
                        localAudioPath = audioPath,
                        localArtworkPath = artPath,
                        fileSizeBytes = obj.optLong("size", audioFile.length()),
                        downloadedAtMs = obj.optLong("ts", audioFile.lastModified()),
                        hasCachedLyrics = obj.optBoolean("lyrics", false)
                    )
                )
            }
            valid.sortedByDescending { it.downloadedAtMs }
        }.getOrDefault(emptyList())
    }

    private fun persistIndexRecords(records: List<OfflineTrackRecord>) {
        val dir = getOfflineDir(appContext)
        val indexFile = File(dir, INDEX_FILE_NAME)
        val tmpFile = File(dir, "$INDEX_FILE_NAME.tmp")
        runCatching {
            val arr = JSONArray()
            records.forEach { rec ->
                val t = rec.track
                arr.put(
                    JSONObject().apply {
                        put("id", t.id)
                        put("title", t.title)
                        put("artist", t.artist)
                        put("thumb", t.thumbnailUrl)
                        put("dur", t.durationSec)
                        put("src", t.sourceType.name)
                        put("url", if (t.sourceType == TrackSource.PIPED) "" else t.streamUrl)
                        put("mood", t.moodTag.name)
                        put("views", t.streamCount)
                        put("official", t.isOfficialChannel)
                        put("audioPath", rec.localAudioPath)
                        put("artPath", rec.localArtworkPath)
                        put("size", rec.fileSizeBytes)
                        put("ts", rec.downloadedAtMs)
                        put("lyrics", rec.hasCachedLyrics)
                    }
                )
            }
            tmpFile.writeText(arr.toString(), Charsets.UTF_8)
            commitAtomicFile(tmpFile, indexFile)
        }
    }
}
