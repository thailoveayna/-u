package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlin.math.abs
import com.example.R
import com.example.model.LyricsLine
import com.example.model.LyricsState
import com.example.model.RepeatMode
import com.example.model.SleepTimerMode
import com.example.model.Track
import com.example.model.TrackSource
import com.example.model.formatDurationMs
import com.example.player.PlayerState
import com.example.ui.components.AmbientGlowBackground
import com.example.ui.components.GlassSurface
import com.example.ui.components.TrackArtwork
import com.example.ui.components.tactilePressScale
import com.example.ui.theme.AuraCyan
import com.example.ui.theme.AuraRose
import com.example.ui.theme.GlassBorderBright
import com.example.ui.theme.GlassBorderSubtle
import com.example.ui.theme.GlassFillDark
import com.example.ui.theme.GlassFillLight
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary

enum class PlayerTab(val label: String) {
    PLAYER("Player"),
    UP_NEXT("Up Next"),
    LYRICS("Lyrics")
}

@Composable
fun NowPlayingScreen(
    playerState: PlayerState,
    lyricsState: LyricsState,
    isLiked: Boolean,
    onCollapse: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleLike: () -> Unit,
    onOpenAddToPlaylist: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onOpenPlaybackSpeed: () -> Unit,
    onJumpToQueueIndex: (Int) -> Unit,
    onMoveQueueItem: (Int, Int) -> Unit,
    onRemoveQueueItem: (Int) -> Unit,
    onClearUpcomingQueue: () -> Unit,
    onRetryLyrics: () -> Unit
) {
    BackHandler { onCollapse() }

    val track = playerState.currentTrack ?: return
    val accent = playerState.ambientPalette.primary
    var activeTab by remember { mutableStateOf(PlayerTab.PLAYER) }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val dismissOffsetY = remember { Animatable(0f) }

    val dragProgress = (dismissOffsetY.value / 720f).coerceIn(0f, 1f)
    val sheetCornerRadius = (dragProgress * 36f).dp

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                translationY = dismissOffsetY.value
                val scale = 1f - (dragProgress * 0.08f)
                scaleX = scale
                scaleY = scale
                alpha = 1f - (dragProgress * 0.28f)
            }
            .clip(RoundedCornerShape(topStart = sheetCornerRadius, topEnd = sheetCornerRadius))
            .pointerInput(activeTab) {
                if (activeTab == PlayerTab.PLAYER) {
                    detectVerticalDragGestures(
                        onDragEnd = {
                            scope.launch {
                                if (dismissOffsetY.value > 180f) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    dismissOffsetY.animateTo(
                                        targetValue = 900f,
                                        animationSpec = tween(durationMillis = 190)
                                    )
                                    onCollapse()
                                    dismissOffsetY.snapTo(0f)
                                } else {
                                    dismissOffsetY.animateTo(
                                        targetValue = 0f,
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioLowBouncy,
                                            stiffness = Spring.StiffnessMedium
                                        )
                                    )
                                }
                            }
                        },
                        onDragCancel = {
                            scope.launch {
                                dismissOffsetY.animateTo(
                                    0f,
                                    spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium)
                                )
                            }
                        },
                        onVerticalDrag = { _, dragAmount ->
                            scope.launch {
                                val next = (dismissOffsetY.value + dragAmount).coerceAtLeast(0f)
                                dismissOffsetY.snapTo(next)
                            }
                        }
                    )
                }
            }
    ) {
        AmbientGlowBackground(
            palette = playerState.ambientPalette,
            intensity = 1.35f
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Subtle swipe-down handle pill (works on all tabs)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(Unit) {
                        detectVerticalDragGestures(
                            onDragEnd = {
                                scope.launch {
                                    if (dismissOffsetY.value > 160f) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        dismissOffsetY.animateTo(900f, tween(190))
                                        onCollapse()
                                        dismissOffsetY.snapTo(0f)
                                    } else {
                                        dismissOffsetY.animateTo(
                                            0f,
                                            spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMedium)
                                        )
                                    }
                                }
                            },
                            onDragCancel = {
                                scope.launch { dismissOffsetY.animateTo(0f, spring()) }
                            },
                            onVerticalDrag = { _, dragAmount ->
                                scope.launch {
                                    dismissOffsetY.snapTo((dismissOffsetY.value + dragAmount).coerceAtLeast(0f))
                                }
                            }
                        )
                    }
                    .padding(top = 2.dp, bottom = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(40.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.28f))
                )
            }

            // Top Bar: Collapse + Segmented Glass Tabs
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onCollapse()
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("collapse_now_playing_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        contentDescription = "Minimize player",
                        tint = InkPrimary,
                        modifier = Modifier.size(30.dp)
                    )
                }

                Spacer(modifier = Modifier.width(4.dp))

                GlassSurface(
                    shape = RoundedCornerShape(50),
                    containerColor = GlassFillDark,
                    borderColor = GlassBorderSubtle,
                    contentPadding = PaddingValues(4.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        PlayerTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            val tabBg by animateColorAsState(
                                targetValue = if (selected) accent.copy(alpha = 0.48f) else Color.Transparent,
                                animationSpec = tween(220),
                                label = "player_tab_bg"
                            )
                            val tabText by animateColorAsState(
                                targetValue = if (selected) Color.White else InkSecondary,
                                animationSpec = tween(220),
                                label = "player_tab_text"
                            )
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(50))
                                    .background(tabBg)
                                    .tactilePressScale(
                                        pressedScale = 0.94f,
                                        enableHaptic = true,
                                        onClick = { activeTab = tab }
                                    )
                                    .padding(vertical = 9.dp)
                                    .testTag("player_tab_${tab.name.lowercase()}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = tab.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = tabText,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.width(4.dp))

                IconButton(
                    onClick = onOpenAddToPlaylist,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("now_playing_add_playlist_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.PlaylistAdd,
                        contentDescription = "Add to playlist",
                        tint = InkPrimary
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
            ) {
                AnimatedContent(
                    targetState = activeTab,
                    transitionSpec = {
                        val goingRight = targetState.ordinal > initialState.ordinal
                        val enterOffset: (Int) -> Int = { if (goingRight) it / 4 else -it / 4 }
                        val exitOffset: (Int) -> Int = { if (goingRight) -it / 4 else it / 4 }
                        (slideInHorizontally(
                            animationSpec = spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow),
                            initialOffsetX = enterOffset
                        ) + fadeIn(tween(220)) + scaleIn(initialScale = 0.97f, animationSpec = tween(220))) togetherWith
                            (slideOutHorizontally(
                                animationSpec = tween(200),
                                targetOffsetX = exitOffset
                            ) + fadeOut(tween(170)) + scaleOut(targetScale = 0.97f, animationSpec = tween(170)))
                    },
                    label = "now_playing_tab_transition"
                ) { tab ->
                    when (tab) {
                        PlayerTab.PLAYER -> MainPlayerTabContent(
                            track = track,
                            playerState = playerState,
                            isLiked = isLiked,
                            accent = accent,
                            onTogglePlayPause = onTogglePlayPause,
                            onSkipNext = onSkipNext,
                            onSkipPrevious = onSkipPrevious,
                            onSeekTo = onSeekTo,
                            onToggleShuffle = onToggleShuffle,
                            onCycleRepeat = onCycleRepeat,
                            onToggleLike = onToggleLike,
                            onOpenSleepTimer = onOpenSleepTimer,
                            onOpenPlaybackSpeed = onOpenPlaybackSpeed,
                            onJumpToLyrics = { activeTab = PlayerTab.LYRICS },
                            onJumpToQueue = { activeTab = PlayerTab.UP_NEXT }
                        )

                        PlayerTab.UP_NEXT -> QueueTabContent(
                            queue = playerState.queue,
                            currentIndex = playerState.currentIndex,
                            accent = accent,
                            onJumpTo = onJumpToQueueIndex,
                            onMoveItem = onMoveQueueItem,
                            onRemoveItem = onRemoveQueueItem,
                            onClearUpcoming = onClearUpcomingQueue
                        )

                        PlayerTab.LYRICS -> LyricsTabContent(
                            track = track,
                            lyricsState = lyricsState,
                            positionMs = playerState.positionMs,
                            accent = accent,
                            onSeekTo = onSeekTo,
                            onRetry = onRetryLyrics
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MainPlayerTabContent(
    track: Track,
    playerState: PlayerState,
    isLiked: Boolean,
    accent: Color,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleLike: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onOpenPlaybackSpeed: () -> Unit,
    onJumpToLyrics: () -> Unit,
    onJumpToQueue: () -> Unit
) {
    var isDraggingSlider by remember { mutableStateOf(false) }
    var sliderDragMs by remember { mutableFloatStateOf(0f) }
    var swipeDirection by remember { mutableIntStateOf(1) }
    val artworkDragX = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current

    val durationMs = playerState.durationMs.coerceAtLeast(1L)
    val displayedPosMs = if (isDraggingSlider) sliderDragMs.toLong() else playerState.positionMs.coerceIn(0L, durationMs)

    // Apple Music / SimpMusic style breathing scale: expands when playing, settles softly when paused
    val playingArtworkScale by animateFloatAsState(
        targetValue = if (playerState.isPlaying) 1.0f else 0.91f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "artwork_playing_scale"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Large Glowing Artwork with Live Finger-Tracking Swipe-to-Skip + Tilt Physics
        Box(
            modifier = Modifier
                .fillMaxWidth(0.84f)
                .widthIn(max = 330.dp)
                .aspectRatio(1f)
                .pointerInput(track.id) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            val dx = artworkDragX.value
                            scope.launch {
                                when {
                                    dx < -105f -> {
                                        swipeDirection = 1
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        artworkDragX.animateTo(-520f, tween(150))
                                        onSkipNext()
                                        artworkDragX.snapTo(0f)
                                    }
                                    dx > 105f -> {
                                        swipeDirection = -1
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        artworkDragX.animateTo(520f, tween(150))
                                        onSkipPrevious()
                                        artworkDragX.snapTo(0f)
                                    }
                                    else -> {
                                        artworkDragX.animateTo(
                                            0f,
                                            spring(
                                                dampingRatio = Spring.DampingRatioLowBouncy,
                                                stiffness = Spring.StiffnessMedium
                                            )
                                        )
                                    }
                                }
                            }
                        },
                        onDragCancel = {
                            scope.launch {
                                artworkDragX.animateTo(
                                    0f,
                                    spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium)
                                )
                            }
                        },
                        onHorizontalDrag = { _, delta ->
                            scope.launch {
                                artworkDragX.snapTo((artworkDragX.value + delta).coerceIn(-380f, 380f))
                            }
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            val dragFraction = (abs(artworkDragX.value) / 360f).coerceIn(0f, 1f)
            // Soft luminous halo behind artwork
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val haloScale = playingArtworkScale * (1.06f - dragFraction * 0.08f)
                        scaleX = haloScale
                        scaleY = haloScale
                        alpha = if (playerState.isPlaying) 1f else 0.72f
                    }
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                accent.copy(alpha = 0.50f),
                                playerState.ambientPalette.secondary.copy(alpha = 0.22f),
                                Color.Transparent
                            )
                        ),
                        shape = RoundedCornerShape(36.dp)
                    )
            )
            AnimatedContent(
                targetState = track,
                transitionSpec = {
                    val dir = swipeDirection
                    (slideInHorizontally(
                        animationSpec = spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow)
                    ) { dir * (it / 2) } + fadeIn(tween(240)) + scaleIn(initialScale = 0.88f, animationSpec = tween(240))) togetherWith
                        (slideOutHorizontally(tween(180)) { -dir * (it / 2) } + fadeOut(tween(160)) + scaleOut(targetScale = 0.88f, animationSpec = tween(160)))
                },
                contentKey = { it.id },
                label = "artwork_track_switch"
            ) { animatedTrack ->
                TrackArtwork(
                    track = animatedTrack,
                    size = 300.dp,
                    cornerRadius = 28.dp,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            translationX = artworkDragX.value
                            rotationZ = (artworkDragX.value / 34f).coerceIn(-11f, 11f)
                            val dynamicScale = playingArtworkScale * (1f - dragFraction * 0.08f)
                            scaleX = dynamicScale
                            scaleY = dynamicScale
                            alpha = 1f - (dragFraction * 0.35f)
                        }
                        .shadow(
                            elevation = if (playerState.isPlaying) 28.dp else 14.dp,
                            shape = RoundedCornerShape(28.dp),
                            ambientColor = accent,
                            spotColor = accent
                        )
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Frosted Glass Control Panel
        GlassSurface(
            shape = RoundedCornerShape(28.dp),
            containerColor = GlassFillDark,
            borderColor = GlassBorderBright,
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Title, Artist & Like Button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = track.title,
                            style = MaterialTheme.typography.headlineSmall,
                            color = InkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = track.artist,
                                style = MaterialTheme.typography.bodyMedium,
                                color = InkSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            val sourceBadge = when (track.sourceType) {
                                TrackSource.PIPED -> "YouTube Audio"
                                TrackSource.DEMO -> "Aura Demo"
                                TrackSource.LOCAL -> "Local File"
                            }
                            Text(
                                text = sourceBadge,
                                style = MaterialTheme.typography.labelSmall,
                                color = AuraCyan,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(AuraCyan.copy(alpha = 0.14f))
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                    val heartScale by animateFloatAsState(
                        targetValue = if (isLiked) 1.18f else 1.0f,
                        animationSpec = spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMedium),
                        label = "now_playing_heart_scale"
                    )
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleLike()
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("now_playing_like_button")
                    ) {
                        Icon(
                            imageVector = if (isLiked) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = if (isLiked) "Unlike song" else "Like song",
                            tint = if (isLiked) AuraRose else InkPrimary,
                            modifier = Modifier
                                .size(26.dp)
                                .graphicsLayer {
                                    scaleX = heartScale
                                    scaleY = heartScale
                                }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Interactive Seek Bar
                Slider(
                    value = displayedPosMs.toFloat(),
                    onValueChange = {
                        isDraggingSlider = true
                        sliderDragMs = it
                    },
                    onValueChangeFinished = {
                        onSeekTo(sliderDragMs.toLong())
                        isDraggingSlider = false
                    },
                    valueRange = 0f..durationMs.toFloat(),
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = accent,
                        inactiveTrackColor = Color.White.copy(alpha = 0.18f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("now_playing_seek_bar")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = formatDurationMs(displayedPosMs),
                        style = MaterialTheme.typography.labelMedium,
                        color = InkSecondary
                    )
                    Text(
                        text = formatDurationMs(durationMs),
                        style = MaterialTheme.typography.labelMedium,
                        color = InkSecondary
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Transport Controls Row: Shuffle, Prev, Play/Pause, Next, Repeat
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onToggleShuffle,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("shuffle_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Shuffle,
                            contentDescription = "Toggle shuffle",
                            tint = if (playerState.shuffleEnabled) accent else InkSecondary
                        )
                    }

                    IconButton(
                        onClick = {
                            swipeDirection = -1
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSkipPrevious()
                        },
                        modifier = Modifier
                            .size(52.dp)
                            .testTag("prev_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.SkipPrevious,
                            contentDescription = "Previous track",
                            tint = InkPrimary,
                            modifier = Modifier.size(34.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(68.dp)
                            .shadow(16.dp, CircleShape, ambientColor = accent, spotColor = accent)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    listOf(accent, playerState.ambientPalette.secondary)
                                )
                            )
                            .border(1.5.dp, GlassBorderBright, CircleShape)
                            .tactilePressScale(
                                pressedScale = 0.88f,
                                enableHaptic = true,
                                onClick = onTogglePlayPause
                            )
                            .testTag("now_playing_play_pause_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        if (playerState.isBuffering) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(28.dp)
                            )
                        } else {
                            AnimatedContent(
                                targetState = playerState.isPlaying,
                                transitionSpec = {
                                    (scaleIn(spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium)) + fadeIn(tween(140))) togetherWith
                                        (scaleOut(tween(120)) + fadeOut(tween(120)))
                                },
                                label = "play_pause_icon_morph"
                            ) { playing ->
                                Icon(
                                    imageVector = if (playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = if (playing) "Pause" else "Play",
                                    tint = Color.White,
                                    modifier = Modifier.size(36.dp)
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = {
                            swipeDirection = 1
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSkipNext()
                        },
                        modifier = Modifier
                            .size(52.dp)
                            .testTag("next_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.SkipNext,
                            contentDescription = "Next track",
                            tint = InkPrimary,
                            modifier = Modifier.size(34.dp)
                        )
                    }

                    IconButton(
                        onClick = onCycleRepeat,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("repeat_button")
                    ) {
                        Icon(
                            imageVector = if (playerState.repeatMode == RepeatMode.ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                            contentDescription = "Cycle repeat mode",
                            tint = if (playerState.repeatMode != RepeatMode.OFF) accent else InkSecondary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Utility Chips Row: Sleep Timer, Speed, Lyrics, Up Next
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val timerLabel = when {
                        playerState.sleepTimerMode == SleepTimerMode.END_OF_TRACK -> "End"
                        playerState.sleepTimerRemainingMs != null -> formatDurationMs(playerState.sleepTimerRemainingMs)
                        else -> "Timer"
                    }
                    UtilityGlassPill(
                        icon = Icons.Default.Timer,
                        label = timerLabel,
                        active = playerState.sleepTimerMode != SleepTimerMode.OFF,
                        accent = accent,
                        onClick = onOpenSleepTimer,
                        modifier = Modifier.testTag("sleep_timer_button")
                    )
                    UtilityGlassPill(
                        icon = Icons.Default.Speed,
                        label = "${playerState.playbackSpeed}x",
                        active = playerState.playbackSpeed != 1.0f,
                        accent = accent,
                        onClick = onOpenPlaybackSpeed,
                        modifier = Modifier.testTag("playback_speed_button")
                    )
                    UtilityGlassPill(
                        icon = Icons.Default.Lyrics,
                        label = "Lyrics",
                        active = false,
                        accent = accent,
                        onClick = onJumpToLyrics
                    )
                    UtilityGlassPill(
                        icon = Icons.Default.QueueMusic,
                        label = "${playerState.queue.size}",
                        active = false,
                        accent = accent,
                        onClick = onJumpToQueue
                    )
                }
            }
        }
    }
}

@Composable
private fun UtilityGlassPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    GlassSurface(
        shape = RoundedCornerShape(50),
        containerColor = if (active) accent.copy(alpha = 0.30f) else GlassFillLight,
        borderColor = if (active) accent.copy(alpha = 0.8f) else GlassBorderSubtle,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        modifier = modifier.tactilePressScale(
            pressedScale = 0.92f,
            enableHaptic = true,
            onClick = onClick
        )
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (active) Color.White else InkSecondary,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (active) Color.White else InkSecondary
            )
        }
    }
}

@Composable
private fun QueueTabContent(
    queue: List<Track>,
    currentIndex: Int,
    accent: Color,
    onJumpTo: (Int) -> Unit,
    onMoveItem: (Int, Int) -> Unit,
    onRemoveItem: (Int) -> Unit,
    onClearUpcoming: () -> Unit
) {
    GlassSurface(
        shape = RoundedCornerShape(28.dp),
        containerColor = GlassFillDark,
        borderColor = GlassBorderSubtle,
        contentPadding = PaddingValues(14.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Up Next (${queue.size})",
                    style = MaterialTheme.typography.titleLarge,
                    color = InkPrimary
                )
                if (queue.size > 1) {
                    TextButton(onClick = onClearUpcoming) {
                        Icon(Icons.Default.DeleteSweep, contentDescription = null, tint = InkSecondary, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Clear Upcoming", color = InkSecondary)
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            if (queue.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.empty_queue), color = InkSecondary)
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    itemsIndexed(queue, key = { idx, t -> "${idx}_${t.id}" }) { index, track ->
                        val isCurrent = index == currentIndex
                        GlassSurface(
                            shape = RoundedCornerShape(16.dp),
                            containerColor = if (isCurrent) accent.copy(alpha = 0.28f) else GlassFillLight,
                            borderColor = if (isCurrent) accent.copy(alpha = 0.8f) else GlassBorderSubtle,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onJumpTo(index) }
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TrackArtwork(track = track, size = 44.dp, cornerRadius = 10.dp)
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = track.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (isCurrent) Color.White else InkPrimary,
                                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (isCurrent) "Now Playing • ${track.artist}" else track.artist,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isCurrent) AuraCyan else InkSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (index > 0) {
                                    IconButton(onClick = { onMoveItem(index, index - 1) }, modifier = Modifier.size(36.dp)) {
                                        Icon(Icons.Default.ArrowUpward, contentDescription = "Move up", tint = InkSecondary, modifier = Modifier.size(18.dp))
                                    }
                                }
                                if (index < queue.lastIndex) {
                                    IconButton(onClick = { onMoveItem(index, index + 1) }, modifier = Modifier.size(36.dp)) {
                                        Icon(Icons.Default.ArrowDownward, contentDescription = "Move down", tint = InkSecondary, modifier = Modifier.size(18.dp))
                                    }
                                }
                                IconButton(onClick = { onRemoveItem(index) }, modifier = Modifier.size(36.dp)) {
                                    Icon(Icons.Default.Close, contentDescription = "Remove from queue", tint = InkMuted, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LyricsTabContent(
    track: Track,
    lyricsState: LyricsState,
    positionMs: Long,
    accent: Color,
    onSeekTo: (Long) -> Unit,
    onRetry: () -> Unit
) {
    GlassSurface(
        shape = RoundedCornerShape(28.dp),
        containerColor = GlassFillDark,
        borderColor = GlassBorderSubtle,
        contentPadding = PaddingValues(18.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        when (lyricsState) {
            LyricsState.Idle, LyricsState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = accent)
                        Spacer(modifier = Modifier.height(12.dp))
                        Text("Fetching synced lyrics from LRCLIB…", color = InkSecondary, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            is LyricsState.Synced -> {
                SyncedLyricsScroller(
                    lines = lyricsState.lines,
                    sourceLabel = lyricsState.source,
                    positionMs = positionMs,
                    accent = accent,
                    onSeekTo = onSeekTo
                )
            }

            is LyricsState.Plain -> {
                Column(modifier = Modifier.fillMaxSize()) {
                    Text(
                        text = "${track.title} • ${lyricsState.source}",
                        style = MaterialTheme.typography.labelMedium,
                        color = AuraCyan
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = lyricsState.text,
                        style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 28.sp),
                        color = InkPrimary,
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                    )
                }
            }

            LyricsState.Unavailable -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Default.Lyrics,
                            contentDescription = null,
                            tint = InkMuted,
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = stringResource(R.string.empty_lyrics),
                            color = InkSecondary,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        TextButton(onClick = onRetry) {
                            Text("Retry LRCLIB Lookup", color = AuraCyan)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SyncedLyricsScroller(
    lines: List<LyricsLine>,
    sourceLabel: String,
    positionMs: Long,
    accent: Color,
    onSeekTo: (Long) -> Unit
) {
    val listState = rememberLazyListState()
    val activeIndex = remember(lines, positionMs) {
        lines.indexOfLast { it.timeMs <= positionMs + 250L }.coerceAtLeast(0)
    }

    LaunchedEffect(activeIndex) {
        if (lines.isNotEmpty()) {
            val target = (activeIndex - 2).coerceAtLeast(0)
            listState.animateScrollToItem(target)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Text(
            text = "Synced Lyrics • $sourceLabel (tap any line to seek)",
            style = MaterialTheme.typography.labelMedium,
            color = AuraCyan
        )
        Spacer(modifier = Modifier.height(12.dp))
        LazyColumn(
            state = listState,
            verticalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = PaddingValues(vertical = 24.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            itemsIndexed(lines) { index, line ->
                val isCurrent = index == activeIndex
                val textColor by animateColorAsState(
                    targetValue = if (isCurrent) Color.White else InkMuted.copy(alpha = 0.65f),
                    animationSpec = tween(250),
                    label = "lyric_color"
                )
                val scale by animateFloatAsState(
                    targetValue = if (isCurrent) 1.03f else 0.97f,
                    animationSpec = tween(250),
                    label = "lyric_scale"
                )

                Text(
                    text = line.text,
                    style = if (isCurrent) {
                        MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold)
                    } else {
                        MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Medium)
                    },
                    color = textColor,
                    modifier = Modifier
                        .fillMaxWidth()
                        .scale(scale)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isCurrent) accent.copy(alpha = 0.16f) else Color.Transparent)
                        .clickable { onSeekTo(line.timeMs) }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
    }
}
