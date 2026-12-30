package com.example.data

import android.content.Context
import android.net.Uri
import android.util.Log
import com.example.model.AudioQuality
import com.example.model.CuratedSoundCloudPlaylist
import com.example.model.MoodCategory
import com.example.model.SearchFilterTab
import com.example.model.Track
import com.example.model.TrackSource
import com.example.model.isKaraokeBeat
import com.example.model.karaokeCleanTitle
import com.example.player.AuraMediaCache
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.text.Normalizer
import java.util.Calendar
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.log10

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

open class YouTubeMusicService(
    private val httpClient: OkHttpClient = AuraMediaCache.sharedOkHttpClient
) {
    companion object {
        private const val TAG = "YouTubeMusicService"
        private const val USER_AGENT = "AuraMusic/1.0 (Android; Ad-Free Client)"
        private const val ENGINE_DIRECT = "YouTube + SoundCloud (Fast)"
        private const val ENGINE_YT_INNERTUBE = "YouTube Music (Direct)"
        private const val ENGINE_NEWPIPE = "YouTube + SoundCloud (Direct)"
        private const val ENGINE_SOUNDCLOUD = "SoundCloud (Direct)"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        /** Steps down audio bitrate tier when the network is unstable or rebuffering repeatedly. */
        fun stepDownQuality(current: AudioQuality): AudioQuality = when (current) {
            AudioQuality.HIGH -> AudioQuality.MEDIUM
            AudioQuality.MEDIUM -> AudioQuality.DATA_SAVER
            AudioQuality.DATA_SAVER -> AudioQuality.DATA_SAVER
        }

        private const val STREAM_CACHE_TTL_MS = 210L * 60L * 1000L // 3.5 hours (googlevideo lasts ~6h)
        private const val SOUNDCLOUD_CACHE_TTL_MS = 35L * 60L * 1000L
        /** 15-minute safety margin so a cached googlevideo URL can NEVER expire mid-song. */
        private const val GOOGLEVIDEO_EXPIRY_SAFETY_MARGIN_SEC = 15L * 60L
        private const val FEED_CACHE_TTL_MS = 12L * 60L * 1000L
        private const val SEARCH_CACHE_TTL_MS = 6L * 60L * 1000L
        private const val SOUNDCLOUD_DISCOVERY_BUDGET_MS = 2_400L
        private const val SOUNDCLOUD_PLAYLIST_CACHE_TTL_MS = 18L * 60L * 1000L
        private const val SOUNDCLOUD_PLAYLIST_TRACKS_TTL_MS = 30L * 60L * 1000L

        val DEFAULT_PIPED_INSTANCES = listOf(
            "https://pipedapi.kavin.rocks",
            "https://pipedapi.adminforge.de",
            "https://api.piped.private.coffee"
        )

        val FALLBACK_INVIDIOUS_INSTANCES = listOf(
            "https://inv.nadeko.net",
            "https://yewtu.be"
        )

        private val VIETNAMESE_DIACRITIC_REGEX = Regex("[àáạảãâầấậẩẫăằắặẳẵèéẹẻẽêềếệểễìíịỉĩòóọỏõôồốộổỗơờớợởỡùúụủũưừứựửữỳýỵỷỹđÀÁẠẢÃÂẦẤẬẨẪĂẰẮẶẲẴÈÉẸẺẼÊỀẾỆỂỄÌÍỊỈĨÒÓỌỎÕÔỒỐỘỔỖƠỜỚỢỞỠÙÚỤỦŨƯỪỨỰỬỮỲÝỴỶỸĐ]")

        private val VIETNAMESE_MUSIC_HINTS = listOf(
            "việt", "vietnam", "viet nam", "vpop", "v-pop", "nhạc", "nhac", "tết", "tet",
            "vinahouse", "vietsub", "karaoke", "bolero", "sơn tùng", "son tung", "mtp",
            "hieuthuhai", "đen vâu", "den vau", "hoàng thùy linh", "mỹ tâm", "hà anh tuấn",
            "bùi anh tuấn", "bùi công nam", "vũ.", "tlinh", "wren evans", "low g", "mck",
            "grey d", "hoàng dũng", "phan mạnh quỳnh", "đức phúc", "erik", "hòa minzy", "mono",
            "trúc nhân", "soobin", "bích phương", "amee", "karik", "justatee", "b ray", "binz",
            "andree", "rhyder", "quang hùng", "quang hung", "tăng duy tân", "tang duy tan",
            "phương mỹ chi", "phuong my chi", "dương domic", "duong domic", "anh trai say hi",
            "anh trai vượt ngàn chông gai", "obito", "wxrdie", "24k.right", "buitruonglinh",
            "chillies", "ngọt", "cá hồi hoang", "vũ cát tường", "noo phước thịnh", "khắc việt",
            "trung quân", "văn mai hương", "quân a.p", "quan a.p", "masew", "touliver",
            "rhymastic", "spacespeakers", "hứa kim tuyền", "lyly", "marzuz", "pháo", "datkaa",
            "trịnh đình quang", "kay trần", "lê bảo bình", "chi dân", "hương tràm", "bảo anh",
            "jack", "j97", "k-icm", "rap việt", "rap viet", "indie việt", "lofi việt", "ballad việt"
        )

        private val COMBINING_DIACRITICS_REGEX = Regex("\\p{InCombiningDiacriticalMarks}+")
        private val NON_ALNUM_SPACE_REGEX = Regex("[^\\p{L}\\p{Nd}]+")
        private val TITLE_DECORATOR_BRACKET_REGEX = Regex(
            """[\(\[\{【「][^)\]\}】」]*(?:official|music\s*video|lyric|lyrics|audio|mv|hd|4k|visualizer|color\s*coded|vietsub|engsub|prod\.|feat\.|ft\.)[^)\]\}】」]*[\)\]\}】」]""",
            RegexOption.IGNORE_CASE
        )
        private val TITLE_DECORATOR_PIPE_REGEX = Regex(
            """\s*[\|｜]\s*(?:official.*|mv.*|lyrics?.*|audio.*)$""",
            RegexOption.IGNORE_CASE
        )
        private val DERIVATIVE_MODIFIERS = listOf(
            "remix", "sped up", "speed up", "slowed", "reverb", "nightcore", "8d",
            "mashup", "cover", "parody", "piano version", "lofi", "lo fi", "acoustic", "tiktok"
        )
        private val NON_SONG_MODIFIERS = listOf(
            "reaction", "teaser", "trailer", "shorts", "1 hour", "10 hours",
            "review", "interview", "behind the scenes", "making of", "live stream", "podcast"
        )
        private val KARAOKE_MODIFIERS = listOf(
            "karaoke", "beat", "instrumental", "off vocal", "ktv", "伴奏", "カラオケ"
        )

        /**
         * Normalizes Vietnamese & Unicode text for accent-insensitive search comparison:
         * e.g. "Đen Vâu - Lạc Trôi (Official MV)" -> "den vau lac troi official mv".
         */
        fun normalizeSearchText(raw: String): String {
            if (raw.isBlank()) return ""
            val mappedD = raw
                .replace('đ', 'd')
                .replace('Đ', 'd')
            val stripped = COMBINING_DIACRITICS_REGEX
                .replace(Normalizer.normalize(mappedD, Normalizer.Form.NFD), "")
                .lowercase()
            return NON_ALNUM_SPACE_REGEX.replace(stripped, " ").trim()
        }

        internal fun stripTitleDecorators(rawTitle: String): String {
            val noBrackets = TITLE_DECORATOR_BRACKET_REGEX.replace(rawTitle, " ")
            val noPipe = TITLE_DECORATOR_PIPE_REGEX.replace(noBrackets, " ")
            return normalizeSearchText(noPipe)
        }

        /**
         * Finds the [IntRange] (start inclusive, end exclusive) in [text] that matches [query]
         * accent-insensitively, so typing "lac troi" highlights "Lạc Trôi" in suggestion rows.
         */
        fun findAccentInsensitiveRange(text: String, query: String): IntRange? {
            val trimmedQuery = query.trim()
            if (text.isEmpty() || trimmedQuery.isEmpty()) return null
            val directIdx = text.indexOf(trimmedQuery, ignoreCase = true)
            if (directIdx >= 0) return directIdx until (directIdx + trimmedQuery.length)

            val normQuery = normalizeSearchText(trimmedQuery)
            if (normQuery.isEmpty()) return null

            val normBuilder = StringBuilder(text.length)
            val origIndices = IntArray(text.length * 2)
            var outLen = 0
            var lastWasSpace = true
            for (i in text.indices) {
                val ch = text[i]
                val mapped = when (ch) {
                    'đ', 'Đ' -> "d"
                    else -> COMBINING_DIACRITICS_REGEX.replace(
                        Normalizer.normalize(ch.toString(), Normalizer.Form.NFD),
                        ""
                    ).lowercase()
                }
                for (c in mapped) {
                    if (c.isLetterOrDigit()) {
                        normBuilder.append(c)
                        if (outLen < origIndices.size) origIndices[outLen] = i
                        outLen++
                        lastWasSpace = false
                    } else if (!lastWasSpace) {
                        normBuilder.append(' ')
                        if (outLen < origIndices.size) origIndices[outLen] = i
                        outLen++
                        lastWasSpace = true
                    }
                }
            }
            val normText = normBuilder.toString().trimEnd()
            val matchStart = normText.indexOf(normQuery)
            if (matchStart < 0) return null
            val matchEndIdx = (matchStart + normQuery.length - 1).coerceAtMost(outLen - 1)
            val startOrig = origIndices[matchStart]
            val endOrig = (origIndices[matchEndIdx] + 1).coerceAtMost(text.length)
            return if (endOrig > startOrig) startOrig until endOrig else null
        }

        private fun levenshteinWithin1(a: String, b: String): Boolean {
            if (a == b) return true
            val lenDiff = kotlin.math.abs(a.length - b.length)
            if (lenDiff > 1) return false
            if (a.length == b.length) {
                var diffs = 0
                var firstDiff = -1
                for (i in a.indices) {
                    if (a[i] != b[i]) {
                        diffs++
                        if (diffs == 1) firstDiff = i
                        else if (diffs == 2) {
                            // Allow adjacent character transposition (e.g. "lca" vs "lac")
                            if (i == firstDiff + 1 && a[firstDiff] == b[i] && a[i] == b[firstDiff]) {
                                continue
                            }
                            return false
                        } else {
                            return false
                        }
                    }
                }
                return diffs <= 2
            }
            val shorter = if (a.length < b.length) a else b
            val longer = if (a.length < b.length) b else a
            var i = 0
            var j = 0
            var skipped = false
            while (i < shorter.length && j < longer.length) {
                if (shorter[i] == longer[j]) {
                    i++
                    j++
                } else {
                    if (skipped) return false
                    skipped = true
                    j++
                }
            }
            return true
        }
    }

    private data class CachedStream(
        val result: StreamExtractionResult,
        val cachedAtMs: Long,
        val expiresAtMs: Long
    )

    private data class CachedDiscovery(
        val result: DiscoveryResult,
        val cachedAtMs: Long
    )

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
            clientVersion = "1.65.10",
            userAgent = "com.google.android.apps.youtube.vr.oculus/1.65.10 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip",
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

    private val streamCache = ConcurrentHashMap<String, CachedStream>()
    private val videoStreamCache = ConcurrentHashMap<String, CachedStream>()
    private val inFlightExtractions = ConcurrentHashMap<String, Deferred<StreamExtractionResult?>>()
    private val extractionScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val cachePersistenceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile
    private var persistCacheJob: Job? = null
    private val homeFeedCache = ConcurrentHashMap<String, CachedDiscovery>()
    private val seasonalTrendCache = ConcurrentHashMap<String, CachedDiscovery>()
    private val searchCache = ConcurrentHashMap<String, CachedDiscovery>()
    private val suggestionCache = ConcurrentHashMap<String, Pair<List<String>, Long>>()
    private val relatedTracksCache = ConcurrentHashMap<String, Pair<List<Track>, Long>>()
    private val scPlaylistsCache = ConcurrentHashMap<String, Pair<List<CuratedSoundCloudPlaylist>, Long>>()
    private val scPlaylistTracksCache = ConcurrentHashMap<String, Pair<List<Track>, Long>>()
    private val prefetchSemaphore = Semaphore(2)

    private fun <K, V> trimMapIfNeeded(map: ConcurrentHashMap<K, V>, maxEntries: Int) {
        if (map.size <= maxEntries) return
        val toRemove = (maxEntries / 4).coerceAtLeast(1)
        val keys = map.keys.take(toRemove)
        keys.forEach { map.remove(it) }
    }

    private fun trimStreamCacheIfNeeded(
        map: ConcurrentHashMap<String, CachedStream>,
        maxEntries: Int,
        dropCount: Int
    ) {
        if (map.size <= maxEntries) return
        val oldestKeys = map.entries
            .sortedBy { it.value.cachedAtMs }
            .take(dropCount)
            .map { it.key }
        oldestKeys.forEach { map.remove(it) }
    }

    @Volatile
    private var connectionsPrewarmed = false

    /**
     * Warms up the HTTP/2 TLS connection pool to both YouTube & YouTube Music InnerTube hosts on
     * app startup so the very first song tap skips ~150-300ms of DNS + TCP + TLS handshake overhead.
     */
    fun prewarmConnections() {
        if (connectionsPrewarmed) return
        connectionsPrewarmed = true
        extractionScope.launch {
            listOf(
                "https://www.youtube.com/generate_204",
                "https://music.youtube.com/generate_204"
            ).forEach { target ->
                launch {
                    runCatching {
                        val req = Request.Builder()
                            .url(target)
                            .head()
                            .header("User-Agent", USER_AGENT)
                            .build()
                        httpClient.newCall(req).execute().close()
                    }
                }
            }
        }
    }

    @Volatile
    var onStreamCacheUpdated: ((Map<String, Triple<String, List<String>, Long>>) -> Unit)? = null

    @Volatile
    var customInstanceUrl: String = ""

    @Volatile
    var lastHealthyInstance: String? = ENGINE_DIRECT

    @Volatile
    var activeRegion: MusicRegion = RegionCatalog.GLOBAL

    fun getCachedHomeFeed(
        mood: MoodCategory,
        region: MusicRegion = activeRegion,
        karaokeMode: Boolean = false
    ): DiscoveryResult? {
        val key = "${region.code}|${mood.name}|$karaokeMode|${customInstanceUrl.trim()}"
        val entry = homeFeedCache[key] ?: return null
        return if (System.currentTimeMillis() - entry.cachedAtMs <= FEED_CACHE_TTL_MS) {
            entry.result
        } else {
            homeFeedCache.remove(key)
            null
        }
    }

    fun getCachedSeasonalHotTrends(
        eventType: SeasonalEventType,
        region: MusicRegion = activeRegion
    ): DiscoveryResult? {
        val key = "${region.code}|${eventType.name}"
        val entry = seasonalTrendCache[key] ?: return null
        return if (System.currentTimeMillis() - entry.cachedAtMs <= FEED_CACHE_TTL_MS) {
            entry.result
        } else {
            seasonalTrendCache.remove(key)
            null
        }
    }

    fun getCachedSoundCloudPlaylists(region: MusicRegion = activeRegion): List<CuratedSoundCloudPlaylist>? {
        val entry = scPlaylistsCache[region.code] ?: return null
        return if (System.currentTimeMillis() - entry.second <= SOUNDCLOUD_PLAYLIST_CACHE_TTL_MS) {
            entry.first
        } else {
            scPlaylistsCache.remove(region.code)
            null
        }
    }

    fun getCachedSoundCloudPlaylistTracks(playlistUrl: String): List<Track>? {
        val entry = scPlaylistTracksCache[playlistUrl] ?: return null
        return if (System.currentTimeMillis() - entry.second <= SOUNDCLOUD_PLAYLIST_TRACKS_TTL_MS) {
            entry.first
        } else {
            scPlaylistTracksCache.remove(playlistUrl)
            null
        }
    }

    /**
     * Computes exact expiration timestamp (ms) for a resolved stream URL:
     * combines our configured TTL with any signed `expire=` query parameter (minus a 15-minute
     * safety margin so a cached URL can never expire mid-song).
     */
    internal fun computeStreamExpiryMs(url: String?, cachedAtMs: Long, maxTtlMs: Long): Long {
        val ttlDeadline = cachedAtMs + maxTtlMs
        if (url.isNullOrBlank()) return ttlDeadline
        val expireSec = runCatching { Uri.parse(url).getQueryParameter("expire")?.toLongOrNull() }.getOrNull()
            ?: return ttlDeadline
        val safeUrlDeadlineMs = (expireSec - GOOGLEVIDEO_EXPIRY_SAFETY_MARGIN_SEC) * 1000L
        return minOf(ttlDeadline, safeUrlDeadlineMs)
    }

    private fun getValidCachedStream(
        map: ConcurrentHashMap<String, CachedStream>,
        cacheKey: String
    ): StreamExtractionResult? {
        val cached = map[cacheKey] ?: return null
        val url = cached.result.streamUrl.orEmpty()
        val now = System.currentTimeMillis()
        if (url.startsWith("http") && now < cached.expiresAtMs && !isGoogleVideoUrlExpired(url)) {
            return cached.result
        }
        map.remove(cacheKey)
        return null
    }

    fun hydratePersistedStreamCache(entries: Map<String, Triple<String, List<String>, Long>>) {
        val now = System.currentTimeMillis()
        entries.forEach { (key, triple) ->
            val (url, fallbacks, ts) = triple
            val expiresAt = computeStreamExpiryMs(url, ts, STREAM_CACHE_TTL_MS)
            if (url.startsWith("http") && now < expiresAt && !isGoogleVideoUrlExpired(url)) {
                // Eagerly infer & register client User-Agent so cold-start cached URLs stream at full CDN speed
                AuraMediaCache.resolveUserAgentFor(url)
                fallbacks.forEach { AuraMediaCache.resolveUserAgentFor(it) }
                streamCache[key] = CachedStream(
                    result = StreamExtractionResult(
                        streamUrl = url,
                        instanceUsed = "Disk Cache",
                        fallbackUrls = fallbacks.filter { !isGoogleVideoUrlExpired(it) }
                    ),
                    cachedAtMs = ts,
                    expiresAtMs = expiresAt
                )
            }
        }
        trimStreamCacheIfNeeded(streamCache, maxEntries = 240, dropCount = 50)
    }

    private fun putStreamCache(
        cacheKey: String,
        result: StreamExtractionResult,
        ttlMs: Long = STREAM_CACHE_TTL_MS,
        persistToDisk: Boolean = true
    ) {
        val url = result.streamUrl
        if (url.isNullOrBlank()) return
        val now = System.currentTimeMillis()
        val expiresAt = computeStreamExpiryMs(url, now, ttlMs)
        if (expiresAt <= now) return
        streamCache[cacheKey] = CachedStream(result, now, expiresAt)
        trimStreamCacheIfNeeded(streamCache, maxEntries = 240, dropCount = 50)
        if (persistToDisk) {
            schedulePersistCacheSnapshot()
        }
    }

    private fun putVideoStreamCache(cacheKey: String, result: StreamExtractionResult) {
        val url = result.streamUrl
        if (url.isNullOrBlank()) return
        val now = System.currentTimeMillis()
        val expiresAt = computeStreamExpiryMs(url, now, STREAM_CACHE_TTL_MS)
        if (expiresAt <= now) return
        videoStreamCache[cacheKey] = CachedStream(result, now, expiresAt)
        trimStreamCacheIfNeeded(videoStreamCache, maxEntries = 80, dropCount = 20)
    }

    private fun schedulePersistCacheSnapshot() {
        persistCacheJob?.cancel()
        persistCacheJob = cachePersistenceScope.launch {
            delay(1_500L)
            flushCacheSnapshotNow()
        }
    }

    private fun flushCacheSnapshotNow() {
        val listener = onStreamCacheUpdated ?: return
        val now = System.currentTimeMillis()
        val snapshot = HashMap<String, Triple<String, List<String>, Long>>(streamCache.size)
        streamCache.forEach { (key, cached) ->
            val url = cached.result.streamUrl
            if (!url.isNullOrBlank() && url.startsWith("http") && now < cached.expiresAtMs) {
                snapshot[key] = Triple(url, cached.result.fallbackUrls, cached.cachedAtMs)
            }
        }
        listener.invoke(snapshot)
    }

    internal fun isGoogleVideoUrlExpired(url: String): Boolean {
        val expireSec = runCatching { Uri.parse(url).getQueryParameter("expire")?.toLongOrNull() }.getOrNull()
            ?: return false
        val nowSec = System.currentTimeMillis() / 1000L
        return expireSec <= nowSec + GOOGLEVIDEO_EXPIRY_SAFETY_MARGIN_SEC
    }

    open fun invalidateStreamCache(trackKey: String) {
        val keys = streamCache.keys.filter { it.startsWith("$trackKey|") }
        keys.forEach { streamCache.remove(it) }
        videoStreamCache.keys.removeIf { it.startsWith("video|$trackKey|") }
        schedulePersistCacheSnapshot()
    }

    /** Clears all IP-bound stream URLs when network transport changes (e.g. Wi-Fi <-> 4G/5G). */
    open fun invalidateAllStreamCaches() {
        streamCache.clear()
        videoStreamCache.clear()
        schedulePersistCacheSnapshot()
    }

    /**
     * Proactive audio warm-up:
     * 1. Extracts & caches stream URLs for up to 10 visible/upcoming tracks in parallel via
     *    single-flight coalescing (if user taps mid-prefetch, tap joins the exact running call!).
     * 2. Pre-caches the first 512 KB (~25-32s of audio) straight into ExoPlayer's SimpleCache for
     *    the top [headPreCacheCount] tracks so tapping them starts audio in ~0-50ms!
     * 3. Downloads 100% complete local audio files in the background for the top [audioBytePreCacheCount]
     *    tracks (e.g. next 1-2 tracks in the queue) so transitions are instant and never drop mid-song.
     */
    suspend fun prefetchAudioStreams(
        tracks: List<Track>,
        quality: AudioQuality = AudioQuality.HIGH,
        appContext: Context? = null,
        audioBytePreCacheCount: Int = 0,
        headPreCacheCount: Int = 0
    ) = withContext(Dispatchers.IO) {
        val targets = tracks
            .filter {
                (it.sourceType == TrackSource.PIPED && it.id.isNotBlank() && !it.streamUrl.startsWith("http")) ||
                    (it.sourceType == TrackSource.SOUNDCLOUD && it.streamUrl.startsWith("http"))
            }
            .distinctBy { it.id }
            .take(6)

        coroutineScope {
            targets.forEachIndexed { index, track ->
                launch {
                    AuraMediaCache.yieldForPrimaryPlaybackIfNeeded()
                    prefetchSemaphore.withPermit {
                        AuraMediaCache.yieldForPrimaryPlaybackIfNeeded()
                        runCatching {
                            // If already 100% cached on disk, skip network completely
                            if (appContext != null &&
                                AuraMediaCache.getCompletedTrackFile(appContext, track.id, quality) != null
                            ) {
                                return@runCatching
                            }

                            val extracted = if (track.sourceType == TrackSource.SOUNDCLOUD) {
                                extractSoundCloudStream(track.streamUrl, quality)
                            } else {
                                extractCoalescedFastInnerTube(track.id, quality)
                            }

                            if (appContext != null && extracted != null) {
                                val candidates = buildList {
                                    extracted.streamUrl?.let(::add)
                                    addAll(extracted.fallbackUrls)
                                }.filter { it.startsWith("http") && !it.contains(".m3u8", ignoreCase = true) }

                                if (candidates.isNotEmpty()) {
                                    if (index < audioBytePreCacheCount) {
                                        AuraMediaCache.ensureFullTrackDownloaded(
                                            context = appContext,
                                            trackId = track.id,
                                            quality = quality,
                                            candidateUrls = candidates,
                                            isBackgroundPreload = true
                                        )
                                    } else if (index < headPreCacheCount) {
                                        AuraMediaCache.precacheHeadBytes(
                                            context = appContext,
                                            trackId = track.id,
                                            quality = quality,
                                            url = candidates.first()
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    /**
     * Single-flight coalesced fast InnerTube extraction:
     * If a background prefetch and a user tap ask for the same (videoId, quality) simultaneously,
     * both share the exact same in-flight network request instead of duplicating work!
     */
    private suspend fun extractCoalescedFastInnerTube(
        videoId: String,
        quality: AudioQuality
    ): StreamExtractionResult? {
        val cacheKey = "$videoId|${quality.name}"
        getValidCachedStream(streamCache, cacheKey)?.let { return it }

        inFlightExtractions[cacheKey]?.let { existing ->
            return runCatching { existing.await() }.getOrNull()
        }

        val deferred = extractionScope.async {
            extractFastInnerTubeRace(videoId, quality)?.also { fast ->
                if (!fast.streamUrl.isNullOrBlank()) {
                    putStreamCache(cacheKey, fast)
                    lastHealthyInstance = fast.instanceUsed
                }
            }
        }

        val raced = inFlightExtractions.putIfAbsent(cacheKey, deferred)
        val active = if (raced != null) {
            deferred.cancel()
            raced
        } else {
            deferred.invokeOnCompletion { inFlightExtractions.remove(cacheKey, deferred) }
            deferred
        }
        return runCatching { active.await() }.getOrNull()
    }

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

    /**
     * Fetches real-time Hot Trend tracks for an active seasonal calendar event (e.g., Christmas
     * countdown, upcoming Tết, or regional Top Streams) and ranks them by real stream counts.
     */
    suspend fun fetchSeasonalHotTrends(
        event: SeasonalEventInfo,
        region: MusicRegion = activeRegion,
        forceRefresh: Boolean = false
    ): DiscoveryResult = withContext(Dispatchers.IO) {
        activeRegion = region
        val cacheKey = "${region.code}|${event.type.name}"
        if (!forceRefresh) {
            seasonalTrendCache[cacheKey]?.let { cached ->
                if (System.currentTimeMillis() - cached.cachedAtMs <= FEED_CACHE_TTL_MS) {
                    return@withContext cached.result
                }
            }
        }

        val custom = customInstanceUrl.trim().trimEnd('/')
        val hasCustomInstance = custom.startsWith("http://") || custom.startsWith("https://")
        val isoRegion = if (region.code == "GLOBAL") "US" else region.code
        val langCode = region.languageCode

        val (combinedRaw, activeLabel) = coroutineScope {
            // Prioritize official YouTube Music Charts for Top Streams (and regional hit validation)
            val chartsJob = async {
                if (!hasCustomInstance && event.type == SeasonalEventType.TOP_STREAMS) {
                    withTimeoutOrNull(3_200L) {
                        runCatching { fetchYouTubeMusicCharts(isoRegion, langCode) }
                            .onFailure { Log.w(TAG, "YT Music Charts browse failed ($isoRegion): ${it.message}") }
                            .getOrDefault(emptyList())
                    } ?: emptyList()
                } else {
                    emptyList()
                }
            }

            // Query official YouTube Music + verified high-view standard videos in parallel
            val ytJobs = event.ytQueries.mapIndexed { idx, q ->
                async {
                    fetchYouTubeTracksFast(
                        query = q,
                        isoRegion = isoRegion,
                        isTrending = idx == 0 && event.type == SeasonalEventType.TOP_STREAMS,
                        hasCustomInstance = hasCustomInstance,
                        hlCode = langCode
                    )
                }
            }

            // Fetch standard YouTube search sorted by view count / official MVs for seasonal hits
            val highViewStdJob = async {
                if (!hasCustomInstance && event.ytQueries.isNotEmpty()) {
                    withTimeoutOrNull(3_200L) {
                        runCatching {
                            searchInnerTubeStandard(
                                query = event.ytQueries.first(),
                                glCode = isoRegion,
                                hlCode = langCode,
                                sortByViews = true
                            )
                        }.getOrDefault(emptyList())
                    } ?: emptyList()
                } else {
                    emptyList()
                }
            }

            val chartTracks = chartsJob.await()
            val ytResults = ytJobs.awaitAll()
            val highViewTracks = highViewStdJob.await()
            val allYt = (chartTracks + ytResults.flatMap { it.first } + highViewTracks).distinctBy { it.id }
            val sourceLabel = when {
                chartTracks.isNotEmpty() -> "YouTube Music Charts"
                else -> ytResults.firstNotNullOfOrNull { it.second }
            }
            Pair(allYt, sourceLabel)
        }

        val ranked = SeasonalTrendEngine.rankHotTrendTracks(
            rawTracks = combinedRaw,
            eventBadge = event.tabLabel,
            maxTotal = 16,
            regionBoost = { regionTrackBoost(it, region) }
        )
        if (ranked.isNotEmpty()) {
            val result = DiscoveryResult(
                tracks = ranked,
                activeInstance = activeLabel ?: ENGINE_DIRECT,
                usedFallback = false
            )
            seasonalTrendCache[cacheKey] = CachedDiscovery(result, System.currentTimeMillis())
            return@withContext result
        }

        DiscoveryResult(
            tracks = DemoCatalog.tracks.take(8).map { it.copy(vibeBadge = event.tabLabel) },
            activeInstance = null,
            usedFallback = true
        )
    }

    /**
     * Ultra-fast location-aware predictive search suggestions powered by YouTube's autocomplete API.
     * Prioritizes predictions matching the user's active region & language (e.g., Việt Nam).
     */
    suspend fun fetchSearchSuggestions(
        query: String,
        region: MusicRegion = activeRegion
    ): List<String> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext emptyList()
        val isoRegion = if (region.code == "GLOBAL") "US" else region.code
        val lang = region.languageCode
        val cacheKey = "${trimmed.lowercase()}|$isoRegion|$lang|${SeasonalTrendEngine.activeEventCacheTag()}"
        suggestionCache[cacheKey]?.let { (cached, ts) ->
            if (System.currentTimeMillis() - ts <= SEARCH_CACHE_TTL_MS) {
                return@withContext cached
            }
        }

        val encoded = Uri.encode(trimmed)
        val url = "https://suggestqueries.google.com/complete/search?client=firefox&ds=yt&hl=$lang&gl=$isoRegion&q=$encoded"
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/131.0.0.0 Mobile Safari/537.36")
            .header("Accept-Language", region.acceptLanguageHeader)
            .get()
            .build()

        val rawSuggestions = runCatching {
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use emptyList()
                val body = response.body?.string() ?: return@use emptyList()
                val arr = JSONArray(body)
                val items = arr.optJSONArray(1) ?: return@use emptyList()
                buildList<String> {
                    for (i in 0 until items.length()) {
                        val term = items.optString(i, "").trim()
                        if (term.isNotEmpty() && !term.equals(trimmed, ignoreCase = true)) {
                            add(term)
                        }
                        if (size >= 12) break
                    }
                }
            }
        }.getOrDefault(emptyList())

        val prioritized = rankSearchSuggestions(rawSuggestions, trimmed, region).take(8)
        if (prioritized.isNotEmpty()) {
            suggestionCache[cacheKey] = prioritized to System.currentTimeMillis()
            trimMapIfNeeded(suggestionCache, maxEntries = 100)
        }
        prioritized
    }

    /**
     * Ranks autocomplete suggestions strictly by closeness to [query] combined with active
     * seasonal/event spotlight hits (e.g. "All I Want for Christmas Is You" on "all" in December),
     * preserving Google Suggest's popularity order with only a gentle region tie-breaker.
     */
    internal fun rankSearchSuggestions(
        suggestions: List<String>,
        query: String,
        region: MusicRegion,
        now: Calendar = Calendar.getInstance()
    ): List<String> {
        val normQuery = normalizeSearchText(query)
        val rawLowerQuery = query.trim().lowercase()
        val useRegionTieBreaker = region.code !in setOf("GLOBAL", "US", "GB")
        val seasonalSpotlights = SeasonalTrendEngine.matchingSeasonalSpotlights(query, region, now)

        val mergedCandidates = buildList<String> {
            seasonalSpotlights.forEach { hit ->
                val candidate = hit.displaySuggestion
                val normCand = normalizeSearchText(candidate)
                if (normCand != normQuery && none { normalizeSearchText(it) == normCand }) {
                    add(candidate)
                }
            }
            suggestions.forEach { term ->
                val normTerm = normalizeSearchText(term)
                if (none { normalizeSearchText(it) == normTerm }) {
                    add(term)
                }
            }
        }
        if (mergedCandidates.size <= 1) return mergedCandidates

        return mergedCandidates.mapIndexed { idx, term ->
            val normTerm = normalizeSearchText(term)
            var score = (16 - idx.coerceAtMost(16)) * 2.0
            if (normQuery.isNotEmpty()) {
                when {
                    normTerm == normQuery -> score += 120.0
                    normTerm.startsWith("$normQuery ") || normTerm.startsWith(normQuery) -> score += 65.0
                    normTerm.contains(normQuery) -> score += 35.0
                }
                if (term.lowercase().startsWith(rawLowerQuery)) {
                    score += 6.0
                }
            }
            val matchedSpotlight = seasonalSpotlights.firstOrNull { hit ->
                val hitTitle = normalizeSearchText(hit.title)
                normTerm.contains(hitTitle)
            }
            if (matchedSpotlight != null) {
                score += 75.0 * matchedSpotlight.priorityWeight
            }
            if (useRegionTieBreaker) {
                score += (regionAffinityScore(term, region) * 0.8).coerceAtMost(3.0)
            }
            term to score
        }.sortedByDescending { it.second }.map { it.first }
    }

    /**
     * Computes how closely [track] matches the user's [query] (accent-insensitive, Vietnamese
     * `đ`/`d`-aware, token-reordering-aware, and 1-char typo tolerant).
     * Returns a pair of (totalScore, pureTextMatchScore).
     */
    internal fun scoreTrackRelevance(
        track: Track,
        query: String,
        sourceIndex: Int,
        region: MusicRegion = activeRegion,
        prioritizeKaraokeBeat: Boolean = false,
        now: Calendar = Calendar.getInstance()
    ): Pair<Double, Double> {
        val normQuery = normalizeSearchText(query)
        if (normQuery.isEmpty()) {
            val base = (20 - sourceIndex.coerceAtMost(20)).toDouble()
            return base to 0.0
        }
        val rawLowerQuery = query.trim().lowercase()
        val queryTokens = normQuery.split(' ').filter { it.isNotEmpty() }

        val normTitle = normalizeSearchText(track.title)
        val cleanTitle = stripTitleDecorators(track.title).ifEmpty { normTitle }
        val normArtist = normalizeSearchText(track.artist)
        val normCombined = "$cleanTitle $normArtist".trim()
        val rawLowerTitle = track.title.trim().lowercase()

        val titleTokens = cleanTitle.split(' ').filter { it.isNotEmpty() }
        val fullTitleTokens = normTitle.split(' ').filter { it.isNotEmpty() }
        val artistTokens = normArtist.split(' ').filter { it.isNotEmpty() }

        var textScore = 0.0

        // 1. Exact / prefix / phrase match on title, artist, or title+artist
        when {
            cleanTitle == normQuery || normTitle == normQuery -> {
                textScore += 145.0
                if (rawLowerTitle == rawLowerQuery || rawLowerTitle.startsWith("$rawLowerQuery ")) {
                    textScore += 8.0
                }
            }
            cleanTitle.startsWith("$normQuery ") || normTitle.startsWith("$normQuery ") -> {
                val extraPenalty = ((cleanTitle.length - normQuery.length).coerceAtLeast(0) * 0.35).coerceAtMost(18.0)
                textScore += 112.0 - extraPenalty
            }
            cleanTitle.startsWith(normQuery) || normTitle.startsWith(normQuery) -> {
                val extraPenalty = ((cleanTitle.length - normQuery.length).coerceAtLeast(0) * 0.35).coerceAtMost(18.0)
                textScore += 104.0 - extraPenalty
            }
            cleanTitle.contains(normQuery) || normTitle.contains(normQuery) -> {
                textScore += 82.0
            }
            normCombined == normQuery -> {
                textScore += 120.0
            }
            normCombined.contains(normQuery) -> {
                textScore += 74.0
            }
        }

        // Artist match (crucial when searching an artist name or "artist + song")
        when {
            normArtist == normQuery -> textScore += 92.0
            normArtist.startsWith("$normQuery ") || normArtist.startsWith(normQuery) -> textScore += 66.0
            normArtist.contains(normQuery) -> textScore += 44.0
        }

        // 2. Token-level coverage (handles word reordering like "son tung lac troi" & minor typos)
        if (queryTokens.isNotEmpty()) {
            var matchedWeight = 0.0
            var matchedCount = 0
            var lastTitleTokenPos = -1
            var inOrderTitleHits = 0

            for (qt in queryTokens) {
                val exactTitleIdx = titleTokens.indexOfFirst { it == qt }
                val weight = when {
                    exactTitleIdx >= 0 -> {
                        if (exactTitleIdx > lastTitleTokenPos) {
                            inOrderTitleHits++
                            lastTitleTokenPos = exactTitleIdx
                        }
                        1.0
                    }
                    fullTitleTokens.any { it == qt } -> 0.94
                    artistTokens.any { it == qt } -> 0.92
                    titleTokens.any { it.startsWith(qt) || (qt.length >= 3 && qt.startsWith(it) && it.length >= 3) } -> 0.82
                    artistTokens.any { it.startsWith(qt) } -> 0.74
                    qt.length >= 4 && titleTokens.any { levenshteinWithin1(qt, it) } -> 0.66
                    qt.length >= 4 && artistTokens.any { levenshteinWithin1(qt, it) } -> 0.58
                    else -> 0.0
                }
                if (weight > 0.0) {
                    matchedWeight += weight
                    matchedCount++
                }
            }

            val coverage = matchedWeight / queryTokens.size.toDouble()
            textScore += coverage * 80.0
            if (matchedCount == queryTokens.size) {
                textScore += 28.0
            }
            if (queryTokens.size >= 2 && inOrderTitleHits == queryTokens.size) {
                textScore += 14.0
            }
        }

        var totalScore = textScore

        // 3. Penalize derivative / non-song noise unless the user explicitly asked for it
        val rawTitleLower = track.title.lowercase()
        val normTitleForModifiers = normTitle
        for (mod in DERIVATIVE_MODIFIERS) {
            if (normTitleForModifiers.contains(mod) && !normQuery.contains(mod)) {
                totalScore -= 20.0
                break
            }
        }
        for (mod in NON_SONG_MODIFIERS) {
            if (normTitleForModifiers.contains(mod) && !normQuery.contains(mod)) {
                totalScore -= 34.0
                break
            }
        }
        val hasKaraokeMarker = track.isKaraokeBeat || KARAOKE_MODIFIERS.any { rawTitleLower.contains(it) || normTitleForModifiers.contains(it) }
        val userAskedKaraoke = KARAOKE_MODIFIERS.any { rawLowerQuery.contains(it) || normQuery.contains(it) }
        if (prioritizeKaraokeBeat) {
            if (hasKaraokeMarker) totalScore += 28.0
            if (rawTitleLower.contains("beat chuẩn") || rawTitleLower.contains("tone nam") || rawTitleLower.contains("tone nữ")) {
                totalScore += 5.0
            }
        } else if (hasKaraokeMarker && !userAskedKaraoke) {
            totalScore -= 24.0
        }

        // 4. Popularity (most-played/most-searched hits) & active seasonal/event boost
        if (track.streamCount > 0L) {
            val popularityBoost = (log10(track.streamCount.toDouble() + 1.0) * 4.2).coerceAtMost(42.0)
            totalScore += popularityBoost
        }
        if (!prioritizeKaraokeBeat) {
            totalScore += SeasonalTrendEngine.seasonalEventBoostScore(
                track = track,
                query = query,
                region = region,
                now = now
            )
        }

        // 5. Gentle tie-breakers: original engine rank, official studio release, source & region
        totalScore += (18 - sourceIndex.coerceAtMost(18)) * 1.2
        if (track.isOfficialChannel) {
            totalScore += 10.0
        }
        if (track.sourceType == TrackSource.SOUNDCLOUD) {
            // Compete fairly on query closeness; only gently prefer official YT studio release on ties
            totalScore -= 4.0
        }
        if (region.code !in setOf("GLOBAL", "US", "GB")) {
            val affinity = regionAffinityScore("${track.title} ${track.artist}", region)
            totalScore += (affinity * 1.2).coerceAtMost(6.0)
        }

        return totalScore to textScore
    }

    /**
     * Merges and ranks YouTube + SoundCloud search results by closest match to [query],
     * popularity (`streamCount`), and active seasonal/event trends.
     */
    internal fun rankSearchTracks(
        primaryTracks: List<Track>,
        secondaryTracks: List<Track>,
        query: String,
        region: MusicRegion = activeRegion,
        prioritizeKaraokeBeat: Boolean = false,
        now: Calendar = Calendar.getInstance()
    ): List<Track> {
        val candidates = ArrayList<Pair<Track, Double>>(primaryTracks.size + secondaryTracks.size)
        val seenIds = HashSet<String>(primaryTracks.size + secondaryTracks.size)

        primaryTracks.forEachIndexed { idx, track ->
            if (seenIds.add(track.id)) {
                val (score, _) = scoreTrackRelevance(track, query, idx, region, prioritizeKaraokeBeat, now)
                candidates.add(track to score)
            }
        }
        secondaryTracks.forEachIndexed { idx, track ->
            if (seenIds.add(track.id)) {
                val (score, _) = scoreTrackRelevance(track, query, idx, region, prioritizeKaraokeBeat, now)
                candidates.add(track to score)
            }
        }

        return candidates
            .sortedByDescending { it.second }
            .map { it.first }
    }

    private fun regionAffinityScore(text: String, region: MusicRegion): Int {
        if (text.isBlank()) return 0
        val lower = text.lowercase()
        return when (region.code.uppercase()) {
            "VN" -> {
                var score = 0
                if (VIETNAMESE_DIACRITIC_REGEX.containsMatchIn(text)) score += 3
                if (VIETNAMESE_MUSIC_HINTS.any { lower.contains(it) }) score += 2
                score
            }
            "KR" -> if (text.any { it in '\uAC00'..'\uD7A3' } || lower.contains("kpop") || lower.contains("k-pop")) 3 else 0
            "JP" -> if (text.any { it in '\u3040'..'\u30FF' } || lower.contains("jpop") || lower.contains("j-pop")) 3 else 0
            "TH" -> if (text.any { it in '\u0E00'..'\u0E7F' } || lower.contains("thailand") || lower.contains("t-pop")) 3 else 0
            "ID" -> if (lower.contains("indonesia") || lower.contains("indo") || lower.contains("lagu")) 2 else 0
            "FR" -> if (lower.contains("français") || lower.contains("france") || lower.contains("chanson")) 2 else 0
            "DE" -> if (lower.contains("deutsch") || lower.contains("germany") || lower.contains("musik")) 2 else 0
            "BR" -> if (lower.contains("brasil") || lower.contains("brazil") || lower.contains("sertanejo") || lower.contains("funk")) 2 else 0
            else -> 0
        }
    }

    /**
     * Strong numerical regional boost for Home/Trending ranking so when region == VN,
     * genuine Vietnamese songs reliably lead Quick Picks, Trending, and Top Streams instead of
     * being overshadowed by multi-billion-view global English tracks.
     */
    private fun regionTrackBoost(track: Track, region: MusicRegion): Double {
        if (region.code == "GLOBAL" || region.code == "US" || region.code == "GB") return 0.0
        val affinity = regionAffinityScore("${track.title} ${track.artist} ${track.vibeBadge}", region)
        if (affinity <= 0) return 0.0
        return if (region.code == "VN") {
            when {
                affinity >= 5 -> 130.0
                affinity >= 3 -> 100.0
                else -> 78.0
            }
        } else {
            affinity * 28.0
        }
    }

    suspend fun fetchHomeFeed(
        mood: MoodCategory,
        region: MusicRegion = activeRegion,
        forceRefresh: Boolean = false,
        diversitySeed: Int = 0,
        karaokeMode: Boolean = false,
        onPartialResult: ((DiscoveryResult) -> Unit)? = null
    ): DiscoveryResult = withContext(Dispatchers.IO) {
        activeRegion = region
        val cacheKey = "${region.code}|${mood.name}|$karaokeMode|${customInstanceUrl.trim()}"
        if (!forceRefresh) {
            homeFeedCache[cacheKey]?.let { cached ->
                if (System.currentTimeMillis() - cached.cachedAtMs <= FEED_CACHE_TTL_MS) {
                    return@withContext cached.result
                }
            }
        }

        val custom = customInstanceUrl.trim().trimEnd('/')
        val hasCustomInstance = custom.startsWith("http://") || custom.startsWith("https://")
        val isoRegion = if (region.code == "GLOBAL") "US" else region.code
        val buckets = SeasonalTrendEngine.diverseHomeBuckets(
            mood = mood,
            region = region,
            seed = diversitySeed
        )
        val regionTag = region.moodRegionTag.trim()
        val moodQuery = if (karaokeMode) mood.karaokeSearchQuery else mood.searchQuery
        val scQuery = if (region.code == "VN") {
            when (mood) {
                MoodCategory.ALL -> "nhac viet vpop remix lofi hot"
                MoodCategory.CHILL -> "nhac viet lofi chill acoustic"
                MoodCategory.FOCUS -> "nhac viet piano lofi khong loi"
                MoodCategory.WORKOUT -> "nhac viet remix vinahouse tap gym"
                MoodCategory.LATE_NIGHT -> "nhac viet dem khuya lofi ballad"
                MoodCategory.ENERGIZE -> "nhac tre viet nam remix soi dong"
                MoodCategory.INDIE -> "indie viet nam acoustic chill"
            }
        } else if (mood == MoodCategory.ALL) {
            region.scTrendingQuery
        } else if (regionTag.isNotEmpty()) {
            "$moodQuery $regionTag"
        } else {
            moodQuery
        }

        val (mixedTracks, activeLabel) = coroutineScope {
            val soundCloudDeferred = async {
                withTimeoutOrNull(SOUNDCLOUD_DISCOVERY_BUDGET_MS) {
                    runCatching { searchSoundCloudWithNewPipe(scQuery) }
                        .onFailure { Log.w(TAG, "SoundCloud home feed failed (${mood.label}/${region.code}): ${it.message}") }
                        .getOrDefault(emptyList())
                } ?: emptyList()
            }

            // Official YouTube Music Charts seed for MoodCategory.ALL so regional studio hits anchor Home & Karaoke Lobby
            val chartsDeferred = async {
                if (!hasCustomInstance && mood == MoodCategory.ALL && diversitySeed == 0) {
                    withTimeoutOrNull(3_200L) {
                        runCatching { fetchYouTubeMusicCharts(isoRegion, region.languageCode) }
                            .getOrDefault(emptyList())
                    } ?: emptyList()
                } else {
                    emptyList()
                }
            }

            // Launch 4 clean studio music buckets in parallel (100% locked LRCLIB sync for both Music & Karaoke Mode!)
            val bucketDeferreds = buckets.mapIndexed { idx, bucket ->
                async {
                    val bucketQuery = if (karaokeMode && mood != MoodCategory.ALL) {
                        "${mood.karaokeSearchQuery} ${regionTag.ifBlank { "" }}".trim()
                    } else {
                        bucket.ytQuery
                    }
                    val (tracks, source) = withTimeoutOrNull(3_800L) {
                        fetchYouTubeTracksFast(
                            query = bucketQuery,
                            isoRegion = isoRegion,
                            isTrending = idx == 0 && mood == MoodCategory.ALL,
                            hasCustomInstance = hasCustomInstance,
                            hlCode = region.languageCode
                        )
                    } ?: Pair(emptyList(), null)
                    Triple(bucket.vibeLabel, tracks, source)
                }
            }

            // Fast first-bucket paint (~280ms) while remaining buckets finish in parallel
            val firstBucket = bucketDeferreds.firstOrNull()?.await()
            if (firstBucket != null && firstBucket.second.isNotEmpty()) {
                val quickPartial = SeasonalTrendEngine.mixDiverseTracks(
                    buckets = listOf(firstBucket.first to firstBucket.second),
                    maxPerArtist = 1,
                    maxTotal = 14,
                    regionBoost = { regionTrackBoost(it, region) }
                ).map { it.copy(moodTag = mood) }
                if (quickPartial.isNotEmpty()) {
                    onPartialResult?.invoke(
                        DiscoveryResult(
                            tracks = quickPartial,
                            activeInstance = firstBucket.third ?: ENGINE_YT_INNERTUBE,
                            usedFallback = false
                        )
                    )
                }
            }

            val remainingBuckets = bucketDeferreds.drop(1).awaitAll()
            val chartTracks = chartsDeferred.await()
            val allBucketResults = buildList {
                if (firstBucket != null) add(firstBucket)
                addAll(remainingBuckets)
            }
            val sc = soundCloudDeferred.await()

            val labeledBuckets = buildList<Pair<String, List<Track>>> {
                if (region.code == "VN") {
                    // For VN region, lead with our 4 curated Vietnamese buckets first, then VN-prioritized Charts & SoundCloud
                    allBucketResults.forEach { (label, list, _) ->
                        if (list.isNotEmpty()) add(label to list)
                    }
                    if (chartTracks.isNotEmpty()) {
                        val vnFirstCharts = chartTracks.filter {
                            regionAffinityScore("${it.title} ${it.artist}", region) > 0
                        }
                        val chartPool = if (vnFirstCharts.size >= 6) vnFirstCharts else chartTracks
                        add("Top VN" to chartPool)
                    }
                    if (sc.isNotEmpty()) {
                        add("SoundCloud VN" to sc)
                    }
                } else {
                    if (chartTracks.isNotEmpty()) {
                        add("Charts" to chartTracks)
                    }
                    allBucketResults.forEach { (label, list, _) ->
                        if (list.isNotEmpty()) add(label to list)
                    }
                    if (sc.isNotEmpty()) {
                        add("SoundCloud" to sc)
                    }
                }
            }

            val mixed = SeasonalTrendEngine.mixDiverseTracks(
                buckets = labeledBuckets,
                maxPerArtist = 1,
                maxTotal = 28,
                regionBoost = { regionTrackBoost(it, region) }
            )
            val ytSource = allBucketResults.firstNotNullOfOrNull { it.third }
            val label = when {
                mixed.isNotEmpty() && sc.isNotEmpty() -> ENGINE_DIRECT
                ytSource != null -> ytSource
                sc.isNotEmpty() -> ENGINE_SOUNDCLOUD
                else -> null
            }
            Pair(mixed, label)
        }

        if (mixedTracks.isNotEmpty()) {
            lastHealthyInstance = activeLabel
            val result = DiscoveryResult(
                tracks = mixedTracks.map { it.copy(moodTag = mood) },
                activeInstance = activeLabel,
                usedFallback = false
            )
            homeFeedCache[cacheKey] = CachedDiscovery(result, System.currentTimeMillis())
            return@withContext result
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

    private fun ensureKaraokeBeatQuery(rawQuery: String): String {
        val cleaned = rawQuery
            .replace(Regex("""\b(?:official\s+audio|official\s+mv|official\s+music\s+video)\b""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s+"""), " ")
            .trim()
        val hasKaraokeTerm = Regex("""(?i)\b(karaoke|beat|instrumental|off\s*vocal|ktv)\b|伴奏|カラオケ""").containsMatchIn(cleaned)
        return if (hasKaraokeTerm) cleaned else "$cleaned karaoke"
    }

    private fun prioritizeKaraokeBeats(tracks: List<Track>): List<Track> {
        if (tracks.size <= 1) return tracks
        return tracks.sortedByDescending { track ->
            val t = track.title.lowercase()
            var score = 0
            if (track.isKaraokeBeat) score += 6
            if (t.contains("karaoke")) score += 5
            if (t.contains("beat") || t.contains("instrumental") || t.contains("伴奏") || t.contains("カラオケ")) score += 3
            if (t.contains("beat chuẩn") || t.contains("tone nam") || t.contains("tone nữ") || t.contains("lyrics")) score += 2
            score
        }
    }

    internal fun applySearchFilter(
        tracks: List<Track>,
        query: String,
        filter: SearchFilterTab
    ): List<Track> {
        if (tracks.isEmpty() || filter == SearchFilterTab.ALL) return tracks
        val normQuery = normalizeSearchText(query)
        val queryTokens = normQuery.split(' ').filter { it.isNotEmpty() }

        return when (filter) {
            SearchFilterTab.ALL -> tracks
            SearchFilterTab.TRACKS -> {
                val filtered = tracks.filter { t ->
                    val normTitle = normalizeSearchText(t.title)
                    val tooLong = t.durationSec > 720
                    val isNonSong = NON_SONG_MODIFIERS.any { mod ->
                        normTitle.contains(mod) && !normQuery.contains(mod)
                    }
                    !tooLong && !isNonSong
                }
                filtered.ifEmpty { tracks }
            }
            SearchFilterTab.ARTISTS -> {
                tracks.mapIndexed { idx, t ->
                    val normArtist = normalizeSearchText(t.artist)
                    val artistTokens = normArtist.split(' ').filter { it.isNotEmpty() }
                    var boost = (24 - idx.coerceAtMost(24)).toDouble()
                    if (normQuery.isNotEmpty()) {
                        when {
                            normArtist == normQuery -> boost += 200.0
                            normArtist.startsWith("$normQuery ") || normArtist.startsWith(normQuery) -> boost += 140.0
                            normArtist.contains(normQuery) -> boost += 95.0
                            else -> {
                                val matched = queryTokens.count { qt ->
                                    artistTokens.any { it == qt || it.startsWith(qt) }
                                }
                                if (matched > 0) boost += (matched.toDouble() / queryTokens.size.coerceAtLeast(1)) * 75.0
                            }
                        }
                    }
                    if (t.isOfficialChannel) boost += 15.0
                    t to boost
                }.sortedByDescending { it.second }.map { it.first }
            }
            SearchFilterTab.SOUNDCLOUD -> {
                tracks.filter { it.sourceType == TrackSource.SOUNDCLOUD }.ifEmpty { tracks }
            }
            SearchFilterTab.REMIX_LIVE -> {
                val markers = listOf("remix", "live", "mashup", "acoustic", "sped up", "slowed", "lofi", "lo fi", "vinahouse", "cover", "dj")
                val matched = tracks.filter { t ->
                    val normText = normalizeSearchText("${t.title} ${t.artist}")
                    markers.any { normText.contains(it) }
                }
                if (matched.isNotEmpty()) {
                    matched + tracks.filterNot { it in matched }
                } else {
                    tracks
                }
            }
            SearchFilterTab.LONG_MIX -> {
                val mixMarkers = listOf("mix", "mixset", "nonstop", "mashup", "1 hour", "full album", "playlist", "dj set", "continuous", "megamix")
                val matched = tracks.filter { t ->
                    val normTitle = normalizeSearchText(t.title)
                    t.durationSec >= 420 || mixMarkers.any { normTitle.contains(it) }
                }
                if (matched.isNotEmpty()) {
                    matched.sortedByDescending { it.durationSec >= 420 }
                } else {
                    tracks.sortedByDescending { it.durationSec }
                }
            }
        }
    }

    suspend fun searchMusic(
        query: String,
        region: MusicRegion = activeRegion,
        prioritizeKaraokeBeat: Boolean = false,
        youtubeVideoMode: Boolean = false,
        searchFilter: SearchFilterTab = SearchFilterTab.ALL,
        onPartialResult: ((DiscoveryResult) -> Unit)? = null
    ): DiscoveryResult = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            return@withContext DiscoveryResult(emptyList(), lastHealthyInstance, false)
        }

        val isYoutubeOnlyVideoSearch = prioritizeKaraokeBeat || youtubeVideoMode
        val isSoundCloudOnly = !isYoutubeOnlyVideoSearch && searchFilter == SearchFilterTab.SOUNDCLOUD
        val normTrimmed = normalizeSearchText(trimmed)
        val effectiveQuery = when {
            prioritizeKaraokeBeat -> ensureKaraokeBeatQuery(trimmed)
            !isYoutubeOnlyVideoSearch && searchFilter == SearchFilterTab.REMIX_LIVE &&
                listOf("remix", "live", "mashup", "acoustic", "lofi", "vinahouse", "sped up", "slowed").none { normTrimmed.contains(it) } ->
                "$trimmed remix"
            !isYoutubeOnlyVideoSearch && searchFilter == SearchFilterTab.LONG_MIX &&
                listOf("mix", "nonstop", "mashup", "1 hour", "set").none { normTrimmed.contains(it) } ->
                "$trimmed mixset nonstop"
            else -> trimmed
        }
        val eventCacheTag = SeasonalTrendEngine.activeEventCacheTag()
        val cacheKey = "${effectiveQuery.lowercase()}|$prioritizeKaraokeBeat|$youtubeVideoMode|${searchFilter.name}|${region.code}|$eventCacheTag|${customInstanceUrl.trim()}"
        searchCache[cacheKey]?.let { cached ->
            if (System.currentTimeMillis() - cached.cachedAtMs <= SEARCH_CACHE_TTL_MS) {
                return@withContext cached.result
            }
        }

        val custom = customInstanceUrl.trim().trimEnd('/')
        val hasCustomInstance = custom.startsWith("http://") || custom.startsWith("https://")
        val isoRegion = if (region.code == "GLOBAL") "US" else region.code
        val langCode = region.languageCode
        val topSeasonalSpotlight = if (!isYoutubeOnlyVideoSearch && !hasCustomInstance && searchFilter == SearchFilterTab.ALL) {
            SeasonalTrendEngine.matchingSeasonalSpotlights(trimmed, region).firstOrNull()
        } else {
            null
        }

        val (ytTracks, scTracks, activeLabel) = coroutineScope {
            val scDeferred = async {
                if (isYoutubeOnlyVideoSearch) {
                    // YouTube Karaoke / Video search focuses strictly on playable YouTube videos
                    emptyList()
                } else {
                    val scBudgetMs = if (isSoundCloudOnly) 4_800L else SOUNDCLOUD_DISCOVERY_BUDGET_MS
                    withTimeoutOrNull(scBudgetMs) {
                        runCatching { searchSoundCloudWithNewPipe(effectiveQuery) }
                            .onFailure { Log.w(TAG, "SoundCloud search failed for '$effectiveQuery': ${it.message}") }
                            .getOrDefault(emptyList())
                    } ?: emptyList()
                }
            }

            // If user query matches an active seasonal/event hit (e.g. "all" on Christmas ->
            // "All I Want for Christmas Is You"), fetch that exact track in parallel so it surfaces immediately!
            val seasonalSpotlightDeferred = async {
                if (topSeasonalSpotlight != null) {
                    val spotlightQuery = listOf(topSeasonalSpotlight.title, topSeasonalSpotlight.artist)
                        .filter { it.isNotBlank() }
                        .joinToString(" ")
                    withTimeoutOrNull(2_200L) {
                        runCatching {
                            searchInnerTubeMusic(spotlightQuery, isoRegion, langCode)
                        }.getOrDefault(emptyList())
                    }.orEmpty()
                } else {
                    emptyList()
                }
            }

            // Query standard YouTube video catalog directly so ALL YouTube videos (Karaoke videos with
            // burned-in lyrics, Beat videos, MVs, Live stages, Covers) appear with full thumbnails!
            val ytStandardVideoDeferred = async {
                if (!isSoundCloudOnly && (isYoutubeOnlyVideoSearch || searchFilter == SearchFilterTab.LONG_MIX) && !hasCustomInstance) {
                    withTimeoutOrNull(3_600L) {
                        runCatching {
                            searchInnerTubeStandard(
                                query = effectiveQuery,
                                glCode = isoRegion,
                                hlCode = langCode,
                                sortByViews = false
                            )
                        }.getOrDefault(emptyList())
                    } ?: emptyList()
                } else {
                    emptyList()
                }
            }

            val ytDeferred = async {
                if (isSoundCloudOnly) {
                    emptyList<Track>() to null
                } else {
                    fetchYouTubeTracksFast(
                        query = effectiveQuery,
                        isoRegion = isoRegion,
                        hlCode = langCode,
                        isTrending = false,
                        hasCustomInstance = hasCustomInstance
                    )
                }
            }

            val ytStandard = ytStandardVideoDeferred.await()
            val spotlightTracks = seasonalSpotlightDeferred.await()
            val (yt, ytSource) = ytDeferred.await()
            var mergedYt = when {
                isSoundCloudOnly -> emptyList()
                (isYoutubeOnlyVideoSearch || searchFilter == SearchFilterTab.LONG_MIX) && ytStandard.isNotEmpty() ->
                    (ytStandard + yt).distinctBy { it.id }
                spotlightTracks.isNotEmpty() -> (spotlightTracks + yt).distinctBy { it.id }
                else -> yt
            }

            // If YouTube Music's strict "Songs" filter didn't return a close text match (common for
            // Vietnamese indie, underground, covers, or YouTube-only uploads), supplement with standard YouTube.
            if (!isSoundCloudOnly && !isYoutubeOnlyVideoSearch && !hasCustomInstance) {
                val bestTextScore = mergedYt.take(6).mapIndexed { idx, track ->
                    scoreTrackRelevance(track, trimmed, idx, region, prioritizeKaraokeBeat).second
                }.maxOrNull() ?: 0.0
                if (bestTextScore < 75.0) {
                    val supplementalStd = withTimeoutOrNull(2_200L) {
                        runCatching {
                            searchInnerTubeStandard(
                                query = effectiveQuery,
                                glCode = isoRegion,
                                hlCode = langCode,
                                sortByViews = false
                            )
                        }.getOrDefault(emptyList())
                    }.orEmpty()
                    if (supplementalStd.isNotEmpty()) {
                        mergedYt = (mergedYt + supplementalStd).distinctBy { it.id }
                    }
                }
            }

            val prioritizedYt = applySearchFilter(
                tracks = rankSearchTracks(
                    primaryTracks = mergedYt,
                    secondaryTracks = emptyList(),
                    query = trimmed,
                    region = region,
                    prioritizeKaraokeBeat = prioritizeKaraokeBeat
                ),
                query = trimmed,
                filter = searchFilter
            )
            if (prioritizedYt.isNotEmpty() && !scDeferred.isCompleted) {
                onPartialResult?.invoke(
                    DiscoveryResult(
                        tracks = prioritizedYt,
                        activeInstance = when {
                            youtubeVideoMode -> "YouTube Video"
                            prioritizeKaraokeBeat && ytStandard.isNotEmpty() -> "YouTube Karaoke"
                            else -> ytSource ?: ENGINE_YT_INNERTUBE
                        },
                        usedFallback = false
                    )
                )
            }

            val sc = scDeferred.await()
            val label = when {
                isSoundCloudOnly && sc.isNotEmpty() -> ENGINE_SOUNDCLOUD
                youtubeVideoMode && prioritizedYt.isNotEmpty() -> "YouTube Video"
                prioritizeKaraokeBeat && prioritizedYt.isNotEmpty() -> "YouTube Karaoke"
                prioritizedYt.isNotEmpty() && sc.isNotEmpty() -> ENGINE_DIRECT
                prioritizedYt.isNotEmpty() -> ytSource ?: ENGINE_YT_INNERTUBE
                sc.isNotEmpty() -> ENGINE_SOUNDCLOUD
                else -> null
            }
            Triple(mergedYt, sc, label)
        }

        val combined = applySearchFilter(
            tracks = rankSearchTracks(
                primaryTracks = ytTracks,
                secondaryTracks = scTracks,
                query = trimmed,
                region = region,
                prioritizeKaraokeBeat = prioritizeKaraokeBeat
            ),
            query = trimmed,
            filter = searchFilter
        )
        if (combined.isNotEmpty()) {
            lastHealthyInstance = activeLabel
            val result = DiscoveryResult(
                tracks = combined,
                activeInstance = activeLabel,
                usedFallback = false
            )
            searchCache[cacheKey] = CachedDiscovery(result, System.currentTimeMillis())
            trimMapIfNeeded(searchCache, maxEntries = 80)
            return@withContext result
        }

        // Final fallback: Demo catalog (ranked closest to query, accent-insensitive)
        val normFallbackQuery = normalizeSearchText(trimmed)
        val localMatches = DemoCatalog.tracks.filter {
            normalizeSearchText(it.title).contains(normFallbackQuery) ||
                normalizeSearchText(it.artist).contains(normFallbackQuery) ||
                normalizeSearchText(it.moodTag.label).contains(normFallbackQuery)
        }.let { matched ->
            if (matched.isNotEmpty()) rankSearchTracks(matched, emptyList(), trimmed, region, prioritizeKaraokeBeat)
            else DemoCatalog.tracks
        }

        DiscoveryResult(
            tracks = localMatches,
            activeInstance = null,
            usedFallback = true,
            notice = "YouTube & SoundCloud unreachable — showing built-in demo tracks"
        )
    }

    /**
     * Finds the cleanest dedicated Karaoke Beat / Instrumental version of an active vocal track
     * so users can one-tap switch from an original song to its pure Beat right on the Stage.
     */
    suspend fun findKaraokeBeatAlternative(
        track: Track,
        region: MusicRegion = activeRegion
    ): Track? = withContext(Dispatchers.IO) {
        val cleanTitle = track.karaokeCleanTitle()
        val query = "$cleanTitle karaoke beat"
        val result = searchMusic(
            query = query,
            region = region,
            prioritizeKaraokeBeat = true
        )
        result.tracks.firstOrNull { candidate ->
            candidate.id != track.id && candidate.isKaraokeBeat
        } ?: result.tracks.firstOrNull { it.id != track.id }
    }

    /**
     * Fast YouTube discovery pipeline:
     * 1. Direct InnerTube JSON Search (WEB_REMIX Music API -> ~250ms, zero JS parsing)
     * 2. Direct InnerTube Standard Search (ANDROID client -> ~250ms)
     * 3. On-device NewPipeExtractor fallback
     * 4. Parallel-raced Piped/Invidious fallback
     */
    private suspend fun fetchYouTubeTracksFast(
        query: String,
        isoRegion: String,
        isTrending: Boolean,
        hasCustomInstance: Boolean,
        hlCode: String = activeRegion.languageCode
    ): Pair<List<Track>, String?> {
        if (!hasCustomInstance) {
            // Engine A: Direct YouTube Music InnerTube JSON POST (~250ms)
            val ytMusicDirect = runCatching { searchInnerTubeMusic(query, isoRegion, hlCode) }
                .onFailure { Log.w(TAG, "InnerTube Music search failed for '$query': ${it.message}") }
                .getOrDefault(emptyList())
            if (ytMusicDirect.isNotEmpty()) {
                return ytMusicDirect to ENGINE_YT_INNERTUBE
            }

            // Engine B: Direct YouTube Standard InnerTube JSON POST (~250ms)
            val ytStdDirect = runCatching { searchInnerTubeStandard(query, isoRegion, hlCode) }
                .onFailure { Log.w(TAG, "InnerTube Standard search failed for '$query': ${it.message}") }
                .getOrDefault(emptyList())
            if (ytStdDirect.isNotEmpty()) {
                return ytStdDirect to ENGINE_YT_INNERTUBE
            }

            // Engine C: NewPipeExtractor fallback
            val newPipeTracks = runCatching { searchWithNewPipe(query) }
                .onFailure { Log.w(TAG, "NewPipe YT search failed for '$query': ${it.message}") }
                .getOrDefault(emptyList())
            if (newPipeTracks.isNotEmpty()) {
                return newPipeTracks to ENGINE_NEWPIPE
            }
        }

        // Engine D: Parallel-raced Piped / Invidious instances (first non-empty wins!)
        val instances = buildInstanceChain().take(3)
        val raced = raceFirstNonNull(timeoutMs = 5_000L, tasks = instances.map { base ->
            suspend {
                val tracks = if (isTrending) {
                    if (isLikelyInvidious(base)) fetchInvidiousTrending(base, isoRegion)
                    else fetchPipedTrending(base, isoRegion).ifEmpty { fetchPipedSearch(base, query) }
                } else {
                    if (isLikelyInvidious(base)) fetchInvidiousSearch(base, query)
                    else fetchPipedSearch(base, query)
                }
                if (tracks.isNotEmpty()) tracks to base else null
            }
        })
        return raced ?: (emptyList<Track>() to null)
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

    open suspend fun extractSoundCloudStream(
        trackUrl: String,
        quality: AudioQuality = AudioQuality.HIGH
    ): StreamExtractionResult = withContext(Dispatchers.IO) {
        val cacheKey = "$trackUrl|${quality.name}"
        getValidCachedStream(streamCache, cacheKey)?.let { return@withContext it }

        inFlightExtractions[cacheKey]?.let { existing ->
            runCatching { existing.await() }.getOrNull()?.let { return@withContext it }
        }

        val deferred = extractionScope.async {
            try {
                NewPipeDownloaderImpl.ensureInitialized()
                val streamInfo = StreamInfo.getInfo(ServiceList.SoundCloud, trackUrl)
                val audioStreams = streamInfo.audioStreams.filter { stream ->
                    val contentUrl = stream.content
                    !contentUrl.isNullOrBlank() &&
                        (contentUrl.startsWith("http://") || contentUrl.startsWith("https://"))
                }
                if (audioStreams.isEmpty()) {
                    return@async StreamExtractionResult(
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
                    val result = StreamExtractionResult(
                        streamUrl = candidates.first(),
                        instanceUsed = ENGINE_SOUNDCLOUD,
                        fallbackUrls = candidates.drop(1)
                    )
                    putStreamCache(cacheKey, result, ttlMs = SOUNDCLOUD_CACHE_TTL_MS, persistToDisk = false)
                    return@async result
                }
                null
            } catch (e: Exception) {
                Log.w(TAG, "SoundCloud extraction failed for $trackUrl: ${e.message}")
                StreamExtractionResult(
                    streamUrl = null,
                    instanceUsed = null,
                    errorMessage = e.message
                )
            }
        }

        val raced = inFlightExtractions.putIfAbsent(cacheKey, deferred)
        val active = if (raced != null) {
            deferred.cancel()
            raced
        } else {
            deferred.invokeOnCompletion { inFlightExtractions.remove(cacheKey, deferred) }
            deferred
        }

        runCatching { active.await() }.getOrNull()
            ?: StreamExtractionResult(null, null, "No playable SoundCloud audio stream found")
    }

    /**
     * Ultra-fast audio stream extraction:
     * 0. In-memory LRU/TTL Stream Cache (0 ms hit!)
     * 1. Parallel InnerTube ANDROID_VR + IOS race (~180-350 ms — 10x faster than NewPipe JS deciphering!)
     * 2. On-device NewPipeExtractor fallback (for age-restricted/signature-ciphered videos)
     * 3. Parallel Piped/Invidious proxy fallback
     */
    open suspend fun extractAudioStream(
        videoId: String,
        quality: AudioQuality = AudioQuality.HIGH
    ): StreamExtractionResult = withContext(Dispatchers.IO) {
        val cacheKey = "$videoId|${quality.name}"
        getValidCachedStream(streamCache, cacheKey)?.let { cached ->
            Log.d(TAG, "Stream cache HIT (0ms) for $videoId")
            return@withContext cached
        }

        // 1. Primary (Ultra-Fast ~0-250ms): Coalesced 3-way parallel InnerTube race (joins active prefetch!)
        val fastInnerTube = extractCoalescedFastInnerTube(videoId, quality)
        if (fastInnerTube != null && !fastInnerTube.streamUrl.isNullOrBlank()) {
            return@withContext fastInnerTube
        }

        // 2. Secondary (Parallel Race): NewPipeExtractor + Top Piped/Invidious Proxies simultaneously
        //    so whichever resolves first starts music immediately with zero sequential waterfall stalls!
        val parallelBackup = raceBackupEngines(videoId, quality)
        if (parallelBackup != null && !parallelBackup.streamUrl.isNullOrBlank()) {
            putStreamCache(cacheKey, parallelBackup)
            lastHealthyInstance = parallelBackup.instanceUsed
            return@withContext parallelBackup
        }

        StreamExtractionResult(
            streamUrl = null,
            instanceUsed = null,
            errorMessage = "Could not extract audio stream"
        )
    }

    /**
     * Silent auto-recovery extractor that always invalidates stale cached URLs and cycles across
     * distinct extraction clients/engines (`attemptIndex` 0 -> rotated InnerTube, 1 -> NewPipe +
     * fallback InnerTube, 2 -> Piped/Invidious proxies + NewPipe) so HTTP 403/410/IP-change
     * failures never keep retrying the same broken endpoint.
     */
    open suspend fun extractFreshAudioStream(
        videoId: String,
        quality: AudioQuality = AudioQuality.HIGH,
        attemptIndex: Int = 0
    ): StreamExtractionResult = withContext(Dispatchers.IO) {
        invalidateStreamCache(videoId)
        val cacheKey = "$videoId|${quality.name}"
        val slot = kotlin.math.abs(attemptIndex) % 3

        if (slot == 0) {
            // Rotate InnerTube profiles so a failing primary client yields to alternate clients first
            val rotatedProfiles = if (innerTubeProfiles.size > 1) {
                innerTubeProfiles.drop(1) + innerTubeProfiles.first()
            } else {
                innerTubeProfiles
            }
            val tasks = mutableListOf<suspend () -> StreamExtractionResult?>()
            rotatedProfiles.forEachIndexed { idx, profile ->
                tasks.add {
                    if (idx == rotatedProfiles.lastIndex && rotatedProfiles.size > 1) {
                        delay(250L)
                    }
                    val urls = extractAllWithInnerTube(videoId, profile, quality)
                    if (urls.isNotEmpty()) {
                        urls.forEach { AuraMediaCache.registerStreamUserAgent(it, profile.userAgent) }
                        StreamExtractionResult(
                            streamUrl = urls.first(),
                            instanceUsed = profile.label,
                            fallbackUrls = urls.drop(1)
                        )
                    } else null
                }
            }
            tasks.add {
                delay(750L)
                val urls = extractWithNewPipe(videoId, quality)
                if (urls.isNotEmpty()) {
                    StreamExtractionResult(
                        streamUrl = urls.first(),
                        instanceUsed = ENGINE_NEWPIPE,
                        fallbackUrls = urls.drop(1)
                    )
                } else null
            }
            val fresh = raceFirstNonNull(timeoutMs = 4_200L, tasks = tasks)
            if (fresh != null && !fresh.streamUrl.isNullOrBlank()) {
                putStreamCache(cacheKey, fresh)
                lastHealthyInstance = fresh.instanceUsed
                return@withContext fresh
            }
        }

        if (slot == 1) {
            val backup = extractBackupAudioStream(videoId, quality)
            if (!backup.streamUrl.isNullOrBlank()) {
                return@withContext backup
            }
        }

        // Final tier / slot 2: race Piped/Invidious proxies + NewPipe + all InnerTube clients
        val allTasks = mutableListOf<suspend () -> StreamExtractionResult?>()
        buildInstanceChain().take(3).forEach { base ->
            allTasks.add {
                val url = if (isLikelyInvidious(base)) {
                    extractInvidiousAudio(base, videoId, quality)
                } else {
                    extractPipedAudio(base, videoId, quality)
                }
                if (!url.isNullOrBlank()) StreamExtractionResult(url, base) else null
            }
        }
        allTasks.add {
            val urls = extractWithNewPipe(videoId, quality)
            if (urls.isNotEmpty()) {
                StreamExtractionResult(urls.first(), ENGINE_NEWPIPE, fallbackUrls = urls.drop(1))
            } else null
        }
        innerTubeProfiles.forEach { profile ->
            allTasks.add {
                val urls = extractAllWithInnerTube(videoId, profile, quality)
                if (urls.isNotEmpty()) {
                    urls.forEach { AuraMediaCache.registerStreamUserAgent(it, profile.userAgent) }
                    StreamExtractionResult(urls.first(), profile.label, fallbackUrls = urls.drop(1))
                } else null
            }
        }
        val recovered = raceFirstNonNull(timeoutMs = 5_500L, tasks = allTasks)
        if (recovered != null && !recovered.streamUrl.isNullOrBlank()) {
            putStreamCache(cacheKey, recovered)
            lastHealthyInstance = recovered.instanceUsed
            return@withContext recovered
        }

        StreamExtractionResult(
            streamUrl = null,
            instanceUsed = null,
            errorMessage = "Fresh audio stream re-extraction failed"
        )
    }

    private suspend fun raceBackupEngines(
        videoId: String,
        quality: AudioQuality
    ): StreamExtractionResult? {
        val tasks = mutableListOf<suspend () -> StreamExtractionResult?>()
        tasks.add {
            val urls = extractWithNewPipe(videoId, quality)
            if (urls.isNotEmpty()) {
                StreamExtractionResult(
                    streamUrl = urls.first(),
                    instanceUsed = ENGINE_NEWPIPE,
                    fallbackUrls = urls.drop(1)
                )
            } else null
        }
        buildInstanceChain().take(3).forEach { base ->
            tasks.add {
                val url = if (isLikelyInvidious(base)) {
                    extractInvidiousAudio(base, videoId, quality)
                } else {
                    extractPipedAudio(base, videoId, quality)
                }
                if (!url.isNullOrBlank()) StreamExtractionResult(url, base) else null
            }
        }
        return raceFirstNonNull(timeoutMs = 5_500L, tasks = tasks)
    }

    open suspend fun extractBackupAudioStream(
        videoId: String,
        quality: AudioQuality = AudioQuality.HIGH
    ): StreamExtractionResult = withContext(Dispatchers.IO) {
        // Evict stale cached URL if caller explicitly requested backup engine after playback failure
        invalidateStreamCache(videoId)
        val cacheKey = "$videoId|${quality.name}"
        var lastError: String? = null

        // Try NewPipeExtractor first if primary was InnerTube and ExoPlayer failed on that URL
        try {
            val npUrls = extractWithNewPipe(videoId, quality)
            if (npUrls.isNotEmpty()) {
                val result = StreamExtractionResult(
                    streamUrl = npUrls.first(),
                    instanceUsed = ENGINE_NEWPIPE,
                    fallbackUrls = npUrls.drop(1)
                )
                putStreamCache(cacheKey, result)
                return@withContext result
            }
        } catch (e: Exception) {
            lastError = e.message
            Log.w(TAG, "Backup NewPipe failed for $videoId: ${e.message}")
        }

        // Try remaining InnerTube profile (ANDROID_TESTSUITE)
        val fallbackProfile = innerTubeProfiles.lastOrNull()
        if (fallbackProfile != null) {
            try {
                val urls = extractAllWithInnerTube(videoId, fallbackProfile, quality)
                if (urls.isNotEmpty()) {
                    urls.forEach { AuraMediaCache.registerStreamUserAgent(it, fallbackProfile.userAgent) }
                    val result = StreamExtractionResult(
                        streamUrl = urls.first(),
                        instanceUsed = fallbackProfile.label,
                        fallbackUrls = urls.drop(1)
                    )
                    putStreamCache(cacheKey, result)
                    return@withContext result
                }
            } catch (e: Exception) {
                lastError = e.message
            }
        }

        // Parallel race top Piped & Invidious proxies
        val instances = buildInstanceChain().take(3)
        val raced = raceFirstNonNull(timeoutMs = 5_000L, tasks = instances.map { base ->
            suspend {
                val url = if (isLikelyInvidious(base)) {
                    extractInvidiousAudio(base, videoId, quality)
                } else {
                    extractPipedAudio(base, videoId, quality)
                }
                if (!url.isNullOrBlank()) {
                    StreamExtractionResult(url, base)
                } else null
            }
        })
        if (raced != null) {
            lastHealthyInstance = raced.instanceUsed
            putStreamCache(cacheKey, raced)
            return@withContext raced
        }

        StreamExtractionResult(
            streamUrl = null,
            instanceUsed = null,
            errorMessage = lastError ?: "Could not extract backup audio stream"
        )
    }

    /**
     * Multi-engine YouTube Video + Audio stream extraction for Karaoke Video Stage:
     * 1. Parallel InnerTube IOS (adaptive HLS 360p-1080p) + ANDROID_VR + ANDROID_TESTSUITE (muxed 720p/360p MP4)
     * 2. Parallel backup race: NewPipeExtractor (videoStreams + hlsUrl) + Piped/Invidious video streams
     */
    suspend fun extractVideoStream(
        videoId: String,
        quality: AudioQuality = AudioQuality.HIGH
    ): StreamExtractionResult = withContext(Dispatchers.IO) {
        val cacheKey = "video|$videoId|${quality.name}"
        getValidCachedStream(videoStreamCache, cacheKey)?.let { return@withContext it }

        // 1. Primary (Ultra-Fast): Parallel InnerTube IOS (HLS) + ANDROID_VR + ANDROID_TESTSUITE (Muxed MP4)
        val fastInnerTube = raceFirstNonNull(
            timeoutMs = 4_200L,
            tasks = innerTubeProfiles.map { profile ->
                suspend {
                    val urls = runCatching { extractVideoWithInnerTube(videoId, profile, quality) }
                        .getOrDefault(emptyList())
                    if (urls.isNotEmpty()) {
                        urls.forEach { AuraMediaCache.registerStreamUserAgent(it, profile.userAgent) }
                        StreamExtractionResult(
                            streamUrl = urls.first(),
                            instanceUsed = "${profile.label} Video",
                            fallbackUrls = urls.drop(1)
                        )
                    } else null
                }
            }
        )
        if (fastInnerTube != null && !fastInnerTube.streamUrl.isNullOrBlank()) {
            putVideoStreamCache(cacheKey, fastInnerTube)
            lastHealthyInstance = fastInnerTube.instanceUsed
            return@withContext fastInnerTube
        }

        // 2. Secondary (Parallel Race): NewPipeExtractor + Piped/Invidious video endpoints
        val backup = extractBackupVideoStream(videoId, quality)
        if (!backup.streamUrl.isNullOrBlank()) {
            return@withContext backup
        }

        StreamExtractionResult(
            streamUrl = null,
            instanceUsed = null,
            errorMessage = "Could not extract playable YouTube video stream"
        )
    }

    suspend fun extractBackupVideoStream(
        videoId: String,
        quality: AudioQuality = AudioQuality.HIGH
    ): StreamExtractionResult = withContext(Dispatchers.IO) {
        videoStreamCache.keys.removeIf { it.startsWith("video|$videoId|") }
        val cacheKey = "video|$videoId|${quality.name}"

        val tasks = mutableListOf<suspend () -> StreamExtractionResult?>()
        tasks.add {
            val urls = runCatching { extractVideoWithNewPipe(videoId, quality) }.getOrDefault(emptyList())
            if (urls.isNotEmpty()) {
                StreamExtractionResult(
                    streamUrl = urls.first(),
                    instanceUsed = "$ENGINE_NEWPIPE Video",
                    fallbackUrls = urls.drop(1)
                )
            } else null
        }
        buildInstanceChain().take(3).forEach { base ->
            tasks.add {
                val urls = runCatching {
                    if (isLikelyInvidious(base)) extractInvidiousVideo(base, videoId, quality)
                    else extractPipedVideo(base, videoId, quality)
                }.getOrDefault(emptyList())
                if (urls.isNotEmpty()) {
                    StreamExtractionResult(
                        streamUrl = urls.first(),
                        instanceUsed = "$base (Video)",
                        fallbackUrls = urls.drop(1)
                    )
                } else null
            }
        }

        val raced = raceFirstNonNull(timeoutMs = 6_500L, tasks = tasks)
        if (raced != null && !raced.streamUrl.isNullOrBlank()) {
            putVideoStreamCache(cacheKey, raced)
            lastHealthyInstance = raced.instanceUsed
            return@withContext raced
        }

        StreamExtractionResult(
            streamUrl = null,
            instanceUsed = null,
            errorMessage = "Backup YouTube video stream unavailable"
        )
    }

    private fun extractVideoWithInnerTube(
        videoId: String,
        profile: InnerTubeClientProfile,
        quality: AudioQuality
    ): List<String> {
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
            if (!response.isSuccessful) return emptyList()
            val body = response.body?.string() ?: return emptyList()
            val root = JSONObject(body)
            val streamingData = root.optJSONObject("streamingData") ?: return emptyList()

            val hlsUrl = streamingData.optString("hlsManifestUrl", "")
                .trim()
                .takeIf { it.startsWith("http") }

            val muxedCandidates = mutableListOf<Pair<Int, String>>()
            val formats = streamingData.optJSONArray("formats")
            if (formats != null) {
                for (i in 0 until formats.length()) {
                    val obj = formats.optJSONObject(i) ?: continue
                    val url = obj.optString("url", "").trim()
                    if (!url.startsWith("http")) continue
                    val mime = obj.optString("mimeType", "").lowercase()
                    if (!mime.contains("video")) continue
                    val height = obj.optInt("height", 360)
                    val mp4Bonus = if (mime.contains("mp4")) 1000 else 0
                    muxedCandidates.add((height + mp4Bonus) to url)
                }
            }

            val orderedMuxed = when (quality) {
                AudioQuality.DATA_SAVER -> muxedCandidates.sortedBy { it.first }
                else -> muxedCandidates.sortedByDescending { it.first }
            }.map { it.second }

            return buildList {
                if (quality == AudioQuality.DATA_SAVER) {
                    addAll(orderedMuxed)
                    hlsUrl?.let(::add)
                } else {
                    // Prefer adaptive HLS (up to 1080p) on IOS, then 720p/360p muxed MP4
                    hlsUrl?.let(::add)
                    addAll(orderedMuxed)
                }
            }.distinct()
        }
    }

    private fun extractVideoWithNewPipe(videoId: String, quality: AudioQuality): List<String> {
        NewPipeDownloaderImpl.ensureInitialized()
        val watchUrl = "https://www.youtube.com/watch?v=$videoId"
        val streamInfo = StreamInfo.getInfo(ServiceList.YouTube, watchUrl)

        val hlsUrl = streamInfo.hlsUrl
            ?.takeIf { it.startsWith("http://") || it.startsWith("https://") }

        val muxed = streamInfo.videoStreams
            .filter { s ->
                val u = s.content
                !u.isNullOrBlank() && (u.startsWith("http://") || u.startsWith("https://"))
            }
            .sortedWith(
                compareByDescending<org.schabi.newpipe.extractor.stream.VideoStream> {
                    if (it.format == MediaFormat.MPEG_4) 1 else 0
                }.thenByDescending {
                    it.resolution.filter(Char::isDigit).toIntOrNull() ?: 360
                }
            )
            .let { list -> if (quality == AudioQuality.DATA_SAVER) list.reversed() else list }
            .mapNotNull { it.content }

        return buildList {
            if (quality == AudioQuality.DATA_SAVER) {
                addAll(muxed)
                hlsUrl?.let(::add)
            } else {
                hlsUrl?.let(::add)
                addAll(muxed)
            }
        }.distinct()
    }

    private fun extractPipedVideo(baseUrl: String, videoId: String, quality: AudioQuality): List<String> {
        val body = executeGet("$baseUrl/streams/$videoId")
        val json = JSONObject(body)
        val hls = json.optString("hls", "").trim().takeIf { it.startsWith("http") }
        val muxed = mutableListOf<Pair<Int, String>>()
        val videoStreams = json.optJSONArray("videoStreams")
        if (videoStreams != null) {
            for (i in 0 until videoStreams.length()) {
                val obj = videoStreams.optJSONObject(i) ?: continue
                if (obj.optBoolean("videoOnly", true)) continue
                val url = obj.optString("url", "").trim()
                if (!url.startsWith("http")) continue
                val height = obj.optString("quality", "360").filter(Char::isDigit).toIntOrNull() ?: 360
                muxed.add(height to url)
            }
        }
        val orderedMuxed = (if (quality == AudioQuality.DATA_SAVER) muxed.sortedBy { it.first } else muxed.sortedByDescending { it.first })
            .map { it.second }
        return buildList {
            hls?.let(::add)
            addAll(orderedMuxed)
        }.distinct()
    }

    private fun extractInvidiousVideo(baseUrl: String, videoId: String, quality: AudioQuality): List<String> {
        val body = executeGet("$baseUrl/api/v1/videos/$videoId")
        val json = JSONObject(body)
        val hls = json.optString("hlsUrl", "").trim().takeIf { it.startsWith("http") }
        val muxed = mutableListOf<Pair<Int, String>>()
        val formats = json.optJSONArray("formatStreams")
        if (formats != null) {
            for (i in 0 until formats.length()) {
                val obj = formats.optJSONObject(i) ?: continue
                val url = obj.optString("url", "").trim()
                if (!url.startsWith("http")) continue
                val height = obj.optString("resolution", "360").filter(Char::isDigit).toIntOrNull() ?: 360
                muxed.add(height to url)
            }
        }
        val orderedMuxed = (if (quality == AudioQuality.DATA_SAVER) muxed.sortedBy { it.first } else muxed.sortedByDescending { it.first })
            .map { it.second }
        return buildList {
            hls?.let(::add)
            addAll(orderedMuxed)
        }.distinct()
    }

    /**
     * Races ALL fast InnerTube player clients concurrently at t=0ms (~150-350 ms for normal tracks),
     * and automatically hedges NewPipeExtractor at t=900ms if InnerTube is slow/blocked so tail
     * load latency never waits a full 3.6s before starting ciphered-stream extraction.
     */
    private suspend fun extractFastInnerTubeRace(
        videoId: String,
        quality: AudioQuality
    ): StreamExtractionResult? {
        val tasks = mutableListOf<suspend () -> StreamExtractionResult?>()
        innerTubeProfiles.forEach { profile ->
            tasks.add {
                val urls = extractAllWithInnerTube(videoId, profile, quality)
                if (urls.isNotEmpty()) {
                    urls.forEach { AuraMediaCache.registerStreamUserAgent(it, profile.userAgent) }
                    Log.d(TAG, "Fast InnerTube HIT (${profile.label}) for $videoId (${urls.size} candidates)")
                    StreamExtractionResult(
                        streamUrl = urls.first(),
                        instanceUsed = profile.label,
                        fallbackUrls = urls.drop(1)
                    )
                } else {
                    null
                }
            }
        }
        // Hedged NewPipe fallback after 900ms — cancelled automatically with zero work when InnerTube wins fast!
        tasks.add {
            delay(900L)
            val urls = extractWithNewPipe(videoId, quality)
            if (urls.isNotEmpty()) {
                Log.d(TAG, "Hedged NewPipe HIT for $videoId (${urls.size} candidates)")
                StreamExtractionResult(
                    streamUrl = urls.first(),
                    instanceUsed = ENGINE_NEWPIPE,
                    fallbackUrls = urls.drop(1)
                )
            } else {
                null
            }
        }
        return raceFirstNonNull(timeoutMs = 3_800L, tasks = tasks)
    }

    /**
     * Concurrently executes multiple suspend tasks and returns the FIRST non-null result immediately,
     * cancelling slower siblings once a winner arrives.
     */
    private suspend fun <T> raceFirstNonNull(
        timeoutMs: Long,
        tasks: List<suspend () -> T?>
    ): T? {
        if (tasks.isEmpty()) return null
        return withTimeoutOrNull(timeoutMs) {
            coroutineScope {
                val winner = CompletableDeferred<T?>()
                val jobs = tasks.map { task ->
                    launch(Dispatchers.IO) {
                        val value = runCatching { task() }.getOrNull()
                        if (value != null) {
                            winner.complete(value)
                        }
                    }
                }
                launch {
                    jobs.forEach { it.join() }
                    if (!winner.isCompleted) {
                        winner.complete(null)
                    }
                }
                val result = winner.await()
                jobs.forEach { it.cancel() }
                result
            }
        }
    }

    // -------------------------------------------------------------------------
    // Engine 0: Official YouTube Music Charts + InnerTube Search (~250ms JSON API)
    // -------------------------------------------------------------------------

    /**
     * Fetches official regional Top Songs & Top Music Videos directly from YouTube Music's
     * `FEmusic_charts` browse endpoint for the selected ISO region (e.g. VN, US, KR, JP).
     */
    private fun fetchYouTubeMusicCharts(
        glCode: String,
        hlCode: String = activeRegion.languageCode
    ): List<Track> {
        val clientJson = JSONObject().apply {
            put("clientName", "WEB_REMIX")
            put("clientVersion", "1.20241127.01.00")
            put("hl", hlCode)
            put("gl", glCode)
        }
        val payload = JSONObject().apply {
            put("browseId", "FEmusic_charts")
            put("context", JSONObject().put("client", clientJson))
        }

        val request = Request.Builder()
            .url("https://music.youtube.com/youtubei/v1/browse?prettyPrint=false")
            .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36")
            .header("X-YouTube-Client-Name", "67")
            .header("X-YouTube-Client-Version", "1.20241127.01.00")
            .header("Origin", "https://music.youtube.com")
            .header("Referer", "https://music.youtube.com/")
            .header("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return emptyList()
            val body = response.body?.string() ?: return emptyList()
            val root = JSONObject(body)
            val tracks = mutableListOf<Track>()
            collectMusicResponsiveItems(root, tracks, markOfficialChart = true)
            collectMusicTwoRowItems(root, tracks, markOfficialChart = true)
            return tracks.distinctBy { it.id }.take(28)
        }
    }

    private fun collectMusicTwoRowItems(
        node: Any?,
        out: MutableList<Track>,
        markOfficialChart: Boolean = false
    ) {
        if (node == null || out.size >= 36) return
        when (node) {
            is JSONObject -> {
                val renderer = node.optJSONObject("musicTwoRowItemRenderer")
                if (renderer != null) {
                    parseMusicTwoRowItem(renderer, markOfficialChart)?.let { out.add(it) }
                    return
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    collectMusicTwoRowItems(node.opt(keys.next()), out, markOfficialChart)
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    collectMusicTwoRowItems(node.opt(i), out, markOfficialChart)
                }
            }
        }
    }

    private fun parseMusicTwoRowItem(renderer: JSONObject, markOfficialChart: Boolean): Track? {
        val watchEndpoint = renderer.optJSONObject("navigationEndpoint")?.optJSONObject("watchEndpoint")
            ?: renderer.optJSONObject("thumbnailOverlay")
                ?.optJSONObject("musicItemThumbnailOverlayRenderer")
                ?.optJSONObject("content")
                ?.optJSONObject("musicPlayButtonRenderer")
                ?.optJSONObject("playNavigationEndpoint")
                ?.optJSONObject("watchEndpoint")
            ?: return null
        val videoId = watchEndpoint.optString("videoId", "").trim()
        if (videoId.length != 11) return null

        val title = renderer.optJSONObject("title")?.optJSONArray("runs")
            ?.let { runs -> (0 until runs.length()).joinToString("") { runs.optJSONObject(it)?.optString("text", "").orEmpty() } }
            ?.trim()
            .orEmpty()
        if (title.isBlank()) return null

        var artist = ""
        var streamCount = 0L
        val subRuns = renderer.optJSONObject("subtitle")?.optJSONArray("runs")
        if (subRuns != null) {
            for (i in 0 until subRuns.length()) {
                val text = subRuns.optJSONObject(i)?.optString("text", "")?.trim().orEmpty()
                if (text.isBlank() || text == "•" || text == "&" || text == ",") continue
                if (isViewOrPlayCountToken(text)) {
                    val parsed = parseStreamCount(text)
                    if (parsed > streamCount) streamCount = parsed
                } else if (artist.isBlank() && !text.equals("Song", true) && !text.equals("Video", true)) {
                    artist = text
                }
            }
        }

        val thumbs = renderer.optJSONObject("thumbnailRenderer")
            ?.optJSONObject("musicThumbnailRenderer")
            ?.optJSONObject("thumbnail")
            ?.optJSONArray("thumbnails")
        val rawThumb = if (thumbs != null && thumbs.length() > 0) {
            thumbs.optJSONObject(thumbs.length() - 1)?.optString("url", "").orEmpty()
        } else ""

        return Track(
            id = videoId,
            title = title,
            artist = artist.replace(" - Topic", "").trim().ifBlank { "Official Chart Artist" },
            thumbnailUrl = com.example.ui.components.ArtworkUrlResolver.upgradeThumbnailUrl(
                rawUrl = rawThumb,
                videoId = videoId,
                preferHeroResolution = true
            ),
            sourceType = TrackSource.PIPED,
            streamCount = streamCount,
            isOfficialChannel = markOfficialChart || isOfficialArtistName(artist)
        )
    }

    private fun searchInnerTubeMusic(
        query: String,
        glCode: String,
        hlCode: String = activeRegion.languageCode
    ): List<Track> {
        val clientJson = JSONObject().apply {
            put("clientName", "WEB_REMIX")
            put("clientVersion", "1.20241127.01.00")
            put("hl", hlCode)
            put("gl", glCode)
        }
        val payload = JSONObject().apply {
            put("query", query)
            put("params", "EgWKAQIIAWoKEAkQBRAKEAMQBA%3D%3D") // YouTube Music "Songs" filter
            put("context", JSONObject().put("client", clientJson))
        }

        val request = Request.Builder()
            .url("https://music.youtube.com/youtubei/v1/search?prettyPrint=false")
            .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36")
            .header("X-YouTube-Client-Name", "67")
            .header("X-YouTube-Client-Version", "1.20241127.01.00")
            .header("Origin", "https://music.youtube.com")
            .header("Referer", "https://music.youtube.com/")
            .header("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return emptyList()
            val body = response.body?.string() ?: return emptyList()
            val root = JSONObject(body)
            val tracks = mutableListOf<Track>()
            collectMusicResponsiveItems(root, tracks, markOfficialChart = false)
            return tracks.distinctBy { it.id }.take(24)
        }
    }

    private fun collectMusicResponsiveItems(
        node: Any?,
        out: MutableList<Track>,
        markOfficialChart: Boolean = false
    ) {
        if (node == null || out.size >= 36) return
        when (node) {
            is JSONObject -> {
                val renderer = node.optJSONObject("musicResponsiveListItemRenderer")
                if (renderer != null) {
                    parseMusicResponsiveListItem(renderer, markOfficialChart)?.let { out.add(it) }
                    return
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    collectMusicResponsiveItems(node.opt(key), out, markOfficialChart)
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    collectMusicResponsiveItems(node.opt(i), out, markOfficialChart)
                }
            }
        }
    }

    private fun parseMusicResponsiveListItem(
        renderer: JSONObject,
        markOfficialChart: Boolean = false
    ): Track? {
        var videoId = renderer.optJSONObject("playlistItemData")?.optString("videoId", "").orEmpty()
        val flexColumns = renderer.optJSONArray("flexColumns") ?: return null

        var title = ""
        val subtitleTokens = mutableListOf<String>()
        var hasOfficialArtistNav = false

        for (i in 0 until flexColumns.length()) {
            val col = flexColumns.optJSONObject(i)
                ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
                ?.optJSONObject("text")
                ?.optJSONArray("runs") ?: continue

            if (i == 0) {
                val sb = StringBuilder()
                for (r in 0 until col.length()) {
                    val run = col.optJSONObject(r) ?: continue
                    sb.append(run.optString("text", ""))
                    if (videoId.isBlank()) {
                        videoId = run.optJSONObject("navigationEndpoint")
                            ?.optJSONObject("watchEndpoint")
                            ?.optString("videoId", "")
                            .orEmpty()
                    }
                }
                title = sb.toString().trim()
            } else {
                for (r in 0 until col.length()) {
                    val run = col.optJSONObject(r) ?: continue
                    val pageType = run.optJSONObject("navigationEndpoint")
                        ?.optJSONObject("browseEndpoint")
                        ?.optJSONObject("browseEndpointContextSupportedConfigs")
                        ?.optJSONObject("browseEndpointContextMusicConfig")
                        ?.optString("pageType", "")
                        .orEmpty()
                    if (pageType == "MUSIC_PAGE_TYPE_ARTIST" || pageType == "MUSIC_PAGE_TYPE_ALBUM") {
                        hasOfficialArtistNav = true
                    }
                    val text = run.optString("text", "").trim()
                    if (text.isNotBlank() && text != "•" && text != "&" && text != ",") {
                        subtitleTokens.add(text)
                    }
                }
            }
        }

        if (videoId.isBlank() || title.isBlank()) return null

        var durationSec = 0
        var artist = ""
        var streamCount = 0L
        var isExplicitMusicSong = false
        for (token in subtitleTokens) {
            val parsedDur = parseDurationSeconds(token)
            if (parsedDur > 0) {
                durationSec = parsedDur
            } else if (isViewOrPlayCountToken(token)) {
                val parsedCount = parseStreamCount(token)
                if (parsedCount > streamCount) streamCount = parsedCount
            } else if (token.equals("Song", ignoreCase = true) || token.equals("Bài hát", ignoreCase = true)) {
                isExplicitMusicSong = true
            } else if (artist.isBlank() &&
                !token.equals("Video", ignoreCase = true)
            ) {
                artist = token
            }
        }

        val thumbs = renderer.optJSONObject("thumbnail")
            ?.optJSONObject("musicThumbnailRenderer")
            ?.optJSONObject("thumbnail")
            ?.optJSONArray("thumbnails")
        var thumbUrl = ""
        if (thumbs != null && thumbs.length() > 0) {
            thumbUrl = thumbs.optJSONObject(thumbs.length() - 1)?.optString("url", "").orEmpty()
        }
        thumbUrl = com.example.ui.components.ArtworkUrlResolver.upgradeThumbnailUrl(
            rawUrl = thumbUrl,
            videoId = videoId,
            preferHeroResolution = true
        )

        val isOfficial = markOfficialChart || hasOfficialArtistNav || isExplicitMusicSong || isOfficialArtistName(artist)

        return Track(
            id = videoId,
            title = title,
            artist = artist.replace(" - Topic", "").trim().ifBlank { "Unknown Artist" },
            thumbnailUrl = thumbUrl,
            durationSec = durationSec,
            sourceType = TrackSource.PIPED,
            streamCount = streamCount,
            isOfficialChannel = isOfficial
        )
    }

    private fun searchInnerTubeStandard(
        query: String,
        glCode: String,
        hlCode: String = activeRegion.languageCode,
        sortByViews: Boolean = false
    ): List<Track> {
        val clientJson = JSONObject().apply {
            put("clientName", "WEB")
            put("clientVersion", "2.20241126.01.00")
            put("hl", hlCode)
            put("gl", glCode)
        }
        val payload = JSONObject().apply {
            put("query", query)
            if (sortByViews) {
                // YouTube InnerTube "Sort by view count" protobuf param (CAMSAhAB = Videos sorted by view count)
                put("params", "CAMSAhAB")
            }
            put("context", JSONObject().put("client", clientJson))
        }

        val request = Request.Builder()
            .url("https://www.youtube.com/youtubei/v1/search?prettyPrint=false")
            .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36")
            .header("X-YouTube-Client-Name", "1")
            .header("X-YouTube-Client-Version", "2.20241126.01.00")
            .header("Origin", "https://www.youtube.com")
            .header("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return emptyList()
            val body = response.body?.string() ?: return emptyList()
            val root = JSONObject(body)
            val tracks = mutableListOf<Track>()
            collectStandardVideoItems(root, tracks)
            return tracks.distinctBy { it.id }.take(24)
        }
    }

    private fun collectStandardVideoItems(node: Any?, out: MutableList<Track>) {
        if (node == null || out.size >= 30) return
        when (node) {
            is JSONObject -> {
                val videoRenderer = node.optJSONObject("videoRenderer")
                if (videoRenderer != null) {
                    val videoId = videoRenderer.optString("videoId", "").trim()
                    val title = videoRenderer.optJSONObject("title")
                        ?.optJSONArray("runs")
                        ?.optJSONObject(0)
                        ?.optString("text", "")
                        ?.trim()
                        .orEmpty()
                    val rawOwner = videoRenderer.optJSONObject("ownerText")
                        ?.optJSONArray("runs")
                        ?.optJSONObject(0)
                        ?.optString("text", "")
                        ?.trim()
                        .orEmpty()
                    val hasVerifiedBadge = hasVerifiedOwnerBadge(videoRenderer.optJSONArray("ownerBadges"))
                    val isOfficial = hasVerifiedBadge || isOfficialArtistName(rawOwner)
                    val artist = rawOwner
                        .replace(" - Topic", "")
                        .trim()
                        .ifBlank { "Unknown Artist" }
                    val lengthText = videoRenderer.optJSONObject("lengthText")?.optString("simpleText", "").orEmpty()
                    val durationSec = parseDurationSeconds(lengthText)
                    val viewText = videoRenderer.optJSONObject("viewCountText")?.optString("simpleText", "").orEmpty()
                        .ifBlank { videoRenderer.optJSONObject("shortViewCountText")?.optString("simpleText", "").orEmpty() }
                    val streamCount = parseStreamCount(viewText)
                    val thumbs = videoRenderer.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
                    val thumbUrl = if (thumbs != null && thumbs.length() > 0) {
                        thumbs.optJSONObject(thumbs.length() - 1)?.optString("url", "").orEmpty()
                    } else ""
                    if (videoId.isNotBlank() && title.isNotBlank()) {
                        out.add(
                            Track(
                                id = videoId,
                                title = title,
                                artist = artist,
                                thumbnailUrl = com.example.ui.components.ArtworkUrlResolver.upgradeThumbnailUrl(
                                    rawUrl = thumbUrl,
                                    videoId = videoId,
                                    preferHeroResolution = true
                                ),
                                durationSec = durationSec,
                                sourceType = TrackSource.PIPED,
                                streamCount = streamCount,
                                isOfficialChannel = isOfficial
                            )
                        )
                    }
                    return
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    collectStandardVideoItems(node.opt(keys.next()), out)
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    collectStandardVideoItems(node.opt(i), out)
                }
            }
        }
    }

    private fun hasVerifiedOwnerBadge(badges: JSONArray?): Boolean {
        if (badges == null) return false
        for (i in 0 until badges.length()) {
            val style = badges.optJSONObject(i)
                ?.optJSONObject("metadataBadgeRenderer")
                ?.optString("style", "")
                .orEmpty()
            if (style.contains("VERIFIED", ignoreCase = true) ||
                style.contains("ARTIST", ignoreCase = true)
            ) {
                return true
            }
        }
        return false
    }

    private fun isOfficialArtistName(rawChannel: String): Boolean {
        if (rawChannel.isBlank()) return false
        return rawChannel.endsWith("- Topic", ignoreCase = true) ||
            rawChannel.contains("VEVO", ignoreCase = true) ||
            rawChannel.contains("Official", ignoreCase = true) ||
            rawChannel.contains("Records", ignoreCase = true) ||
            rawChannel.contains("Entertainment", ignoreCase = true)
    }

    private fun isViewOrPlayCountToken(token: String): Boolean {
        return token.contains("plays", ignoreCase = true) ||
            token.contains("views", ignoreCase = true) ||
            token.contains("lượt", ignoreCase = true) ||
            token.contains("xem", ignoreCase = true) ||
            token.contains("nghe", ignoreCase = true) ||
            token.contains("조회", ignoreCase = true) ||
            token.contains("回視聴", ignoreCase = true) ||
            token.contains("ditonton", ignoreCase = true)
    }

    private fun parseStreamCount(raw: String): Long {
        val text = raw.trim().uppercase()
        if (text.isEmpty()) return 0L

        // Vietnamese localized compact suffixes: "12,5 TR lượt xem" (Triệu), "540 N lượt xem" (Nghìn), "1,2 T lượt xem" (Tỷ)
        val vnMatch = Regex("""(\d+(?:[.,]\d+)?)\s*(TỶ|TY|TR|TRIỆU|TRIEU|NGHÌN|NGHIN|NGÀN|NGAN|N|T)\b""").find(text)
        if (vnMatch != null) {
            val num = vnMatch.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return 0L
            val mult = when (vnMatch.groupValues[2]) {
                "TỶ", "TY", "T" -> 1_000_000_000.0
                "TR", "TRIỆU", "TRIEU" -> 1_000_000.0
                "NGHÌN", "NGHIN", "NGÀN", "NGAN", "N" -> 1_000.0
                else -> 1.0
            }
            return (num * mult).toLong().coerceAtLeast(0L)
        }

        // Indonesian compact suffixes: "12 jt" (juta = 1M), "540 rb" (ribu = 1K)
        val idMatch = Regex("""(\d+(?:[.,]\d+)?)\s*(M|JT|RB)\b""").find(text)
        if (idMatch != null && (idMatch.groupValues[2] == "JT" || idMatch.groupValues[2] == "RB")) {
            val num = idMatch.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return 0L
            val mult = if (idMatch.groupValues[2] == "JT") 1_000_000.0 else 1_000.0
            return (num * mult).toLong().coerceAtLeast(0L)
        }

        // Korean / Japanese suffixes: 억 (100M), 만 / 万 (10K)
        val cjkMatch = Regex("""(\d+(?:[.,]\d+)?)\s*(억|만|万|億)""").find(text)
        if (cjkMatch != null) {
            val num = cjkMatch.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return 0L
            val mult = when (cjkMatch.groupValues[2]) {
                "억", "億" -> 100_000_000.0
                "만", "万" -> 10_000.0
                else -> 1.0
            }
            return (num * mult).toLong().coerceAtLeast(0L)
        }

        // English / International compact suffixes: K, M, B
        val compactMatch = Regex("""(\d+(?:[.,]\d+)?)\s*([KMB])\b""").find(text)
        if (compactMatch != null) {
            val num = compactMatch.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return 0L
            val mult = when (compactMatch.groupValues[2]) {
                "B" -> 1_000_000_000.0
                "M" -> 1_000_000.0
                "K" -> 1_000.0
                else -> 1.0
            }
            return (num * mult).toLong().coerceAtLeast(0L)
        }

        val digitsOnly = text.replace(Regex("[^0-9]"), "")
        return digitsOnly.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
    }

    private fun parseDurationSeconds(raw: String): Int {
        val parts = raw.trim().split(":")
        if (parts.size !in 2..3) return 0
        val nums = parts.map { it.toIntOrNull() ?: return 0 }
        return if (nums.size == 2) {
            nums[0] * 60 + nums[1]
        } else {
            nums[0] * 3600 + nums[1] * 60 + nums[2]
        }
    }

    // -------------------------------------------------------------------------
    // Related / Same-Genre Song Radio Engine (YTM RDAMVM + YT RD + SoundCloud)
    // -------------------------------------------------------------------------

    /**
     * Fetches genuinely related, same-genre tracks for [seedTrack] using real music graphs:
     * 1. YouTube Music InnerTube `next` Song Radio (`RDAMVM<videoId>`) — exact genre/mood/artist match (~250ms)
     * 2. YouTube Watch Mix (`RD<videoId>`) & NewPipe YouTube related items
     * 3. SoundCloud NewPipe `relatedItems` graph for SoundCloud tracks
     * 4. Artist + genre/mood fallback search (also powers Local/Demo tracks)
     */
    open suspend fun fetchRelatedTracks(
        seedTrack: Track,
        excludeIds: Set<String> = emptySet(),
        forceRefresh: Boolean = false,
        desiredCount: Int = 12
    ): List<Track> = withContext(Dispatchers.IO) {
        val isoRegion = if (activeRegion.code == "GLOBAL") "US" else activeRegion.code
        val allExcludedIds = excludeIds + seedTrack.id
        val seedSignature = normalizeTrackSignature(seedTrack.title, seedTrack.artist)

        fun filterFresh(pool: List<Track>): List<Track> {
            val seenIds = HashSet<String>(allExcludedIds)
            val seenSigs = HashSet<String>().apply { add(seedSignature) }
            val filtered = mutableListOf<Track>()
            for (t in pool) {
                if (t.id.isBlank() || t.title.isBlank()) continue
                val sig = normalizeTrackSignature(t.title, t.artist)
                if (seenIds.add(t.id) && seenSigs.add(sig)) {
                    filtered.add(t.copy(moodTag = seedTrack.moodTag))
                }
            }
            return filtered
        }

        // Fast memory cache hit (unless user explicitly tapped Refresh)
        if (!forceRefresh) {
            relatedTracksCache[seedTrack.id]?.let { (cachedList, ts) ->
                if (System.currentTimeMillis() - ts <= FEED_CACHE_TTL_MS) {
                    val fresh = filterFresh(cachedList)
                    if (fresh.size >= 4) {
                        return@withContext fresh.take(desiredCount)
                    }
                }
            }
        }

        val collected = mutableListOf<Track>()

        when (seedTrack.sourceType) {
            TrackSource.PIPED -> {
                // 1. Primary: Official YouTube Music Song Radio (`RDAMVM<videoId>`)
                val ytmRadio = runCatching { fetchInnerTubeMusicRadio(seedTrack.id, isoRegion) }
                    .onFailure { Log.w(TAG, "YTM radio failed for ${seedTrack.id}: ${it.message}") }
                    .getOrDefault(emptyList())
                collected.addAll(ytmRadio)

                // 2. If forceRefresh or thin results, enrich from YouTube Watch Mix (`RD<videoId>`)
                if (forceRefresh || filterFresh(collected).size < desiredCount) {
                    val watchMix = runCatching { fetchInnerTubeWatchMix(seedTrack.id, isoRegion) }
                        .onFailure { Log.w(TAG, "YT watch mix failed for ${seedTrack.id}: ${it.message}") }
                        .getOrDefault(emptyList())
                    collected.addAll(watchMix)
                }

                // 3. Tertiary: On-device NewPipe YouTube related items
                if (filterFresh(collected).size < 6) {
                    val npRelated = runCatching { fetchNewPipeYouTubeRelated(seedTrack.id) }
                        .onFailure { Log.w(TAG, "NewPipe YT related failed for ${seedTrack.id}: ${it.message}") }
                        .getOrDefault(emptyList())
                    collected.addAll(npRelated)
                }

                // 4. Artist + genre/vibe fallback search if radio returned few fresh tracks
                if (filterFresh(collected).size < 6) {
                    val query = buildSameGenreSeedQuery(seedTrack, forceRefresh)
                    val searchFallback = runCatching { searchInnerTubeMusic(query, isoRegion) }
                        .getOrDefault(emptyList())
                    collected.addAll(searchFallback)
                }
            }

            TrackSource.SOUNDCLOUD -> {
                // 1. Primary: SoundCloud's native related tracks graph via NewPipeExtractor
                val scRelated = runCatching { fetchNewPipeSoundCloudRelated(seedTrack.streamUrl) }
                    .onFailure { Log.w(TAG, "SoundCloud related failed for ${seedTrack.id}: ${it.message}") }
                    .getOrDefault(emptyList())
                collected.addAll(scRelated)

                // 2. Fallback: Similar artist/vibe on SoundCloud & YouTube Music
                if (filterFresh(collected).size < 6) {
                    val query = buildSameGenreSeedQuery(seedTrack, forceRefresh)
                    val ytmMatch = runCatching { searchInnerTubeMusic(query, isoRegion) }
                        .getOrDefault(emptyList())
                    collected.addAll(ytmMatch)
                }
            }

            TrackSource.LOCAL, TrackSource.DEMO -> {
                val query = buildSameGenreSeedQuery(seedTrack, forceRefresh)
                val ytmMatch = runCatching { searchInnerTubeMusic(query, isoRegion) }
                    .onFailure { Log.w(TAG, "Local/Demo related search failed: ${it.message}") }
                    .getOrDefault(emptyList())
                collected.addAll(ytmMatch)

                if (filterFresh(collected).isEmpty()) {
                    collected.addAll(DemoCatalog.tracks.filter { it.moodTag == seedTrack.moodTag })
                    collected.addAll(DemoCatalog.tracks)
                }
            }
        }

        val dedupedAll = collected.distinctBy { it.id }
        if (dedupedAll.isNotEmpty()) {
            relatedTracksCache[seedTrack.id] = dedupedAll to System.currentTimeMillis()
            trimMapIfNeeded(relatedTracksCache, maxEntries = 100)
        }

        val freshResults = filterFresh(dedupedAll)
        if (forceRefresh && freshResults.size > 4) {
            // Shuffle slightly on explicit refresh so user gets a genuinely fresh vibe order
            freshResults.shuffled().take(desiredCount)
        } else {
            freshResults.take(desiredCount)
        }
    }

    private fun buildSameGenreSeedQuery(track: Track, diversify: Boolean): String {
        val cleanArtist = track.artist
            .replace(" - Topic", "")
            .trim()
            .takeIf {
                it.isNotBlank() &&
                    !it.equals("Unknown Artist", ignoreCase = true) &&
                    !it.equals("On This Device", ignoreCase = true) &&
                    !it.equals("SoundCloud Artist", ignoreCase = true)
            }
        val moodHint = if (track.moodTag != MoodCategory.ALL) track.moodTag.label else ""
        return when {
            cleanArtist != null && diversify -> "$cleanArtist similar artists $moodHint mix".trim()
            cleanArtist != null -> "$cleanArtist $moodHint songs".trim()
            moodHint.isNotBlank() -> "$moodHint ${track.title.take(24)} music".trim()
            else -> "${track.title.take(30)} similar songs".trim()
        }
    }

    private fun normalizeTrackSignature(title: String, artist: String): String {
        val normTitle = title.lowercase()
            .replace(Regex("\\([^)]*\\)|\\[[^]]*\\]"), "")
            .replace(Regex("[^a-z0-9\\p{L}]+"), " ")
            .trim()
        val normArtist = artist.lowercase()
            .replace(" - topic", "")
            .replace(Regex("[^a-z0-9\\p{L}]+"), " ")
            .trim()
        return "$normTitle|$normArtist"
    }

    /**
     * Calls YouTube Music's official Up Next Song Radio (`RDAMVM<videoId>`) endpoint (~250ms).
     * Returns 15–25 songs matched specifically by genre, mood, language, and artist graph.
     */
    private fun fetchInnerTubeMusicRadio(videoId: String, glCode: String): List<Track> {
        val clientJson = JSONObject().apply {
            put("clientName", "WEB_REMIX")
            put("clientVersion", "1.20241127.01.00")
            put("hl", "en")
            put("gl", glCode)
        }
        val payload = JSONObject().apply {
            put("videoId", videoId)
            put("playlistId", "RDAMVM$videoId")
            put("isAudioOnly", true)
            put("enablePersistentPlaylistPanel", true)
            put("tunerSettingValue", "AUTOMIX_SETTING_NORMAL")
            put("context", JSONObject().put("client", clientJson))
        }

        val request = Request.Builder()
            .url("https://music.youtube.com/youtubei/v1/next?prettyPrint=false")
            .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36")
            .header("X-YouTube-Client-Name", "67")
            .header("X-YouTube-Client-Version", "1.20241127.01.00")
            .header("Origin", "https://music.youtube.com")
            .header("Referer", "https://music.youtube.com/")
            .header("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return emptyList()
            val body = response.body?.string() ?: return emptyList()
            val root = JSONObject(body)
            val tracks = mutableListOf<Track>()
            collectPlaylistPanelVideoItems(root, tracks)
            return tracks.distinctBy { it.id }.take(25)
        }
    }

    /**
     * Calls standard YouTube's Watch Mix (`RD<videoId>`) endpoint as a rich secondary related source.
     */
    private fun fetchInnerTubeWatchMix(videoId: String, glCode: String): List<Track> {
        val clientJson = JSONObject().apply {
            put("clientName", "WEB")
            put("clientVersion", "2.20241126.01.00")
            put("hl", "en")
            put("gl", glCode)
        }
        val payload = JSONObject().apply {
            put("videoId", videoId)
            put("playlistId", "RD$videoId")
            put("context", JSONObject().put("client", clientJson))
        }

        val request = Request.Builder()
            .url("https://www.youtube.com/youtubei/v1/next?prettyPrint=false")
            .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36")
            .header("X-YouTube-Client-Name", "1")
            .header("X-YouTube-Client-Version", "2.20241126.01.00")
            .header("Origin", "https://www.youtube.com")
            .header("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return emptyList()
            val body = response.body?.string() ?: return emptyList()
            val root = JSONObject(body)
            val tracks = mutableListOf<Track>()
            collectPlaylistPanelVideoItems(root, tracks)
            if (tracks.size < 8) {
                collectCompactVideoItems(root, tracks)
            }
            return tracks.distinctBy { it.id }.take(25)
        }
    }

    private fun collectPlaylistPanelVideoItems(node: Any?, out: MutableList<Track>) {
        if (node == null || out.size >= 30) return
        when (node) {
            is JSONObject -> {
                val renderer = node.optJSONObject("playlistPanelVideoRenderer")
                if (renderer != null) {
                    parsePlaylistPanelVideoRenderer(renderer)?.let { out.add(it) }
                    return
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    collectPlaylistPanelVideoItems(node.opt(keys.next()), out)
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    collectPlaylistPanelVideoItems(node.opt(i), out)
                }
            }
        }
    }

    private fun parsePlaylistPanelVideoRenderer(renderer: JSONObject): Track? {
        val videoId = renderer.optString("videoId", "").trim()
        if (videoId.isBlank()) return null

        val titleObj = renderer.optJSONObject("title")
        val title = titleObj?.optString("simpleText", "")?.trim().orEmpty().ifBlank {
            val runs = titleObj?.optJSONArray("runs")
            if (runs != null) {
                buildString {
                    for (i in 0 until runs.length()) {
                        append(runs.optJSONObject(i)?.optString("text", "").orEmpty())
                    }
                }.trim()
            } else ""
        }
        if (title.isBlank()) return null

        val byline = renderer.optJSONObject("shortBylineText") ?: renderer.optJSONObject("longBylineText")
        val artist = byline?.optJSONArray("runs")
            ?.optJSONObject(0)
            ?.optString("text", "")
            ?.replace(" - Topic", "")
            ?.trim()
            .orEmpty()
            .ifBlank { "Unknown Artist" }

        val lengthObj = renderer.optJSONObject("lengthText")
        val lengthText = lengthObj?.optString("simpleText", "").orEmpty().ifBlank {
            lengthObj?.optJSONArray("runs")?.optJSONObject(0)?.optString("text", "").orEmpty()
        }
        val durationSec = parseDurationSeconds(lengthText)

        val thumbs = renderer.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
        var thumbUrl = if (thumbs != null && thumbs.length() > 0) {
            thumbs.optJSONObject(thumbs.length() - 1)?.optString("url", "").orEmpty()
        } else ""
        thumbUrl = com.example.ui.components.ArtworkUrlResolver.upgradeThumbnailUrl(
            rawUrl = thumbUrl,
            videoId = videoId,
            preferHeroResolution = true
        )

        return Track(
            id = videoId,
            title = title,
            artist = artist,
            thumbnailUrl = thumbUrl,
            durationSec = durationSec,
            sourceType = TrackSource.PIPED
        )
    }

    private fun collectCompactVideoItems(node: Any?, out: MutableList<Track>) {
        if (node == null || out.size >= 30) return
        when (node) {
            is JSONObject -> {
                val renderer = node.optJSONObject("compactVideoRenderer")
                if (renderer != null) {
                    val videoId = renderer.optString("videoId", "").trim()
                    val titleObj = renderer.optJSONObject("title")
                    val title = titleObj?.optString("simpleText", "")?.trim().orEmpty().ifBlank {
                        titleObj?.optJSONArray("runs")?.optJSONObject(0)?.optString("text", "")?.trim().orEmpty()
                    }
                    val artist = (renderer.optJSONObject("shortBylineText") ?: renderer.optJSONObject("longBylineText"))
                        ?.optJSONArray("runs")
                        ?.optJSONObject(0)
                        ?.optString("text", "")
                        ?.replace(" - Topic", "")
                        ?.trim()
                        .orEmpty()
                        .ifBlank { "Unknown Artist" }
                    val lengthText = renderer.optJSONObject("lengthText")?.optString("simpleText", "").orEmpty()
                    val durationSec = parseDurationSeconds(lengthText)
                    val thumbs = renderer.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
                    val thumbUrl = if (thumbs != null && thumbs.length() > 0) {
                        thumbs.optJSONObject(thumbs.length() - 1)?.optString("url", "").orEmpty()
                    } else ""
                    if (videoId.isNotBlank() && title.isNotBlank() && durationSec in 45..900) {
                        out.add(
                            Track(
                                id = videoId,
                                title = title,
                                artist = artist,
                                thumbnailUrl = com.example.ui.components.ArtworkUrlResolver.upgradeThumbnailUrl(
                                    rawUrl = thumbUrl,
                                    videoId = videoId,
                                    preferHeroResolution = true
                                ),
                                durationSec = durationSec,
                                sourceType = TrackSource.PIPED
                            )
                        )
                    }
                    return
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    collectCompactVideoItems(node.opt(keys.next()), out)
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    collectCompactVideoItems(node.opt(i), out)
                }
            }
        }
    }

    private fun fetchNewPipeYouTubeRelated(videoId: String): List<Track> {
        NewPipeDownloaderImpl.ensureInitialized()
        val watchUrl = "https://www.youtube.com/watch?v=$videoId"
        val info = StreamInfo.getInfo(ServiceList.YouTube, watchUrl)
        return info.relatedItems
            .filterIsInstance<StreamInfoItem>()
            .mapNotNull { item ->
                val id = extractVideoId(item.url ?: "")
                val title = item.name?.trim().orEmpty()
                val duration = item.duration.toInt().coerceAtLeast(0)
                if (id.isBlank() || title.isBlank() || (duration > 900)) return@mapNotNull null
                val artist = (item.uploaderName ?: "Unknown Artist")
                    .replace(" - Topic", "")
                    .trim()
                    .ifBlank { "Unknown Artist" }
                val thumb = com.example.ui.components.ArtworkUrlResolver.upgradeThumbnailUrl(
                    rawUrl = item.thumbnails.maxByOrNull { it.width }?.url.orEmpty(),
                    videoId = id,
                    preferHeroResolution = true
                )
                Track(
                    id = id,
                    title = title,
                    artist = artist,
                    thumbnailUrl = thumb,
                    durationSec = duration,
                    sourceType = TrackSource.PIPED
                )
            }
            .distinctBy { it.id }
            .take(18)
    }

    private fun fetchNewPipeSoundCloudRelated(trackUrl: String): List<Track> {
        if (!trackUrl.startsWith("http")) return emptyList()
        NewPipeDownloaderImpl.ensureInitialized()
        val info = StreamInfo.getInfo(ServiceList.SoundCloud, trackUrl)
        return info.relatedItems
            .filterIsInstance<StreamInfoItem>()
            .mapNotNull { item ->
                val url = item.url?.trim().orEmpty()
                val title = item.name?.trim().orEmpty()
                if (url.isBlank() || title.isBlank()) return@mapNotNull null
                val artist = (item.uploaderName ?: "SoundCloud Artist").trim().ifBlank { "SoundCloud Artist" }
                val thumb = com.example.ui.components.ArtworkUrlResolver.upgradeThumbnailUrl(
                    rawUrl = item.thumbnails.maxByOrNull { it.width }?.url.orEmpty(),
                    preferHeroResolution = true
                )
                val duration = item.duration.toInt().coerceAtLeast(0)
                val stableId = "sc_${url.hashCode().toUInt()}"
                Track(
                    id = stableId,
                    title = title,
                    artist = artist,
                    thumbnailUrl = thumb,
                    durationSec = duration,
                    sourceType = TrackSource.SOUNDCLOUD,
                    streamUrl = url
                )
            }
            .distinctBy { it.id }
            .take(16)
    }

    // -------------------------------------------------------------------------
    // Engine 1: NewPipeExtractor (SoundCloud + On-Device YouTube Fallback)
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
                        val thumb = com.example.ui.components.ArtworkUrlResolver.upgradeThumbnailUrl(
                            rawUrl = item.thumbnails.maxByOrNull { it.width }?.url.orEmpty(),
                            videoId = videoId,
                            preferHeroResolution = true
                        )
                        val duration = item.duration.toInt().coerceAtLeast(0)
                        Track(
                            id = videoId,
                            title = title,
                            artist = artist,
                            thumbnailUrl = thumb,
                            durationSec = duration,
                            sourceType = TrackSource.PIPED,
                            streamCount = item.viewCount.coerceAtLeast(0L)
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
                        val thumb = com.example.ui.components.ArtworkUrlResolver.upgradeThumbnailUrl(
                            rawUrl = item.thumbnails.maxByOrNull { it.width }?.url.orEmpty(),
                            preferHeroResolution = true
                        )
                        val duration = item.duration.toInt().coerceAtLeast(0)
                        val stableId = "sc_${trackUrl.hashCode().toUInt()}"
                        Track(
                            id = stableId,
                            title = title,
                            artist = artist,
                            thumbnailUrl = thumb,
                            durationSec = duration,
                            sourceType = TrackSource.SOUNDCLOUD,
                            streamUrl = trackUrl,
                            streamCount = item.viewCount.coerceAtLeast(0L)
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

    /**
     * Fetches real, popular pre-made playlists with many listeners live from SoundCloud
     * using NewPipeExtractor's SoundCloud playlist search, tailored to the user's active region.
     */
    suspend fun fetchPopularSoundCloudPlaylists(
        region: MusicRegion = activeRegion,
        forceRefresh: Boolean = false
    ): List<CuratedSoundCloudPlaylist> = withContext(Dispatchers.IO) {
        if (!forceRefresh) {
            getCachedSoundCloudPlaylists(region)?.let { cached ->
                if (cached.isNotEmpty()) return@withContext cached
            }
        }

        val queryPairs: List<Pair<String, String>> = when (region.code.uppercase()) {
            "VN" -> listOf(
                "V-Pop Hot" to "vpop nhac viet hot hits",
                "Remix Việt" to "nhac viet remix vinahouse non stop",
                "Lo-Fi Việt" to "nhac viet lofi chill buon",
                "Rap & Indie" to "rap viet indie vietnam chill"
            )
            "KR" -> listOf(
                "K-Pop Hits" to "kpop top hits korea",
                "K-R&B Chill" to "krnb korean chill lofi",
                "K-HipHop" to "khiphop korean rap",
                "Remix KR" to "korean pop remix trending"
            )
            "JP" -> listOf(
                "J-Pop Hits" to "jpop japan top hits",
                "City Pop" to "japanese city pop night",
                "Anime Lo-Fi" to "anime lofi japan chill",
                "J-Indie" to "japanese indie rock chill"
            )
            else -> listOf(
                "Top Hits" to "${region.scTrendingQuery} top hits",
                "Lo-Fi & Chill" to "lofi chill beats study",
                "EDM & Club" to "electronic house dance remix",
                "Hip-Hop & R&B" to "hip hop rnb top hits"
            )
        }

        val bucketLists = coroutineScope {
            queryPairs.map { (vibeTag, query) ->
                async {
                    withTimeoutOrNull(5_500L) {
                        runCatching { searchSoundCloudPlaylistsWithNewPipe(query, vibeTag) }
                            .onFailure { Log.w(TAG, "SoundCloud playlist search failed ($query): ${it.message}") }
                            .getOrDefault(emptyList())
                    } ?: emptyList()
                }
            }.awaitAll()
        }

        // Rank within each vibe bucket by regional match + healthy track count + artwork availability
        val rankedBuckets = bucketLists.map { list ->
            list.sortedByDescending { pl ->
                val regionBonus = regionAffinityScore("${pl.title} ${pl.curator} ${pl.vibeTag}", region) * 35
                val sizeBonus = when {
                    pl.trackCount in 12..120 -> 55
                    pl.trackCount in 6..250 -> 35
                    pl.trackCount > 250 -> 20
                    else -> 10
                }
                val coverBonus = if (pl.thumbnailUrl.isNotBlank()) 15 else 0
                regionBonus + sizeBonus + coverBonus
            }
        }

        // Round-robin interleave across the 4 vibe buckets for an editorial, non-repetitive carousel
        val merged = ArrayList<CuratedSoundCloudPlaylist>(14)
        val seenUrls = HashSet<String>()
        val seenTitles = HashSet<String>()
        val queues = rankedBuckets.map { ArrayDeque(it) }
        var progressed = true
        while (progressed && merged.size < 14) {
            progressed = false
            for (q in queues) {
                if (merged.size >= 14) break
                while (q.isNotEmpty()) {
                    val candidate = q.removeFirst()
                    val urlKey = candidate.playlistUrl.trim().lowercase()
                    val titleKey = candidate.title.trim().lowercase().replace(Regex("[^\\p{L}\\p{N}]"), "").take(24)
                    if (!seenUrls.add(urlKey)) continue
                    if (titleKey.length >= 4 && !seenTitles.add(titleKey)) continue
                    merged.add(candidate)
                    progressed = true
                    break
                }
            }
        }

        if (merged.isNotEmpty()) {
            scPlaylistsCache[region.code] = merged to System.currentTimeMillis()
        }
        merged
    }

    private fun searchSoundCloudPlaylistsWithNewPipe(
        query: String,
        vibeTag: String
    ): List<CuratedSoundCloudPlaylist> {
        NewPipeDownloaderImpl.ensureInitialized()
        val scService = ServiceList.SoundCloud
        val filterSets = listOf(listOf("playlists"), emptyList())

        for (filters in filterSets) {
            try {
                val queryHandler = scService.searchQHFactory.fromQuery(query, filters, "")
                val searchInfo = SearchInfo.getInfo(scService, queryHandler)
                val items = searchInfo.relatedItems
                    .filterIsInstance<PlaylistInfoItem>()
                    .mapNotNull { item ->
                        val url = item.url?.trim().orEmpty()
                        val title = item.name?.trim().orEmpty()
                        if (url.isBlank() || title.isBlank()) return@mapNotNull null
                        val count = item.streamCount.toInt()
                        if (count in 0..3) return@mapNotNull null // Skip empty or tiny 1-3 track playlists
                        val curator = (item.uploaderName ?: "SoundCloud").trim().ifBlank { "SoundCloud" }
                        val rawThumb = item.thumbnails.maxByOrNull { it.width }?.url.orEmpty()
                        val thumb = com.example.ui.components.ArtworkUrlResolver.upgradeThumbnailUrl(
                            rawUrl = rawThumb,
                            preferHeroResolution = true
                        )
                        val stableId = "sc_pl_${url.hashCode().toUInt()}"
                        CuratedSoundCloudPlaylist(
                            id = stableId,
                            title = title,
                            curator = curator,
                            playlistUrl = url,
                            thumbnailUrl = thumb,
                            trackCount = count.coerceAtLeast(0),
                            vibeTag = vibeTag
                        )
                    }
                    .distinctBy { it.playlistUrl }
                    .take(10)

                if (items.isNotEmpty()) return items
            } catch (e: Exception) {
                Log.w(TAG, "SoundCloud playlist search filter=$filters failed: ${e.message}")
            }
        }
        return emptyList()
    }

    /**
     * Fetches the live playable tracks inside a SoundCloud playlist URL via NewPipeExtractor.
     */
    suspend fun fetchSoundCloudPlaylistTracks(
        playlistUrl: String,
        forceRefresh: Boolean = false
    ): List<Track> = withContext(Dispatchers.IO) {
        val cleanUrl = playlistUrl.trim()
        if (cleanUrl.isBlank()) return@withContext emptyList()
        if (!forceRefresh) {
            getCachedSoundCloudPlaylistTracks(cleanUrl)?.let { cached ->
                if (cached.isNotEmpty()) return@withContext cached
            }
        }

        val tracks = runCatching {
            NewPipeDownloaderImpl.ensureInitialized()
            val scService = ServiceList.SoundCloud
            val info = PlaylistInfo.getInfo(scService, cleanUrl)
            val rawItems = ArrayList<StreamInfoItem>()
            rawItems.addAll(info.relatedItems.filterIsInstance<StreamInfoItem>())
            if (rawItems.size < 25 && info.hasNextPage() && info.nextPage != null) {
                runCatching {
                    val more = PlaylistInfo.getMoreItems(scService, cleanUrl, info.nextPage)
                    rawItems.addAll(more.items.filterIsInstance<StreamInfoItem>())
                }
            }
            rawItems.mapNotNull { item ->
                val trackUrl = item.url?.trim().orEmpty()
                val title = item.name?.trim().orEmpty()
                if (trackUrl.isBlank() || title.isBlank()) return@mapNotNull null
                val artist = (item.uploaderName ?: "SoundCloud Artist").trim().ifBlank { "SoundCloud Artist" }
                val rawThumb = item.thumbnails.maxByOrNull { it.width }?.url.orEmpty()
                val thumb = com.example.ui.components.ArtworkUrlResolver.upgradeThumbnailUrl(
                    rawUrl = rawThumb,
                    preferHeroResolution = true
                )
                val duration = item.duration.toInt().coerceAtLeast(0)
                Track(
                    id = "sc_${trackUrl.hashCode().toUInt()}",
                    title = title,
                    artist = artist,
                    thumbnailUrl = thumb,
                    durationSec = duration,
                    sourceType = TrackSource.SOUNDCLOUD,
                    streamUrl = trackUrl,
                    streamCount = item.viewCount.coerceAtLeast(0L),
                    vibeBadge = "SoundCloud"
                )
            }
                .distinctBy { it.id }
                .take(45)
        }.onFailure {
            Log.w(TAG, "Failed to load SoundCloud playlist tracks ($cleanUrl): ${it.message}")
        }.getOrDefault(emptyList())

        if (tracks.isNotEmpty()) {
            scPlaylistTracksCache[cleanUrl] = tracks to System.currentTimeMillis()
        }
        tracks
    }

    private fun extractWithNewPipe(videoId: String, quality: AudioQuality): List<String> {
        NewPipeDownloaderImpl.ensureInitialized()
        val watchUrl = "https://www.youtube.com/watch?v=$videoId"
        val streamInfo = StreamInfo.getInfo(ServiceList.YouTube, watchUrl)
        val rawAudioStreams: List<AudioStream> = streamInfo.audioStreams
            .filter { stream ->
                val contentUrl = stream.content
                !contentUrl.isNullOrBlank() &&
                    (contentUrl.startsWith("http://") || contentUrl.startsWith("https://")) &&
                    !contentUrl.contains(".m3u8", ignoreCase = true)
            }

        if (rawAudioStreams.isEmpty()) return emptyList()

        // Prefer original/default audio track and stereo bitrates (<= 256 kbps) to avoid 5.1 surround bloat
        val stereoPreferred = rawAudioStreams
            .filter { it.averageBitrate <= 256 }
            .ifEmpty { rawAudioStreams }

        val progressive = stereoPreferred
            .filter { it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP }
            .ifEmpty { stereoPreferred }

        val targetKbps = when (quality) {
            AudioQuality.HIGH -> 160
            AudioQuality.MEDIUM -> 128
            AudioQuality.DATA_SAVER -> 64
        }

        fun pickForQuality(pool: List<AudioStream>): AudioStream? {
            if (pool.isEmpty()) return null
            return when (quality) {
                AudioQuality.HIGH -> pool.minByOrNull { stream ->
                    val br = if (stream.averageBitrate > 0) stream.averageBitrate else 128
                    kotlin.math.abs(br - targetKbps) + if (br < 96) 80 else 0
                }
                AudioQuality.MEDIUM -> pool.minByOrNull { stream ->
                    val br = if (stream.averageBitrate > 0) stream.averageBitrate else 128
                    kotlin.math.abs(br - targetKbps)
                }
                AudioQuality.DATA_SAVER -> pool.minByOrNull { stream ->
                    val br = if (stream.averageBitrate > 0) stream.averageBitrate else 64
                    kotlin.math.abs(br - targetKbps)
                }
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

        val lowBitrateFallback = (opusPool + m4aPool)
            .filter { it.averageBitrate in 32..96 }
            .minByOrNull { kotlin.math.abs(it.averageBitrate - 64) }
            ?.content

        return when (quality) {
            AudioQuality.HIGH, AudioQuality.DATA_SAVER -> listOfNotNull(
                pickForQuality(opusPool)?.content,
                pickForQuality(m4aPool)?.content,
                lowBitrateFallback,
                pickForQuality(otherPool)?.content
            )
            AudioQuality.MEDIUM -> listOfNotNull(
                pickForQuality(m4aPool)?.content,
                pickForQuality(opusPool)?.content,
                lowBitrateFallback,
                pickForQuality(otherPool)?.content
            )
        }.distinct()
    }

    // -------------------------------------------------------------------------
    // Engine 2: Direct YouTube InnerTube Player API (Primary Ultra-Fast Engine)
    // -------------------------------------------------------------------------

    private fun extractAllWithInnerTube(
        videoId: String,
        profile: InnerTubeClientProfile,
        quality: AudioQuality
    ): List<String> {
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
            val body = response.body?.string() ?: return emptyList()
            val root = JSONObject(body)
            val streamingData = root.optJSONObject("streamingData") ?: return emptyList()
            val adaptiveFormats = streamingData.optJSONArray("adaptiveFormats") ?: return emptyList()
            return pickRankedAudioStreams(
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
            val thumbnail = com.example.ui.components.ArtworkUrlResolver.upgradeThumbnailUrl(
                rawUrl = obj.optString("thumbnail", ""),
                videoId = videoId,
                preferHeroResolution = true
            )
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
        return pickRankedAudioStreams(
            streams = audioStreams,
            baseUrl = baseUrl,
            quality = quality,
            urlKey = "url",
            mimeKey = "mimeType",
            formatKey = "format",
            bitrateKey = "bitrate"
        ).firstOrNull()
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
            val rawThumb = if (thumbs != null && thumbs.length() > 0) {
                thumbs.optJSONObject(0)?.optString("url", "") ?: ""
            } else {
                ""
            }
            val thumbUrl = com.example.ui.components.ArtworkUrlResolver.upgradeThumbnailUrl(
                rawUrl = rawThumb,
                videoId = videoId,
                preferHeroResolution = true
            )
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
        return pickRankedAudioStreams(
            streams = adaptiveFormats,
            baseUrl = baseUrl,
            quality = quality,
            urlKey = "url",
            mimeKey = "type",
            formatKey = "container",
            bitrateKey = "bitrate"
        ).firstOrNull()
    }

    internal fun pickRankedAudioStreams(
        streams: JSONArray,
        baseUrl: String,
        quality: AudioQuality,
        urlKey: String,
        mimeKey: String,
        formatKey: String,
        bitrateKey: String
    ): List<String> {
        data class Candidate(
            val url: String,
            val bitrateBps: Int,
            val isM4aMp4: Boolean,
            val isOpus: Boolean,
            val isDefaultTrack: Boolean,
            val isDrc: Boolean
        )

        val rejectedVideoOrSurroundItags = setOf(18, 22, 37, 59, 78, 256, 258, 327, 328, 380)
        val rawCandidates = mutableListOf<Candidate>()

        for (i in 0 until streams.length()) {
            val obj = streams.optJSONObject(i) ?: continue
            val rawUrl = obj.optString(urlKey, "").trim()
            if (rawUrl.isBlank()) continue
            val url = if (rawUrl.startsWith("/")) "${baseUrl.trimEnd('/')}$rawUrl" else rawUrl
            if (!url.startsWith("http://") && !url.startsWith("https://")) continue
            if (url.contains(".m3u8", ignoreCase = true) || url.contains(".mpd", ignoreCase = true)) continue

            // Strictly reject any stream carrying video frames or 5.1/7.1 surround channels
            if (obj.optInt("width", 0) > 0 || obj.optInt("height", 0) > 0) continue
            if (obj.optInt("audioChannels", 2) > 2) continue
            val itag = obj.optInt("itag", 0)
            if (itag in rejectedVideoOrSurroundItags) continue

            val mime = obj.optString(mimeKey, "").lowercase()
            val format = obj.optString(formatKey, "").lowercase()
            if (mime.contains("video")) continue
            if (mime.isNotBlank() && !mime.contains("audio")) continue
            if (mime.isBlank() && format.isNotBlank() &&
                format != "m4a" && format != "webm" && format != "opus" && format != "mp3" && format != "ogg"
            ) {
                continue
            }
            // Reject surround codecs (ac-3 / ec-3 / dts)
            if (mime.contains("ec-3") || mime.contains("ac-3") || mime.contains("eac3")) continue

            val audioTrackObj = obj.optJSONObject("audioTrack")
            val isDefaultTrack = audioTrackObj == null ||
                !audioTrackObj.has("audioIsDefault") ||
                audioTrackObj.optBoolean("audioIsDefault", true)
            val isDrc = obj.optBoolean("isDrc", false) ||
                audioTrackObj?.optString("id", "")?.contains("drc", ignoreCase = true) == true

            val rawBitrate = obj.optInt("averageBitrate", 0).takeIf { it > 0 } ?: obj.optInt(bitrateKey, 0)
            val bitrateBps = if (rawBitrate in 1..1_000) rawBitrate * 1_000 else rawBitrate
            val isM4a = mime.contains("audio/mp4") || format.contains("m4a")
            val isOpus = mime.contains("opus") || mime.contains("webm") || format.contains("opus")
            rawCandidates.add(
                Candidate(
                    url = url,
                    bitrateBps = bitrateBps,
                    isM4aMp4 = isM4a,
                    isOpus = isOpus,
                    isDefaultTrack = isDefaultTrack,
                    isDrc = isDrc
                )
            )
        }
        if (rawCandidates.isEmpty()) return emptyList()

        // Prefer original default audio track (never pick foreign AI-dubbed tracks when default exists)
        val defaultFiltered = rawCandidates.filter { it.isDefaultTrack }.ifEmpty { rawCandidates }
        // Prefer clean uncompressed studio master over DRC-compressed duplicate
        val candidates = defaultFiltered.filter { !it.isDrc }.ifEmpty { defaultFiltered }

        val targetBps = when (quality) {
            AudioQuality.HIGH -> 160_000
            AudioQuality.MEDIUM -> 128_000
            AudioQuality.DATA_SAVER -> 64_000
        }

        fun scoreCandidate(c: Candidate): Int {
            val br = if (c.bitrateBps > 0) c.bitrateBps else 128_000
            val distancePenalty = kotlin.math.abs(br - targetBps) / 1_000
            // Penalize unnecessarily heavy (>256 kbps) or ultra-thin (<96 kbps in HIGH) bitrates
            val bloatPenalty = if (br > 256_000) ((br - 256_000) / 500) + 120 else 0
            val thinPenalty = if (quality == AudioQuality.HIGH && br < 96_000) 90 else 0
            val codecBonus = when {
                c.isOpus && quality != AudioQuality.MEDIUM -> -12 // Opus 160k / 64k has best clarity-to-bandwidth ratio
                c.isM4aMp4 -> -10                                 // M4A AAC-LC 128k has universal hardware decode & fast sidx
                else -> 15
            }
            return distancePenalty + bloatPenalty + thinPenalty + codecBonus
        }

        fun pickBestFromPool(pool: List<Candidate>): Candidate? =
            pool.minByOrNull(::scoreCandidate)

        val m4aPool = candidates.filter { it.isM4aMp4 }
        val opusPool = candidates.filter { it.isOpus }
        val otherPool = candidates.filter { !it.isM4aMp4 && !it.isOpus }

        val bestM4a = pickBestFromPool(m4aPool)
        val bestOpus = pickBestFromPool(opusPool)
        val bestOther = pickBestFromPool(otherPool)

        val primaryLeads = when (quality) {
            // For HIGH & DATA_SAVER, lead with whichever of Opus (~160k / ~64k) or M4A (~128k / ~48k) scores best,
            // keeping the alternate container right behind as an instant #2 fallback.
            AudioQuality.HIGH, AudioQuality.DATA_SAVER ->
                listOfNotNull(bestOpus, bestM4a).sortedBy(::scoreCandidate)
            AudioQuality.MEDIUM ->
                listOfNotNull(bestM4a, bestOpus).sortedBy(::scoreCandidate)
        }

        val lowBitrateFallback = (opusPool + m4aPool)
            .filter { it.bitrateBps in 32_000..96_000 }
            .minByOrNull { kotlin.math.abs(it.bitrateBps - 64_000) }

        val remainingFallbacks = candidates
            .sortedBy(::scoreCandidate)
            .map { it.url }

        return buildList {
            primaryLeads.forEach { add(it.url) }
            lowBitrateFallback?.let { add(it.url) }
            bestOther?.let { add(it.url) }
            addAll(remainingFallbacks)
        }.distinct().take(4)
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
