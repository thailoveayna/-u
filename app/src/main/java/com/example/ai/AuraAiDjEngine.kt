package com.example.ai

import android.util.Log
import com.example.model.AppLanguage
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

data class AiDjSetPlan(
    val vibeTitle: String,
    val vibeTag: String,
    val djCommentary: String,
    val trackQueries: List<String>
)

/**
 * Real Gemini-powered Spotify-style AI DJ curator backed by Firebase AI Logic.
 *
 * Uses `gemini-4-hydrogen` (ThinkingLevel.LOW) with automatic split-timeout failover to
 * `gemini-3.5-flash-lite` (ThinkingLevel.MINIMAL) and structured JSON output via `Schema.obj`.
 */
class AuraAiDjEngine {

    companion object {
        private const val TAG = "AuraAiDjEngine"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L

        private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
            "unavailable",
            "overloaded",
            "high demand",
            "resource exhausted",
            "resource_exhausted",
            "quota",
            "rate limit",
            "too many requests",
            "deadline exceeded"
        )
    }

    private val djSetSchema = Schema.obj(
        properties = mapOf(
            "vibeTitle" to Schema.string(
                description = "Catchy 2-5 word DJ set title matching the vibe in the requested language"
            ),
            "vibeTag" to Schema.string(
                description = "Short 1-2 word mood or genre badge"
            ),
            "djCommentary" to Schema.string(
                description = "Warm, energetic 2-sentence radio DJ spoken intro in the requested language (max 42 words, natural for text-to-speech, no emojis or markdown)"
            ),
            "trackQueries" to Schema.array(
                items = Schema.string(
                    description = "Specific song search query in 'Song Title - Artist' format"
                ),
                description = "Exactly 5 real, popular playable songs matching this vibe and user's region/taste"
            )
        )
    )

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = djSetSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL)
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun curateNextSet(
        language: AppLanguage,
        regionName: String,
        timeOfDayLabel: String,
        recentArtists: List<String>,
        recentTitles: List<String>,
        previousVibes: List<String>,
        requestedMoodPivot: String? = null
    ): AiDjSetPlan {
        val langName = when (language) {
            AppLanguage.VIETNAMESE -> "Vietnamese (Tiếng Việt tự nhiên, thân thiện như phát thanh viên radio âm nhạc)"
            AppLanguage.ENGLISH -> "English (warm, charismatic music radio DJ)"
            AppLanguage.CHINESE -> "Simplified Chinese (自然亲切的音乐电台 DJ 风格)"
            AppLanguage.JAPANESE -> "Japanese (親しみやすく洗練された音楽ラジオDJ風)"
        }
        val artistsBlock = recentArtists.take(8).joinToString(", ").ifBlank { "Diverse popular hits" }
        val titlesBlock = recentTitles.take(6).joinToString(", ").ifBlank { "Fresh trending picks" }
        val avoidVibes = previousVibes.takeLast(5).joinToString(", ").ifBlank { "None yet" }
        val pivotInstruction = if (!requestedMoodPivot.isNullOrBlank()) {
            "User tapped 'Switch Vibe' — pivot noticeably into a fresh mood: $requestedMoodPivot."
        } else if (previousVibes.isNotEmpty()) {
            "User tapped 'Switch Vibe' — shift to a noticeably different, fresh musical mood compared to previous sets ($avoidVibes)."
        } else {
            "Open the live DJ session with an inviting vibe tailored to the listener's recent taste and time of day."
        }

        val prompt = """
            You are Aura DJ, a charismatic personal music radio DJ inside AuraMusic.
            Target language for vibeTitle, vibeTag, and djCommentary: $langName.
            Listener region: $regionName.
            Current time of day: $timeOfDayLabel.
            Listener's recent artists: $artistsBlock.
            Listener's recent tracks: $titlesBlock.
            Previous DJ vibes to avoid repeating: $avoidVibes.
            Direction: $pivotInstruction

            Requirements:
            1. Pick 5 real, widely available songs (mix of listener's region/language favorites and great international matches) formatted cleanly as "Song Title - Artist".
            2. Write a short, natural spoken djCommentary (2 crisp sentences, <= 42 words, plain spoken text with NO emojis, NO hashtags, NO markdown) greeting the listener, naming the vibe, and hyping the opening track.
            3. Return strictly valid JSON matching the schema.
        """.trimIndent()

        val rawJson = runWithFallback { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }

        if (rawJson.isBlank()) {
            throw IllegalStateException("AI DJ returned an empty response.")
        }

        val json = JSONObject(rawJson)
        val vibeTitle = json.optString("vibeTitle").trim().ifBlank { "Aura DJ Live Mix" }
        val vibeTag = json.optString("vibeTag").trim().ifBlank { "Live Mix" }
        val commentary = json.optString("djCommentary").trim()
        val queriesArr = json.optJSONArray("trackQueries")
        val queries = buildList {
            if (queriesArr != null) {
                for (i in 0 until queriesArr.length()) {
                    val q = queriesArr.optString(i).trim()
                    if (q.isNotBlank()) add(q)
                }
            }
        }
        if (queries.isEmpty()) {
            throw IllegalStateException("AI DJ did not return any playable song picks.")
        }
        return AiDjSetPlan(
            vibeTitle = vibeTitle,
            vibeTag = vibeTag,
            djCommentary = commentary,
            trackQueries = queries.take(5)
        )
    }
}
