package com.example.data

import android.content.Context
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
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.abs

class LyricsService(
    private val appContext: Context? = null,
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
        private val PAREN_NOISE_REGEX = Regex(
            """[\(\[\{][^)\]}]*(?:official|video|mv|m/v|audio|lyric|vietsub|karaoke|visualizer|hd|4k|live|prod\.|feat\.|ft\.|remix|speed up|slowed|reverb)[^)\]}]*[\)\]\}]""",
            RegexOption.IGNORE_CASE
        )
        private val TRAILING_PIPE_REGEX = Regex("""\s*[\|•]\s*.*$""")
        private val FEAT_TAIL_REGEX = Regex("""\s+(?:feat\.?|ft\.?|x)\s+.*$""", RegexOption.IGNORE_CASE)
    }

    private val lyricsCache = ConcurrentHashMap<String, LyricsState>()

    suspend fun fetchLyrics(track: Track, forceRefresh: Boolean = false): LyricsState = withContext(Dispatchers.IO) {
        if (!forceRefresh) {
            lyricsCache[track.id]?.let { cached ->
                if (cached !is LyricsState.Unavailable) return@withContext cached
            }
            // Instant 0ms offline lyrics hit for downloaded tracks (works with zero internet!)
            appContext?.let { ctx ->
                OfflineDownloadManager.getOfflineLyricsState(ctx, track.id)?.let { offlineLyrics ->
                    lyricsCache[track.id] = offlineLyrics
                    return@withContext offlineLyrics
                }
            }
        }

        if (track.sourceType == TrackSource.DEMO) {
            val parsed = parseLrc(DemoCatalog.lyricsForDemo(track.id))
            val result = if (parsed.isNotEmpty()) {
                LyricsState.Synced(parsed, "AuraMusic Synced LRC")
            } else {
                LyricsState.Unavailable
            }
            lyricsCache[track.id] = result
            return@withContext result
        }

        val cleanTitle = cleanQueryText(track.title)
        val cleanArtist = cleanArtistText(track.artist)

        // Detect YouTube "Artist - Song Title" format when uploader is a label/channel
        val dashSplit = splitArtistAndSong(cleanTitle)
        val candidatePairs = buildList {
            if (cleanTitle.isNotBlank()) add(cleanArtist to cleanTitle)
            if (dashSplit != null) {
                add(dashSplit.first to dashSplit.second)
                add(cleanArtist to dashSplit.second)
            }
        }.distinct()

        // 1. Try exact LRCLIB /api/get for top candidate pairs
        for ((artistCandidate, titleCandidate) in candidatePairs) {
            if (titleCandidate.isBlank() || artistCandidate.isBlank()) continue
            try {
                val encodedTitle = Uri.encode(titleCandidate)
                val encodedArtist = Uri.encode(artistCandidate)
                val durationParam = if (track.durationSec > 0) "&duration=${track.durationSec}" else ""
                val url = "https://lrclib.net/api/get?artist_name=$encodedArtist&track_name=$encodedTitle$durationParam"
                val body = executeGet(url)
                if (body != null) {
                    val state = parseLrclibObject(JSONObject(body))
                    if (state != null) {
                        lyricsCache[track.id] = state
                        return@withContext state
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "LRCLIB /api/get failed: ${e.message}")
            }
        }

        // 2. Fallback to LRCLIB /api/search with smart duration ranking (synced preferred)
        val searchQueries = buildList {
            val primarySong = dashSplit?.second ?: cleanTitle
            val primaryArtist = dashSplit?.first ?: cleanArtist
            val combined = "$primarySong $primaryArtist".trim()
            if (combined.isNotBlank()) add(combined)
            val bareSong = FEAT_TAIL_REGEX.replace(primarySong, "").trim()
            if (bareSong.isNotBlank() && bareSong != combined) add(bareSong)
        }.distinct()

        var bestPlainFallback: LyricsState.Plain? = null

        for (q in searchQueries) {
            try {
                val url = "https://lrclib.net/api/search?q=${Uri.encode(q)}"
                val body = executeGet(url) ?: continue
                val arr = JSONArray(body)
                if (arr.length() == 0) continue

                val bestSynced = pickBestSyncedMatch(arr, track.durationSec)
                if (bestSynced != null) {
                    lyricsCache[track.id] = bestSynced
                    return@withContext bestSynced
                }

                if (bestPlainFallback == null) {
                    bestPlainFallback = pickBestPlainMatch(arr, track.durationSec)
                }
            } catch (e: Exception) {
                Log.w(TAG, "LRCLIB /api/search failed for '$q': ${e.message}")
            }
        }

        val finalState = bestPlainFallback ?: LyricsState.Unavailable
        lyricsCache[track.id] = finalState
        finalState
    }

    private fun pickBestSyncedMatch(arr: JSONArray, targetDurationSec: Int): LyricsState.Synced? {
        var bestLines: List<LyricsLine>? = null
        var bestScore = Int.MAX_VALUE

        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val synced = obj.optString("syncedLyrics", "").trim()
            if (synced.isEmpty() || synced == "null") continue
            val lines = parseLrc(synced)
            if (lines.isEmpty()) continue
            val itemDur = obj.optDouble("duration", 0.0).toInt()
            val diff = if (targetDurationSec > 0 && itemDur > 0) abs(itemDur - targetDurationSec) else i * 10
            if (diff < bestScore) {
                bestScore = diff
                bestLines = lines
            }
        }
        return bestLines?.let { LyricsState.Synced(it, "LRCLIB") }
    }

    private fun pickBestPlainMatch(arr: JSONArray, targetDurationSec: Int): LyricsState.Plain? {
        var bestText: String? = null
        var bestScore = Int.MAX_VALUE

        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val plain = obj.optString("plainLyrics", "").trim()
            if (plain.isEmpty() || plain == "null") continue
            val itemDur = obj.optDouble("duration", 0.0).toInt()
            val diff = if (targetDurationSec > 0 && itemDur > 0) abs(itemDur - targetDurationSec) else i * 10
            if (diff < bestScore) {
                bestScore = diff
                bestText = plain
            }
        }
        return bestText?.let { LyricsState.Plain(it, "LRCLIB") }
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

    private fun splitArtistAndSong(title: String): Pair<String, String>? {
        val parts = title.split(" - ", " – ", " — ")
        if (parts.size < 2) return null
        val left = parts[0].trim()
        val right = parts.drop(1).joinToString(" - ").trim()
        if (left.length !in 2..50 || right.length !in 2..80) return null
        return left to right
    }

    private fun cleanQueryText(input: String): String {
        return input
            .let { TRAILING_PIPE_REGEX.replace(it, "") }
            .let { PAREN_NOISE_REGEX.replace(it, "") }
            .replace(Regex("""\b(?:Official\s+MV|Official\s+Music\s+Video|M/V|MV)\b""", RegexOption.IGNORE_CASE), "")
            .replace(" - Topic", "", ignoreCase = true)
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    private fun cleanArtistText(input: String): String {
        return input
            .replace(" - Topic", "", ignoreCase = true)
            .replace(Regex("""\b(?:Official|VEVO|Music|Channel|Records|Entertainment)\b""", RegexOption.IGNORE_CASE), "")
            .let { FEAT_TAIL_REGEX.replace(it, "") }
            .replace(Regex("""\s+"""), " ")
            .trim()
            .ifBlank { input.trim() }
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
