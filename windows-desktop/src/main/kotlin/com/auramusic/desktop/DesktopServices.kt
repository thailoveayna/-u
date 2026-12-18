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
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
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

    private val stateFile: File by lazy {
        val dir = File(System.getProperty("user.home"), ".auramusic")
        if (!dir.exists()) dir.mkdirs()
        File(dir, "desktop_state.json")
    }

    suspend fun searchTracks(query: String, limit: Int = 20): List<DesktopTrack> = withContext(Dispatchers.IO) {
        val encoded = URLEncoder.encode(query.trim(), StandardCharsets.UTF_8)
        for (base in pipedInstances) {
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
                        if (results.isNotEmpty()) return@withContext results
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
                        if (results.isNotEmpty()) return@withContext results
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
        for (base in pipedInstances) {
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
                        var fallbackUrl: String? = null
                        for (i in 0 until audioStreams.length()) {
                            val item = audioStreams.optJSONObject(i) ?: continue
                            val url = item.optString("url")
                            if (url.isBlank()) continue
                            val mime = item.optString("mimeType").lowercase()
                            val bitrate = item.optInt("bitrate", 0)
                            if (fallbackUrl == null) fallbackUrl = url
                            // JavaFX MediaPlayer natively supports MP4/M4A (AAC) and MP3 streams cleanly on Windows
                            if ((mime.contains("mp4") || mime.contains("m4a") || mime.contains("mpeg")) && bitrate > bestM4aBitrate) {
                                bestM4aBitrate = bitrate
                                bestM4aUrl = url
                            }
                        }
                        if (!bestM4aUrl.isNullOrBlank()) return@withContext bestM4aUrl
                        if (!fallbackUrl.isNullOrBlank()) return@withContext fallbackUrl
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
                            val bitrate = item.optString("bitrate").toIntOrNull() ?: 0
                            if (type.contains("mp4") && bitrate > bestBitrate) {
                                bestBitrate = bitrate
                                bestUrl = url
                            }
                        }
                        if (!bestUrl.isNullOrBlank()) return@withContext bestUrl
                    }
                }
            } catch (_: Exception) {
                // Next instance
            }
        }
        null
    }

    suspend fun fetchSyncedLyrics(track: DesktopTrack): List<DesktopLyricLine> = withContext(Dispatchers.IO) {
        val cleanTitle = track.title
            .replace(Regex("\\(.*?\\)|\\[.*?]"), "")
            .trim()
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
                        return@withContext parseLrcWithProsodyWords(synced, track.durationMs)
                    }
                }
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val plain = obj.optString("plainLyrics")
                    if (plain.isNotBlank()) {
                        val rawLines = plain.lines().map { it.trim() }.filter { it.isNotEmpty() }
                        val step = if (rawLines.isEmpty()) 4000L else max(2500L, (track.durationMs.takeIf { it > 0 } ?: 180_000L) / rawLines.size)
                        return@withContext rawLines.mapIndexed { idx, line ->
                            val start = idx * step
                            val end = start + step
                            DesktopLyricLine(
                                timeMs = start,
                                endMs = end,
                                text = line,
                                words = estimateWordTimings(line, start, end)
                            )
                        }
                    }
                }
            }
        } catch (_: Exception) {
            // Ignore lyrics network failures gracefully
        }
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
            stateFile.writeText(json.toString(2), StandardCharsets.UTF_8)
        } catch (_: Exception) {
            // Ignore disk write failure
        }
    }

    /** Exports an Android-compatible AuraMusic JSON backup file. */
    fun exportAndroidCompatibleBackup(file: File, state: DesktopPersistedState) {
        val root = JSONObject().apply {
            put("format", "auramusic_backup_v1")
            put("exportedAt", System.currentTimeMillis())
            put("platform", "windows_desktop")
            put("language", state.language.code)
            put("region", state.region.code)
            put("likedTracks", tracksToJsonArray(state.likedTracks))
            put("recentTracks", tracksToJsonArray(state.recentTracks))
            put("playlists", JSONArray())
        }
        file.writeText(root.toString(2), StandardCharsets.UTF_8)
    }

    /** Imports tracks from either an Android AuraMusic JSON backup or a Desktop backup. */
    fun importAndroidCompatibleBackup(file: File, current: DesktopPersistedState): DesktopPersistedState {
        val json = JSONObject(file.readText(StandardCharsets.UTF_8))
        val importedLiked = jsonArrayToTracks(json.optJSONArray("likedTracks"))
        val importedRecent = jsonArrayToTracks(json.optJSONArray("recentTracks"))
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
            val videoId = url.substringAfter("v=", "").substringBefore("&").ifBlank { continue }
            val title = item.optString("title").ifBlank { continue }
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
            val videoId = item.optString("videoId").ifBlank { continue }
            val title = item.optString("title").ifBlank { continue }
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
            val id = obj.optString("id").ifBlank { continue }
            val title = obj.optString("title").ifBlank { continue }
            out.add(
                DesktopTrack(
                    id = id,
                    title = title,
                    artist = obj.optString("artist", "Unknown"),
                    album = obj.optString("album", ""),
                    durationMs = obj.optLong("durationMs", 0L),
                    thumbnailUrl = obj.optString("thumbnailUrl", ""),
                    streamUrl = obj.optString("streamUrl", ""),
                    isLocal = obj.optBoolean("isLocal", false)
                )
            )
        }
        return out
    }
}
