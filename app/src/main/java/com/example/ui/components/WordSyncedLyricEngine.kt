package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.LyricWord
import com.example.model.LyricsLine
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * 120fps frame-locked lyric clock that anchors to ExoPlayer's periodic `positionMs` updates and
 * interpolates smoothly at native display refresh rate (`withFrameNanos`), scaled by
 * `playbackSpeed` and paused cleanly when playback is paused or buffering.
 */
@Composable
fun rememberSmoothLyricPositionMs(
    positionMs: Long,
    isPlaying: Boolean,
    isBuffering: Boolean = false,
    playbackSpeed: Float = 1.0f
): State<Long> {
    val smoothPosState = remember { mutableLongStateOf(positionMs) }
    val latestPositionMs by rememberUpdatedState(positionMs)
    val latestSpeed by rememberUpdatedState(playbackSpeed.coerceIn(0.25f, 3.0f))

    // Anchor state tracked cleanly across ExoPlayer ticks without triggering parent recompositions
    val anchorPosRef = remember { mutableLongStateOf(positionMs) }
    val anchorNanoRef = remember { mutableLongStateOf(System.nanoTime()) }

    LaunchedEffect(positionMs, isPlaying, isBuffering) {
        val nowNano = System.nanoTime()
        val currentSmooth = smoothPosState.longValue
        val drift = abs(positionMs - currentSmooth)
        if (!isPlaying || isBuffering || drift > 280L) {
            // Immediate snap on seek, pause, buffering, or large correction
            anchorPosRef.longValue = positionMs
            anchorNanoRef.longValue = nowNano
            smoothPosState.longValue = positionMs
        } else {
            // Soft phase-locked blend during steady playback to avoid micro backward stutter
            val blended = (currentSmooth * 0.30 + positionMs * 0.70).toLong()
            anchorPosRef.longValue = blended
            anchorNanoRef.longValue = nowNano
        }
    }

    LaunchedEffect(isPlaying, isBuffering) {
        if (!isPlaying || isBuffering) {
            smoothPosState.longValue = latestPositionMs
            return@LaunchedEffect
        }
        while (true) {
            withFrameNanos { frameNano ->
                val elapsedMs = ((frameNano - anchorNanoRef.longValue).coerceAtLeast(0L) / 1_000_000L)
                // Cap extrapolation so lyrics never run away if audio stalls silently
                val clampedElapsed = elapsedMs.coerceAtMost(650L)
                val extrapolated = anchorPosRef.longValue + (clampedElapsed * latestSpeed).toLong()
                if (extrapolated != smoothPosState.longValue) {
                    smoothPosState.longValue = extrapolated
                }
            }
        }
    }

    return smoothPosState
}

/**
 * Full-screen Apple Music Sing-style word-by-word glowing lyric line.
 * Each word transitions smoothly from dimmed waiting white -> feathered left-to-right liquid glow
 * sweep with subtle upward float -> crisp illuminated white once sung.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppleMusicWordByWordLine(
    line: LyricsLine,
    smoothPositionState: State<Long>,
    accent: Color,
    isPastLine: Boolean = false,
    modifier: Modifier = Modifier
) {
    val words = remember(line) {
        if (line.words.isNotEmpty()) {
            line.words
        } else {
            val end = if (line.endTimeMs > line.timeMs) line.endTimeMs else line.timeMs + 2600L
            val tokens = line.text.trim().split(Regex("""\s+""")).filter { it.isNotEmpty() }
            if (tokens.isEmpty()) emptyList()
            else {
                val dur = (end - line.timeMs).coerceAtLeast(300L)
                tokens.mapIndexed { idx, tok ->
                    val s = line.timeMs + (dur * idx) / tokens.size
                    val e = line.timeMs + (dur * (idx + 1)) / tokens.size
                    LyricWord(tok, s, e.coerceAtLeast(s + 80L))
                }
            }
        }
    }

    val baseStyle = MaterialTheme.typography.headlineMedium.copy(
        fontWeight = FontWeight.ExtraBold,
        fontSize = 26.sp,
        lineHeight = 35.sp,
        letterSpacing = (-0.4).sp
    )

    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        words.forEachIndexed { idx, word ->
            AppleMusicGlowWordToken(
                word = word,
                smoothPositionState = smoothPositionState,
                baseStyle = baseStyle,
                accent = accent,
                forceLit = isPastLine,
                keyToken = "${line.timeMs}_${idx}_${word.text}"
            )
        }
    }
}

@Composable
private fun AppleMusicGlowWordToken(
    word: LyricWord,
    smoothPositionState: State<Long>,
    baseStyle: TextStyle,
    accent: Color,
    forceLit: Boolean,
    keyToken: String
) {
    var wordWidthPx by remember(keyToken) { mutableFloatStateOf(0f) }

    val rawProgress by remember(keyToken, word.startMs, word.endMs, forceLit) {
        derivedStateOf {
            if (forceLit) 1f
            else {
                val posMs = smoothPositionState.value
                when {
                    posMs <= word.startMs -> 0f
                    posMs >= word.endMs -> 1f
                    else -> {
                        val span = (word.endMs - word.startMs).coerceAtLeast(1L).toFloat()
                        val raw = ((posMs - word.startMs).toFloat() / span).coerceIn(0f, 1f)
                        val quantized = (raw * 60f).toInt() / 60f
                        quantized.coerceIn(0.005f, 0.995f)
                    }
                }
            }
        }
    }

    val isCurrentlySinging = rawProgress > 0.001f && rawProgress < 0.999f
    val liftCurve = if (isCurrentlySinging) sin(rawProgress * PI).toFloat() else 0f

    val dimColor = Color.White.copy(alpha = 0.34f)
    val litColor = Color.White.copy(alpha = 0.98f)
    val glowEdgeColor = remember(accent) { lerp(Color.White, accent, 0.24f).copy(alpha = 0.94f) }
    val activeAuraColor = remember(accent) { lerp(Color.White, accent, 0.48f) }

    val styled = when {
        rawProgress <= 0.001f -> baseStyle.copy(color = dimColor)
        rawProgress >= 0.999f -> baseStyle.copy(
            color = litColor,
            shadow = Shadow(
                color = accent.copy(alpha = 0.44f),
                blurRadius = 18f
            )
        )
        else -> {
            val width = wordWidthPx.coerceAtLeast(1f)
            val feather = 0.28f
            val sweepCenter = rawProgress * (1f + feather) - (feather * 0.5f)
            val stopLitEnd = (sweepCenter - feather * 0.55f).coerceIn(0f, 1f)
            val stopEdgeMid = sweepCenter.coerceIn(stopLitEnd, 1f)
            val stopDimStart = (sweepCenter + feather * 0.55f).coerceIn(stopEdgeMid, 1f)

            val sweepBrush = Brush.horizontalGradient(
                0f to litColor,
                stopLitEnd to litColor,
                stopEdgeMid to glowEdgeColor,
                stopDimStart to dimColor,
                1f to dimColor,
                startX = 0f,
                endX = width
            )
            baseStyle.copy(
                brush = sweepBrush,
                shadow = Shadow(
                    color = activeAuraColor.copy(alpha = 0.48f + 0.30f * liftCurve),
                    blurRadius = 22f
                )
            )
        }
    }

    Text(
        text = word.text,
        style = styled,
        maxLines = 1,
        softWrap = false,
        modifier = Modifier
            .onSizeChanged { sz ->
                if (sz.width > 0) wordWidthPx = sz.width.toFloat()
            }
            .graphicsLayer {
                if (liftCurve > 0.001f) {
                    translationY = -2.2.dp.toPx() * liftCurve
                    val scale = 1f + (0.032f * liftCurve)
                    scaleX = scale
                    scaleY = scale
                    transformOrigin = TransformOrigin(0.5f, 0.72f)
                }
            }
    )
}

/**
 * Single-line progressive Apple Music glowing lyric renderer for the compact Now Playing inline
 * lyric preview. Maps the active line's word-level timing spans proportionally to horizontal pixels
 * so the wipe follows the exact prosody rhythm while respecting `maxLines = 1` + ellipsis.
 */
@Composable
fun ProgressiveSingleLineLyricText(
    line: LyricsLine,
    smoothPositionState: State<Long>,
    accent: Color,
    modifier: Modifier = Modifier
) {
    var renderedWidthPx by remember(line.timeMs, line.text) { mutableFloatStateOf(0f) }

    val wordCharBounds = remember(line) {
        computeWordCharacterBounds(line)
    }

    val lineProgress by remember(line, wordCharBounds) {
        derivedStateOf {
            val posMs = smoothPositionState.value
            val raw = computeProsodyLineProgress(
                line = line,
                wordCharBounds = wordCharBounds,
                posMs = posMs
            )
            when {
                raw <= 0.002f -> 0f
                raw >= 0.998f -> 1f
                else -> ((raw * 80f).toInt() / 80f).coerceIn(0.005f, 0.995f)
            }
        }
    }

    val baseStyle = MaterialTheme.typography.bodyMedium.copy(
        fontSize = 14.5.sp,
        fontWeight = FontWeight.SemiBold
    )
    val dimColor = Color.White.copy(alpha = 0.42f)
    val litColor = Color.White.copy(alpha = 0.98f)
    val glowEdgeColor = remember(accent) { lerp(Color.White, accent, 0.25f).copy(alpha = 0.95f) }

    val styled = when {
        lineProgress <= 0.002f -> baseStyle.copy(color = dimColor)
        lineProgress >= 0.998f -> baseStyle.copy(
            color = litColor,
            shadow = Shadow(
                color = accent.copy(alpha = 0.42f),
                blurRadius = 12f
            )
        )
        else -> {
            val width = renderedWidthPx.coerceAtLeast(1f)
            val feather = 0.14f
            val sweepCenter = lineProgress * (1f + feather) - (feather * 0.5f)
            val stopLitEnd = (sweepCenter - feather * 0.5f).coerceIn(0f, 1f)
            val stopEdgeMid = sweepCenter.coerceIn(stopLitEnd, 1f)
            val stopDimStart = (sweepCenter + feather * 0.5f).coerceIn(stopEdgeMid, 1f)

            val brush = Brush.horizontalGradient(
                0f to litColor,
                stopLitEnd to litColor,
                stopEdgeMid to glowEdgeColor,
                stopDimStart to dimColor,
                1f to dimColor,
                startX = 0f,
                endX = width
            )
            baseStyle.copy(
                brush = brush,
                shadow = Shadow(
                    color = accent.copy(alpha = 0.46f),
                    blurRadius = 14f
                )
            )
        }
    }

    Text(
        text = line.text,
        style = styled,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        onTextLayout = { layout ->
            if (layout.lineCount > 0) {
                val w = layout.getLineRight(0) - layout.getLineLeft(0)
                if (w > 1f) renderedWidthPx = w
            }
        },
        modifier = modifier
    )
}

/**
 * Subtle Apple Music-style 3-dot breathing instrumental interlude indicator shown during long
 * pauses (> 2.2s) between sung phrases.
 */
@Composable
fun AppleMusicInterludeDots(
    progress: Float,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val clamped = progress.coerceIn(0f, 1f)
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.padding(top = 10.dp, bottom = 2.dp)
    ) {
        for (dotIndex in 0 until 3) {
            val dotStart = dotIndex / 3f
            val dotEnd = (dotIndex + 1) / 3f
            val localP = ((clamped - dotStart) / (dotEnd - dotStart)).coerceIn(0f, 1f)
            val dotAlpha = 0.24f + (0.72f * localP)
            val dotScale = 0.85f + (0.25f * sin(localP * PI).toFloat())
            val dotColor = if (localP > 0.1f) {
                lerp(Color.White, accent, 0.22f).copy(alpha = dotAlpha)
            } else {
                Color.White.copy(alpha = dotAlpha)
            }
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .graphicsLayer {
                        scaleX = dotScale
                        scaleY = dotScale
                    }
                    .clip(CircleShape)
                    .background(dotColor)
            )
        }
    }
}

private data class WordCharSpan(
    val word: LyricWord,
    val startFraction: Float,
    val endFraction: Float
)

private fun computeWordCharacterBounds(line: LyricsLine): List<WordCharSpan> {
    if (line.words.isEmpty() || line.text.isBlank()) return emptyList()
    val totalChars = line.text.length.coerceAtLeast(1).toFloat()
    val result = ArrayList<WordCharSpan>(line.words.size)
    var searchCursor = 0
    for (w in line.words) {
        val found = line.text.indexOf(w.text, startIndex = searchCursor)
        val startIdx = if (found >= 0) found else searchCursor
        val endIdx = (startIdx + w.text.length).coerceAtMost(line.text.length)
        searchCursor = (endIdx + 1).coerceAtMost(line.text.length)
        result.add(
            WordCharSpan(
                word = w,
                startFraction = (startIdx / totalChars).coerceIn(0f, 1f),
                endFraction = (endIdx / totalChars).coerceIn(0f, 1f)
            )
        )
    }
    return result
}

private fun computeProsodyLineProgress(
    line: LyricsLine,
    wordCharBounds: List<WordCharSpan>,
    posMs: Long
): Float {
    if (wordCharBounds.isEmpty()) {
        val end = if (line.endTimeMs > line.timeMs) line.endTimeMs else line.timeMs + 2800L
        return ((posMs - line.timeMs).toFloat() / (end - line.timeMs).coerceAtLeast(1L).toFloat())
            .coerceIn(0f, 1f)
    }

    val firstWord = wordCharBounds.first()
    if (posMs <= firstWord.word.startMs) return 0f

    val lastWord = wordCharBounds.last()
    if (posMs >= lastWord.word.endMs) return 1f

    for (i in wordCharBounds.indices) {
        val span = wordCharBounds[i]
        if (posMs in span.word.startMs..span.word.endMs) {
            val wDur = (span.word.endMs - span.word.startMs).coerceAtLeast(1L).toFloat()
            val localP = ((posMs - span.word.startMs).toFloat() / wDur).coerceIn(0f, 1f)
            return span.startFraction + (span.endFraction - span.startFraction) * localP
        }
        val nextSpan = wordCharBounds.getOrNull(i + 1)
        if (nextSpan != null && posMs > span.word.endMs && posMs < nextSpan.word.startMs) {
            return span.endFraction
        }
    }
    return 1f
}
