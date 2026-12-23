package com.example.data

import android.content.Context
import android.net.Uri
import android.util.Log
import com.example.model.LyricWord
import com.example.model.LyricsCandidate
import com.example.model.LyricsLine
import com.example.model.LyricsPreferences
import com.example.model.LyricsProvider
import com.example.model.LyricsState
import com.example.model.Track
import com.example.model.TrackSource
import com.example.model.isKaraokeBeat
import com.example.player.AuraMediaCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.Collections
import java.util.LinkedHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.abs

class LyricsService(
    private val appContext: Context? = null,
    private val httpClient: OkHttpClient = AuraMediaCache.sharedOkHttpClient.newBuilder()
        .dns(SecureDnsBus)
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .callTimeout(8, TimeUnit.SECONDS)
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

    private data class CachedLyricsEntry(val state: LyricsState, val cachedAtMs: Long)

    private val lyricsCache: MutableMap<String, CachedLyricsEntry> = Collections.synchronizedMap(
        object : LinkedHashMap<String, CachedLyricsEntry>(64, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedLyricsEntry>?): Boolean {
                return size > 160
            }
        }
    )

    private fun putCachedLyrics(trackId: String, state: LyricsState) {
        lyricsCache[trackId] = CachedLyricsEntry(state, System.currentTimeMillis())
    }

    private fun getCachedLyrics(trackId: String): LyricsState? {
        val entry = lyricsCache[trackId] ?: return null
        if (entry.state is LyricsState.Unavailable &&
            System.currentTimeMillis() - entry.cachedAtMs > 5 * 60_000L
        ) {
            lyricsCache.remove(trackId)
            return null
        }
        return entry.state
    }

    fun invalidateCache(trackId: String? = null) {
        if (trackId == null) lyricsCache.clear() else lyricsCache.remove(trackId)
    }

    suspend fun fetchLyrics(
        track: Track,
        forceRefresh: Boolean = false,
        preferences: LyricsPreferences = LyricsPreferences(),
        pinnedOverride: LyricsState? = null
    ): LyricsState = withContext(Dispatchers.IO) {
        if (pinnedOverride != null && pinnedOverride !is LyricsState.Unavailable) {
            putCachedLyrics(track.id, pinnedOverride)
            return@withContext pinnedOverride
        }

        if (!forceRefresh) {
            getCachedLyrics(track.id)?.let { return@withContext it }
            // Instant 0ms offline lyrics hit for downloaded tracks (works with zero internet!)
            appContext?.let { ctx ->
                OfflineDownloadManager.getOfflineLyricsState(ctx, track.id)?.let { offlineLyrics ->
                    putCachedLyrics(track.id, offlineLyrics)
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
            putCachedLyrics(track.id, result)
            return@withContext result
        }

        val orderedProviders = buildEffectiveProviderOrder(preferences)
        var bestSyncedFallback: LyricsState.Synced? = null
        var bestPlainFallback: LyricsState.Plain? = null

        for ((index, provider) in orderedProviders.withIndex()) {
            val candidates = fetchFromProvider(track, provider, preferences)
            if (candidates.isEmpty()) continue

            val wordSynced = candidates.firstOrNull { it.isWordSynced }?.state as? LyricsState.Synced
            val lineSynced = candidates.firstOrNull { it.isSynced }?.state as? LyricsState.Synced
            val plain = candidates.firstOrNull { it.state is LyricsState.Plain }?.state as? LyricsState.Plain

            if (wordSynced != null) {
                putCachedLyrics(track.id, wordSynced)
                return@withContext wordSynced
            }
            if (lineSynced != null) {
                if (!preferences.preferWordByWord) {
                    putCachedLyrics(track.id, lineSynced)
                    return@withContext lineSynced
                }
                if (bestSyncedFallback == null) {
                    bestSyncedFallback = lineSynced
                }
                // Race remaining word-timing providers concurrently with a tight budget
                // instead of paying sequential round-trips across every provider.
                val remainingWordProviders = orderedProviders
                    .drop(index + 1)
                    .filter { it != LyricsProvider.YOUTUBE_TRANSCRIPT }
                if (remainingWordProviders.isNotEmpty()) {
                    val upgraded = withTimeoutOrNull(1_200L) {
                        coroutineScope {
                            remainingWordProviders.map { wp ->
                                async {
                                    runCatching {
                                        fetchFromProvider(track, wp, preferences)
                                            .firstOrNull { it.isWordSynced }?.state as? LyricsState.Synced
                                    }.getOrNull()
                                }
                            }.awaitAll().firstOrNull { it != null }
                        }
                    }
                    if (upgraded != null) {
                        putCachedLyrics(track.id, upgraded)
                        return@withContext upgraded
                    }
                }
                putCachedLyrics(track.id, bestSyncedFallback)
                return@withContext bestSyncedFallback
            }
            if (bestPlainFallback == null && plain != null) {
                bestPlainFallback = plain
            }
        }

        val finalState = bestSyncedFallback ?: bestPlainFallback ?: LyricsState.Unavailable
        putCachedLyrics(track.id, finalState)
        finalState
    }

    /**
     * SimpMusic v2.9 "Find Other Lyrics": queries all enabled providers concurrently
     * so users can preview and pin any lyrics result to the current track.
     */
    suspend fun searchAllLyricsCandidates(
        track: Track,
        preferences: LyricsPreferences = LyricsPreferences()
    ): List<LyricsCandidate> = withContext(Dispatchers.IO) {
        if (track.sourceType == TrackSource.DEMO) {
            val lines = parseLrc(DemoCatalog.lyricsForDemo(track.id))
            return@withContext if (lines.isNotEmpty()) {
                listOf(
                    LyricsCandidate(
                        id = "demo_${track.id}",
                        provider = LyricsProvider.LRCLIB,
                        sourceLabel = "AuraMusic Demo",
                        title = track.title,
                        artist = track.artist,
                        isWordSynced = lines.any { it.hasNativeWordSync },
                        isSynced = true,
                        state = LyricsState.Synced(lines, "AuraMusic Demo"),
                        previewLine = lines.firstOrNull()?.text.orEmpty()
                    )
                )
            } else {
                emptyList()
            }
        }

        val providers = buildEffectiveProviderOrder(preferences)
        val combined = coroutineScope {
            providers.map { provider ->
                async {
                    runCatching { fetchFromProvider(track, provider, preferences) }
                        .getOrDefault(emptyList())
                }
            }.awaitAll().flatten()
        }

        combined
            .distinctBy { "${it.provider.name}_${it.title.lowercase()}_${it.isWordSynced}_${it.isSynced}_${it.previewLine.take(24)}" }
            .sortedWith(
                compareByDescending<LyricsCandidate> { if (preferences.preferWordByWord) it.isWordSynced else false }
                    .thenByDescending { it.isSynced }
            )
            .take(18)
    }

    private fun buildEffectiveProviderOrder(preferences: LyricsPreferences): List<LyricsProvider> {
        val enabled = preferences.sources.filter { it.enabled }.map { it.provider }.toMutableList()
        if (enabled.isEmpty()) {
            enabled.add(LyricsProvider.LRCLIB)
        }
        if (preferences.preferYoutubeTranscripts && LyricsProvider.YOUTUBE_TRANSCRIPT in enabled) {
            enabled.remove(LyricsProvider.YOUTUBE_TRANSCRIPT)
            enabled.add(0, LyricsProvider.YOUTUBE_TRANSCRIPT)
        }
        return enabled
    }

    private fun fetchFromProvider(
        track: Track,
        provider: LyricsProvider,
        preferences: LyricsPreferences
    ): List<LyricsCandidate> {
        return when (provider) {
            LyricsProvider.LRCLIB -> fetchLrclibCandidates(track)
            LyricsProvider.NETEASE -> fetchNetEaseCandidates(track)
            LyricsProvider.KUGOU -> fetchKuGouCandidates(track)
            LyricsProvider.LRC_RED -> fetchLrcRedCandidates(track)
            LyricsProvider.YOUTUBE_TRANSCRIPT -> fetchYoutubeTranscriptCandidates(track, preferences.allowAutoCaptions)
        }
    }

    private fun buildCleanSearchParts(track: Track): Triple<String, String, List<Pair<String, String>>> {
        val cleanTitle = cleanQueryText(track.title)
        val cleanArtist = cleanArtistText(track.artist)
        val dashSplit = splitArtistAndSong(cleanTitle)
        val candidatePairs = buildList {
            if (cleanTitle.isNotBlank()) add(cleanArtist to cleanTitle)
            if (dashSplit != null) {
                add(dashSplit.first to dashSplit.second)
                add(cleanArtist to dashSplit.second)
            }
        }.distinct()
        val primarySong = dashSplit?.second ?: cleanTitle
        val primaryArtist = dashSplit?.first ?: cleanArtist
        return Triple(primarySong, primaryArtist, candidatePairs)
    }

    private fun fetchLrclibCandidates(track: Track): List<LyricsCandidate> {
        val (primarySong, primaryArtist, candidatePairs) = buildCleanSearchParts(track)
        val isBeatTrack = track.isKaraokeBeat
        val expectedTitle = primarySong.lowercase()
        val results = mutableListOf<LyricsCandidate>()

        for ((artistCandidate, titleCandidate) in candidatePairs) {
            if (titleCandidate.isBlank() || artistCandidate.isBlank()) continue
            try {
                val encodedTitle = Uri.encode(titleCandidate)
                val encodedArtist = Uri.encode(artistCandidate)
                val durationParam = if (!isBeatTrack && track.durationSec > 0) "&duration=${track.durationSec}" else ""
                val url = "https://lrclib.net/api/get?artist_name=$encodedArtist&track_name=$encodedTitle$durationParam"
                val body = executeGet(url) ?: continue
                val obj = JSONObject(body)
                val state = parseLrclibObject(obj) ?: continue
                results.add(stateToCandidate("lrclib_exact_${obj.optInt("id", results.size)}", LyricsProvider.LRCLIB, obj.optString("trackName", titleCandidate), obj.optString("artistName", artistCandidate), state))
                if (state is LyricsState.Synced) {
                    return results
                }
                break
            } catch (e: Exception) {
                Log.w(TAG, "LRCLIB /api/get failed: ${e.message}")
            }
        }

        val searchQueries = buildList {
            val combined = "$primarySong $primaryArtist".trim()
            if (combined.isNotBlank()) add(combined)
            val bareSong = FEAT_TAIL_REGEX.replace(primarySong, "").trim()
            if (bareSong.isNotBlank() && bareSong != combined) add(bareSong)
        }.distinct()

        for (q in searchQueries) {
            try {
                val url = "https://lrclib.net/api/search?q=${Uri.encode(q)}"
                val body = executeGet(url) ?: continue
                val arr = JSONArray(body)
                if (arr.length() == 0) continue

                val ranked = (0 until arr.length()).mapNotNull { idx ->
                    val obj = arr.optJSONObject(idx) ?: return@mapNotNull null
                    val penalty = computeCandidatePenalty(obj, idx, track.durationSec, expectedTitle, isBeatTrack)
                    obj to penalty
                }.sortedBy { it.second }.take(5)

                ranked.forEachIndexed { idx, (obj, _) ->
                    val state = parseLrclibObject(obj) ?: return@forEachIndexed
                    results.add(
                        stateToCandidate(
                            id = "lrclib_${obj.optInt("id", idx)}_${q.hashCode()}",
                            provider = LyricsProvider.LRCLIB,
                            title = obj.optString("trackName", primarySong),
                            artist = obj.optString("artistName", primaryArtist),
                            state = state
                        )
                    )
                }
                if (results.any { it.isSynced }) break
            } catch (e: Exception) {
                Log.w(TAG, "LRCLIB /api/search failed for '$q': ${e.message}")
            }
        }
        return results
    }

    private fun fetchNetEaseCandidates(track: Track): List<LyricsCandidate> {
        val (primarySong, primaryArtist, _) = buildCleanSearchParts(track)
        val query = "$primarySong $primaryArtist".trim()
        if (query.isBlank()) return emptyList()
        val results = mutableListOf<LyricsCandidate>()
        try {
            val searchUrl = "https://music.163.com/api/search/get/web?s=${Uri.encode(query)}&type=1&limit=4"
            val searchBody = executeGet(
                url = searchUrl,
                extraHeaders = mapOf("Referer" to "https://music.163.com/")
            ) ?: return emptyList()
            val songs = JSONObject(searchBody).optJSONObject("result")?.optJSONArray("songs") ?: return emptyList()
            val limit = minOf(songs.length(), 3)
            for (i in 0 until limit) {
                val song = songs.optJSONObject(i) ?: continue
                val songId = song.optLong("id", 0L)
                if (songId <= 0L) continue
                val title = song.optString("name", primarySong)
                val artist = song.optJSONArray("artists")?.optJSONObject(0)?.optString("name").orEmpty().ifBlank { primaryArtist }
                val lyricUrl = "https://music.163.com/api/song/lyric?id=$songId&lv=1&yv=1&tv=-1"
                val lyricBody = executeGet(
                    url = lyricUrl,
                    extraHeaders = mapOf("Referer" to "https://music.163.com/")
                ) ?: continue
                val lyricJson = JSONObject(lyricBody)
                val yrcRaw = lyricJson.optJSONObject("yrc")?.optString("lyric", "").orEmpty().trim()
                val lrcRaw = lyricJson.optJSONObject("lrc")?.optString("lyric", "").orEmpty().trim()

                val yrcLines = if (yrcRaw.isNotEmpty()) parseNetEaseYrc(yrcRaw) else emptyList()
                if (yrcLines.isNotEmpty()) {
                    results.add(
                        stateToCandidate(
                            id = "netease_yrc_$songId",
                            provider = LyricsProvider.NETEASE,
                            title = title,
                            artist = artist,
                            state = LyricsState.Synced(yrcLines, "NetEase Word-Sync")
                        )
                    )
                    continue
                }
                val lrcLines = if (lrcRaw.isNotEmpty()) parseLrc(lrcRaw) else emptyList()
                if (lrcLines.isNotEmpty()) {
                    results.add(
                        stateToCandidate(
                            id = "netease_lrc_$songId",
                            provider = LyricsProvider.NETEASE,
                            title = title,
                            artist = artist,
                            state = LyricsState.Synced(lrcLines, "NetEase")
                        )
                    )
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "NetEase lyrics lookup failed: ${e.message}")
        }
        return results
    }

    private fun parseNetEaseYrc(raw: String): List<LyricsLine> {
        val lineRegex = Regex("""^\[(\d+),(\d+)](.*)$""")
        val wordRegex = Regex("""\((\d+),(\d+),\d+\)([^(]*)""")
        val rawLines = mutableListOf<LyricsLine>()
        raw.lineSequence().forEach { rawLine ->
            val trimmed = rawLine.trim()
            val match = lineRegex.find(trimmed) ?: return@forEach
            val lineStart = match.groupValues[1].toLongOrNull() ?: return@forEach
            val lineDur = match.groupValues[2].toLongOrNull() ?: 0L
            val body = match.groupValues[3]
            val words = mutableListOf<LyricWord>()
            wordRegex.findAll(body).forEach { wm ->
                val wStart = wm.groupValues[1].toLongOrNull() ?: return@forEach
                val wDur = wm.groupValues[2].toLongOrNull() ?: 120L
                val wText = wm.groupValues[3].trim()
                if (wText.isNotEmpty()) {
                    words.add(LyricWord(wText, wStart, (wStart + wDur).coerceAtLeast(wStart + 60L)))
                }
            }
            if (words.isNotEmpty()) {
                rawLines.add(
                    LyricsLine(
                        timeMs = lineStart,
                        text = words.joinToString(" ") { it.text }.trim(),
                        endTimeMs = (lineStart + lineDur).coerceAtLeast(words.last().endMs),
                        words = words,
                        hasNativeWordSync = true
                    )
                )
            }
        }
        return enrichWordTimings(rawLines)
    }

    private fun fetchKuGouCandidates(track: Track): List<LyricsCandidate> {
        val (primarySong, primaryArtist, _) = buildCleanSearchParts(track)
        val keyword = "$primarySong $primaryArtist".trim()
        if (keyword.isBlank()) return emptyList()
        val results = mutableListOf<LyricsCandidate>()
        try {
            val durMs = (track.durationSec.coerceAtLeast(180) * 1000L)
            val searchUrl = "https://krcs.kugou.com/search?ver=1&man=yes&client=mobi&keyword=${Uri.encode(keyword)}&duration=$durMs"
            val searchBody = executeGet(searchUrl) ?: return emptyList()
            val candidatesArr = JSONObject(searchBody).optJSONArray("candidates") ?: return emptyList()
            val limit = minOf(candidatesArr.length(), 3)
            for (i in 0 until limit) {
                val item = candidatesArr.optJSONObject(i) ?: continue
                val id = item.optString("id", "")
                val accessKey = item.optString("accesskey", "")
                if (id.isBlank() || accessKey.isBlank()) continue
                val title = item.optString("song", primarySong)
                val artist = item.optString("singer", primaryArtist)
                val dlUrl = "https://lyrics.kugou.com/download?ver=1&client=pc&id=${Uri.encode(id)}&accesskey=${Uri.encode(accessKey)}&fmt=lrc&charset=utf8"
                val dlBody = executeGet(dlUrl) ?: continue
                val contentB64 = JSONObject(dlBody).optString("content", "")
                if (contentB64.isBlank()) continue
                val decoded = String(android.util.Base64.decode(contentB64, android.util.Base64.DEFAULT), Charsets.UTF_8)
                val lines = parseLrc(decoded)
                if (lines.isNotEmpty()) {
                    results.add(
                        stateToCandidate(
                            id = "kugou_$id",
                            provider = LyricsProvider.KUGOU,
                            title = title,
                            artist = artist,
                            state = LyricsState.Synced(lines, "KuGou")
                        )
                    )
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "KuGou lyrics lookup failed: ${e.message}")
        }
        return results
    }

    private fun fetchLrcRedCandidates(track: Track): List<LyricsCandidate> {
        val (primarySong, primaryArtist, _) = buildCleanSearchParts(track)
        if (primarySong.isBlank()) return emptyList()
        val results = mutableListOf<LyricsCandidate>()
        try {
            val url = "https://api.lrc.cx/lyrics?title=${Uri.encode(primarySong)}&artist=${Uri.encode(primaryArtist)}"
            val body = executeGet(url)
            if (!body.isNullOrBlank()) {
                val lines = parseLrc(body)
                if (lines.isNotEmpty()) {
                    results.add(
                        stateToCandidate(
                            id = "lrcred_${primarySong.hashCode()}",
                            provider = LyricsProvider.LRC_RED,
                            title = primarySong,
                            artist = primaryArtist,
                            state = LyricsState.Synced(lines, "lrc.red")
                        )
                    )
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "lrc.red lookup failed: ${e.message}")
        }
        return results
    }

    private fun fetchYoutubeTranscriptCandidates(
        track: Track,
        allowAutoCaptions: Boolean
    ): List<LyricsCandidate> {
        val videoId = track.id
            .takeIf { id ->
                id.length == 11 &&
                    !id.startsWith("demo_") &&
                    !id.startsWith("local_") &&
                    !id.startsWith("sc_") &&
                    id.all { it.isLetterOrDigit() || it == '_' || it == '-' }
            } ?: return emptyList()
        val results = mutableListOf<LyricsCandidate>()
        try {
            val watchHtml = executeGet(
                url = "https://www.youtube.com/watch?v=${Uri.encode(videoId)}",
                extraHeaders = mapOf("Accept-Language" to "en-US,en;q=0.9,vi;q=0.8")
            ) ?: return emptyList()
            val marker = "\"captionTracks\":"
            val idx = watchHtml.indexOf(marker)
            if (idx < 0) return emptyList()
            val arrayStart = watchHtml.indexOf('[', idx)
            if (arrayStart < 0) return emptyList()
            var depth = 0
            var endPos = -1
            for (pos in arrayStart until minOf(watchHtml.length, arrayStart + 18_000)) {
                when (watchHtml[pos]) {
                    '[' -> depth++
                    ']' -> {
                        depth--
                        if (depth == 0) {
                            endPos = pos
                            break
                        }
                    }
                }
            }
            if (endPos <= arrayStart) return emptyList()
            val tracksJson = JSONArray(watchHtml.substring(arrayStart, endPos + 1))
            for (i in 0 until minOf(tracksJson.length(), 4)) {
                val cap = tracksJson.optJSONObject(i) ?: continue
                val kind = cap.optString("kind", "")
                val isAuto = kind.equals("asr", ignoreCase = true)
                if (isAuto && !allowAutoCaptions) continue
                val baseUrl = cap.optString("baseUrl", "").replace("\\u0026", "&")
                if (baseUrl.isBlank()) continue
                val langLabel = cap.optJSONObject("name")?.optString("simpleText")
                    ?: cap.optString("languageCode", "CC")
                val json3Url = if (baseUrl.contains("fmt=")) baseUrl else "$baseUrl&fmt=json3"
                val capBody = executeGet(json3Url) ?: continue
                val lines = parseYoutubeJson3Captions(capBody)
                if (lines.isNotEmpty()) {
                    val label = if (isAuto) "YouTube Auto ($langLabel)" else "YouTube CC ($langLabel)"
                    results.add(
                        stateToCandidate(
                            id = "yt_cc_${videoId}_$i",
                            provider = LyricsProvider.YOUTUBE_TRANSCRIPT,
                            title = track.title,
                            artist = label,
                            state = LyricsState.Synced(lines, label)
                        )
                    )
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "YouTube transcript lookup failed: ${e.message}")
        }
        return results
    }

    private fun parseYoutubeJson3Captions(rawJson: String): List<LyricsLine> {
        val events = runCatching { JSONObject(rawJson).optJSONArray("events") }.getOrNull() ?: return emptyList()
        val lines = mutableListOf<LyricsLine>()
        for (i in 0 until events.length()) {
            val ev = events.optJSONObject(i) ?: continue
            val startMs = ev.optLong("tStartMs", -1L)
            if (startMs < 0L) continue
            val durMs = ev.optLong("dDurationMs", 2400L).coerceAtLeast(350L)
            val segs = ev.optJSONArray("segs") ?: continue
            val textBuilder = StringBuilder()
            for (s in 0 until segs.length()) {
                val segText = segs.optJSONObject(s)?.optString("utf8", "").orEmpty()
                textBuilder.append(segText)
            }
            val cleaned = textBuilder.toString().replace("\n", " ").replace(WHITESPACE_SPLIT_REGEX, " ").trim()
            if (cleaned.isNotEmpty() && cleaned != "[Music]" && cleaned != "♪") {
                lines.add(LyricsLine(timeMs = startMs, text = cleaned, endTimeMs = startMs + durMs))
            }
        }
        return enrichWordTimings(lines)
    }

    private fun stateToCandidate(
        id: String,
        provider: LyricsProvider,
        title: String,
        artist: String,
        state: LyricsState
    ): LyricsCandidate {
        val isWordSynced = (state as? LyricsState.Synced)?.lines?.any { it.hasNativeWordSync } == true
        val isSynced = state is LyricsState.Synced
        val preview = when (state) {
            is LyricsState.Synced -> state.lines.firstOrNull { it.text.length > 4 }?.text ?: state.lines.firstOrNull()?.text.orEmpty()
            is LyricsState.Plain -> state.text.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty()
            else -> ""
        }
        return LyricsCandidate(
            id = id,
            provider = provider,
            sourceLabel = when (state) {
                is LyricsState.Synced -> state.source
                is LyricsState.Plain -> state.source
                else -> provider.displayName
            },
            title = title,
            artist = artist,
            isWordSynced = isWordSynced,
            isSynced = isSynced,
            state = state,
            previewLine = preview
        )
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

    private fun executeGet(url: String, extraHeaders: Map<String, String> = emptyMap()): String? {
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", LRCLIB_USER_AGENT)
            .header("Accept", "application/json, text/plain, */*")
            .get()
        extraHeaders.forEach { (k, v) -> builder.header(k, v) }
        httpClient.newCall(builder.build()).execute().use { response ->
            if (!response.isSuccessful) return null
            return response.body?.string()
        }
    }
}
