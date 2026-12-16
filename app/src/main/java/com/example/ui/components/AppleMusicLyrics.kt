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
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.LyricsLine
import com.example.model.LyricsState
import com.example.model.Track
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
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.fillMaxSize()) {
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
                    accent = accent,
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
                        Text(
                            text = lyricsState.text,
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

@Composable
private fun AppleMusicSyncedLyricsList(
    lines: List<LyricsLine>,
    sourceLabel: String,
    positionMs: Long,
    accent: Color,
    onSeekTo: (Long) -> Unit
) {
    val listState = rememberLazyListState()
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    var viewportHeightPx by remember { mutableIntStateOf(0) }
    var isUserBrowsing by remember { mutableStateOf(false) }

    val activeIndex = remember(lines, positionMs) {
        lines.indexOfLast { it.timeMs <= positionMs + 240L }.coerceAtLeast(0)
    }

    // Track manual scrolling so Apple Music temporarily clears blur while user reads ahead
    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress) {
            isUserBrowsing = true
        } else if (isUserBrowsing) {
            delay(2600L)
            isUserBrowsing = false
        }
    }

    // Smoothly float the active lyric line into the upper-third Apple Music focal zone
    LaunchedEffect(activeIndex, isUserBrowsing, viewportHeightPx) {
        if (!isUserBrowsing && lines.isNotEmpty() && viewportHeightPx > 0) {
            val focalOffset = -(viewportHeightPx * 0.28f).toInt()
            listState.animateScrollToItem(
                index = activeIndex,
                scrollOffset = focalOffset
            )
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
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
                verticalArrangement = Arrangement.spacedBy(18.dp),
                contentPadding = PaddingValues(top = 36.dp, bottom = 140.dp),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .onSizeChanged { viewportHeightPx = it.height }
                    .verticalEdgeFadeMask()
            ) {
                itemsIndexed(lines, key = { idx, line -> "${idx}_${line.timeMs}" }) { index, line ->
                    val distance = abs(index - activeIndex)
                    val isCurrent = distance == 0
                    val isPast = index < activeIndex

                    val targetAlpha = when {
                        isUserBrowsing -> if (isCurrent) 1.0f else 0.72f
                        isCurrent -> 1.0f
                        distance == 1 -> if (isPast) 0.30f else 0.48f
                        distance == 2 -> if (isPast) 0.18f else 0.28f
                        else -> 0.14f
                    }

                    val targetBlur = when {
                        isUserBrowsing -> 0.dp
                        isCurrent -> 0.dp
                        distance == 1 -> 1.4.dp
                        distance == 2 -> 2.6.dp
                        else -> 3.8.dp
                    }

                    val targetScale = when {
                        isCurrent -> 1.04f
                        distance == 1 -> 0.99f
                        else -> 0.96f
                    }

                    val animatedAlpha by animateFloatAsState(
                        targetValue = targetAlpha,
                        animationSpec = tween(durationMillis = 320),
                        label = "apple_lyric_alpha"
                    )
                    val animatedBlur by animateDpAsState(
                        targetValue = targetBlur,
                        animationSpec = tween(durationMillis = 320),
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
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                isUserBrowsing = false
                                onSeekTo(line.timeMs)
                            }
                            .padding(horizontal = 4.dp, vertical = 6.dp)
                            .testTag("lyric_line_$index"),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Text(
                            text = line.text,
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 26.sp,
                                lineHeight = 35.sp,
                                letterSpacing = (-0.4).sp,
                                shadow = if (isCurrent) {
                                    Shadow(
                                        color = accent.copy(alpha = 0.65f),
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
                            val focalOffset = -(viewportHeightPx * 0.28f).toInt()
                            listState.animateScrollToItem(activeIndex, focalOffset)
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
                0.09f to Color.Black,
                0.84f to Color.Black,
                1.0f to Color.Transparent
            ),
            blendMode = BlendMode.DstIn
        )
    }
