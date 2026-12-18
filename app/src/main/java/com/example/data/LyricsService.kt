package com.example.data

import android.content.Context
import android.net.Uri
import android.util.Log
import com.example.model.LyricWord
import com.example.model.LyricsLine
import com.example.model.LyricsState
import com.example.model.Track
import com.example.model.TrackSource
import com.example.model.isKaraokeBeat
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
        private val LEADING_LRC_TAG_REGEX = Regex("""^\[(\d{1,2}):(\d{2})(?:\.(\d{1,3}))?]""")
        private val INLINE_WORD_TAG_REGEX = Regex("""[<\[]((\d{1,2}):(\d{2})(?:\.(\d{1,3}))?)[>\]]""")
        private val WHITESPACE_SPLIT_REGEX = Regex("""\s+""")
        private val PAREN_NOISE_REGEX = Regex(
            """[\(\[\{][^)\]}]*(?:official|video|mv|m/v|audio|lyric|vietsub|karaoke|beat|instrumental|off\s*vocal|tone|tông|nhạc\s*sống|nhac\s*song|ktv|visualizer|hd|4k|live|prod\.|feat\.|ft\.|remix|speed up|slowed|reverb|伴奏|カラオケ)[^)\]}]*[\)\]\}]""",
            RegexOption.IGNORE_CASE
        )
        private val TRAILING_PIPE_REGEX = Regex("""\s*[\|•]\s*.*$""")
        private val FEAT_TAIL_REGEX = Regex("""\s+(?:feat\.?|ft\.?|x)\s+.*$""", RegexOption.IGNORE_CASE)
        private const val VOWEL_CHARS = "aeiouyAEIOUYàáảãạăằắẳẵặâầấẩẫậèéẻẽẹêềếểễệìíỉĩịòóỏõọôồốổỗộơờớởỡợùúủũụưừứửữựỳýỷỹỵ"

        /**
         * Enriches synced lyrics lines with word-level timing spans.
         * - Lines with native Enhanced LRC word timestamps retain their exact timings (clamped cleanly).
         * - Standard line-synced lines receive smart prosody-weighted word intervals factoring
         *   syllable/character length, vowel richness, punctuation breath pauses, final-word sustain,
         *   and smart instrumental gap clamping.
         */
        fun enrichWordTimings(rawLines: List<LyricsLine>): List<LyricsLine> {
            if (rawLines.isEmpty()) return emptyList()
            val sorted = rawLines.sortedBy { it.timeMs }
            return sorted.mapIndexed { index, line ->
                val lineStart = line.timeMs.coerceAtLeast(0L)
                val nextLineStart = sorted.getOrNull(index + 1)?.timeMs?.takeIf { it > lineStart }

                if (line.hasNativeWordSync && line.words.isNotEmpty()) {
                    val fixedWords = line.words.mapIndexed { wIdx, word ->
                        val wStart = word.startMs.coerceAtLeast(lineStart)
                        val fallbackEnd = line.words.getOrNull(wIdx + 1)?.startMs
                            ?: nextLineStart
                            ?: (wStart + estimateSingleWordDurationMs(word.text))
                        val wEnd = when {
                            word.endMs > wStart -> word.endMs
                            fallbackEnd > wStart -> fallbackEnd
                            else -> wStart + estimateSingleWordDurationMs(word.text)
                        }
                        word.copy(startMs = wStart, endMs = wEnd)
                    }
                    val resolvedEnd = maxOf(
                        line.endTimeMs,
                        fixedWords.last().endMs
                    ).let { end ->
                        if (nextLineStart != null) end.coerceAtMost(nextLineStart) else end
                    }.coerceAtLeast(lineStart + 250L)

                    line.copy(
                        endTimeMs = resolvedEnd,
                        words = fixedWords,
                        hasNativeWordSync = true
                    )
                } else {
                    val tokens = line.text.trim()
                        .split(WHITESPACE_SPLIT_REGEX)
                        .filter { it.isNotEmpty() }
                    if (tokens.isEmpty()) {
                        val fallbackEnd = nextLineStart ?: (lineStart + 2400L)
                        line.copy(endTimeMs = fallbackEnd, words = emptyList(), hasNativeWordSync = false)
                    } else {
                        val weights = tokens.mapIndexed { wIdx, token ->
                            computeProsodyWeight(token = token, isLastWord = wIdx == tokens.lastIndex)
                        }
                        val totalWeight = weights.sum().coerceAtLeast(1f)
                        val naturalVocalMs = (totalWeight * 295f).toLong().coerceIn(950L, 7800L)

                        val effectiveVocalDurMs = if (nextLineStart != null) {
                            val gapMs = nextLineStart - lineStart
                            val leadBufferMs = (gapMs * 0.055f).toLong().coerceIn(70L, 240L)
                            val maxVocalWindowMs = (naturalVocalMs * 1.48f).toLong().coerceAtLeast(2100L)
                            val availableMs = (gapMs - leadBufferMs).coerceAtLeast(280L)
                            availableMs.coerceAtMost(maxVocalWindowMs)
                        } else {
                            naturalVocalMs.coerceIn(1800L, 5600L)
                        }

                        var cursorWeight = 0f
                        val computedWords = tokens.mapIndexed { wIdx, token ->
                            val wWeight = weights[wIdx]
                            val startOffset = ((cursorWeight / totalWeight) * effectiveVocalDurMs).toLong()
                            cursorWeight += wWeight
                            val rawEndOffset = if (wIdx == tokens.lastIndex) {
                                effectiveVocalDurMs
                            } else {
                                ((cursorWeight / totalWeight) * effectiveVocalDurMs).toLong()
                            }
                            val startMs = lineStart + startOffset
                            val endMs = (lineStart + rawEndOffset).coerceAtLeast(startMs + 75L)
                            LyricWord(
                                text = token,
                                startMs = startMs,
                                endMs = endMs
                            )
                        }

                        val finalEndMs = maxOf(
                            lineStart + effectiveVocalDurMs,
                            computedWords.last().endMs
                        )
                        line.copy(
                            endTimeMs = finalEndMs,
                            words = computedWords,
                            hasNativeWordSync = false
                        )
                    }
                }
            }
        }

        private fun computeProsodyWeight(token: String, isLastWord: Boolean): Float {
            val core = token.filter { it.isLetterOrDigit() }
            val len = core.length
            val baseWeight = when {
                len == 0 -> 0.55f
                len <= 2 -> 0.78f + (len * 0.16f)
                else -> 0.68f + (len.coerceAtMost(12) * 0.23f)
            }
            // Subtle bonus for open vowels / multi-vowel syllables (Vietnamese & English singing sustain)
            var vowelGroups = 0
            var prevVowel = false
            for (ch in core) {
                val isVowel = VOWEL_CHARS.indexOf(ch) >= 0
                if (isVowel && !prevVowel) vowelGroups++
                prevVowel = isVowel
            }
            val vowelBonus = ((vowelGroups - 1).coerceAtLeast(0)) * 0.14f

            // Realistic vocal breath/pause weight on trailing punctuation
            val lastChar = token.lastOrNull()
            val punctuationPause = when (lastChar) {
                ',', '、' -> 0.52f
                ';', ':', '–', '—' -> 0.72f
                '.', '?', '!', '…' -> 0.88f
                else -> 0f
            }

            val combined = baseWeight + vowelBonus + punctuationPause
            return if (isLastWord) combined * 1.18f else combined
        }

        private fun estimateSingleWordDurationMs(token: String): Long {
            val weight = computeProsodyWeight(token, isLastWord = false)
            return (weight * 290f).toLong().coerceIn(220L, 1400L)
        }

        private fun parseTimestampToMs(minsStr: String, secsStr: String, fracStr: String): Long? {
            val mins = minsStr.toLongOrNull() ?: return null
            val secs = secsStr.toLongOrNull() ?: return null
            val millis = when (fracStr.length) {
                0 -> 0L
                1 -> (fracStr.toLongOrNull() ?: 0L) * 100L
                2 -> (fracStr.toLongOrNull() ?: 0L) * 10L
                else -> (fracStr.take(3).toLongOrNull() ?: 0L)
            }
            return (mins * 60_000L) + (secs * 1_000L) + millis
        }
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

        val isBeatTrack = track.isKaraokeBeat
        val expectedTitle = (dashSplit?.second ?: cleanTitle).lowercase()

        // 1. Try exact LRCLIB /api/get for top candidate pairs
        // Skip strict &duration= on YouTube Karaoke Beat videos because channel intros/outros alter total length
        for ((artistCandidate, titleCandidate) in candidatePairs) {
            if (titleCandidate.isBlank() || artistCandidate.isBlank()) continue
            try {
                val encodedTitle = Uri.encode(titleCandidate)
                val encodedArtist = Uri.encode(artistCandidate)
                val durationParam = if (!isBeatTrack && track.durationSec > 0) "&duration=${track.durationSec}" else ""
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

        // 2. Fallback to LRCLIB /api/search with title-similarity + smart duration ranking (synced preferred)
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

                val bestSynced = pickBestSyncedMatch(arr, track.durationSec, expectedTitle, isBeatTrack)
                if (bestSynced != null) {
                    lyricsCache[track.id] = bestSynced
                    return@withContext bestSynced
                }

                if (bestPlainFallback == null) {
                    bestPlainFallback = pickBestPlainMatch(arr, track.durationSec, expectedTitle, isBeatTrack)
                }
            } catch (e: Exception) {
                Log.w(TAG, "LRCLIB /api/search failed for '$q': ${e.message}")
            }
        }

        val finalState = bestPlainFallback ?: LyricsState.Unavailable
        lyricsCache[track.id] = finalState
        finalState
    }

    private fun computeCandidatePenalty(
        obj: JSONObject,
        index: Int,
        targetDurationSec: Int,
        expectedTitle: String,
        isBeatTrack: Boolean
    ): Int {
        val candidateName = obj.optString("trackName", "").lowercase().trim()
        val expectedTokens = expectedTitle.split(WHITESPACE_SPLIT_REGEX).filter { it.length >= 2 }.toSet()
        val candidateTokens = candidateName.split(WHITESPACE_SPLIT_REGEX).filter { it.length >= 2 }.toSet()
        val titlePenalty = if (expectedTokens.isNotEmpty() && candidateTokens.isNotEmpty()) {
            val overlap = expectedTokens.count { it in candidateTokens }
            val ratio = overlap.toFloat() / expectedTokens.size.toFloat()
            ((1f - ratio) * 140f).toInt()
        } else {
            25
        }
        val itemDur = obj.optDouble("duration", 0.0).toInt()
        val durationPenalty = if (targetDurationSec > 0 && itemDur > 0) {
            val diff = abs(itemDur - targetDurationSec)
            if (isBeatTrack) (diff / 3).coerceAtMost(45) else diff.coerceAtMost(90)
        } else {
            index * 8
        }
        return titlePenalty + durationPenalty + (index * 2)
    }

    private fun pickBestSyncedMatch(
        arr: JSONArray,
        targetDurationSec: Int,
        expectedTitle: String,
        isBeatTrack: Boolean
    ): LyricsState.Synced? {
        var bestLines: List<LyricsLine>? = null
        var bestScore = Int.MAX_VALUE

        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val synced = obj.optString("syncedLyrics", "").trim()
            if (synced.isEmpty() || synced == "null") continue
            val lines = parseLrc(synced)
            if (lines.isEmpty()) continue
            val penalty = computeCandidatePenalty(obj, i, targetDurationSec, expectedTitle, isBeatTrack)
            if (penalty < bestScore) {
                bestScore = penalty
                bestLines = lines
            }
        }
        return bestLines?.let { LyricsState.Synced(it, "LRCLIB") }
    }

    private fun pickBestPlainMatch(
        arr: JSONArray,
        targetDurationSec: Int,
        expectedTitle: String,
        isBeatTrack: Boolean
    ): LyricsState.Plain? {
        var bestText: String? = null
        var bestScore = Int.MAX_VALUE

        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val plain = obj.optString("plainLyrics", "").trim()
            if (plain.isEmpty() || plain == "null") continue
            val penalty = computeCandidatePenalty(obj, i, targetDurationSec, expectedTitle, isBeatTrack)
            if (penalty < bestScore) {
                bestScore = penalty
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
        val rawLines = mutableListOf<LyricsLine>()
        raw.lineSequence().forEach { line ->
            var remaining = line.trim()
            if (remaining.isEmpty()) return@forEach

            // Support multi-timestamp chorus lines like [00:12.30][01:18.40]Chorus text
            val lineTimestamps = mutableListOf<Long>()
            while (true) {
                val leadMatch = LEADING_LRC_TAG_REGEX.find(remaining) ?: break
                val timeMs = parseTimestampToMs(
                    leadMatch.groupValues[1],
                    leadMatch.groupValues[2],
                    leadMatch.groupValues[3]
                ) ?: break
                lineTimestamps.add(timeMs)
                remaining = remaining.substring(leadMatch.range.last + 1)
            }

            if (lineTimestamps.isEmpty()) return@forEach
            val body = remaining.trim()
            if (body.isEmpty()) return@forEach

            // Check for Enhanced LRC inline word timestamps (<mm:ss.xx> or inline [mm:ss.xx])
            val inlineMatches = INLINE_WORD_TAG_REGEX.findAll(body).toList()
            if (inlineMatches.isNotEmpty() && lineTimestamps.size == 1) {
                val baseTimeMs = lineTimestamps.first()
                val parsedWords = mutableListOf<LyricWord>()
                var cursor = 0

                // Any leading text before the first inline tag starts at baseTimeMs
                val prefixText = body.substring(0, inlineMatches.first().range.first).trim()
                val firstTagMs = parseTimestampToMs(
                    inlineMatches.first().groupValues[2],
                    inlineMatches.first().groupValues[3],
                    inlineMatches.first().groupValues[4]
                ) ?: baseTimeMs

                if (prefixText.isNotEmpty()) {
                    val prefixTokens = prefixText.split(WHITESPACE_SPLIT_REGEX).filter { it.isNotEmpty() }
                    val spanMs = (firstTagMs - baseTimeMs).coerceAtLeast(180L)
                    prefixTokens.forEachIndexed { pIdx, tok ->
                        val s = baseTimeMs + (spanMs * pIdx) / prefixTokens.size
                        val e = baseTimeMs + (spanMs * (pIdx + 1)) / prefixTokens.size
                        parsedWords.add(LyricWord(tok, s, e.coerceAtLeast(s + 70L)))
                    }
                }

                for (mIdx in inlineMatches.indices) {
                    val m = inlineMatches[mIdx]
                    val tagMs = parseTimestampToMs(
                        m.groupValues[2],
                        m.groupValues[3],
                        m.groupValues[4]
                    ) ?: continue
                    cursor = m.range.last + 1
                    val nextTagMatch = inlineMatches.getOrNull(mIdx + 1)
                    val endOffset = nextTagMatch?.range?.first ?: body.length
                    val segmentText = body.substring(cursor, endOffset).trim()
                    if (segmentText.isEmpty()) continue

                    val nextTagMs = nextTagMatch?.let { nm ->
                        parseTimestampToMs(nm.groupValues[2], nm.groupValues[3], nm.groupValues[4])
                    }
                    val segTokens = segmentText.split(WHITESPACE_SPLIT_REGEX).filter { it.isNotEmpty() }
                    val segSpan = if (nextTagMs != null && nextTagMs > tagMs) {
                        nextTagMs - tagMs
                    } else {
                        segTokens.sumOf { estimateSingleWordDurationMs(it) }
                    }
                    segTokens.forEachIndexed { sIdx, tok ->
                        val s = tagMs + (segSpan * sIdx) / segTokens.size
                        val e = tagMs + (segSpan * (sIdx + 1)) / segTokens.size
                        parsedWords.add(LyricWord(tok, s, e.coerceAtLeast(s + 70L)))
                    }
                }

                val cleanText = parsedWords.joinToString(" ") { it.text }.trim()
                if (cleanText.isNotEmpty()) {
                    rawLines.add(
                        LyricsLine(
                            timeMs = baseTimeMs,
                            text = cleanText,
                            endTimeMs = parsedWords.lastOrNull()?.endMs ?: 0L,
                            words = parsedWords,
                            hasNativeWordSync = true
                        )
                    )
                }
            } else {
                val cleanText = INLINE_WORD_TAG_REGEX.replace(body, " ")
                    .replace(WHITESPACE_SPLIT_REGEX, " ")
                    .trim()
                if (cleanText.isNotEmpty()) {
                    lineTimestamps.forEach { ts ->
                        rawLines.add(LyricsLine(timeMs = ts, text = cleanText))
                    }
                }
            }
        }
        return enrichWordTimings(rawLines)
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
            .replace(
                Regex(
                    """\b(?:Official\s+MV|Official\s+Music\s+Video|M/V|MV|Karaoke|Beat\s+Chuẩn|Beat\s+Chuan|Beat\s+Gốc|Beat\s+Goc|Beat|Instrumental|Off\s*Vocal|Backing\s*Track|Tone\s+Nam|Tone\s+Nữ|Tone\s+Nu|Tông\s+Nam|Tông\s+Nữ|Nhạc\s+Sống|Nhac\s+Song|KTV|HD|4K)\b|伴奏|消音|カラオケ|オフボーカル""",
                    RegexOption.IGNORE_CASE
                ),
                ""
            )
            .replace(" - Topic", "", ignoreCase = true)
            .replace(Regex("""\s*[-–—]\s*$"""), "")
            .replace(Regex("""^\s*[-–—]\s*"""), "")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    private fun cleanArtistText(input: String): String {
        return input
            .replace(" - Topic", "", ignoreCase = true)
            .replace(
                Regex(
                    """\b(?:Official|VEVO|Music|Channel|Records|Entertainment|Karaoke|Beat|KTV|Production|Studio)\b|伴奏|カラオケ""",
                    RegexOption.IGNORE_CASE
                ),
                ""
            )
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
