package com.example.ai

import android.util.Log
import com.example.model.Track
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

enum class CrossfadeCurveStyle {
    EQUAL_POWER,
    BEAT_DROP_CUT,
    SILKY_S_CURVE,
    DJ_TEMPO_GLIDE
}

data class AiCrossfadePlan(
    val fromTrackId: String,
    val toTrackId: String,
    val crossfadeDurationMs: Long,
    val outroLeadMs: Long,
    val incomingEntryOffsetMs: Long,
    val incomingStartTempoRatio: Float,
    val curveStyle: CrossfadeCurveStyle,
    val transitionBadge: String,
    val isGeminiPlanned: Boolean
)

/**
 * AI-powered AutoMix / Smart Crossfade planner (inspired by Apple Music AutoMix & pro DJ decks).
 *
 * Uses Firebase AI Logic (`gemini-3.5-flash-lite` with structured JSON schema, fast 4.5s budget)
 * to estimate BPM, energy profile, outro fade-out point, and dead-intro skip offset for each
 * `(outgoing -> incoming)` song pair. Falls back instantaneously to a deterministic acoustic/genre
 * heuristic engine when offline or if Gemini times out, so AI crossfade NEVER stalls playback.
 */
class AiCrossfadeEngine {

    companion object {
        private const val TAG = "AiCrossfadeEngine"
        private const val GEMINI_MIX_TIMEOUT_MS = 4_500L
        private const val MAX_CACHE_SIZE = 96

        private val EDM_CLUB_HINTS = listOf(
            "remix", "vinahouse", "edm", "house", "techno", "dance", "club", "dj", "nonstop", "trap", "phonk", "mixset"
        )
        private val BALLAD_CHILL_HINTS = listOf(
            "ballad", "acoustic", "piano", "lofi", "lo-fi", "chill", "ambient", "ost", "buồn", "mưa", "tình", "slow", "sleep"
        )
        private val HIPHOP_POP_HINTS = listOf(
            "rap", "hip hop", "hip-hop", "r&b", "rnb", "pop", "vpop", "kpop", "k-pop", "funk", "disco", "rock"
        )

        /**
         * Computes outgoing and incoming gains at normalized progress [t] in `[0f, 1f]` for [style].
         */
        fun computeCurveGains(
            style: CrossfadeCurveStyle,
            tRaw: Float,
            initialOutVol: Float = 1.0f
        ): Pair<Float, Float> {
            val t = tRaw.coerceIn(0f, 1f)
            val baseOut = initialOutVol.coerceIn(0.1f, 1.0f)
            return when (style) {
                CrossfadeCurveStyle.EQUAL_POWER,
                CrossfadeCurveStyle.DJ_TEMPO_GLIDE -> {
                    val outGain = (baseOut * cos(t * PI * 0.5).toFloat()).coerceIn(0f, 1f)
                    val inGain = sin(t * PI * 0.5).toFloat().coerceIn(0f, 1f)
                    outGain to inGain
                }
                CrossfadeCurveStyle.BEAT_DROP_CUT -> {
                    // Keeps outgoing track punchy until 55%, then drops cleanly as incoming beat hits full energy
                    val outGain = (baseOut * (1f - t.toDouble().pow(2.2).toFloat())).coerceIn(0f, 1f)
                    val inGain = (1f - (1f - t).toDouble().pow(1.8).toFloat()).coerceIn(0f, 1f)
                    outGain to inGain
                }
                CrossfadeCurveStyle.SILKY_S_CURVE -> {
                    // Ultra-smooth cosine S-curve for acoustic, piano, ballad, and ambient blends
                    val s = (0.5 - 0.5 * cos(t * PI)).toFloat()
                    val outGain = (baseOut * (1f - s)).coerceIn(0f, 1f)
                    val inGain = s.coerceIn(0f, 1f)
                    outGain to inGain
                }
            }
        }

        /**
         * Computes safe tempo-gliding playback speed for incoming track during crossfade,
         * smoothly converging from `baseSpeed * startRatio` back to `baseSpeed` by t = 1.0.
         */
        fun computeGlidedTempoSpeed(
            baseSpeed: Float,
            startRatio: Float,
            tRaw: Float
        ): Float {
            val t = tRaw.coerceIn(0f, 1f)
            val clampedRatio = startRatio.coerceIn(0.96f, 1.04f)
            val eased = (0.5 - 0.5 * cos(t * PI)).toFloat()
            val liveRatio = clampedRatio + (1.0f - clampedRatio) * eased
            return (baseSpeed * liveRatio).coerceIn(0.5f, 2.0f)
        }
    }

    private val planCache = ConcurrentHashMap<String, AiCrossfadePlan>()

    private val crossfadeSchema = Schema.obj(
        properties = mapOf(
            "estimatedOutgoingBpm" to Schema.integer(
                description = "Estimated BPM of the outgoing song (60 to 180)"
            ),
            "estimatedIncomingBpm" to Schema.integer(
                description = "Estimated BPM of the incoming song (60 to 180)"
            ),
            "crossfadeDurationMs" to Schema.integer(
                description = "Optimal overlap duration in milliseconds (1800 to 9000)"
            ),
            "outroTrimMs" to Schema.integer(
                description = "Extra trailing silence/outro milliseconds before the end of outgoing song to start mixing (0 to 5000)"
            ),
            "incomingEntryOffsetMs" to Schema.integer(
                description = "Milliseconds to skip silent intro on incoming song so beat/melody enters cleanly (0 to 8000)"
            ),
            "curveStyle" to Schema.string(
                description = "One of: EQUAL_POWER, BEAT_DROP_CUT, SILKY_S_CURVE, DJ_TEMPO_GLIDE"
            ),
            "shortMixLabel" to Schema.string(
                description = "Short 2-4 word Vietnamese mix style label, e.g. 'Khớp nhịp DJ', 'Chuyển Ballad mượt', 'Nối beat nhanh'"
            )
        )
    )

    private val mixModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = crossfadeSchema
                maxOutputTokens = 512
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            }
        )
    }

    fun getCachedPlan(fromTrackId: String, toTrackId: String): AiCrossfadePlan? {
        return planCache["$fromTrackId->$toTrackId"]
    }

    /**
     * Generates (or returns cached) an AI AutoMix transition plan between [outgoing] and [incoming].
     */
    suspend fun planTransition(
        outgoing: Track,
        incoming: Track,
        fallbackDurationMs: Int = 4_000
    ): AiCrossfadePlan = withContext(Dispatchers.IO) {
        val key = "${outgoing.id}->${incoming.id}"
        planCache[key]?.let { return@withContext it }

        val geminiPlan = withTimeoutOrNull(GEMINI_MIX_TIMEOUT_MS) {
            try {
                requestGeminiPlan(outgoing, incoming, fallbackDurationMs)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Gemini AI crossfade unavailable, using local AutoMix heuristic: ${e.message}")
                null
            }
        }

        val resolved = geminiPlan ?: buildHeuristicPlan(outgoing, incoming, fallbackDurationMs)
        if (planCache.size >= MAX_CACHE_SIZE) {
            planCache.keys.take(24).forEach { planCache.remove(it) }
        }
        planCache[key] = resolved
        resolved
    }

    private suspend fun requestGeminiPlan(
        outgoing: Track,
        incoming: Track,
        fallbackDurationMs: Int
    ): AiCrossfadePlan? {
        val prompt = buildString {
            appendLine("You are an expert live music DJ AutoMix engine.")
            appendLine("Plan the smoothest musical crossfade transition between these two songs:")
            appendLine("OUTGOING: \"${outgoing.title}\" by ${outgoing.artist} (${outgoing.durationSec}s, mood=${outgoing.moodTag.label})")
            appendLine("INCOMING: \"${incoming.title}\" by ${incoming.artist} (${incoming.durationSec}s, mood=${incoming.moodTag.label})")
            appendLine("Rules:")
            appendLine("- For upbeat EDM/Dance/Remix/Pop with close BPM, prefer DJ_TEMPO_GLIDE or BEAT_DROP_CUT (4500-7500ms) and skip 1000-4000ms of silent intro if needed.")
            appendLine("- For Ballad/Acoustic/Piano/Lo-fi, prefer SILKY_S_CURVE (3500-6000ms) with gentle outro blend.")
            appendLine("- For contrasting energy/tempo, keep crossfade shorter (2200-3800ms) with EQUAL_POWER.")
            appendLine("- Return strict JSON matching the schema.")
        }

        val response = mixModel.generateContent(prompt)
        val raw = response.text?.trim().orEmpty()
        if (raw.isBlank()) return null
        return parseGeminiPlanJson(raw, outgoing, incoming, fallbackDurationMs)
    }

    internal fun parseGeminiPlanJson(
        rawJson: String,
        outgoing: Track,
        incoming: Track,
        fallbackDurationMs: Int = 4_000
    ): AiCrossfadePlan? {
        val cleaned = rawJson
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val obj = runCatching { JSONObject(cleaned) }.getOrNull() ?: return null

        val outBpm = obj.optInt("estimatedOutgoingBpm", 0).coerceIn(0, 200)
        val inBpm = obj.optInt("estimatedIncomingBpm", 0).coerceIn(0, 200)
        val rawDuration = obj.optLong("crossfadeDurationMs", fallbackDurationMs.toLong())
        val durationMs = rawDuration.coerceIn(1_800L, 9_500L)
        val outroTrimMs = obj.optLong("outroTrimMs", 1_200L).coerceIn(0L, 5_000L)

        val maxSafeOffsetMs = ((incoming.durationSec * 1000L) * 0.12).toLong().coerceIn(0L, 8_000L)
        val entryOffsetMs = obj.optLong("incomingEntryOffsetMs", 0L).coerceIn(0L, maxSafeOffsetMs)

        val curveStyle = when (obj.optString("curveStyle", "").trim().uppercase()) {
            "BEAT_DROP_CUT" -> CrossfadeCurveStyle.BEAT_DROP_CUT
            "SILKY_S_CURVE" -> CrossfadeCurveStyle.SILKY_S_CURVE
            "DJ_TEMPO_GLIDE" -> CrossfadeCurveStyle.DJ_TEMPO_GLIDE
            else -> CrossfadeCurveStyle.EQUAL_POWER
        }

        val tempoRatio = if (curveStyle == CrossfadeCurveStyle.DJ_TEMPO_GLIDE && outBpm in 65..185 && inBpm in 65..185) {
            val ratio = outBpm.toFloat() / inBpm.toFloat()
            if (abs(ratio - 1.0f) <= 0.12f) ratio.coerceIn(0.96f, 1.04f) else 1.0f
        } else {
            1.0f
        }

        val maxSafeLeadMs = ((outgoing.durationSec * 1000L) * 0.25).toLong().coerceAtLeast(durationMs)
        val outroLeadMs = (durationMs + outroTrimMs).coerceIn(durationMs, minOf(14_000L, maxSafeLeadMs))

        val label = obj.optString("shortMixLabel", "").trim().ifBlank {
            when (curveStyle) {
                CrossfadeCurveStyle.DJ_TEMPO_GLIDE -> "Khớp nhịp DJ"
                CrossfadeCurveStyle.BEAT_DROP_CUT -> "Nối beat nhanh"
                CrossfadeCurveStyle.SILKY_S_CURVE -> "Chuyển mượt"
                CrossfadeCurveStyle.EQUAL_POWER -> "Hòa âm êm"
            }
        }
        val secLabel = String.format(java.util.Locale.US, "%.1fs", durationMs / 1000.0)
        val badge = if (outBpm in 65..185 && inBpm in 65..185) {
            "✨ AI Mix • $label ($secLabel • ${outBpm}→${inBpm} BPM)"
        } else {
            "✨ AI Mix • $label ($secLabel)"
        }

        return AiCrossfadePlan(
            fromTrackId = outgoing.id,
            toTrackId = incoming.id,
            crossfadeDurationMs = durationMs,
            outroLeadMs = outroLeadMs,
            incomingEntryOffsetMs = entryOffsetMs,
            incomingStartTempoRatio = tempoRatio,
            curveStyle = curveStyle,
            transitionBadge = badge,
            isGeminiPlanned = true
        )
    }

    /**
     * Deterministic, zero-latency acoustic/genre heuristic AutoMix planner used whenever Gemini
     * is unavailable or offline.
     */
    internal fun buildHeuristicPlan(
        outgoing: Track,
        incoming: Track,
        fallbackDurationMs: Int = 4_000
    ): AiCrossfadePlan {
        val outText = "${outgoing.title} ${outgoing.artist} ${outgoing.moodTag.label}".lowercase()
        val inText = "${incoming.title} ${incoming.artist} ${incoming.moodTag.label}".lowercase()

        val outIsEdm = EDM_CLUB_HINTS.any { outText.contains(it) }
        val inIsEdm = EDM_CLUB_HINTS.any { inText.contains(it) }
        val outIsBallad = BALLAD_CHILL_HINTS.any { outText.contains(it) }
        val inIsBallad = BALLAD_CHILL_HINTS.any { inText.contains(it) }
        val sameArtist = outgoing.artist.equals(incoming.artist, ignoreCase = true) && outgoing.artist.isNotBlank()

        val baseDur = fallbackDurationMs.toLong().coerceIn(2_000L, 9_000L)
        val (style, durationMs, outroTrimMs, rawEntryOffsetMs, tempoRatio, label) = when {
            outIsEdm && inIsEdm -> {
                SixTuple(
                    CrossfadeCurveStyle.DJ_TEMPO_GLIDE,
                    baseDur.coerceIn(5_000L, 7_500L),
                    2_200L,
                    2_000L,
                    1.02f,
                    "Khớp beat DJ"
                )
            }
            outIsEdm || inIsEdm -> {
                SixTuple(
                    CrossfadeCurveStyle.BEAT_DROP_CUT,
                    baseDur.coerceIn(2_800L, 4_500L),
                    1_500L,
                    1_200L,
                    1.0f,
                    "Nối nhịp năng lượng"
                )
            }
            outIsBallad && inIsBallad -> {
                SixTuple(
                    CrossfadeCurveStyle.SILKY_S_CURVE,
                    baseDur.coerceIn(4_200L, 6_200L),
                    2_000L,
                    800L,
                    1.0f,
                    "Chuyển Ballad mượt"
                )
            }
            sameArtist || (HIPHOP_POP_HINTS.any { outText.contains(it) } && HIPHOP_POP_HINTS.any { inText.contains(it) }) -> {
                SixTuple(
                    CrossfadeCurveStyle.EQUAL_POWER,
                    baseDur.coerceIn(3_200L, 5_000L),
                    1_500L,
                    1_000L,
                    1.0f,
                    "Hòa âm đồng điệu"
                )
            }
            else -> {
                SixTuple(
                    CrossfadeCurveStyle.EQUAL_POWER,
                    baseDur.coerceIn(2_600L, 4_200L),
                    1_200L,
                    600L,
                    1.0f,
                    "Chuyển bài thông minh"
                )
            }
        }

        val maxSafeOffsetMs = ((incoming.durationSec * 1000L) * 0.10).toLong().coerceIn(0L, 6_000L)
        val safeEntryOffset = rawEntryOffsetMs.coerceIn(0L, maxSafeOffsetMs)
        val maxSafeLeadMs = ((outgoing.durationSec * 1000L) * 0.25).toLong().coerceAtLeast(durationMs)
        val outroLeadMs = (durationMs + outroTrimMs).coerceIn(durationMs, minOf(13_000L, maxSafeLeadMs))
        val secLabel = String.format(java.util.Locale.US, "%.1fs", durationMs / 1000.0)

        return AiCrossfadePlan(
            fromTrackId = outgoing.id,
            toTrackId = incoming.id,
            crossfadeDurationMs = durationMs,
            outroLeadMs = outroLeadMs,
            incomingEntryOffsetMs = safeEntryOffset,
            incomingStartTempoRatio = tempoRatio,
            curveStyle = style,
            transitionBadge = "✨ AI Mix • $label ($secLabel)",
            isGeminiPlanned = false
        )
    }

    private data class SixTuple<A, B, C, D, E, F>(
        val first: A,
        val second: B,
        val third: C,
        val fourth: D,
        val fifth: E,
        val sixth: F
    )
}
