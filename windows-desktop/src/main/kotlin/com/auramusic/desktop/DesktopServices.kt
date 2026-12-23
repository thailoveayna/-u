package com.auramusic.desktop

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.min

data class DesktopTrack(
    val id: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val durationMs: Long = 0L,
    val thumbnailUrl: String = "",
    val streamUrl: String = "",
    val isLocal: Boolean = false
)

data class DesktopLyricWord(
    val text: String,
    val startMs: Long,
    val endMs: Long,
    val trailingSpace: Boolean
)

data class DesktopLyricLine(
    val timeMs: Long,
    val endMs: Long,
    val text: String,
    val words: List<DesktopLyricWord> = emptyList()
)

data class DesktopPersistedState(
    val language: DesktopLanguage = DesktopLanguage.VIETNAMESE,
    val hasSelectedLanguage: Boolean = false,
    val region: DesktopRegion = DesktopRegion.VN,
    val likedTracks: List<DesktopTrack> = emptyList(),
    val recentTracks: List<DesktopTrack> = emptyList(),
    val localTracks: List<DesktopTrack> = emptyList()
)

class DesktopServices {
    private val client = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(7, TimeUnit.SECONDS)
        .callTimeout(9, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val pipedInstances = listOf(
        "https://pipedapi.kavin.rocks",
        "https://pipedapi.adminforge.de",
        "https://api.piped.yt",
        "https://pipedapi.leptons.xyz"
    )

    private val invidiousInstances = listOf(
        "https://inv.nadeko.net",
        "https://invidious.nerdvpn.de",
        "https://yt.artemislena.eu"
    )

    @Volatile
    private var preferredPipedBase: String? = null

    private data class CacheEntry<T>(val value: T, val cachedAtMs: Long)

    private fun <T> newLru(maxSize: Int): MutableMap<String, CacheEntry<T>> =
        java.util.Collections.synchronizedMap(
            object : java.util.LinkedHashMap<String, CacheEntry<T>>(32, 0.75f, true) {
                override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CacheEntry<T>>?): Boolean =
                    size > maxSize
            }
        )

    private val streamCache = newLru<String>(120)
    private val lyricsCache = newLru<List<DesktopLyricLine>>(160)
    private val searchCache = newLru<List<DesktopTrack>>(60)

    private fun orderedPipedInstances(): List<String> {
        val pref = preferredPipedBase ?: return pipedInstances
        return listOf(pref) + pipedInstances.filter { it != pref }
    }

    private val stateFile: File by lazy {
        val dir = File(System.getProperty("user.home"), ".auramusic")
        if (!dir.exists()) dir.mkdirs()
        File(dir, "desktop_state.json")
    }

    suspend fun searchTracks(query: String, limit: Int = 20): List<DesktopTrack> = withContext(Dispatchers.IO) {
        val cacheKey = "${query.trim().lowercase()}|$limit"
        searchCache[cacheKey]?.takeIf { System.currentTimeMillis() - it.cachedAtMs < 5 * 60_000L }?.let {
            return@withContext it.value
        }
        val encoded = URLEncoder.encode(query.trim(), StandardCharsets.UTF_8)
        for (base in orderedPipedInstances()) {
            try {
                val req = Request.Builder()
                    .url("$base/search?q=$encoded&filter=music_songs")
                    .header("User-Agent", "AuraMusicDesktop/1.0")
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val body = resp.body?.string().orEmpty()
                        val items = JSONObject(body).optJSONArray("items") ?: JSONArray()
                        val results = parsePipedItems(items, limit)
                        if (results.isNotEmpty()) {
                            preferredPipedBase = base
                            searchCache[cacheKey] = CacheEntry(results, System.currentTimeMillis())
                            return@withContext results
                        }
                    }
                }
            } catch (_: Exception) {
                // Try next Piped instance
            }
        }

        for (base in invidiousInstances) {
            try {
                val req = Request.Builder()
                    .url("$base/api/v1/search?q=$encoded&type=video")
                    .header("User-Agent", "AuraMusicDesktop/1.0")
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val body = resp.body?.string().orEmpty()
                        val arr = JSONArray(body)
                        val results = parseInvidiousItems(arr, limit)
                        if (results.isNotEmpty()) {
                            searchCache[cacheKey] = CacheEntry(results, System.currentTimeMillis())
                            return@withContext results
                        }
                    }
                }
            } catch (_: Exception) {
                // Try next Invidious instance
            }
        }
        emptyList()
    }

    suspend fun resolveAudioStreamUrl(track: DesktopTrack): String? = withContext(Dispatchers.IO) {
        if (track.isLocal && track.streamUrl.isNotBlank()) return@withContext track.streamUrl
        if (track.streamUrl.startsWith("http")) return@withContext track.streamUrl

        val videoId = track.id.removePrefix("yt_").removePrefix("piped_")
        streamCache[videoId]?.takeIf { System.currentTimeMillis() - it.cachedAtMs < 15 * 60_000L }?.let {
            return@withContext it.value
        }

        for (base in orderedPipedInstances()) {
            try {
                val req = Request.Builder()
                    .url("$base/streams/$videoId")
                    .header("User-Agent", "AuraMusicDesktop/1.0")
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val json = JSONObject(resp.body?.string().orEmpty())
                        val audioStreams = json.optJSONArray("audioStreams") ?: JSONArray()
                        var bestM4aUrl: String? = null
                        var bestM4aBitrate = -1
                        for (i in 0 until audioStreams.length()) {
                            val item = audioStreams.optJSONObject(i) ?: continue
                            val url = item.optString("url")
                            if (url.isBlank()) continue
                            val mime = item.optString("mimeType").lowercase()
                            // JavaFX MediaPlayer does not support WebM/Opus on Windows; skip them explicitly
                            if (mime.contains("webm") || mime.contains("opus")) continue
                            val bitrate = item.optInt("bitrate", 0)
                            if ((mime.contains("mp4") || mime.contains("m4a") || mime.contains("mpeg") || mime.contains("aac")) && bitrate > bestM4aBitrate) {
                                bestM4aBitrate = bitrate
                                bestM4aUrl = url
                            }
                        }
                        if (!bestM4aUrl.isNullOrBlank()) {
                            preferredPipedBase = base
                            streamCache[videoId] = CacheEntry(bestM4aUrl, System.currentTimeMillis())
                            return@withContext bestM4aUrl
                        }
                    }
                }
            } catch (_: Exception) {
                // Next instance
            }
        }

        for (base in invidiousInstances) {
            try {
                val req = Request.Builder()
                    .url("$base/api/v1/videos/$videoId")
                    .header("User-Agent", "AuraMusicDesktop/1.0")
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val json = JSONObject(resp.body?.string().orEmpty())
                        val formats = json.optJSONArray("adaptiveFormats") ?: JSONArray()
                        var bestUrl: String? = null
                        var bestBitrate = -1
                        for (i in 0 until formats.length()) {
                            val item = formats.optJSONObject(i) ?: continue
                            val type = item.optString("type").lowercase()
                            val url = item.optString("url")
                            if (url.isBlank() || !type.startsWith("audio/")) continue
                            if (type.contains("webm") || type.contains("opus")) continue
                            val bitrate = item.optString("bitrate").toIntOrNull() ?: 0
                            if ((type.contains("mp4") || type.contains("mpeg") || type.contains("aac")) && bitrate > bestBitrate) {
                                bestBitrate = bitrate
                                bestUrl = url
                            }
                        }
                        if (!bestUrl.isNullOrBlank()) {
                            streamCache[videoId] = CacheEntry(bestUrl, System.currentTimeMillis())
                            return@withContext bestUrl
                        }
                    }
                }
            } catch (_: Exception) {
                // Next instance
            }
        }
        null
    }

    suspend fun fetchSyncedLyrics(track: DesktopTrack): List<DesktopLyricLine> = withContext(Dispatchers.IO) {
        lyricsCache[track.id]?.let { entry ->
            val ttl = if (entry.value.isEmpty()) 5 * 60_000L else 60 * 60_000L
            if (System.currentTimeMillis() - entry.cachedAtMs < ttl) return@withContext entry.value
        }
        val cleanTitle = track.title
            .replace(Regex("\\(.*?\\)|\\[.*?]"), "")
            .trim()

        // Fast path: exact LRCLIB /api/get lookup before broader /api/search
        if (cleanTitle.isNotBlank() && track.artist.isNotBlank()) {
            try {
                val encTitle = URLEncoder.encode(cleanTitle, StandardCharsets.UTF_8)
                val encArtist = URLEncoder.encode(track.artist.trim(), StandardCharsets.UTF_8)
                val durParam = if (track.durationMs > 0L) "&duration=${track.durationMs / 1000L}" else ""
                val req = Request.Builder()
                    .url("https://lrclib.net/api/get?artist_name=$encArtist&track_name=$encTitle$durParam")
                    .header("User-Agent", "AuraMusicDesktop/1.0")
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val obj = JSONObject(resp.body?.string().orEmpty())
                        val synced = obj.optString("syncedLyrics")
                        if (synced.isNotBlank()) {
                            val parsed = parseLrcWithProsodyWords(synced, track.durationMs)
                            if (parsed.isNotEmpty()) {
                                lyricsCache[track.id] = CacheEntry(parsed, System.currentTimeMillis())
                                return@withContext parsed
                            }
                        }
                    }
                }
            } catch (_: Exception) {
            }
        }

        val encodedQuery = URLEncoder.encode("$cleanTitle ${track.artist}".trim(), StandardCharsets.UTF_8)
        try {
            val req = Request.Builder()
                .url("https://lrclib.net/api/search?q=$encodedQuery")
                .header("User-Agent", "AuraMusicDesktop/1.0")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext emptyList()
                val arr = JSONArray(resp.body?.string().orEmpty())
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val synced = obj.optString("syncedLyrics")
                    if (synced.isNotBlank()) {
                        val parsed = parseLrcWithProsodyWords(synced, track.durationMs)
                        lyricsCache[track.id] = CacheEntry(parsed, System.currentTimeMillis())
                        return@withContext parsed
                    }
                }
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val plain = obj.optString("plainLyrics")
                    if (plain.isNotBlank()) {
                        val rawLines = plain.lines().map { it.trim() }.filter { it.isNotEmpty() }
                        val step = if (rawLines.isEmpty()) 4000L else max(2500L, (track.durationMs.takeIf { it > 0 } ?: 180_000L) / rawLines.size)
                        val parsed = rawLines.mapIndexed { idx, line ->
                            val start = idx * step
                            val end = start + step
                            DesktopLyricLine(
                                timeMs = start,
                                endMs = end,
                                text = line,
                                words = estimateWordTimings(line, start, end)
                            )
                        }
                        lyricsCache[track.id] = CacheEntry(parsed, System.currentTimeMillis())
                        return@withContext parsed
                    }
                }
            }
        } catch (_: Exception) {
            // Ignore lyrics network failures gracefully
        }
        lyricsCache[track.id] = CacheEntry(emptyList(), System.currentTimeMillis())
        emptyList()
    }

    suspend fun fetchImageBytes(url: String): ByteArray? = withContext(Dispatchers.IO) {
        if (!url.startsWith("http")) return@withContext null
        try {
            val req = Request.Builder().url(url).header("User-Agent", "AuraMusicDesktop/1.0").build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) resp.body?.bytes() else null
            }
        } catch (_: Exception) {
            null
        }
    }

    fun loadPersistedState(): DesktopPersistedState {
        return try {
            if (!stateFile.exists()) return DesktopPersistedState()
            val json = JSONObject(stateFile.readText(StandardCharsets.UTF_8))
            DesktopPersistedState(
                language = DesktopLanguage.fromCode(json.optString("language", "vi")),
                hasSelectedLanguage = json.optBoolean("hasSelectedLanguage", false),
                region = DesktopRegion.fromCode(json.optString("region", "VN")),
                likedTracks = jsonArrayToTracks(json.optJSONArray("likedTracks")),
                recentTracks = jsonArrayToTracks(json.optJSONArray("recentTracks")),
                localTracks = jsonArrayToTracks(json.optJSONArray("localTracks"))
            )
        } catch (_: Exception) {
            DesktopPersistedState()
        }
    }

    fun savePersistedState(state: DesktopPersistedState) {
        try {
            val json = JSONObject().apply {
                put("language", state.language.code)
                put("hasSelectedLanguage", state.hasSelectedLanguage)
                put("region", state.region.code)
                put("likedTracks", tracksToJsonArray(state.likedTracks))
                put("recentTracks", tracksToJsonArray(state.recentTracks))
                put("localTracks", tracksToJsonArray(state.localTracks))
            }
            val tmp = File(stateFile.parentFile, "${stateFile.name}.tmp")
            tmp.writeText(json.toString(2), StandardCharsets.UTF_8)
            if (!tmp.renameTo(stateFile)) {
                stateFile.writeText(json.toString(2), StandardCharsets.UTF_8)
                tmp.delete()
            }
        } catch (_: Exception) {
            // Ignore disk write failure
        }
    }

    /** Exports an Android-compatible AuraMusic JSON backup file. */
    fun exportAndroidCompatibleBackup(file: File, state: DesktopPersistedState) {
        val now = System.currentTimeMillis()
        val historyArr = JSONArray().apply {
            state.recentTracks.forEach { t ->
                put(
                    JSONObject().apply {
                        put(
                            "track",
                            JSONObject().apply {
                                put("id", t.id)
                                put("title", t.title)
                                put("artist", t.artist)
                                put("thumbnailUrl", t.thumbnailUrl)
                                put("durationSec", (t.durationMs / 1000L).coerceAtLeast(0L))
                                put("sourceType", if (t.isLocal) "LOCAL" else "PIPED")
                                put("streamUrl", t.streamUrl)
                            }
                        )
                        put("playCount", 1)
                        put("lastPlayedAtMs", now)
                    }
                )
            }
        }
        val likedArr = JSONArray().apply {
            state.likedTracks.forEach { t ->
                put(
                    JSONObject().apply {
                        put("id", t.id)
                        put("title", t.title)
                        put("artist", t.artist)
                        put("thumbnailUrl", t.thumbnailUrl)
                        put("durationSec", (t.durationMs / 1000L).coerceAtLeast(0L))
                        put("sourceType", if (t.isLocal) "LOCAL" else "PIPED")
                        put("streamUrl", t.streamUrl)
                    }
                )
            }
        }
        val root = JSONObject().apply {
            put("app", "AuraMusic")
            put("schemaVersion", 1)
            put("exportedAt", now)
            put("platform", "windows_desktop")
            put("preferences", JSONObject().apply {
                put("language", state.language.code)
                put("region", state.region.code)
            })
            put("likedSongs", likedArr)
            put("listeningHistory", historyArr)
            put("playlists", JSONArray())
        }
        file.writeText(root.toString(2), StandardCharsets.UTF_8)
    }

    /** Imports tracks from either an Android AuraMusic JSON backup or a legacy Desktop backup. */
    fun importAndroidCompatibleBackup(file: File, current: DesktopPersistedState): DesktopPersistedState {
        val json = JSONObject(file.readText(StandardCharsets.UTF_8))
        val importedLiked = jsonArrayToTracks(json.optJSONArray("likedSongs"))
            .ifEmpty { jsonArrayToTracks(json.optJSONArray("likedTracks")) }
        val importedHistory = json.optJSONArray("listeningHistory")?.let { arr ->
            val out = mutableListOf<DesktopTrack>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i)?.optJSONObject("track") ?: continue
                val id = obj.optString("id")
                if (id.isBlank()) continue
                val title = obj.optString("title")
                if (title.isBlank()) continue
                val durMs = if (obj.has("durationMs")) obj.optLong("durationMs", 0L)
                else obj.optLong("durationSec", 0L) * 1000L
                out.add(
                    DesktopTrack(
                        id = id,
                        title = title,
                        artist = obj.optString("artist", "Unknown"),
                        durationMs = durMs,
                        thumbnailUrl = obj.optString("thumbnailUrl", ""),
                        streamUrl = obj.optString("streamUrl", ""),
                        isLocal = obj.optString("sourceType") == "LOCAL"
                    )
                )
            }
            out
        }.orEmpty()
        val importedRecent = importedHistory.ifEmpty { jsonArrayToTracks(json.optJSONArray("recentTracks")) }
        val mergedLiked = (importedLiked + current.likedTracks).distinctBy { it.id }
        val mergedRecent = (importedRecent + current.recentTracks).distinctBy { it.id }.take(50)
        return current.copy(
            likedTracks = mergedLiked,
            recentTracks = mergedRecent
        )
    }

    private fun parsePipedItems(items: JSONArray, limit: Int): List<DesktopTrack> {
        val out = mutableListOf<DesktopTrack>()
        for (i in 0 until items.length()) {
            if (out.size >= limit) break
            val item = items.optJSONObject(i) ?: continue
            val url = item.optString("url")
            val videoId = url.substringAfter("v=", "").substringBefore("&")
            if (videoId.isBlank()) continue
            val title = item.optString("title")
            if (title.isBlank()) continue
            val artist = item.optString("uploaderName").ifBlank { "Unknown Artist" }
            val durationSec = item.optLong("duration", 0L)
            val thumb = item.optString("thumbnail")
            out.add(
                DesktopTrack(
                    id = "yt_$videoId",
                    title = title,
                    artist = artist,
                    durationMs = max(0L, durationSec * 1000L),
                    thumbnailUrl = thumb
                )
            )
        }
        return out
    }

    private fun parseInvidiousItems(items: JSONArray, limit: Int): List<DesktopTrack> {
        val out = mutableListOf<DesktopTrack>()
        for (i in 0 until items.length()) {
            if (out.size >= limit) break
            val item = items.optJSONObject(i) ?: continue
            val videoId = item.optString("videoId")
            if (videoId.isBlank()) continue
            val title = item.optString("title")
            if (title.isBlank()) continue
            val artist = item.optString("author").ifBlank { "Unknown Artist" }
            val durationSec = item.optLong("lengthSeconds", 0L)
            val thumbs = item.optJSONArray("videoThumbnails")
            val thumb = if (thumbs != null && thumbs.length() > 0) {
                thumbs.optJSONObject(0)?.optString("url").orEmpty()
            } else {
                "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
            }
            out.add(
                DesktopTrack(
                    id = "yt_$videoId",
                    title = title,
                    artist = artist,
                    durationMs = max(0L, durationSec * 1000L),
                    thumbnailUrl = thumb
                )
            )
        }
        return out
    }

    private fun parseLrcWithProsodyWords(lrc: String, trackDurationMs: Long): List<DesktopLyricLine> {
        val lineRegex = Regex("\\[(\\d{1,2}):(\\d{2})(?:\\.(\\d{1,3}))?](.*)")
        val raw = mutableListOf<Pair<Long, String>>()
        for (rawLine in lrc.lines()) {
            val match = lineRegex.find(rawLine.trim()) ?: continue
            val min = match.groupValues[1].toLongOrNull() ?: 0L
            val sec = match.groupValues[2].toLongOrNull() ?: 0L
            val fracStr = match.groupValues[3]
            val ms = when (fracStr.length) {
                1 -> (fracStr.toLongOrNull() ?: 0L) * 100L
                2 -> (fracStr.toLongOrNull() ?: 0L) * 10L
                3 -> fracStr.toLongOrNull() ?: 0L
                else -> 0L
            }
            val text = match.groupValues[4].trim()
            if (text.isNotEmpty()) {
                raw.add((min * 60_000L + sec * 1000L + ms) to text)
            }
        }
        raw.sortBy { it.first }
        return raw.mapIndexed { idx, (startMs, text) ->
            val nextStart = raw.getOrNull(idx + 1)?.first
                ?: max(startMs + 4200L, trackDurationMs)
            val endMs = min(nextStart, startMs + 8500L).coerceAtLeast(startMs + 900L)
            DesktopLyricLine(
                timeMs = startMs,
                endMs = endMs,
                text = text,
                words = estimateWordTimings(text, startMs, endMs)
            )
        }
    }

    private fun estimateWordTimings(text: String, startMs: Long, endMs: Long): List<DesktopLyricWord> {
        val tokens = tokenizeWords(text)
        if (tokens.isEmpty()) return emptyList()
        val totalSpan = (endMs - startMs).coerceAtLeast(400L)
        val activeSpan = (totalSpan * 0.90).toLong().coerceAtLeast(320L)
        val weights = tokens.map { (word, _) ->
            val base = word.length.coerceAtLeast(1).toDouble()
            val punctBonus = when (word.lastOrNull()) {
                ',', ';', ':' -> 1.4
                '.', '!', '?', '…' -> 2.1
                else -> 0.0
            }
            base + punctBonus
        }
        val totalWeight = weights.sum().coerceAtLeast(1.0)
        var cursor = startMs.toDouble()
        return tokens.mapIndexed { idx, (word, trailingSpace) ->
            val wSpan = (weights[idx] / totalWeight) * activeSpan
            val wStart = cursor.toLong()
            val wEnd = (cursor + wSpan).toLong().coerceAtLeast(wStart + 80L)
            cursor += wSpan
            DesktopLyricWord(
                text = word,
                startMs = wStart,
                endMs = wEnd,
                trailingSpace = trailingSpace
            )
        }
    }

    private fun tokenizeWords(line: String): List<Pair<String, Boolean>> {
        val hasSpaces = line.contains(' ')
        if (!hasSpaces && line.any { Character.UnicodeScript.of(it.code) in setOf(Character.UnicodeScript.HAN, Character.UnicodeScript.HIRAGANA, Character.UnicodeScript.KATAKANA) }) {
            return line.map { ch -> ch.toString() to false }
        }
        val parts = line.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        return parts.mapIndexed { i, w -> w to (i < parts.lastIndex) }
    }

    private fun tracksToJsonArray(tracks: List<DesktopTrack>): JSONArray {
        val arr = JSONArray()
        tracks.forEach { t ->
            arr.put(
                JSONObject().apply {
                    put("id", t.id)
                    put("title", t.title)
                    put("artist", t.artist)
                    put("album", t.album)
                    put("durationMs", t.durationMs)
                    put("thumbnailUrl", t.thumbnailUrl)
                    put("streamUrl", t.streamUrl)
                    put("isLocal", t.isLocal)
                }
            )
        }
        return arr
    }

    private fun jsonArrayToTracks(arr: JSONArray?): List<DesktopTrack> {
        if (arr == null) return emptyList()
        val out = mutableListOf<DesktopTrack>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val id = obj.optString("id")
            if (id.isBlank()) continue
            val title = obj.optString("title")
            if (title.isBlank()) continue
            val durMs = if (obj.has("durationMs")) {
                obj.optLong("durationMs", 0L)
            } else {
                obj.optLong("durationSec", 0L) * 1000L
            }
            out.add(
                DesktopTrack(
                    id = id,
                    title = title,
                    artist = obj.optString("artist", "Unknown"),
                    album = obj.optString("album", ""),
                    durationMs = durMs,
                    thumbnailUrl = obj.optString("thumbnailUrl", ""),
                    streamUrl = obj.optString("streamUrl", ""),
                    isLocal = obj.optBoolean("isLocal", obj.optString("sourceType") == "LOCAL")
                )
            )
        }
        return out
    }
}
