package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.model.isKaraokeBeat
import com.example.player.PlayerState
import com.example.ui.theme.AuraChampagne
import com.example.ui.theme.AuraChampagneDeep
import com.example.ui.theme.AuraCoral
import com.example.ui.theme.AuraGlacier
import com.example.ui.theme.GlassBorderBright
import com.example.ui.theme.GlassFillDark
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.ObsidianBase
import kotlinx.coroutines.launch
import kotlin.math.abs

enum class MainNavTab(
    val label: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    HOME("Home", R.string.nav_home, Icons.Filled.Home, Icons.Outlined.Home),
    DISCOVER("Discover", R.string.nav_discover, Icons.Filled.Explore, Icons.Outlined.Explore),
    SEARCH("Search", R.string.nav_search, Icons.Filled.Search, Icons.Outlined.Search),
    LIBRARY("Library", R.string.nav_library, Icons.Filled.LibraryMusic, Icons.Outlined.LibraryMusic)
}

/**
 * Spotify-Inspired Pinned Mini-Player:
 * - Clean rounded-square artwork (no continuous 60fps spinning vinyl animation)
 * - Swipe-left/right gesture to skip tracks, swipe-up to expand full player
 * - Isolated bottom progress hairline leaf so playback ticks never recompose the dock
 */
@Composable
fun FloatingMiniPlayer(
    playerState: PlayerState,
    isLiked: Boolean,
    isVocalRemoverEnabled: Boolean = false,
    onExpand: () -> Unit,
    onDragExpandStart: () -> Unit = {},
    onDragExpandDelta: (Float) -> Unit = {},
    onDragExpandEnd: (Float) -> Unit = {},
    onTogglePlayPause: () -> Unit,
    onToggleLike: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    modifier: Modifier = Modifier,
    progressProvider: (() -> Float)? = null,
    progressState: kotlinx.coroutines.flow.StateFlow<com.example.player.PlaybackProgress>? = null
) {
    val track = playerState.currentTrack ?: return
    val useGlass = LocalLiquidGlassEnabled.current

    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val dragOffsetX = remember { Animatable(0f) }
    val miniShape = RoundedCornerShape(12.dp)

    val containerModifier = if (useGlass) {
        Modifier.liquidBackdropGlass(
            shape = miniShape,
            cornerRadius = 12.dp,
            blurRadius = 4.dp,
            refractionHeight = 10.dp,
            refractionAmount = 16.dp,
            chromaticAberration = false,
            surfaceTint = Color(0x40282828),
            fallbackColor = Color(0xFF282828),
            borderHighlightAlpha = 0.28f,
            accentBorderTint = Color.White.copy(alpha = 0.35f),
            overscanMargin = 8.dp
        )
    } else {
        Modifier
            .background(Color(0xFF282828), miniShape)
            .border(0.75.dp, Color(0x14FFFFFF), miniShape)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 560.dp)
            .graphicsLayer {
                translationX = dragOffsetX.value
                val horizontalFraction = (abs(dragOffsetX.value) / 220f).coerceIn(0f, 0.35f)
                alpha = 1f - horizontalFraction
            }
            .then(containerModifier)
            .clip(miniShape)
            .pointerInput(track.id) {
                val velocityTracker = VelocityTracker()
                var dragAxis = 0
                detectDragGestures(
                    onDragStart = {
                        velocityTracker.resetTracking()
                        dragAxis = 0
                    },
                    onDragEnd = {
                        if (dragAxis == 2) {
                            val vy = velocityTracker.calculateVelocity().y
                            onDragExpandEnd(vy)
                        } else if (dragAxis == 1) {
                            val dx = dragOffsetX.value
                            scope.launch {
                                when {
                                    dx < -80f -> {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onSkipNext()
                                        dragOffsetX.animateTo(0f, AuraMotion.AppleSnappySpring)
                                    }
                                    dx > 80f -> {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onSkipPrevious()
                                        dragOffsetX.animateTo(0f, AuraMotion.AppleSnappySpring)
                                    }
                                    else -> dragOffsetX.animateTo(0f, AuraMotion.AppleSnappySpring)
                                }
                            }
                        }
                        dragAxis = 0
                    },
                    onDragCancel = {
                        if (dragAxis == 2) onDragExpandEnd(0f)
                        else scope.launch { dragOffsetX.animateTo(0f, AuraMotion.AppleSnappySpring) }
                        dragAxis = 0
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        velocityTracker.addPosition(change.uptimeMillis, change.position)
                        if (dragAxis == 0) {
                            if (abs(dragAmount.y) > abs(dragAmount.x) && dragAmount.y < -2f) {
                                dragAxis = 2
                                onDragExpandStart()
                            } else if (abs(dragAmount.x) > 4f) {
                                dragAxis = 1
                            }
                        }
                        when (dragAxis) {
                            1 -> scope.launch {
                                dragOffsetX.snapTo((dragOffsetX.value + dragAmount.x).coerceIn(-180f, 180f))
                            }
                            2 -> onDragExpandDelta(dragAmount.y)
                        }
                    }
                )
            }
            .tactilePressScale(pressedScale = 0.975f, onClick = onExpand)
            .testTag("floating_mini_player")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, end = 8.dp, top = 8.dp, bottom = 8.dp)
            ) {
                AnimatedContent(
                    targetState = track,
                    transitionSpec = {
                        (fadeIn(tween(220)) + slideInHorizontally(
                            animationSpec = spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow)
                        ) { it / 5 }) togetherWith
                            (fadeOut(tween(160)) + slideOutHorizontally(tween(180)) { -it / 5 })
                    },
                    contentKey = { it.id },
                    modifier = Modifier.weight(1f),
                    label = "mini_player_track_switch"
                ) { animatedTrack ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        // Clean Spotify-style rounded-square artwork (zero continuous rotation)
                        TrackArtwork(
                            track = animatedTrack,
                            size = 44.dp,
                            cornerRadius = 8.dp
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = animatedTrack.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = InkPrimary,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val upcomingKtvCount = (playerState.queue.size - playerState.currentIndex - 1).coerceAtLeast(0)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                KaraokeBeatBadge(isBeat = animatedTrack.isKaraokeBeat, compact = true)
                                if (isVocalRemoverEnabled) {
                                    Icon(
                                        imageVector = Icons.Default.MicOff,
                                        contentDescription = stringResource(R.string.karaoke_vocal_remove_on),
                                        tint = AuraCoral,
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                                Text(
                                    text = animatedTrack.artist,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = InkSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (upcomingKtvCount > 0) {
                                    Text(
                                        text = "+$upcomingKtvCount",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = AuraChampagne,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }

                val likeScale by animateFloatAsState(
                    targetValue = if (isLiked) 1.16f else 1.0f,
                    animationSpec = spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMedium),
                    label = "mini_like_scale"
                )
                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToggleLike()
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("mini_player_like_button")
                ) {
                    Icon(
                        imageVector = if (isLiked) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                        contentDescription = if (isLiked) "Unlike track" else "Like track",
                        tint = if (isLiked) AuraCoral else InkPrimary.copy(alpha = 0.85f),
                        modifier = Modifier.graphicsLayer {
                            scaleX = likeScale
                            scaleY = likeScale
                        }
                    )
                }

                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onTogglePlayPause()
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("mini_player_play_pause")
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(AuraChampagne, AuraChampagneDeep)
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (playerState.isBuffering) {
                            CircularProgressIndicator(
                                color = ObsidianBase,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Icon(
                                imageVector = if (playerState.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = if (playerState.isPlaying) "Pause" else "Play",
                                tint = ObsidianBase,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }

            // Isolated thin bottom progress hairline leaf (never recomposes the parent mini-player)
            if (progressState != null) {
                IsolatedMiniPlayerProgressHairline(progressState = progressState)
            } else {
                MiniPlayerProgressHairline(
                    progressProvider = progressProvider ?: {
                        if (playerState.durationMs > 0L) {
                            (playerState.positionMs.toFloat() / playerState.durationMs.toFloat()).coerceIn(0f, 1f)
                        } else 0f
                    }
                )
            }
        }
    }
}

@Composable
private fun IsolatedMiniPlayerProgressHairline(
    progressState: kotlinx.coroutines.flow.StateFlow<com.example.player.PlaybackProgress>,
    modifier: Modifier = Modifier
) {
    val progress by progressState.collectAsStateWithLifecycle()
    MiniPlayerProgressHairline(
        progressProvider = {
            if (progress.durationMs > 0L) {
                (progress.positionMs.toFloat() / progress.durationMs.toFloat()).coerceIn(0f, 1f)
            } else 0f
        },
        modifier = modifier
    )
}

@Composable
private fun MiniPlayerProgressHairline(
    progressProvider: () -> Float,
    modifier: Modifier = Modifier
) {
    val trackColor = Color.White.copy(alpha = 0.14f)
    val fillColor = Color.White.copy(alpha = 0.92f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(2.dp)
            .drawBehind {
                drawRect(color = trackColor)
                val progress = progressProvider().coerceIn(0f, 1f)
                if (progress > 0f) {
                    drawRect(
                        color = fillColor,
                        size = Size(width = size.width * progress, height = size.height)
                    )
                }
            }
    )
}

/**
 * Unified Spotify-Dark Arc Navigation Bar:
 * Clean 4-tab dock (Home · Discover · Search · Library) with flat dark backing when
 * Liquid Glass is OFF and optional lightweight glass when enabled.
 */
@Composable
fun FloatingBottomNavBar(
    selectedTab: MainNavTab,
    accentColor: Color,
    onSelectTab: (MainNavTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val tabs = remember { MainNavTab.entries }
    val dockShape = RoundedCornerShape(28.dp)
    val useGlass = LocalLiquidGlassEnabled.current

    val dockSurfaceModifier = if (useGlass) {
        Modifier.liquidBackdropGlass(
            shape = dockShape,
            cornerRadius = 28.dp,
            blurRadius = 4.dp,
            refractionHeight = 12.dp,
            refractionAmount = 20.dp,
            chromaticAberration = false,
            surfaceTint = Color(0x36121212),
            fallbackColor = Color(0xEE181818),
            borderHighlightAlpha = 0.36f,
            accentBorderTint = Color.White.copy(alpha = 0.32f),
            overscanMargin = 10.dp
        )
    } else {
        Modifier
            .background(Color(0xF0121212), dockShape)
            .border(0.75.dp, Color(0x14FFFFFF), dockShape)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp)
                .height(64.dp)
                .then(dockSurfaceModifier)
                .clip(dockShape)
                .padding(horizontal = 6.dp, vertical = 5.dp)
                .testTag("aura_unified_nav_dock")
        ) {
            val slotWidth = maxWidth / tabs.size.toFloat()
            val activeIdx = tabs.indexOf(selectedTab).coerceAtLeast(0)
            val indicatorOffsetX by animateDpAsState(
                targetValue = slotWidth * activeIdx,
                animationSpec = spring(dampingRatio = 0.78f, stiffness = 420f),
                label = "aura_dock_pill_x"
            )

            // Warm Champagne-Gold sculpted sliding capsule
            Box(
                modifier = Modifier
                    .offset(x = indicatorOffsetX)
                    .width(slotWidth)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(26.dp))
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                AuraChampagne.copy(alpha = 0.24f),
                                AuraChampagneDeep.copy(alpha = 0.12f)
                            )
                        )
                    )
                    .border(
                        width = 0.9.dp,
                        color = AuraChampagne.copy(alpha = 0.52f),
                        shape = RoundedCornerShape(26.dp)
                    )
            )

            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                tabs.forEach { tab ->
                    val selected = tab == selectedTab
                    val contentTint by animateColorAsState(
                        targetValue = if (selected) AuraChampagne else InkSecondary,
                        animationSpec = tween(220),
                        label = "aura_dock_tint"
                    )
                    val iconScale by animateFloatAsState(
                        targetValue = if (selected) 1.12f else 0.96f,
                        animationSpec = AuraMotion.AppleBouncyIconSpring,
                        label = "aura_dock_icon_scale"
                    )

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(26.dp))
                            .tactilePressScale(
                                pressedScale = 0.93f,
                                enableHaptic = true,
                                onClick = { onSelectTab(tab) }
                            )
                            .testTag("nav_tab_${tab.name.lowercase()}")
                    ) {
                        val tabTitle = stringResource(tab.labelRes)
                        Icon(
                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                            contentDescription = tabTitle,
                            tint = contentTint,
                            modifier = Modifier
                                .size(22.dp)
                                .graphicsLayer {
                                    scaleX = iconScale
                                    scaleY = iconScale
                                }
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = tabTitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = contentTint,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun GlassNavigationRail(
    selectedTab: MainNavTab,
    accentColor: Color,
    onSelectTab: (MainNavTab) -> Unit,
    modifier: Modifier = Modifier
) {
    GlassSurface(
        modifier = modifier
            .fillMaxHeight()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(12.dp)
            .width(88.dp),
        shape = RoundedCornerShape(28.dp),
        containerColor = GlassFillDark,
        borderColor = GlassBorderBright,
        contentPadding = PaddingValues(vertical = 20.dp, horizontal = 8.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxHeight(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            MainNavTab.entries.forEach { tab ->
                val selected = tab == selectedTab
                val tabTitle = stringResource(tab.labelRes)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .size(width = 68.dp, height = 58.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(if (selected) AuraChampagne.copy(alpha = 0.22f) else Color.Transparent)
                        .border(
                            width = if (selected) 1.dp else 0.dp,
                            color = if (selected) AuraChampagne.copy(alpha = 0.56f) else Color.Transparent,
                            shape = RoundedCornerShape(18.dp)
                        )
                        .tactilePressScale(
                            pressedScale = 0.92f,
                            enableHaptic = true,
                            onClick = { onSelectTab(tab) }
                        )
                        .testTag("nav_rail_${tab.name.lowercase()}")
                ) {
                    Icon(
                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                        contentDescription = tabTitle,
                        tint = if (selected) AuraChampagne else InkSecondary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = tabTitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) AuraChampagne else InkSecondary,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
