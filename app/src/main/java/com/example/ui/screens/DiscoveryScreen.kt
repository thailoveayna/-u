package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.LocalAppLanguage
import com.example.model.MoodCategory
import com.example.model.Track
import com.example.model.formatDuration
import com.example.model.formatDurationMs
import com.example.model.isKaraokeBeat
import com.example.model.localizedLabel
import com.example.player.DiscoveryPreviewState
import com.example.ui.components.KaraokeBeatBadge
import com.example.ui.components.TrackArtwork
import com.example.ui.components.TrackSourceBadge
import com.example.ui.components.tactilePressScale
import com.example.ui.theme.AuraCyan
import com.example.ui.theme.AuraRose
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.viewmodel.DiscoveryDeckState
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.hypot

private enum class DiscoverySwipeDirection { LEFT, RIGHT, UP }

private val StampLikeColor = Color(0xFF34E89E)
private val StampSkipColor = Color(0xFFFF5E7E)
private val StampPlayColor = Color(0xFF7B61FF)

@Composable
fun DiscoveryScreen(
    discoveryState: DiscoveryDeckState,
    previewState: DiscoveryPreviewState,
    accentColor: Color,
    bottomContentPadding: Dp,
    onSelectMood: (MoodCategory) -> Unit,
    onSwipeRightLikeQueue: (Track, String) -> Unit,
    onSwipeLeftSkip: (Track) -> Unit,
    onSwipeUpPlayNow: (Track) -> Unit,
    onUndoSwipe: () -> Unit,
    onReloadDeck: () -> Unit,
    onToggleMute: () -> Unit,
    onTogglePausePreview: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeLanguage = LocalAppLanguage.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current

    val cards = discoveryState.cards
    val topCard = cards.firstOrNull()

    // Shared drag/fling animatables for the active top card so both drag gestures and bottom dock
    // buttons drive the exact same smooth spring card physics.
    val offsetX = remember { Animatable(0f) }
    val offsetY = remember { Animatable(0f) }
    var isFlinging by remember { mutableStateOf(false) }

    // Reset card transform immediately whenever top track ID changes
    LaunchedEffect(topCard?.id) {
        offsetX.snapTo(0f)
        offsetY.snapTo(0f)
        isFlinging = false
    }

    val likedToastTemplate = stringResource(R.string.discover_liked_queued_toast)

    fun triggerAnimatedSwipe(direction: DiscoverySwipeDirection) {
        val current = topCard ?: return
        if (isFlinging) return
        isFlinging = true
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        scope.launch {
            val targetX = when (direction) {
                DiscoverySwipeDirection.RIGHT -> 1250f
                DiscoverySwipeDirection.LEFT -> -1250f
                DiscoverySwipeDirection.UP -> 0f
            }
            val targetY = when (direction) {
                DiscoverySwipeDirection.UP -> -1450f
                else -> 110f
            }
            val xJob = launch {
                offsetX.animateTo(
                    targetValue = targetX,
                    animationSpec = tween(durationMillis = 250, easing = FastOutSlowInEasing)
                )
            }
            val yJob = launch {
                offsetY.animateTo(
                    targetValue = targetY,
                    animationSpec = tween(durationMillis = 250, easing = FastOutSlowInEasing)
                )
            }
            xJob.join()
            yJob.join()
            when (direction) {
                DiscoverySwipeDirection.RIGHT -> {
                    val toast = likedToastTemplate.format(current.title)
                    onSwipeRightLikeQueue(current, toast)
                }
                DiscoverySwipeDirection.LEFT -> onSwipeLeftSkip(current)
                DiscoverySwipeDirection.UP -> onSwipeUpPlayNow(current)
            }
            offsetX.snapTo(0f)
            offsetY.snapTo(0f)
            isFlinging = false
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(bottom = bottomContentPadding),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Header: Discover Title + Session Liked Pill + Reload Button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .padding(start = 18.dp, end = 10.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.discover_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = InkPrimary,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = stringResource(R.string.discover_subtitle),
                    style = MaterialTheme.typography.labelMedium,
                    color = InkSecondary.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (discoveryState.likedSessionCount > 0) {
                val badgeScale by animateFloatAsState(
                    targetValue = 1f,
                    animationSpec = spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium),
                    label = "discover_liked_badge"
                )
                Row(
                    modifier = Modifier
                        .graphicsLayer {
                            scaleX = badgeScale
                            scaleY = badgeScale
                        }
                        .clip(RoundedCornerShape(50))
                        .background(StampLikeColor.copy(alpha = 0.16f))
                        .border(1.dp, StampLikeColor.copy(alpha = 0.55f), RoundedCornerShape(50))
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                        .testTag("discover_liked_counter"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Favorite,
                        contentDescription = null,
                        tint = StampLikeColor,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = stringResource(R.string.discover_liked_count, discoveryState.likedSessionCount),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            IconButton(
                onClick = onReloadDeck,
                modifier = Modifier.testTag("discover_reload_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = stringResource(R.string.discover_reload_deck),
                    tint = Color.White.copy(alpha = 0.88f),
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        // Slim Compact Vibe Filter Strip (30.dp pill inside 48.dp accessible touch target)
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .testTag("discover_mood_bar"),
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items(MoodCategory.entries, key = { it.name }) { mood ->
                val selected = discoveryState.selectedMood == mood
                val pillShape = RoundedCornerShape(50)
                val textColor by animateColorAsState(
                    targetValue = if (selected) Color(0xFF06131C) else Color.White.copy(alpha = 0.88f),
                    animationSpec = tween(180),
                    label = "discover_mood_text"
                )
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(30.dp)
                        .clip(pillShape)
                        .background(if (selected) Color(0xFF8CD3F2) else Color.White.copy(alpha = 0.08f))
                        .border(
                            width = if (selected) 0.9.dp else 0.75.dp,
                            color = if (selected) Color.White.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.16f),
                            shape = pillShape
                        )
                        .tactilePressScale(
                            pressedScale = 0.93f,
                            enableHaptic = true,
                            onClick = { onSelectMood(mood) }
                        )
                        .padding(horizontal = 12.dp)
                        .testTag("discover_mood_${mood.name.lowercase()}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = mood.localizedLabel(activeLanguage),
                        style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
                        color = textColor,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1
                    )
                }
            }
        }

        // Central 3-Layer Interactive Swipe Deck Area
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .widthIn(max = 460.dp)
                .padding(horizontal = 18.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            val dragThresholdX = with(density) { (maxWidth * 0.30f).toPx().coerceAtLeast(190f) }
            val dragThresholdY = with(density) { (maxHeight * 0.22f).toPx().coerceAtLeast(170f) }

            when {
                discoveryState.isLoading && cards.isEmpty() -> {
                    DiscoveryLoadingCard(accentColor = accentColor)
                }

                cards.isEmpty() -> {
                    DiscoveryEmptyDeckCard(
                        accentColor = accentColor,
                        onReload = onReloadDeck
                    )
                }

                else -> {
                    // Normalized 0f..1f progress of top card drag to drive smooth depth promotion of cards beneath
                    val dragMagnitude = (hypot(offsetX.value, offsetY.value) / dragThresholdX).coerceIn(0f, 1f)
                    val visibleStack = cards.take(3)

                    // Render back-to-front so index 0 sits crisply on top
                    for (stackIndex in visibleStack.lastIndex downTo 0) {
                        val cardTrack = visibleStack[stackIndex]
                        val isTop = stackIndex == 0

                        key(cardTrack.id) {
                            if (!isTop) {
                                val baseScale = 1f - (stackIndex * 0.06f)
                                val promotedScale = (baseScale + (dragMagnitude * 0.06f)).coerceAtMost(1f)
                                val baseOffsetDp = stackIndex * 14f
                                val promotedOffsetY = with(density) { (baseOffsetDp - dragMagnitude * 14f).dp.toPx() }
                                val layerAlpha = (1f - (stackIndex * 0.22f) + dragMagnitude * 0.22f).coerceIn(0.45f, 1f)

                                DiscoveryTrackCard(
                                    track = cardTrack,
                                    isTopCard = false,
                                    previewState = previewState,
                                    dragOffsetX = 0f,
                                    dragOffsetY = 0f,
                                    dragThresholdX = dragThresholdX,
                                    dragThresholdY = dragThresholdY,
                                    onToggleMute = {},
                                    onTogglePausePreview = {},
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .graphicsLayer {
                                            scaleX = promotedScale
                                            scaleY = promotedScale
                                            translationY = promotedOffsetY
                                            alpha = layerAlpha
                                        }
                                )
                            } else {
                                DiscoveryTrackCard(
                                    track = cardTrack,
                                    isTopCard = true,
                                    previewState = previewState,
                                    dragOffsetX = offsetX.value,
                                    dragOffsetY = offsetY.value,
                                    dragThresholdX = dragThresholdX,
                                    dragThresholdY = dragThresholdY,
                                    onToggleMute = onToggleMute,
                                    onTogglePausePreview = onTogglePausePreview,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .graphicsLayer {
                                            translationX = offsetX.value
                                            translationY = offsetY.value
                                            rotationZ = (offsetX.value / 24f).coerceIn(-16f, 16f)
                                        }
                                        .pointerInput(cardTrack.id) {
                                            val velocityTracker = VelocityTracker()
                                            detectDragGestures(
                                                onDragStart = {
                                                    velocityTracker.resetTracking()
                                                },
                                                onDragEnd = {
                                                    if (isFlinging) return@detectDragGestures
                                                    val velocity = velocityTracker.calculateVelocity()
                                                    val dx = offsetX.value
                                                    val dy = offsetY.value

                                                    val swipeDir = when {
                                                        (dy < -dragThresholdY || velocity.y < -1250f) &&
                                                            abs(dy) > abs(dx) * 0.9f -> DiscoverySwipeDirection.UP
                                                        dx > dragThresholdX || velocity.x > 1150f -> DiscoverySwipeDirection.RIGHT
                                                        dx < -dragThresholdX || velocity.x < -1150f -> DiscoverySwipeDirection.LEFT
                                                        else -> null
                                                    }

                                                    if (swipeDir != null) {
                                                        triggerAnimatedSwipe(swipeDir)
                                                    } else {
                                                        scope.launch {
                                                            launch {
                                                                offsetX.animateTo(
                                                                    0f,
                                                                    spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium)
                                                                )
                                                            }
                                                            launch {
                                                                offsetY.animateTo(
                                                                    0f,
                                                                    spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium)
                                                                )
                                                            }
                                                        }
                                                    }
                                                },
                                                onDragCancel = {
                                                    if (isFlinging) return@detectDragGestures
                                                    scope.launch {
                                                        launch { offsetX.animateTo(0f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium)) }
                                                        launch { offsetY.animateTo(0f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium)) }
                                                    }
                                                },
                                                onDrag = { change, dragAmount ->
                                                    if (isFlinging) return@detectDragGestures
                                                    change.consume()
                                                    velocityTracker.addPosition(change.uptimeMillis, change.position)
                                                    scope.launch {
                                                        offsetX.snapTo(offsetX.value + dragAmount.x)
                                                        offsetY.snapTo((offsetY.value + dragAmount.y).coerceAtMost(140f))
                                                    }
                                                }
                                            )
                                        }
                                        .testTag("discover_top_card")
                                )
                            }
                        }
                    }
                }
            }
        }

        // Tactile Liquid Glass Action Dock: Undo | Skip ✕ | Play Now ▶ | Like + Queue ♥
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp)
                .padding(horizontal = 24.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            DiscoveryCircleActionButton(
                icon = Icons.Default.Replay,
                contentDescription = stringResource(R.string.discover_undo_cd),
                tint = if (discoveryState.canUndo) Color(0xFFFFD166) else Color.White.copy(alpha = 0.30f),
                borderTint = if (discoveryState.canUndo) Color(0xFFFFD166).copy(alpha = 0.55f) else Color.White.copy(alpha = 0.14f),
                size = 48.dp,
                iconSize = 21.dp,
                enabled = discoveryState.canUndo && !isFlinging,
                testTagName = "discover_undo_button",
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onUndoSwipe()
                }
            )

            DiscoveryCircleActionButton(
                icon = Icons.Default.Close,
                contentDescription = stringResource(R.string.discover_skip_cd),
                tint = StampSkipColor,
                borderTint = StampSkipColor.copy(alpha = 0.62f),
                size = 58.dp,
                iconSize = 28.dp,
                enabled = topCard != null && !isFlinging,
                testTagName = "discover_skip_button",
                onClick = { triggerAnimatedSwipe(DiscoverySwipeDirection.LEFT) }
            )

            DiscoveryCircleActionButton(
                icon = Icons.Default.PlayArrow,
                contentDescription = stringResource(R.string.discover_play_cd),
                tint = Color.White,
                borderTint = AuraCyan.copy(alpha = 0.85f),
                fillBrush = Brush.linearGradient(listOf(StampPlayColor, AuraCyan)),
                size = 54.dp,
                iconSize = 28.dp,
                enabled = topCard != null && !isFlinging,
                testTagName = "discover_play_now_button",
                onClick = { triggerAnimatedSwipe(DiscoverySwipeDirection.UP) }
            )

            DiscoveryCircleActionButton(
                icon = Icons.Filled.Favorite,
                contentDescription = stringResource(R.string.discover_like_cd),
                tint = StampLikeColor,
                borderTint = StampLikeColor.copy(alpha = 0.65f),
                size = 58.dp,
                iconSize = 26.dp,
                enabled = topCard != null && !isFlinging,
                testTagName = "discover_like_button",
                onClick = { triggerAnimatedSwipe(DiscoverySwipeDirection.RIGHT) }
            )
        }
    }
}

@Composable
private fun DiscoveryTrackCard(
    track: Track,
    isTopCard: Boolean,
    previewState: DiscoveryPreviewState,
    dragOffsetX: Float,
    dragOffsetY: Float,
    dragThresholdX: Float,
    dragThresholdY: Float,
    onToggleMute: () -> Unit,
    onTogglePausePreview: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cardShape = RoundedCornerShape(28.dp)
    val isThisCardPreviewing = isTopCard && previewState.activeTrackId == track.id
    val likeAlpha = (dragOffsetX / dragThresholdX).coerceIn(0f, 1f)
    val skipAlpha = (-dragOffsetX / dragThresholdX).coerceIn(0f, 1f)
    val playAlpha = if (dragOffsetY < 0f && abs(dragOffsetY) > abs(dragOffsetX) * 0.7f) {
        (-dragOffsetY / dragThresholdY).coerceIn(0f, 1f)
    } else 0f

    val borderAccent = when {
        likeAlpha > 0.12f -> StampLikeColor.copy(alpha = 0.45f + likeAlpha * 0.50f)
        skipAlpha > 0.12f -> StampSkipColor.copy(alpha = 0.45f + skipAlpha * 0.50f)
        playAlpha > 0.12f -> AuraCyan.copy(alpha = 0.45f + playAlpha * 0.50f)
        else -> Color.White.copy(alpha = 0.26f)
    }

    Box(
        modifier = modifier
            .clip(cardShape)
            .background(Color(0xFF0E1320))
            .border(1.3.dp, borderAccent, cardShape)
    ) {
        // Full-bleed high-resolution album cover artwork
        TrackArtwork(
            track = track,
            size = 420.dp,
            cornerRadius = 0.dp,
            isHero = true,
            modifier = Modifier.fillMaxSize()
        )

        // Top subtle vignette for crisp chorus badge readability
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(110.dp)
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Black.copy(alpha = 0.62f), Color.Transparent)
                    )
                )
        )

        // Bottom atmospheric dark scrim for crisp title, artist & chorus progress bar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.50f)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to Color.Transparent,
                            0.42f to Color(0xB8070A12),
                            0.78f to Color(0xEB050810),
                            1.0f to Color(0xFA04060C)
                        )
                    )
                )
        )

        // Top Overlay Row: Interactive Chorus Preview Pill + Mute Toggle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(horizontal = 14.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isTopCard) {
                ChorusPreviewStatusPill(
                    previewState = previewState,
                    isActiveForCard = isThisCardPreviewing,
                    onClick = onTogglePausePreview
                )

                IconButton(
                    onClick = onToggleMute,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.42f))
                        .border(0.9.dp, Color.White.copy(alpha = 0.25f), CircleShape)
                        .testTag("discover_mute_button")
                ) {
                    Icon(
                        imageVector = if (previewState.isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = stringResource(R.string.discover_mute_cd),
                        tint = if (previewState.isMuted) AuraRose else Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        // Drag Stamp Overlays (LIKE + QUEUE / SKIP / PLAY NOW)
        if (likeAlpha > 0.08f) {
            SwipeDecisionStamp(
                label = stringResource(R.string.discover_stamp_like),
                color = StampLikeColor,
                alpha = likeAlpha,
                rotationDeg = -14f,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 22.dp, top = 76.dp)
            )
        }
        if (skipAlpha > 0.08f) {
            SwipeDecisionStamp(
                label = stringResource(R.string.discover_stamp_skip),
                color = StampSkipColor,
                alpha = skipAlpha,
                rotationDeg = 14f,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = 22.dp, top = 76.dp)
            )
        }
        if (playAlpha > 0.08f) {
            SwipeDecisionStamp(
                label = stringResource(R.string.discover_stamp_play),
                color = AuraCyan,
                alpha = playAlpha,
                rotationDeg = 0f,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(bottom = 24.dp)
            )
        }

        // Bottom Track Metadata + Chorus Progress Bar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .padding(start = 20.dp, end = 20.dp, bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                KaraokeBeatBadge(isBeat = track.isKaraokeBeat, compact = false)
                TrackSourceBadge(sourceType = track.sourceType)
                if (!track.vibeBadge.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color.White.copy(alpha = 0.14f))
                            .border(0.75.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(50))
                            .padding(horizontal = 9.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = track.vibeBadge,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
                if (track.durationSec > 0) {
                    Text(
                        text = formatDuration(track.durationSec),
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.72f),
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            val textShadow = Shadow(
                color = Color.Black.copy(alpha = 0.65f),
                offset = Offset(0f, 2f),
                blurRadius = 8f
            )

            Text(
                text = track.title,
                style = MaterialTheme.typography.headlineSmall.copy(shadow = textShadow),
                color = Color.White,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = track.artist,
                style = MaterialTheme.typography.titleMedium.copy(shadow = textShadow),
                color = Color.White.copy(alpha = 0.86f),
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(6.dp))

            // 30-second Chorus Preview Progress Track
            val animatedProgress by animateFloatAsState(
                targetValue = if (isThisCardPreviewing) previewState.progress else 0f,
                animationSpec = tween(durationMillis = 120, easing = LinearEasing),
                label = "discover_chorus_progress"
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.18f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(animatedProgress.coerceIn(0f, 1f))
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(50))
                        .background(
                            Brush.horizontalGradient(listOf(AuraCyan, StampLikeColor))
                        )
                )
            }
        }
    }
}

@Composable
private fun ChorusPreviewStatusPill(
    previewState: DiscoveryPreviewState,
    isActiveForCard: Boolean,
    onClick: () -> Unit
) {
    val pillShape = RoundedCornerShape(50)
    val label = when {
        previewState.isMuted -> stringResource(R.string.discover_muted_badge)
        isActiveForCard && previewState.isBuffering -> stringResource(R.string.discover_loading_preview)
        isActiveForCard && previewState.chorusStartMs > 0L ->
            "${stringResource(R.string.discover_chorus_badge)} · ${formatDurationMs(previewState.chorusStartMs)}"
        else -> stringResource(R.string.discover_chorus_badge)
    }

    Row(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .height(34.dp)
            .clip(pillShape)
            .background(Color.Black.copy(alpha = 0.48f))
            .border(
                width = 0.9.dp,
                color = if (isActiveForCard && previewState.isPlaying && !previewState.isMuted) {
                    AuraCyan.copy(alpha = 0.72f)
                } else {
                    Color.White.copy(alpha = 0.24f)
                },
                shape = pillShape
            )
            .tactilePressScale(pressedScale = 0.94f, enableHaptic = true, onClick = onClick)
            .padding(horizontal = 12.dp)
            .testTag("discover_chorus_pill"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        when {
            isActiveForCard && previewState.isBuffering -> {
                CircularProgressIndicator(
                    color = AuraCyan,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(13.dp)
                )
            }
            isActiveForCard && previewState.isPlaying && !previewState.isMuted -> {
                AnimatedChorusEqualizerBars()
            }
            else -> {
                Icon(
                    imageVector = if (previewState.isPausedByUser) Icons.Default.PlayArrow else Icons.Default.Pause,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(15.dp)
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
            color = Color.White,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
private fun AnimatedChorusEqualizerBars() {
    val transition = rememberInfiniteTransition(label = "chorus_eq")
    val bar1 by transition.animateFloat(
        initialValue = 0.30f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(420, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "bar1"
    )
    val bar2 by transition.animateFloat(
        initialValue = 0.95f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(tween(340, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "bar2"
    )
    val bar3 by transition.animateFloat(
        initialValue = 0.40f,
        targetValue = 0.90f,
        animationSpec = infiniteRepeatable(tween(510, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "bar3"
    )
    Row(
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Bottom,
        modifier = Modifier.height(14.dp)
    ) {
        listOf(bar1, bar2, bar3).forEach { fraction ->
            Box(
                modifier = Modifier
                    .width(2.5.dp)
                    .fillMaxHeight(fraction)
                    .clip(RoundedCornerShape(50))
                    .background(AuraCyan)
            )
        }
    }
}

@Composable
private fun SwipeDecisionStamp(
    label: String,
    color: Color,
    alpha: Float,
    rotationDeg: Float,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .rotate(rotationDeg)
            .graphicsLayer { this.alpha = alpha.coerceIn(0f, 1f) }
            .clip(RoundedCornerShape(12.dp))
            .background(Color.Black.copy(alpha = 0.56f))
            .border(2.2.dp, color, RoundedCornerShape(12.dp))
            .padding(horizontal = 14.dp, vertical = 7.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            color = color,
            fontWeight = FontWeight.Black,
            letterSpacing = 1.2.sp
        )
    }
}

@Composable
private fun DiscoveryCircleActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    tint: Color,
    borderTint: Color,
    size: Dp,
    iconSize: Dp,
    enabled: Boolean,
    testTagName: String,
    fillBrush: Brush? = null,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(size)
            .then(
                if (fillBrush != null) {
                    Modifier
                        .clip(CircleShape)
                        .background(fillBrush)
                        .border(1.2.dp, borderTint, CircleShape)
                } else {
                    Modifier
                        .clip(CircleShape)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color(0xFF1D2436).copy(alpha = 0.88f),
                                    Color(0xFF101522).copy(alpha = 0.94f)
                                )
                            )
                        )
                        .border(
                            width = 1.15.dp,
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = 0.42f),
                                    borderTint.copy(alpha = 0.55f),
                                    Color.White.copy(alpha = 0.14f),
                                    borderTint.copy(alpha = 0.72f)
                                )
                            ),
                            shape = CircleShape
                        )
                }
            )
            .graphicsLayer { alpha = if (enabled) 1f else 0.45f }
            .tactilePressScale(
                pressedScale = 0.90f,
                enableHaptic = enabled,
                onClick = { if (enabled) onClick() }
            )
            .testTag(testTagName),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
private fun DiscoveryLoadingCard(accentColor: Color) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(28.dp))
            .background(Color(0xCC101524))
            .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(28.dp)),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            CircularProgressIndicator(
                color = accentColor,
                strokeWidth = 3.dp,
                modifier = Modifier.size(38.dp)
            )
            Text(
                text = stringResource(R.string.discover_loading_preview),
                style = MaterialTheme.typography.titleMedium,
                color = InkSecondary
            )
        }
    }
}

@Composable
private fun DiscoveryEmptyDeckCard(
    accentColor: Color,
    onReload: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(28.dp))
            .background(Color(0xD9101524))
            .border(1.dp, Color.White.copy(alpha = 0.20f), RoundedCornerShape(28.dp))
            .padding(28.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = 0.18f))
                    .border(1.dp, accentColor.copy(alpha = 0.50f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Explore,
                    contentDescription = null,
                    tint = AuraCyan,
                    modifier = Modifier.size(32.dp)
                )
            }
            Text(
                text = stringResource(R.string.discover_empty_title),
                style = MaterialTheme.typography.headlineSmall,
                color = InkPrimary,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Text(
                text = stringResource(R.string.discover_empty_body),
                style = MaterialTheme.typography.bodyMedium,
                color = InkSecondary,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Button(
                onClick = onReload,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = AuraCyan,
                    contentColor = Color(0xFF04141F)
                ),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("discover_empty_reload_button")
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.discover_reload_deck),
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
