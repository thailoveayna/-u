package com.example.data

import android.net.Uri
import android.util.Log
import com.example.model.LyricsLine
import com.example.model.LyricsState
import com.example.model.Track
import com.example.model.TrackSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class LyricsService(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .callTimeout(10, TimeUnit.SECONDS)
        .build()
) {
    companion object {
        private const val TAG = "LyricsService"
        private const val LRCLIB_USER_AGENT = "AuraMusic/1.0 (https://auramusic.app; Android)"
        private val LRC_LINE_REGEX = Regex("""\[(\d{1,2}):(\d{2})(?:\.(\d{1,3}))?](.*)""")
    }

    suspend fun fetchLyrics(track: Track): LyricsState = withContext(Dispatchers.IO) {
        if (track.sourceType == TrackSource.DEMO) {
            val parsed = parseLrc(DemoCatalog.lyricsForDemo(track.id))
            return@withContext if (parsed.isNotEmpty()) {
                LyricsState.Synced(parsed, "AuraMusic Synced LRC")
            } else {
                LyricsState.Unavailable
            }
        }

        val cleanTitle = cleanQueryText(track.title)
        val cleanArtist = cleanQueryText(track.artist)

        // 1. Try exact LRCLIB /api/get
        try {
            val encodedTitle = Uri.encode(cleanTitle)
            val encodedArtist = Uri.encode(cleanArtist)
            val durationParam = if (track.durationSec > 0) "&duration=${track.durationSec}" else ""
            val url = "https://lrclib.net/api/get?artist_name=$encodedArtist&track_name=$encodedTitle$durationParam"
            val body = executeGet(url)
            if (body != null) {
                val state = parseLrclibObject(JSONObject(body))
                if (state != null) return@withContext state
            }
        } catch (e: Exception) {
            Log.w(TAG, "LRCLIB /api/get failed: ${e.message}")
        }

        // 2. Fallback to LRCLIB /api/search
        try {
            val query = Uri.encode("$cleanTitle $cleanArtist".trim())
            val url = "https://lrclib.net/api/search?q=$query"
            val body = executeGet(url)
            if (body != null) {
                val arr = JSONArray(body)
                // Prefer synced lyrics match first
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val synced = obj.optString("syncedLyrics", "").trim()
                    if (synced.isNotEmpty() && synced != "null") {
                        val lines = parseLrc(synced)
                        if (lines.isNotEmpty()) {
                            return@withContext LyricsState.Synced(lines, "LRCLIB")
                        }
                    }
                }
                // Otherwise return first plain lyrics match
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val plain = obj.optString("plainLyrics", "").trim()
                    if (plain.isNotEmpty() && plain != "null") {
                        return@withContext LyricsState.Plain(plain, "LRCLIB")
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "LRCLIB /api/search failed: ${e.message}")
        }

        LyricsState.Unavailable
    }

    private fun parseLrclibObject(obj: JSONObject): LyricsState? {
        val synced = obj.optString("syncedLyrics", "").trim()
        if (synced.isNotEmpty() && synced != "null") {
            val lines = parseLrc(synced)
            if (lines.isNotEmpty()) {
                return LyricsState.Synced(lines, "LRCLIB")
            }
        }
        val plain = obj.optString("plainLyrics", "").trim()
        if (plain.isNotEmpty() && plain != "null") {
            return LyricsState.Plain(plain, "LRCLIB")
        }
        return null
    }

    fun parseLrc(raw: String): List<LyricsLine> {
        val lines = mutableListOf<LyricsLine>()
        raw.lineSequence().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty()) return@forEach
            val match = LRC_LINE_REGEX.matchEntire(trimmed) ?: return@forEach
            val mins = match.groupValues[1].toLongOrNull() ?: return@forEach
            val secs = match.groupValues[2].toLongOrNull() ?: return@forEach
            val fracStr = match.groupValues[3]
            val millis = when (fracStr.length) {
                0 -> 0L
                1 -> (fracStr.toLongOrNull() ?: 0L) * 100L
                2 -> (fracStr.toLongOrNull() ?: 0L) * 10L
                else -> (fracStr.take(3).toLongOrNull() ?: 0L)
            }
            val text = match.groupValues[4].trim()
            if (text.isNotEmpty()) {
                val timeMs = (mins * 60_000L) + (secs * 1_000L) + millis
                lines.add(LyricsLine(timeMs = timeMs, text = text))
            }
        }
        return lines.sortedBy { it.timeMs }
    }

    private fun cleanQueryText(input: String): String {
        return input
            .replace(Regex("""\(Official.*?\)""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\[Official.*?]""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\(Lyrics?\)""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\(Audio\)""", RegexOption.IGNORE_CASE), "")
            .replace(" - Topic", "", ignoreCase = true)
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    private fun executeGet(url: String): String? {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", LRCLIB_USER_AGENT)
            .header("Accept", "application/json")
            .get()
            .build()
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            return response.body?.string()
        }
    }
}
