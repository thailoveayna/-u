package com.example.data

import android.net.Uri
import android.util.Log
import com.example.model.AudioQuality
import com.example.model.MoodCategory
import com.example.model.Track
import com.example.model.TrackSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.util.concurrent.TimeUnit

data class DiscoveryResult(
    val tracks: List<Track>,
    val activeInstance: String?,
    val usedFallback: Boolean,
    val notice: String? = null
)

data class StreamExtractionResult(
    val streamUrl: String?,
    val instanceUsed: String?,
    val errorMessage: String? = null,
    val fallbackUrls: List<String> = emptyList()
)

class YouTubeMusicService(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .callTimeout(16, TimeUnit.SECONDS)
        .build()
) {
    companion object {
        private const val TAG = "YouTubeMusicService"
        private const val USER_AGENT = "AuraMusic/1.0 (Android; Ad-Free Client)"
        private const val ENGINE_NEWPIPE = "YouTube + SoundCloud (Direct)"
        private const val ENGINE_SOUNDCLOUD = "SoundCloud (Direct)"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        val DEFAULT_PIPED_INSTANCES = listOf(
            "https://pipedapi.kavin.rocks",
            "https://pipedapi.adminforge.de",
            "https://api.piped.private.coffee"
        )

        val FALLBACK_INVIDIOUS_INSTANCES = listOf(
            "https://inv.nadeko.net",
            "https://yewtu.be"
        )
    }

    private data class InnerTubeClientProfile(
        val label: String,
        val clientName: String,
        val clientNameId: String,
        val clientVersion: String,
        val userAgent: String,
        val osName: String,
        val osVersion: String,
        val deviceMake: String? = null,
        val deviceModel: String? = null,
        val androidSdkVersion: Int? = null
    )

    private val innerTubeProfiles = listOf(
        InnerTubeClientProfile(
            label = "InnerTube ANDROID_VR",
            clientName = "ANDROID_VR",
            clientNameId = "28",
            clientVersion = "1.61.48",
            userAgent = "com.google.android.apps.youtube.vr.oculus/1.61.48 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip",
            osName = "Android",
            osVersion = "12L",
            deviceMake = "Oculus",
            deviceModel = "Quest 3",
            androidSdkVersion = 32
        ),
        InnerTubeClientProfile(
            label = "InnerTube IOS",
            clientName = "IOS",
            clientNameId = "5",
            clientVersion = "20.10.4",
            userAgent = "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)",
            osName = "iPhone",
            osVersion = "18.3.2.22D82",
            deviceMake = "Apple",
            deviceModel = "iPhone16,2"
        ),
        InnerTubeClientProfile(
            label = "InnerTube ANDROID_TESTSUITE",
            clientName = "ANDROID_TESTSUITE",
            clientNameId = "30",
            clientVersion = "1.9",
            userAgent = "com.google.android.youtube/1.9 (Linux; U; Android 13) gzip",
            osName = "Android",
            osVersion = "13",
            androidSdkVersion = 33
        )
    )

    @Volatile
    var customInstanceUrl: String = ""

    @Volatile
    var lastHealthyInstance: String? = ENGINE_NEWPIPE

    @Volatile
    var activeRegion: MusicRegion = RegionCatalog.GLOBAL

    private fun buildInstanceChain(): List<String> {
        val list = mutableListOf<String>()
        val custom = customInstanceUrl.trim().trimEnd('/')
        if (custom.startsWith("http://") || custom.startsWith("https://")) {
            list.add(custom)
        }
        lastHealthyInstance?.let { healthy ->
            if ((healthy.startsWith("http://") || healthy.startsWith("https://")) && healthy !in list) {
                list.add(healthy)
            }
        }
        DEFAULT_PIPED_INSTANCES.forEach { if (it !in list) list.add(it) }
        FALLBACK_INVIDIOUS_INSTANCES.forEach { if (it !in list) list.add(it) }
        return list
    }

    private fun isLikelyInvidious(baseUrl: String): Boolean {
        val lower = baseUrl.lowercase()
        return lower.contains("invidious") || lower.contains("yewtu.be") || lower.contains("nadeko.net")
    }

    suspend fun fetchHomeFeed(
        mood: MoodCategory,
        region: MusicRegion = activeRegion
    ): DiscoveryResult = withContext(Dispatchers.IO) {
        activeRegion = region
        val custom = customInstanceUrl.trim().trimEnd('/')
        val hasCustomInstance = custom.startsWith("http://") || custom.startsWith("https://")
        val regionTag = region.moodRegionTag.trim()
        val query = if (mood == MoodCategory.ALL) {
            region.ytTrendingQuery
        } else if (regionTag.isNotEmpty()) {
            "${mood.searchQuery} $regionTag"
        } else {
            mood.searchQuery
        }
        val scQuery = if (mood == MoodCategory.ALL) {
            region.scTrendingQuery
        } else if (regionTag.isNotEmpty()) {
            "${mood.searchQuery} $regionTag"
        } else {
            mood.searchQuery
        }
        val isoRegion = if (region.code == "GLOBAL") "US" else region.code

        // 1. Primary: Run YouTube + SoundCloud discovery IN PARALLEL and interleave results
        val (ytTracks, scTracks, activeLabel) = coroutineScope {
            val soundCloudDeferred = async {
                runCatching { searchSoundCloudWithNewPipe(scQuery) }
                    .onFailure { Log.w(TAG, "SoundCloud home feed failed (${mood.label}/${region.code}): ${it.message}") }
                    .getOrDefault(emptyList())
            }
            val youtubeDeferred = async {
                if (!hasCustomInstance) {
                    val direct = runCatching { searchWithNewPipe(query) }
                        .onFailure { Log.w(TAG, "NewPipe YT home feed failed (${mood.label}/${region.code}): ${it.message}") }
                        .getOrDefault(emptyList())
                    if (direct.isNotEmpty()) {
                        return@async direct to "YouTube"
                    }
                }
                val instances = buildInstanceChain()
                for (base in instances) {
                    try {
                        val tracks = if (mood == MoodCategory.ALL) {
                            if (isLikelyInvidious(base)) fetchInvidiousTrending(base, isoRegion)
                            else fetchPipedTrending(base, isoRegion).ifEmpty { fetchPipedSearch(base, query) }
                        } else {
                            if (isLikelyInvidious(base)) fetchInvidiousSearch(base, query)
                            else fetchPipedSearch(base, query)
                        }
                        if (tracks.isNotEmpty()) return@async tracks to base
                    } catch (e: Exception) {
                        Log.w(TAG, "Instance $base failed for home feed (${mood.label}): ${e.message}")
                    }
                }
                emptyList<Track>() to null
            }

            val (yt, ytSource) = youtubeDeferred.await()
            val sc = soundCloudDeferred.await()
            val label = when {
                yt.isNotEmpty() && sc.isNotEmpty() -> ENGINE_NEWPIPE
                yt.isNotEmpty() -> ytSource ?: "YouTube (Direct)"
                sc.isNotEmpty() -> ENGINE_SOUNDCLOUD
                else -> null
            }
            Triple(yt, sc, label)
        }

        val combined = interleaveTracks(ytTracks, scTracks)
        if (combined.isNotEmpty()) {
            lastHealthyInstance = activeLabel
            return@withContext DiscoveryResult(
                tracks = combined.map { it.copy(moodTag = mood) },
                activeInstance = activeLabel,
                usedFallback = false
            )
        }

        // Final fallback: Built-in AuraMusic catalog
        val demoFiltered = if (mood == MoodCategory.ALL) {
            DemoCatalog.tracks
        } else {
            val matching = DemoCatalog.tracks.filter { it.moodTag == mood }
            if (matching.isNotEmpty()) matching + DemoCatalog.tracks.filter { it.moodTag != mood }
            else DemoCatalog.tracks
        }
        DiscoveryResult(
            tracks = demoFiltered,
            activeInstance = null,
            usedFallback = true,
            notice = "YouTube & SoundCloud offline — playing built-in AuraMusic catalog"
        )
    }

    suspend fun searchMusic(query: String): DiscoveryResult = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            return@withContext DiscoveryResult(emptyList(), lastHealthyInstance, false)
        }

        val custom = customInstanceUrl.trim().trimEnd('/')
        val hasCustomInstance = custom.startsWith("http://") || custom.startsWith("https://")

        // Run YouTube and SoundCloud searches IN PARALLEL and blend with source badges
        val (ytTracks, scTracks, activeLabel) = coroutineScope {
            val scDeferred = async {
                runCatching { searchSoundCloudWithNewPipe(trimmed) }
                    .onFailure { Log.w(TAG, "SoundCloud search failed for '$trimmed': ${it.message}") }
                    .getOrDefault(emptyList())
            }
            val ytDeferred = async {
                if (!hasCustomInstance) {
                    val direct = runCatching { searchWithNewPipe(trimmed) }
                        .onFailure { Log.w(TAG, "NewPipe YT search failed for '$trimmed': ${it.message}") }
                        .getOrDefault(emptyList())
                    if (direct.isNotEmpty()) {
                        return@async direct to "YouTube"
                    }
                }
                val instances = buildInstanceChain()
                for (base in instances) {
                    try {
                        val tracks = if (isLikelyInvidious(base)) {
                            fetchInvidiousSearch(base, trimmed)
                        } else {
                            fetchPipedSearch(base, trimmed)
                        }
                        if (tracks.isNotEmpty()) return@async tracks to base
                    } catch (e: Exception) {
                        Log.w(TAG, "Instance $base failed for search '$trimmed': ${e.message}")
                    }
                }
                emptyList<Track>() to null
            }

            val (yt, ytSource) = ytDeferred.await()
            val sc = scDeferred.await()
            val label = when {
                yt.isNotEmpty() && sc.isNotEmpty() -> ENGINE_NEWPIPE
                yt.isNotEmpty() -> ytSource ?: "YouTube (Direct)"
                sc.isNotEmpty() -> ENGINE_SOUNDCLOUD
                else -> null
            }
            Triple(yt, sc, label)
        }

        val combined = interleaveTracks(ytTracks, scTracks)
        if (combined.isNotEmpty()) {
            lastHealthyInstance = activeLabel
            return@withContext DiscoveryResult(
                tracks = combined,
                activeInstance = activeLabel,
                usedFallback = false
            )
        }

        // Final fallback: Demo catalog
        val localMatches = DemoCatalog.tracks.filter {
            it.title.contains(trimmed, ignoreCase = true) ||
                it.artist.contains(trimmed, ignoreCase = true) ||
                it.moodTag.label.contains(trimmed, ignoreCase = true)
        }.ifEmpty { DemoCatalog.tracks }

        DiscoveryResult(
            tracks = localMatches,
            activeInstance = null,
            usedFallback = true,
            notice = "YouTube & SoundCloud unreachable — showing built-in demo tracks"
        )
    }

    private fun interleaveTracks(primary: List<Track>, secondary: List<Track>): List<Track> {
        if (primary.isEmpty()) return secondary
        if (secondary.isEmpty()) return primary
        val merged = mutableListOf<Track>()
        var i = 0
        var j = 0
        while (i < primary.size || j < secondary.size) {
            // Mix 2 YouTube + 1 SoundCloud rhythm so both catalogs shine naturally
            if (i < primary.size) merged.add(primary[i++])
            if (i < primary.size) merged.add(primary[i++])
            if (j < secondary.size) merged.add(secondary[j++])
        }
        return merged.distinctBy { it.id }
    }

    suspend fun extractSoundCloudStream(
        trackUrl: String,
        quality: AudioQuality = AudioQuality.HIGH
    ): StreamExtractionResult = withContext(Dispatchers.IO) {
        try {
            NewPipeDownloaderImpl.ensureInitialized()
            val streamInfo = StreamInfo.getInfo(ServiceList.SoundCloud, trackUrl)
            val audioStreams = streamInfo.audioStreams.filter { stream ->
                val contentUrl = stream.content
                !contentUrl.isNullOrBlank() &&
                    (contentUrl.startsWith("http://") || contentUrl.startsWith("https://"))
            }
            if (audioStreams.isEmpty()) {
                return@withContext StreamExtractionResult(
                    streamUrl = null,
                    instanceUsed = null,
                    errorMessage = "No SoundCloud audio streams available"
                )
            }

            val progressive = audioStreams.filter { it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP }
            val hls = audioStreams.filter { it.deliveryMethod == DeliveryMethod.HLS }
            val others = audioStreams.filter {
                it.deliveryMethod != DeliveryMethod.PROGRESSIVE_HTTP &&
                    it.deliveryMethod != DeliveryMethod.HLS
            }

            fun ordered(pool: List<AudioStream>): List<String> {
                val sortedDesc = pool.sortedByDescending { it.averageBitrate }
                return when (quality) {
                    AudioQuality.HIGH -> sortedDesc
                    AudioQuality.MEDIUM -> sortedDesc.sortedBy { kotlin.math.abs(it.averageBitrate - 128) }
                    AudioQuality.DATA_SAVER -> sortedDesc.reversed()
                }.mapNotNull { it.content }
            }

            val candidates = (ordered(progressive) + ordered(hls) + ordered(others)).distinct()
            if (candidates.isNotEmpty()) {
                lastHealthyInstance = ENGINE_SOUNDCLOUD
                return@withContext StreamExtractionResult(
                    streamUrl = candidates.first(),
                    instanceUsed = ENGINE_SOUNDCLOUD,
                    fallbackUrls = candidates.drop(1)
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "SoundCloud extraction failed for $trackUrl: ${e.message}")
            return@withContext StreamExtractionResult(
                streamUrl = null,
                instanceUsed = null,
                errorMessage = e.message
            )
        }
        StreamExtractionResult(null, null, "No playable SoundCloud audio stream found")
    }

    suspend fun extractAudioStream(
        videoId: String,
        quality: AudioQuality = AudioQuality.HIGH
    ): StreamExtractionResult = withContext(Dispatchers.IO) {
        var lastError: String? = null

        // 1. Primary: Direct on-device NewPipeExtractor (deciphers JS / SABR from device IP)
        try {
            val urls = extractWithNewPipe(videoId, quality)
            if (urls.isNotEmpty()) {
                lastHealthyInstance = ENGINE_NEWPIPE
                Log.d(TAG, "Extracted ${urls.size} audio candidate(s) via $ENGINE_NEWPIPE for $videoId")
                return@withContext StreamExtractionResult(
                    streamUrl = urls.first(),
                    instanceUsed = ENGINE_NEWPIPE,
                    fallbackUrls = urls.drop(1)
                )
            }
        } catch (e: Exception) {
            lastError = e.message
            Log.w(TAG, "NewPipeExtractor failed for $videoId: ${e.message}")
        }

        // 2 & 3. Secondary: Direct YouTube InnerTube + Piped/Invidious
        val backup = extractBackupAudioStream(videoId, quality)
        if (!backup.streamUrl.isNullOrBlank()) {
            return@withContext backup
        }

        StreamExtractionResult(
            streamUrl = null,
            instanceUsed = null,
            errorMessage = backup.errorMessage ?: lastError ?: "Could not extract audio stream"
        )
    }

    suspend fun extractBackupAudioStream(
        videoId: String,
        quality: AudioQuality = AudioQuality.HIGH
    ): StreamExtractionResult = withContext(Dispatchers.IO) {
        var lastError: String? = null
        val collected = mutableListOf<Pair<String, String>>()

        // Direct YouTube InnerTube mobile/VR client APIs
        for (profile in innerTubeProfiles) {
            try {
                val url = extractWithInnerTube(videoId, profile, quality)
                if (!url.isNullOrBlank()) {
                    lastHealthyInstance = profile.label
                    Log.d(TAG, "Extracted audio via ${profile.label} for $videoId")
                    collected.add(url to profile.label)
                    break
                }
            } catch (e: Exception) {
                lastError = e.message
                Log.w(TAG, "${profile.label} extraction failed for $videoId: ${e.message}")
            }
        }

        if (collected.isNotEmpty()) {
            val (primaryUrl, label) = collected.first()
            return@withContext StreamExtractionResult(
                streamUrl = primaryUrl,
                instanceUsed = label
            )
        }

        // Custom or public Piped & Invidious proxy servers
        val instances = buildInstanceChain()
        for (base in instances) {
            try {
                val url = if (isLikelyInvidious(base)) {
                    extractInvidiousAudio(base, videoId, quality)
                } else {
                    extractPipedAudio(base, videoId, quality)
                }
                if (!url.isNullOrBlank()) {
                    lastHealthyInstance = base
                    return@withContext StreamExtractionResult(url, base)
                }
            } catch (e: Exception) {
                lastError = e.message
                Log.w(TAG, "Proxy extraction failed on $base for $videoId: ${e.message}")
            }
        }

        StreamExtractionResult(
            streamUrl = null,
            instanceUsed = null,
            errorMessage = lastError ?: "Could not extract backup audio stream"
        )
    }

    // -------------------------------------------------------------------------
    // Engine 1: NewPipeExtractor (Direct On-Device YouTube Extraction)
    // -------------------------------------------------------------------------

    private fun searchWithNewPipe(query: String): List<Track> {
        NewPipeDownloaderImpl.ensureInitialized()
        val ytService = ServiceList.YouTube
        val filterSets = listOf(listOf("music_songs"), emptyList())

        for (filters in filterSets) {
            try {
                val queryHandler = ytService.searchQHFactory.fromQuery(query, filters, "")
                val searchInfo = SearchInfo.getInfo(ytService, queryHandler)
                val items = searchInfo.relatedItems
                    .filterIsInstance<StreamInfoItem>()
                    .mapNotNull { item ->
                        val videoId = extractVideoId(item.url ?: "")
                        val title = item.name?.trim().orEmpty()
                        if (videoId.isBlank() || title.isBlank()) return@mapNotNull null
                        val artist = (item.uploaderName ?: "Unknown Artist")
                            .replace(" - Topic", "")
                            .trim()
                            .ifBlank { "Unknown Artist" }
                        val thumb = item.thumbnails
                            .maxByOrNull { it.width }
                            ?.url
                            ?.takeIf { it.startsWith("http") }
                            ?: "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
                        val duration = item.duration.toInt().coerceAtLeast(0)
                        Track(
                            id = videoId,
                            title = title,
                            artist = artist,
                            thumbnailUrl = thumb,
                            durationSec = duration,
                            sourceType = TrackSource.PIPED
                        )
                    }
                    .distinctBy { it.id }
                    .take(24)

                if (items.isNotEmpty()) return items
            } catch (e: Exception) {
                Log.w(TAG, "NewPipe search filter=$filters failed: ${e.message}")
            }
        }
        return emptyList()
    }

    private fun searchSoundCloudWithNewPipe(query: String): List<Track> {
        NewPipeDownloaderImpl.ensureInitialized()
        val scService = ServiceList.SoundCloud
        val filterSets = listOf(listOf("tracks"), emptyList())

        for (filters in filterSets) {
            try {
                val queryHandler = scService.searchQHFactory.fromQuery(query, filters, "")
                val searchInfo = SearchInfo.getInfo(scService, queryHandler)
                val items = searchInfo.relatedItems
                    .filterIsInstance<StreamInfoItem>()
                    .mapNotNull { item ->
                        val trackUrl = item.url?.trim().orEmpty()
                        val title = item.name?.trim().orEmpty()
                        if (trackUrl.isBlank() || title.isBlank()) return@mapNotNull null
                        val artist = (item.uploaderName ?: "SoundCloud Artist").trim().ifBlank { "SoundCloud Artist" }
                        val thumb = item.thumbnails
                            .maxByOrNull { it.width }
                            ?.url
                            ?.takeIf { it.startsWith("http") }
                            .orEmpty()
                        val duration = item.duration.toInt().coerceAtLeast(0)
                        val stableId = "sc_${trackUrl.hashCode().toUInt()}"
                        Track(
                            id = stableId,
                            title = title,
                            artist = artist,
                            thumbnailUrl = thumb,
                            durationSec = duration,
                            sourceType = TrackSource.SOUNDCLOUD,
                            streamUrl = trackUrl
                        )
                    }
                    .distinctBy { it.id }
                    .take(14)

                if (items.isNotEmpty()) return items
            } catch (e: Exception) {
                Log.w(TAG, "SoundCloud search filter=$filters failed: ${e.message}")
            }
        }
        return emptyList()
    }

    private fun extractWithNewPipe(videoId: String, quality: AudioQuality): List<String> {
        NewPipeDownloaderImpl.ensureInitialized()
        val watchUrl = "https://www.youtube.com/watch?v=$videoId"
        val streamInfo = StreamInfo.getInfo(ServiceList.YouTube, watchUrl)
        val audioStreams: List<AudioStream> = streamInfo.audioStreams
            .filter { stream ->
                val contentUrl = stream.content
                !contentUrl.isNullOrBlank() &&
                    (contentUrl.startsWith("http://") || contentUrl.startsWith("https://"))
            }

        if (audioStreams.isEmpty()) return emptyList()

        val progressive = audioStreams
            .filter { it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP }
            .ifEmpty { audioStreams }

        fun pickForQuality(pool: List<AudioStream>): AudioStream? {
            if (pool.isEmpty()) return null
            val sortedDesc = pool.sortedByDescending { it.averageBitrate }
            return when (quality) {
                AudioQuality.HIGH -> sortedDesc.first()
                AudioQuality.MEDIUM -> sortedDesc.firstOrNull { it.averageBitrate in 96..160 }
                    ?: sortedDesc[sortedDesc.size / 2]
                AudioQuality.DATA_SAVER -> sortedDesc.last()
            }
        }

        val m4aPool = progressive.filter { it.format == MediaFormat.M4A }
        val opusPool = progressive.filter {
            it.format == MediaFormat.WEBMA_OPUS || it.format == MediaFormat.WEBMA
        }
        val otherPool = progressive.filter {
            it.format != MediaFormat.M4A &&
                it.format != MediaFormat.WEBMA_OPUS &&
                it.format != MediaFormat.WEBMA
        }

        return listOfNotNull(
            pickForQuality(m4aPool)?.content,
            pickForQuality(opusPool)?.content,
            pickForQuality(otherPool)?.content
        ).distinct()
    }

    // -------------------------------------------------------------------------
    // Engine 2: Direct YouTube InnerTube Player API (ANDROID_VR / IOS fallback)
    // -------------------------------------------------------------------------

    private fun extractWithInnerTube(
        videoId: String,
        profile: InnerTubeClientProfile,
        quality: AudioQuality
    ): String? {
        val glCode = if (activeRegion.code == "GLOBAL") "US" else activeRegion.code
        val clientJson = JSONObject().apply {
            put("clientName", profile.clientName)
            put("clientVersion", profile.clientVersion)
            put("hl", "en")
            put("gl", glCode)
            put("osName", profile.osName)
            put("osVersion", profile.osVersion)
            profile.deviceMake?.let { put("deviceMake", it) }
            profile.deviceModel?.let { put("deviceModel", it) }
            profile.androidSdkVersion?.let { put("androidSdkVersion", it) }
        }
        val payload = JSONObject().apply {
            put("videoId", videoId)
            put("contentCheckOk", true)
            put("racyCheckOk", true)
            put("context", JSONObject().put("client", clientJson))
        }

        val request = Request.Builder()
            .url("https://www.youtube.com/youtubei/v1/player?prettyPrint=false")
            .header("User-Agent", profile.userAgent)
            .header("X-YouTube-Client-Name", profile.clientNameId)
            .header("X-YouTube-Client-Version", profile.clientVersion)
            .header("Origin", "https://www.youtube.com")
            .header("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("HTTP ${response.code} from ${profile.label}")
            }
            val body = response.body?.string() ?: return null
            val root = JSONObject(body)
            val streamingData = root.optJSONObject("streamingData") ?: return null
            val adaptiveFormats = streamingData.optJSONArray("adaptiveFormats") ?: return null
            return pickBestAudioStream(
                streams = adaptiveFormats,
                baseUrl = "https://www.youtube.com",
                quality = quality,
                urlKey = "url",
                mimeKey = "mimeType",
                formatKey = "audioQuality",
                bitrateKey = "bitrate"
            )
        }
    }

    // -------------------------------------------------------------------------
    // Engine 3: Piped & Invidious Proxy Fallbacks
    // -------------------------------------------------------------------------

    private fun fetchPipedSearch(baseUrl: String, query: String): List<Track> {
        val encoded = Uri.encode(query)
        val body = executeGet("$baseUrl/search?q=$encoded&filter=music_songs")
        val json = JSONObject(body)
        val items = json.optJSONArray("items") ?: JSONArray()
        return parsePipedItems(items)
    }

    private fun fetchPipedTrending(baseUrl: String, regionCode: String = "US"): List<Track> {
        val body = executeGet("$baseUrl/trending?region=$regionCode")
        val items = JSONArray(body)
        return parsePipedItems(items).take(20)
    }

    private fun parsePipedItems(items: JSONArray): List<Track> {
        val results = mutableListOf<Track>()
        for (i in 0 until items.length()) {
            val obj = items.optJSONObject(i) ?: continue
            val urlPath = obj.optString("url", "")
            val videoId = extractVideoId(urlPath)
            if (videoId.isBlank()) continue
            val title = obj.optString("title", "").trim()
            if (title.isBlank()) continue
            val artist = obj.optString("uploaderName", "")
                .ifBlank { obj.optString("uploader", "Unknown Artist") }
                .replace(" - Topic", "")
                .trim()
            val thumbnail = obj.optString("thumbnail", "")
            val duration = obj.optInt("duration", 0).coerceAtLeast(0)
            results.add(
                Track(
                    id = videoId,
                    title = title,
                    artist = artist.ifBlank { "Unknown Artist" },
                    thumbnailUrl = thumbnail,
                    durationSec = duration,
                    sourceType = TrackSource.PIPED
                )
            )
        }
        return results.distinctBy { it.id }
    }

    private fun extractPipedAudio(baseUrl: String, videoId: String, quality: AudioQuality): String? {
        val body = executeGet("$baseUrl/streams/$videoId")
        val json = JSONObject(body)
        val audioStreams = json.optJSONArray("audioStreams") ?: return null
        return pickBestAudioStream(
            streams = audioStreams,
            baseUrl = baseUrl,
            quality = quality,
            urlKey = "url",
            mimeKey = "mimeType",
            formatKey = "format",
            bitrateKey = "bitrate"
        )
    }

    private fun fetchInvidiousSearch(baseUrl: String, query: String): List<Track> {
        val encoded = Uri.encode("$query music")
        val body = executeGet("$baseUrl/api/v1/search?q=$encoded&type=video")
        val items = JSONArray(body)
        return parseInvidiousItems(items)
    }

    private fun fetchInvidiousTrending(baseUrl: String, regionCode: String = "US"): List<Track> {
        val body = executeGet("$baseUrl/api/v1/trending?type=Music&region=$regionCode")
        val items = JSONArray(body)
        return parseInvidiousItems(items).take(20)
    }

    private fun parseInvidiousItems(items: JSONArray): List<Track> {
        val results = mutableListOf<Track>()
        for (i in 0 until items.length()) {
            val obj = items.optJSONObject(i) ?: continue
            val videoId = obj.optString("videoId", "").trim()
            if (videoId.isBlank()) continue
            val title = obj.optString("title", "").trim()
            if (title.isBlank()) continue
            val artist = obj.optString("author", "Unknown Artist").replace(" - Topic", "").trim()
            val duration = obj.optInt("lengthSeconds", 0).coerceAtLeast(0)
            val thumbs = obj.optJSONArray("videoThumbnails")
            val thumbUrl = if (thumbs != null && thumbs.length() > 0) {
                thumbs.optJSONObject(0)?.optString("url", "") ?: ""
            } else {
                "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
            }
            results.add(
                Track(
                    id = videoId,
                    title = title,
                    artist = artist.ifBlank { "Unknown Artist" },
                    thumbnailUrl = thumbUrl,
                    durationSec = duration,
                    sourceType = TrackSource.PIPED
                )
            )
        }
        return results.distinctBy { it.id }
    }

    private fun extractInvidiousAudio(baseUrl: String, videoId: String, quality: AudioQuality): String? {
        val body = executeGet("$baseUrl/api/v1/videos/$videoId")
        val json = JSONObject(body)
        val adaptiveFormats = json.optJSONArray("adaptiveFormats") ?: return null
        return pickBestAudioStream(
            streams = adaptiveFormats,
            baseUrl = baseUrl,
            quality = quality,
            urlKey = "url",
            mimeKey = "type",
            formatKey = "container",
            bitrateKey = "bitrate"
        )
    }

    private fun pickBestAudioStream(
        streams: JSONArray,
        baseUrl: String,
        quality: AudioQuality,
        urlKey: String,
        mimeKey: String,
        formatKey: String,
        bitrateKey: String
    ): String? {
        data class Candidate(val url: String, val bitrate: Int, val isM4aMp4: Boolean)

        val candidates = mutableListOf<Candidate>()
        for (i in 0 until streams.length()) {
            val obj = streams.optJSONObject(i) ?: continue
            val rawUrl = obj.optString(urlKey, "").trim()
            if (rawUrl.isBlank()) continue
            val url = if (rawUrl.startsWith("/")) "${baseUrl.trimEnd('/')}$rawUrl" else rawUrl
            if (!url.startsWith("http://") && !url.startsWith("https://")) continue

            val mime = obj.optString(mimeKey, "").lowercase()
            val format = obj.optString(formatKey, "").lowercase()
            if (mime.contains("video")) continue
            if (mime.isNotBlank() && !mime.contains("audio")) continue
            if (mime.isBlank() && format.isNotBlank() && format != "m4a" && format != "webm" && format != "opus" && format != "mp3" && format != "ogg") {
                continue
            }

            val bitrate = obj.optInt(bitrateKey, 0)
            val isM4a = mime.contains("audio/mp4") || format.contains("m4a")
            candidates.add(Candidate(url, bitrate, isM4a))
        }
        if (candidates.isEmpty()) return null

        val preferredPool = candidates.filter { it.isM4aMp4 }.ifEmpty { candidates }
        val sortedDesc = preferredPool.sortedByDescending { it.bitrate }

        return when (quality) {
            AudioQuality.HIGH -> sortedDesc.first().url
            AudioQuality.MEDIUM -> sortedDesc.firstOrNull { it.bitrate in 96_000..160_000 }?.url
                ?: sortedDesc[sortedDesc.size / 2].url
            AudioQuality.DATA_SAVER -> sortedDesc.last().url
        }
    }

    private fun extractVideoId(urlOrId: String): String {
        if (urlOrId.isBlank()) return ""
        val vParam = Regex("[?&]v=([a-zA-Z0-9_-]{6,})").find(urlOrId)?.groupValues?.getOrNull(1)
        if (!vParam.isNullOrBlank()) return vParam
        val shortPath = urlOrId.substringAfterLast("/").substringBefore("?")
        return shortPath.trim()
    }

    private fun executeGet(url: String): String {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json")
            .get()
            .build()
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("HTTP ${response.code} from $url")
            }
            return response.body?.string() ?: throw IllegalStateException("Empty body from $url")
        }
    }
}
