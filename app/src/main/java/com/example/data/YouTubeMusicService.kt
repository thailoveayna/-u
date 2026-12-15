package com.example.data

import android.net.Uri
import android.util.Log
import com.example.model.AudioQuality
import com.example.model.MoodCategory
import com.example.model.Track
import com.example.model.TrackSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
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
    val errorMessage: String? = null
)

class YouTubeMusicService(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .callTimeout(10, TimeUnit.SECONDS)
        .build()
) {
    companion object {
        private const val TAG = "YouTubeMusicService"
        private const val USER_AGENT = "AuraMusic/1.0 (Android; Ad-Free Client)"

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

    @Volatile
    var customInstanceUrl: String = ""

    @Volatile
    var lastHealthyInstance: String? = null

    private fun buildInstanceChain(): List<String> {
        val list = mutableListOf<String>()
        val custom = customInstanceUrl.trim().trimEnd('/')
        if (custom.startsWith("http://") || custom.startsWith("https://")) {
            list.add(custom)
        }
        lastHealthyInstance?.let { healthy ->
            if (healthy.isNotBlank() && healthy !in list) list.add(healthy)
        }
        DEFAULT_PIPED_INSTANCES.forEach { if (it !in list) list.add(it) }
        FALLBACK_INVIDIOUS_INSTANCES.forEach { if (it !in list) list.add(it) }
        return list
    }

    private fun isLikelyInvidious(baseUrl: String): Boolean {
        val lower = baseUrl.lowercase()
        return lower.contains("invidious") || lower.contains("yewtu.be") || lower.contains("nadeko.net")
    }

    suspend fun fetchHomeFeed(mood: MoodCategory): DiscoveryResult = withContext(Dispatchers.IO) {
        val instances = buildInstanceChain()
        for (base in instances) {
            try {
                val tracks = if (mood == MoodCategory.ALL) {
                    if (isLikelyInvidious(base)) {
                        fetchInvidiousTrending(base)
                    } else {
                        fetchPipedTrending(base).ifEmpty {
                            fetchPipedSearch(base, mood.searchQuery)
                        }
                    }
                } else {
                    if (isLikelyInvidious(base)) {
                        fetchInvidiousSearch(base, mood.searchQuery)
                    } else {
                        fetchPipedSearch(base, mood.searchQuery)
                    }
                }

                if (tracks.isNotEmpty()) {
                    lastHealthyInstance = base
                    return@withContext DiscoveryResult(
                        tracks = tracks.map { it.copy(moodTag = mood) },
                        activeInstance = base,
                        usedFallback = false
                    )
                }
            } catch (e: Exception) {
                Log.w(TAG, "Instance $base failed for home feed (${mood.label}): ${e.message}")
            }
        }

        // Graceful fallback to curated 8 demo tracks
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
            notice = "Public YouTube instances unavailable — playing built-in AuraMusic catalog"
        )
    }

    suspend fun searchMusic(query: String): DiscoveryResult = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            return@withContext DiscoveryResult(emptyList(), lastHealthyInstance, false)
        }

        val instances = buildInstanceChain()
        for (base in instances) {
            try {
                val tracks = if (isLikelyInvidious(base)) {
                    fetchInvidiousSearch(base, trimmed)
                } else {
                    fetchPipedSearch(base, trimmed)
                }
                if (tracks.isNotEmpty()) {
                    lastHealthyInstance = base
                    return@withContext DiscoveryResult(
                        tracks = tracks,
                        activeInstance = base,
                        usedFallback = false
                    )
                }
            } catch (e: Exception) {
                Log.w(TAG, "Instance $base failed for search '$trimmed': ${e.message}")
            }
        }

        // Filter demo catalog gracefully if remote APIs fail
        val localMatches = DemoCatalog.tracks.filter {
            it.title.contains(trimmed, ignoreCase = true) ||
                it.artist.contains(trimmed, ignoreCase = true) ||
                it.moodTag.label.contains(trimmed, ignoreCase = true)
        }.ifEmpty { DemoCatalog.tracks }

        DiscoveryResult(
            tracks = localMatches,
            activeInstance = null,
            usedFallback = true,
            notice = "Public Piped/Invidious instances unreachable — showing built-in demo tracks"
        )
    }

    suspend fun extractAudioStream(
        videoId: String,
        quality: AudioQuality = AudioQuality.HIGH
    ): StreamExtractionResult = withContext(Dispatchers.IO) {
        val instances = buildInstanceChain()
        var lastError: String? = null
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
                Log.w(TAG, "Stream extraction failed on $base for $videoId: ${e.message}")
            }
        }
        StreamExtractionResult(
            streamUrl = null,
            instanceUsed = null,
            errorMessage = lastError ?: "Could not extract audio stream from configured instances"
        )
    }

    private fun fetchPipedSearch(baseUrl: String, query: String): List<Track> {
        val encoded = Uri.encode(query)
        val body = executeGet("$baseUrl/search?q=$encoded&filter=music_songs")
        val json = JSONObject(body)
        val items = json.optJSONArray("items") ?: JSONArray()
        return parsePipedItems(items)
    }

    private fun fetchPipedTrending(baseUrl: String): List<Track> {
        val body = executeGet("$baseUrl/trending?region=US")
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

    private fun fetchInvidiousTrending(baseUrl: String): List<Track> {
        val body = executeGet("$baseUrl/api/v1/trending?type=Music&region=US")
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
            // Strictly exclude video-only adaptive streams (which carry no audio track)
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
