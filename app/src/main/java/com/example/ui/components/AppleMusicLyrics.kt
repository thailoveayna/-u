package com.example.ui.components

import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.LyricsRomanizer
import com.example.model.LyricsLine
import com.example.model.LyricsState
import com.example.model.Track
import com.example.ui.theme.AuraChampagne
import com.example.ui.theme.AuraCyan
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Compact Apple Music-inspired live synced lyrics ribbon embedded directly inside the main
 * Now Playing player view. Shows the glowing active lyric + softly blurred next line and
 * expands smoothly into full-screen Apple Music Lyrics on tap.
 */
@Composable
fun LiveLyricsRibbon(
    lyricsState: LyricsState,
    positionMs: Long,
    accent: Color,
    onExpandLyrics: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shouldShow = when (lyricsState) {
        is LyricsState.Synced -> lyricsState.lines.isNotEmpty()
        is LyricsState.Plain -> lyricsState.text.isNotBlank()
        LyricsState.Loading -> true
        else -> false
    }

    AnimatedVisibility(
        visible = shouldShow,
        enter = fadeIn(tween(260)) + slideInVertically(tween(280)) { it / 4 },
        exit = fadeOut(tween(200)),
        modifier = modifier
    ) {
        val shape = RoundedCornerShape(18.dp)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 62.dp)
                .clip(shape)
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.10f),
                            accent.copy(alpha = 0.14f),
                            Color(0x30080A12)
                        )
                    )
                )
                .border(0.75.dp, Color.White.copy(alpha = 0.20f), shape)
                .tactilePressScale(
                    pressedScale = 0.98f,
                    enableHaptic = true,
                    onClick = onExpandLyrics
                )
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .testTag("inline_live_lyrics_card")
        ) {
            when (lyricsState) {
                LyricsState.Loading -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp)
                    ) {
                        CircularProgressIndicator(
                            color = Color.White.copy(alpha = 0.78f),
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.lyrics_loading),
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.72f)
                        )
                    }
                }

                is LyricsState.Synced -> {
                    val lines = lyricsState.lines
                    val activeIndex = remember(lines, positionMs) {
                        lines.indexOfLast { it.timeMs <= positionMs + 240L }.coerceAtLeast(0)
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        AnimatedContent(
                            targetState = activeIndex,
                            transitionSpec = {
                                (slideInVertically(
                                    animationSpec = spring(
                                        dampingRatio = 0.86f,
                                        stiffness = Spring.StiffnessMediumLow
                                    )
                                ) { it / 2 } + fadeIn(tween(220))) togetherWith
                                    (slideOutVertically(tween(180)) { -it / 2 } + fadeOut(tween(150)))
                            },
                            label = "inline_live_lyric_line",
                            modifier = Modifier.weight(1f)
                        ) { idx ->
                            val currentText = lines.getOrNull(idx)?.text.orEmpty()
                            val nextText = lines.getOrNull(idx + 1)?.text
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    text = currentText,
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.5.sp,
                                        lineHeight = 20.sp,
                                        shadow = Shadow(
                                            color = accent.copy(alpha = 0.55f),
                                            blurRadius = 14f
                                        )
                                    ),
                                    color = Color.White,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (!nextText.isNullOrBlank()) {
                                    Text(
                                        text = nextText,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontWeight = FontWeight.Medium,
                                            fontSize = 13.sp,
                                            lineHeight = 17.sp
                                        ),
                                        color = Color.White.copy(alpha = 0.46f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.then(
                                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                                Modifier.blur(1.dp)
                                            } else {
                                                Modifier
                                            }
                                        )
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.width(10.dp))

                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.OpenInFull,
                                contentDescription = stringResource(R.string.lyrics_expand_cd),
                                tint = Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }

                is LyricsState.Plain -> {
                    val previewLines = remember(lyricsState.text) {
                        lyricsState.text.lineSequence()
                            .map { it.trim() }
                            .filter { it.isNotEmpty() }
                            .take(2)
                            .toList()
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = previewLines.firstOrNull().orEmpty(),
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.5.sp
                                ),
                                color = Color.White.copy(alpha = 0.94f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = previewLines.getOrNull(1) ?: stringResource(R.string.lyrics_plain_hint),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.56f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Icon(
                            imageVector = Icons.Default.OpenInFull,
                            contentDescription = stringResource(R.string.lyrics_expand_cd),
                            tint = Color.White.copy(alpha = 0.82f),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                else -> Unit
            }
        }
    }
}

/**
 * Full-screen Apple Music Lyrics stage with glowing active line, distance-based optical depth blur
 * for inactive lines, automatic un-blur while manually browsing, soft top/bottom edge fade masks,
 * and tap-any-line haptic seeking.
 */
@Composable
fun AppleMusicLyricsStage(
    track: Track,
    lyricsState: LyricsState,
    positionMs: Long,
    accent: Color,
    onSeekTo: (Long) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    isPlaying: Boolean = true,
    isBuffering: Boolean = false,
    playbackSpeed: Float = 1.0f,
    isTapSyncMode: Boolean = false,
    onSyncLineAt: ((Long) -> Unit)? = null,
    showRomanization: Boolean = false,
    onToggleRomanization: ((Boolean) -> Unit)? = null,
    onFindOtherLyrics: (() -> Unit)? = null,
    singEnabled: Boolean = false,
    singVocalLevel: Float = 1.0f,
    onToggleSing: (() -> Unit)? = null,
    onSingVocalLevelChange: ((Float) -> Unit)? = null
) {
    Column(modifier = modifier.fillMaxSize()) {
        if (onFindOtherLyrics != null || onToggleRomanization != null || onToggleSing != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onFindOtherLyrics != null) {
                    Row(
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color.White.copy(alpha = 0.10f))
                            .border(0.75.dp, AuraCyan.copy(alpha = 0.48f), RoundedCornerShape(50))
                            .clickable(onClick = onFindOtherLyrics)
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .testTag("lyrics_find_other_button"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                            tint = AuraCyan,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = stringResource(R.string.v29_find_other_lyrics),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
                if (onToggleRomanization != null) {
                    Row(
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(RoundedCornerShape(50))
                            .background(if (showRomanization) AuraCyan.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.08f))
                            .border(
                                0.75.dp,
                                if (showRomanization) AuraCyan.copy(alpha = 0.80f) else Color.White.copy(alpha = 0.20f),
                                RoundedCornerShape(50)
                            )
                            .clickable { onToggleRomanization(!showRomanization) }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .testTag("lyrics_romanize_toggle"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Translate,
                            contentDescription = null,
                            tint = if (showRomanization) AuraCyan else Color.White.copy(alpha = 0.78f),
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = stringResource(R.string.v29_romanize_short),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (showRomanization) AuraCyan else Color.White.copy(alpha = 0.86f),
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
                if (onToggleSing != null) {
                    Row(
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(RoundedCornerShape(50))
                            .background(if (singEnabled) AuraChampagne.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.08f))
                            .border(
                                0.75.dp,
                                if (singEnabled) AuraChampagne.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.20f),
                                RoundedCornerShape(50)
                            )
                            .clickable(onClick = onToggleSing)
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .testTag("apple_sing_toggle_pill"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Mic,
                            contentDescription = stringResource(R.string.apple_sing_label),
                            tint = if (singEnabled) AuraChampagne else Color.White.copy(alpha = 0.82f),
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = if (singEnabled) {
                                "${stringResource(R.string.apple_sing_label)} ${(singVocalLevel.coerceIn(0f, 1f) * 100f).toInt()}%"
                            } else {
                                stringResource(R.string.apple_sing_label)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (singEnabled) AuraChampagne else Color.White.copy(alpha = 0.86f),
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = singEnabled && onSingVocalLevelChange != null,
            enter = fadeIn(tween(220)),
            exit = fadeOut(tween(180))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.White.copy(alpha = 0.09f))
                    .border(0.75.dp, AuraChampagne.copy(alpha = 0.40f), RoundedCornerShape(16.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .testTag("apple_sing_slider_container")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.apple_sing_vocal_volume),
                        style = MaterialTheme.typography.labelSmall,
                        color = AuraChampagne,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "${(singVocalLevel.coerceIn(0f, 1f) * 100f).toInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.88f),
                        fontWeight = FontWeight.Bold
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.MicOff,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.65f),
                        modifier = Modifier.size(16.dp)
                    )
                    Slider(
                        value = singVocalLevel.coerceIn(0f, 1f),
                        onValueChange = { onSingVocalLevelChange?.invoke(it) },
                        valueRange = 0f..1f,
                        colors = SliderDefaults.colors(
                            thumbColor = AuraChampagne,
                            activeTrackColor = AuraChampagne,
                            inactiveTrackColor = Color.White.copy(alpha = 0.22f)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(28.dp)
                            .testTag("apple_sing_vocal_slider")
                    )
                    Icon(
                        imageVector = Icons.Default.Mic,
                        contentDescription = null,
                        tint = AuraChampagne,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (lyricsState) {
                LyricsState.Idle, LyricsState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = Color.White, strokeWidth = 2.6.dp)
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = stringResource(R.string.lyrics_loading),
                                color = Color.White.copy(alpha = 0.78f),
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }

                is LyricsState.Synced -> {
                    AppleMusicSyncedLyricsList(
                        lines = lyricsState.lines,
                        sourceLabel = lyricsState.source,
                        positionMs = positionMs,
                        isPlaying = isPlaying,
                        isBuffering = isBuffering,
                        playbackSpeed = playbackSpeed,
                        accent = accent,
                        isTapSyncMode = isTapSyncMode,
                        showRomanization = showRomanization,
                        onSyncLineAt = onSyncLineAt,
                        onSeekTo = onSeekTo
                    )
                }

                is LyricsState.Plain -> {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(bottom = 8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Lyrics,
                                contentDescription = null,
                                tint = AuraCyan.copy(alpha = 0.85f),
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "${track.title} • ${lyricsState.source}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.62f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .verticalEdgeFadeMask()
                        ) {
                            val renderedPlain = remember(lyricsState.text, showRomanization) {
                                if (!showRomanization) {
                                    lyricsState.text
                                } else {
                                    lyricsState.text.lineSequence().joinToString("\n") { line ->
                                        if (LyricsRomanizer.needsRomanization(line)) {
                                            "$line\n${LyricsRomanizer.romanize(line)}"
                                        } else {
                                            line
                                        }
                                    }
                                }
                            }
                            Text(
                                text = renderedPlain,
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontSize = 23.sp,
                                    lineHeight = 36.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = Color.White.copy(alpha = 0.92f),
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState())
                                    .padding(top = 18.dp, bottom = 64.dp)
                            )
                        }
                    }
                }

                LyricsState.Unavailable -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(horizontal = 24.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Lyrics,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.45f),
                                modifier = Modifier.size(48.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = stringResource(R.string.empty_lyrics),
                                color = Color.White.copy(alpha = 0.74f),
                                style = MaterialTheme.typography.bodyLarge,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            TextButton(
                                onClick = onRetry,
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("retry_lyrics_button")
                            ) {
                                Text(
                                    text = stringResource(R.string.lyrics_retry),
                                    color = AuraCyan,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppleMusicSyncedLyricsList(
    lines: List<LyricsLine>,
    sourceLabel: String,
    positionMs: Long,
    isPlaying: Boolean,
    isBuffering: Boolean,
    playbackSpeed: Float,
    accent: Color,
    isTapSyncMode: Boolean,
    showRomanization: Boolean,
    onSyncLineAt: ((Long) -> Unit)?,
    onSeekTo: (Long) -> Unit
) {
    val listState = rememberLazyListState()
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    var viewportHeightPx by remember { mutableIntStateOf(0) }
    var isUserBrowsing by remember(lines) { mutableStateOf(false) }
    var userScrollToken by remember(lines) { mutableIntStateOf(0) }
    var hasInitialCentered by remember(lines) { mutableStateOf(false) }

    val smoothPositionState = rememberSmoothLyricPositionMs(
        positionMs = positionMs,
        isPlaying = isPlaying,
        isBuffering = isBuffering,
        playbackSpeed = playbackSpeed
    )

    val activeIndex by remember(lines) {
        derivedStateOf {
            lines.indexOfLast { it.timeMs <= smoothPositionState.value + 70L }.coerceAtLeast(0)
        }
    }

    // Detect ONLY physical finger dragging / user-initiated scroll — NEVER programmatic auto-scroll
    val isUserDragging by listState.interactionSource.collectIsDraggedAsState()
    val userScrollDetector = remember(lines) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && abs(available.y) > 0.5f) {
                    isUserBrowsing = true
                    userScrollToken++
                }
                return Offset.Zero
            }
        }
    }

    LaunchedEffect(isUserDragging, userScrollToken) {
        if (isUserDragging) {
            isUserBrowsing = true
        } else if (isUserBrowsing) {
            delay(2800L)
            if (!isUserDragging) {
                isUserBrowsing = false
            }
        }
    }

    // Symmetric half-viewport padding ensures line #0 AND the final line can sit dead-center
    val halfViewportDp = remember(viewportHeightPx, density) {
        if (viewportHeightPx > 0) {
            with(density) { (viewportHeightPx / 2f).toDp() }
        } else {
            180.dp
        }
    }
    val estimatedLineHalfPx = remember(density) { with(density) { 26.dp.roundToPx() } }

    suspend fun scrollActiveLineToDeadCenter(targetIndex: Int, animate: Boolean) {
        if (lines.isEmpty() || viewportHeightPx <= 0) return
        val safeIndex = targetIndex.coerceIn(0, lines.lastIndex)
        val measuredHeight = listState.layoutInfo.visibleItemsInfo
            .firstOrNull { it.index == safeIndex }
            ?.size
        // With top padding == viewportHeight / 2, scrollOffset == itemHeight / 2 places the item's
        // vertical midpoint at exact viewportHeight / 2.
        val centerOffsetPx = ((measuredHeight?.div(2)) ?: estimatedLineHalfPx).coerceAtLeast(0)
        if (animate) {
            listState.animateScrollToItem(index = safeIndex, scrollOffset = centerOffsetPx)
        } else {
            listState.scrollToItem(index = safeIndex, scrollOffset = centerOffsetPx)
        }
        // Refine once laid out if a multi-line lyric wrapped taller than the initial estimate
        if (measuredHeight == null) {
            val postHeight = listState.layoutInfo.visibleItemsInfo
                .firstOrNull { it.index == safeIndex }
                ?.size
            if (postHeight != null) {
                val refinedOffset = (postHeight / 2).coerceAtLeast(0)
                if (abs(refinedOffset - centerOffsetPx) > 8) {
                    if (animate) {
                        listState.animateScrollToItem(index = safeIndex, scrollOffset = refinedOffset)
                    } else {
                        listState.scrollToItem(index = safeIndex, scrollOffset = refinedOffset)
                    }
                }
            }
        }
    }

    // Lock the active lyric dead-center whenever the line advances or viewport initializes
    LaunchedEffect(activeIndex, isUserBrowsing, viewportHeightPx, lines) {
        if (!isUserBrowsing && lines.isNotEmpty() && viewportHeightPx > 0) {
            val animate = hasInitialCentered
            scrollActiveLineToDeadCenter(targetIndex = activeIndex, animate = animate)
            hasInitialCentered = true
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            AnimatedVisibility(
                visible = isTapSyncMode,
                enter = fadeIn(tween(180)) + slideInVertically(tween(200)) { -it / 2 },
                exit = fadeOut(tween(150)) + slideOutVertically(tween(150)) { -it / 2 }
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(KtvNeonMagenta.copy(alpha = 0.24f))
                        .border(1.dp, KtvNeonMagenta.copy(alpha = 0.80f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .testTag("lyrics_tap_sync_banner")
                ) {
                    Icon(
                        imageVector = Icons.Default.MyLocation,
                        contentDescription = null,
                        tint = KtvStageCyan,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = stringResource(R.string.karaoke_tap_sync_banner),
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(bottom = 6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Lyrics,
                    contentDescription = null,
                    tint = AuraCyan.copy(alpha = 0.90f),
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = "${stringResource(R.string.lyrics_synced_badge)} • $sourceLabel",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.58f)
                )
            }

            LazyColumn(
                state = listState,
                verticalArrangement = Arrangement.spacedBy(20.dp),
                contentPadding = PaddingValues(top = halfViewportDp, bottom = halfViewportDp),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .nestedScroll(userScrollDetector)
                    .onSizeChanged { viewportHeightPx = it.height }
                    .verticalEdgeFadeMask()
            ) {
                itemsIndexed(lines, key = { idx, line -> "${idx}_${line.timeMs}" }) { index, line ->
                    val distance = abs(index - activeIndex)
                    val isCurrent = distance == 0
                    val isPast = index < activeIndex

                    val targetAlpha = when {
                        isTapSyncMode -> if (isCurrent) 1.0f else 0.82f
                        isUserBrowsing -> if (isCurrent) 1.0f else 0.72f
                        isCurrent -> 1.0f
                        distance == 1 -> if (isPast) 0.30f else 0.48f
                        distance == 2 -> if (isPast) 0.18f else 0.28f
                        else -> 0.13f
                    }

                    val targetBlur = when {
                        isTapSyncMode || isUserBrowsing -> 0.dp
                        isCurrent -> 0.dp
                        distance == 1 -> 1.5.dp
                        distance == 2 -> 2.8.dp
                        else -> 4.0.dp
                    }

                    val targetScale = when {
                        isCurrent -> 1.04f
                        distance == 1 -> 0.985f
                        else -> 0.955f
                    }

                    val animatedAlpha by animateFloatAsState(
                        targetValue = targetAlpha,
                        animationSpec = tween(durationMillis = 340),
                        label = "apple_lyric_alpha"
                    )
                    val animatedBlur by animateDpAsState(
                        targetValue = targetBlur,
                        animationSpec = tween(durationMillis = 340),
                        label = "apple_lyric_blur"
                    )
                    val animatedScale by animateFloatAsState(
                        targetValue = targetScale,
                        animationSpec = spring(
                            dampingRatio = 0.82f,
                            stiffness = Spring.StiffnessMediumLow
                        ),
                        label = "apple_lyric_scale"
                    )
                    val animatedGlowAlpha by animateFloatAsState(
                        targetValue = if (isCurrent) 0.70f else 0f,
                        animationSpec = tween(durationMillis = 340),
                        label = "apple_lyric_glow"
                    )

                    val blurModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && animatedBlur > 0.1.dp) {
                        Modifier.blur(animatedBlur)
                    } else {
                        Modifier
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .then(
                                if (isTapSyncMode) {
                                    Modifier
                                        .background(Color.White.copy(alpha = if (isCurrent) 0.12f else 0.05f))
                                        .border(
                                            0.75.dp,
                                            KtvStageCyan.copy(alpha = if (isCurrent) 0.65f else 0.22f),
                                            RoundedCornerShape(14.dp)
                                        )
                                } else {
                                    Modifier
                                }
                            )
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                isUserBrowsing = false
                                if (isTapSyncMode && onSyncLineAt != null) {
                                    onSyncLineAt(line.timeMs)
                                } else {
                                    onSeekTo(line.timeMs)
                                }
                            }
                            .padding(horizontal = if (isTapSyncMode) 10.dp else 4.dp, vertical = 6.dp)
                            .testTag("lyric_line_$index"),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (isCurrent) {
                            val nextLineTime = lines.getOrNull(index + 1)?.timeMs
                            val hasInterludeGap = nextLineTime != null &&
                                line.endTimeMs > 0L &&
                                (nextLineTime - line.endTimeMs) >= 2400L

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .graphicsLayer {
                                        scaleX = animatedScale
                                        scaleY = animatedScale
                                        transformOrigin = TransformOrigin(0f, 0.5f)
                                    }
                            ) {
                                AppleMusicWordByWordLine(
                                    line = line,
                                    smoothPositionState = smoothPositionState,
                                    accent = accent,
                                    isPastLine = false,
                                    modifier = Modifier.fillMaxWidth()
                                )

                                val romanizedLine = remember(line.text, showRomanization) {
                                    if (showRomanization && LyricsRomanizer.needsRomanization(line.text)) {
                                        LyricsRomanizer.romanize(line.text)
                                    } else null
                                }
                                if (!romanizedLine.isNullOrBlank()) {
                                    Text(
                                        text = romanizedLine,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontWeight = FontWeight.Medium,
                                            fontSize = 15.sp
                                        ),
                                        color = AuraCyan.copy(alpha = 0.90f),
                                        modifier = Modifier.padding(top = 4.dp)
                                    )
                                }

                                if (hasInterludeGap && nextLineTime != null) {
                                    val livePos = smoothPositionState.value
                                    val showDots = livePos > line.endTimeMs + 250L && livePos < nextLineTime - 120L
                                    AnimatedVisibility(
                                        visible = showDots,
                                        enter = fadeIn(tween(280)),
                                        exit = fadeOut(tween(200))
                                    ) {
                                        val gapSpan = (nextLineTime - line.endTimeMs).coerceAtLeast(1L).toFloat()
                                        val dotProgress = ((livePos - line.endTimeMs).toFloat() / gapSpan).coerceIn(0f, 1f)
                                        AppleMusicInterludeDots(
                                            progress = dotProgress,
                                            accent = accent
                                        )
                                    }
                                }
                            }
                        } else {
                            Text(
                                text = line.text,
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 26.sp,
                                    lineHeight = 35.sp,
                                    letterSpacing = (-0.4).sp,
                                    shadow = if (animatedGlowAlpha > 0.02f) {
                                        Shadow(
                                            color = accent.copy(alpha = animatedGlowAlpha),
                                            blurRadius = 22f
                                        )
                                    } else {
                                        null
                                    }
                                ),
                                color = Color.White.copy(alpha = animatedAlpha),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .graphicsLayer {
                                        scaleX = animatedScale
                                        scaleY = animatedScale
                                        transformOrigin = TransformOrigin(0f, 0.5f)
                                    }
                                    .then(blurModifier)
                            )
                        }
                    }
                }
            }
        }

        // Floating pill to snap back to active lyric when manually scrolling
        AnimatedVisibility(
            visible = isUserBrowsing,
            enter = fadeIn(tween(200)) + slideInVertically(tween(220)) { it / 2 },
            exit = fadeOut(tween(180)) + slideOutVertically(tween(180)) { it / 2 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color(0xCC141824))
                    .border(0.85.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(50))
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        isUserBrowsing = false
                        scope.launch {
                            scrollActiveLineToDeadCenter(targetIndex = activeIndex, animate = true)
                        }
                    }
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .testTag("lyrics_snap_to_current_button")
            ) {
                Icon(
                    imageVector = Icons.Default.MyLocation,
                    contentDescription = null,
                    tint = AuraCyan,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.lyrics_back_to_current),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

private fun Modifier.verticalEdgeFadeMask(): Modifier = this
    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    .drawWithContent {
        drawContent()
        drawRect(
            brush = Brush.verticalGradient(
                0.0f to Color.Transparent,
                0.13f to Color.Black,
                0.86f to Color.Black,
                1.0f to Color.Transparent
            ),
            blendMode = BlendMode.DstIn
        )
    }
