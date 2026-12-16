package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode as AnimRepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.BluetoothAudio
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Headphones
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
import androidx.compose.material.icons.filled.Speaker
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import com.example.R
import com.example.model.LyricsLine
import com.example.model.LyricsState
import com.example.model.RepeatMode
import com.example.model.SleepTimerMode
import com.example.model.Track
import com.example.model.formatDurationMs
import com.example.player.AudioOutputDevice
import com.example.player.AudioOutputType
import com.example.player.AudioSpectrumFrame
import com.example.player.PlayerState
import com.example.ui.components.AmbientGlowBackground
import com.example.ui.components.ChristmasSnowfallOverlay
import com.example.ui.components.GlassSurface
import com.example.ui.components.LocalLiquidBackdropState
import com.example.ui.components.TrackArtwork
import com.example.ui.components.TrackSourceBadge
import com.example.ui.components.liquidBackdropGlass
import com.example.ui.components.liquidBackdropSource
import com.example.ui.components.rememberLiquidBackdropState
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
    audioSpectrum: AudioSpectrumFrame,
    audioOutputDevice: AudioOutputDevice,
    snowfallEnabled: Boolean,
    isLiked: Boolean,
    onCollapse: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleLike: () -> Unit,
    onOpenAudioOutput: () -> Unit,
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

    val playerBackdrop = rememberLiquidBackdropState()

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
        // Dedicated Sibling Backdrop Source for Now Playing glass chrome
        Box(
            modifier = Modifier
                .fillMaxSize()
                .liquidBackdropSource(playerBackdrop)
        ) {
            AmbientGlowBackground(
                palette = playerState.ambientPalette,
                intensity = 1.35f
            )

            ChristmasSnowfallOverlay(
                visible = snowfallEnabled,
                flakeCount = 46,
                modifier = Modifier.fillMaxSize()
            )
        }

        CompositionLocalProvider(LocalLiquidBackdropState provides playerBackdrop) {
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

                // Top Bar: Liquid Glass Circular Collapse + Segmented Glass Tabs + Circular Add-to-Playlist
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 560.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .liquidBackdropGlass(
                                shape = CircleShape,
                                cornerRadius = 23.dp,
                                blurRadius = 18.dp,
                                refractionHeight = 12.dp,
                                refractionAmount = 16.dp,
                                surfaceTint = Color(0x64090B12),
                                fallbackColor = Color(0xDF12141E),
                                borderHighlightAlpha = 0.38f
                            )
                            .clip(CircleShape)
                            .tactilePressScale(
                                pressedScale = 0.90f,
                                enableHaptic = true,
                                onClick = onCollapse
                            )
                            .testTag("collapse_now_playing_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.KeyboardArrowDown,
                            contentDescription = "Minimize player",
                            tint = InkPrimary,
                            modifier = Modifier.size(28.dp)
                        )
                    }

                    val segShape = RoundedCornerShape(50)
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .liquidBackdropGlass(
                                shape = segShape,
                                cornerRadius = 24.dp,
                                blurRadius = 20.dp,
                                refractionHeight = 12.dp,
                                refractionAmount = 16.dp,
                                surfaceTint = Color(0x68090B12),
                                fallbackColor = Color(0xDF12141E),
                                borderHighlightAlpha = 0.38f
                            )
                            .clip(segShape)
                            .padding(4.dp)
                    ) {
                        PlayerTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            val tabBg by animateColorAsState(
                                targetValue = if (selected) accent.copy(alpha = 0.44f) else Color.Transparent,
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

                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .liquidBackdropGlass(
                                shape = CircleShape,
                                cornerRadius = 23.dp,
                                blurRadius = 18.dp,
                                refractionHeight = 12.dp,
                                refractionAmount = 16.dp,
                                surfaceTint = Color(0x64090B12),
                                fallbackColor = Color(0xDF12141E),
                                borderHighlightAlpha = 0.38f
                            )
                            .clip(CircleShape)
                            .tactilePressScale(
                                pressedScale = 0.90f,
                                enableHaptic = true,
                                onClick = onOpenAddToPlaylist
                            )
                            .testTag("now_playing_add_playlist_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlaylistAdd,
                            contentDescription = "Add to playlist",
                            tint = InkPrimary,
                            modifier = Modifier.size(22.dp)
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
                            audioSpectrum = audioSpectrum,
                            audioOutputDevice = audioOutputDevice,
                            isLiked = isLiked,
                            accent = accent,
                            onTogglePlayPause = onTogglePlayPause,
                            onSkipNext = onSkipNext,
                            onSkipPrevious = onSkipPrevious,
                            onSeekTo = onSeekTo,
                            onToggleShuffle = onToggleShuffle,
                            onCycleRepeat = onCycleRepeat,
                            onToggleLike = onToggleLike,
                            onOpenAudioOutput = onOpenAudioOutput,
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
}

@Composable
private fun MainPlayerTabContent(
    track: Track,
    playerState: PlayerState,
    audioSpectrum: AudioSpectrumFrame,
    audioOutputDevice: AudioOutputDevice,
    isLiked: Boolean,
    accent: Color,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleLike: () -> Unit,
    onOpenAudioOutput: () -> Unit,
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

    val liveBass by animateFloatAsState(
        targetValue = if (playerState.isPlaying) audioSpectrum.bass else 0f,
        animationSpec = tween(durationMillis = 75),
        label = "live_bass"
    )
    val liveLevel by animateFloatAsState(
        targetValue = if (playerState.isPlaying) audioSpectrum.level else 0f,
        animationSpec = tween(durationMillis = 75),
        label = "live_level"
    )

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
        // Large Glowing Artwork with Liquid Glass Optical Refraction + Live Swipe-to-Skip Physics
        Box(
            modifier = Modifier
                .fillMaxWidth(0.80f)
                .widthIn(max = 315.dp)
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
            // Soft luminous audio-reactive halo behind artwork
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val haloScale = playingArtworkScale * (1.06f + liveBass * 0.09f - dragFraction * 0.08f)
                        scaleX = haloScale
                        scaleY = haloScale
                        alpha = if (playerState.isPlaying) (0.85f + liveLevel * 0.15f) else 0.68f
                    }
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                accent.copy(alpha = 0.54f),
                                playerState.ambientPalette.secondary.copy(alpha = 0.24f),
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
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            translationX = artworkDragX.value
                            rotationZ = (artworkDragX.value / 34f).coerceIn(-11f, 11f)
                            val dynamicScale = playingArtworkScale * (1f + liveBass * 0.022f - dragFraction * 0.08f)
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
                        .clip(RoundedCornerShape(28.dp))
                ) {
                    // Crisp, razor-sharp album artwork (no self-distortion), framed with subtle specular rim
                    TrackArtwork(
                        track = animatedTrack,
                        size = 300.dp,
                        cornerRadius = 28.dp,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // True Liquid Glass Control Panel (refracts atmospheric backdrop + snowflakes behind controls)
        val panelShape = RoundedCornerShape(28.dp)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .liquidBackdropGlass(
                    shape = panelShape,
                    cornerRadius = 28.dp,
                    blurRadius = 22.dp,
                    refractionHeight = 16.dp,
                    refractionAmount = 22.dp,
                    chromaticAberration = true,
                    surfaceTint = Color(0x6E090B12),
                    fallbackColor = Color(0xE611131C),
                    borderHighlightAlpha = 0.42f,
                    accentBorderTint = accent
                )
                .clip(panelShape)
                .padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Title, Artist, Source Badge & Like Button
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
                            TrackSourceBadge(sourceType = track.sourceType, compact = false)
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

                Spacer(modifier = Modifier.height(10.dp))

                // Interactive Audio-Reactive Resonant Waveform Seek Bar
                ResonantWaveSeekBar(
                    positionMs = displayedPosMs,
                    durationMs = durationMs,
                    isPlaying = playerState.isPlaying,
                    audioSpectrum = audioSpectrum,
                    accentColor = accent,
                    secondaryColor = playerState.ambientPalette.secondary,
                    onScrub = { targetMs ->
                        isDraggingSlider = true
                        sliderDragMs = targetMs.toFloat()
                    },
                    onScrubFinished = { targetMs ->
                        onSeekTo(targetMs)
                        isDraggingSlider = false
                    },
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

                Spacer(modifier = Modifier.height(6.dp))

                // Transport Controls Row: Shuffle, Prev, Resonant Play/Pause, Next, Repeat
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

                    // Play/Pause Button with Audio-Reactive Resonant Halo Ring
                    Box(
                        modifier = Modifier.size(88.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val center = Offset(size.width / 2f, size.height / 2f)
                            val baseRadius = 34.dp.toPx()
                            val energy = (liveBass * 0.65f + liveLevel * 0.35f).coerceIn(0f, 1f)
                            if (playerState.isPlaying || energy > 0.02f) {
                                // Outer glowing resonant ripple ring
                                val outerRadius = baseRadius + 4.dp.toPx() + energy * 10.dp.toPx()
                                drawCircle(
                                    brush = Brush.radialGradient(
                                        colors = listOf(
                                            accent.copy(alpha = 0.22f + energy * 0.28f),
                                            playerState.ambientPalette.secondary.copy(alpha = 0.14f + energy * 0.18f),
                                            Color.Transparent
                                        ),
                                        center = center,
                                        radius = outerRadius + 6.dp.toPx()
                                    ),
                                    radius = outerRadius + 6.dp.toPx(),
                                    center = center
                                )
                                drawCircle(
                                    brush = Brush.sweepGradient(
                                        colors = listOf(
                                            accent.copy(alpha = 0.38f + energy * 0.50f),
                                            AuraCyan.copy(alpha = 0.45f + energy * 0.45f),
                                            playerState.ambientPalette.secondary.copy(alpha = 0.40f + energy * 0.45f),
                                            accent.copy(alpha = 0.38f + energy * 0.50f)
                                        ),
                                        center = center
                                    ),
                                    radius = outerRadius,
                                    center = center,
                                    style = Stroke(width = (1.6f + energy * 2.4f).dp.toPx())
                                )
                                // Inner secondary resonance wave ring
                                drawCircle(
                                    color = Color.White.copy(alpha = 0.16f + energy * 0.28f),
                                    radius = baseRadius + 2.dp.toPx() + energy * 5.dp.toPx(),
                                    center = center,
                                    style = Stroke(width = 1.2.dp.toPx())
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .size(68.dp)
                                .graphicsLayer {
                                    val pulse = 1f + liveBass * 0.055f
                                    scaleX = pulse
                                    scaleY = pulse
                                }
                                .shadow(18.dp, CircleShape, ambientColor = accent, spotColor = accent)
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

                Spacer(modifier = Modifier.height(10.dp))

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

                Spacer(modifier = Modifier.height(10.dp))

                // Real-Time Active Audio Output Device Pill (Bluetooth / Headphones / USB / Speaker)
                AudioOutputDevicePill(
                    device = audioOutputDevice,
                    accent = accent,
                    onClick = onOpenAudioOutput,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("audio_output_device_pill")
                )
            }
        }
    }
}

@Composable
private fun ResonantWaveSeekBar(
    positionMs: Long,
    durationMs: Long,
    isPlaying: Boolean,
    audioSpectrum: AudioSpectrumFrame,
    accentColor: Color,
    secondaryColor: Color,
    onScrub: (Long) -> Unit,
    onScrubFinished: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val fraction = (positionMs.toFloat() / durationMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
    var barWidthPx by remember { mutableFloatStateOf(1f) }
    var lastDraggedMs by remember { mutableFloatStateOf(positionMs.toFloat()) }

    val infiniteTransition = rememberInfiniteTransition(label = "resonant_wave_phase")
    val wavePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1250, easing = LinearEasing),
            repeatMode = AnimRepeatMode.Restart
        ),
        label = "wave_phase"
    )

    val waveActivity by animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0f,
        animationSpec = tween(durationMillis = 280),
        label = "wave_activity"
    )
    val smoothEnergy by animateFloatAsState(
        targetValue = if (isPlaying) (audioSpectrum.level * 0.55f + audioSpectrum.bass * 0.45f).coerceIn(0.14f, 1f) else 0f,
        animationSpec = tween(durationMillis = 80),
        label = "wave_energy"
    )

    fun xToMs(x: Float): Long {
        val ratio = (x / barWidthPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
        return (ratio * durationMs).toLong()
    }

    Box(
        modifier = modifier
            .height(48.dp)
            .onSizeChanged { barWidthPx = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(durationMs) {
                detectTapGestures { offset ->
                    val target = xToMs(offset.x)
                    onScrub(target)
                    onScrubFinished(target)
                }
            }
            .pointerInput(durationMs) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        val target = xToMs(offset.x)
                        lastDraggedMs = target.toFloat()
                        onScrub(target)
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        val target = xToMs(change.position.x)
                        lastDraggedMs = target.toFloat()
                        onScrub(target)
                    },
                    onDragEnd = {
                        onScrubFinished(lastDraggedMs.toLong())
                    },
                    onDragCancel = {
                        onScrubFinished(lastDraggedMs.toLong())
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cy = size.height / 2f
            val pad = 8.dp.toPx()
            val usableWidth = (size.width - pad * 2f).coerceAtLeast(1f)
            val startX = pad
            val endX = size.width - pad
            val thumbX = startX + usableWidth * fraction

            // Inactive frosted track
            drawLine(
                color = Color.White.copy(alpha = 0.20f),
                start = Offset(thumbX, cy),
                end = Offset(endX, cy),
                strokeWidth = 3.2.dp.toPx(),
                cap = StrokeCap.Round
            )

            // Active resonant undulating waveform along played progress
            val activeWidth = (thumbX - startX).coerceAtLeast(0f)
            if (activeWidth > 1f) {
                val path = Path()
                val steps = (activeWidth / 4f).toInt().coerceIn(24, 140)
                val maxAmp = (2.2.dp.toPx() + smoothEnergy * 8.2.dp.toPx()) * waveActivity
                val bands = audioSpectrum.bands

                for (i in 0..steps) {
                    val t = i.toFloat() / steps.toFloat()
                    val x = startX + activeWidth * t
                    // Taper smoothly at start & thumb ends
                    val envelope = sin(t * PI).toFloat().coerceIn(0f, 1f)
                    val bandIdx = ((t * (bands.size - 1)).toInt()).coerceIn(0, bands.lastIndex)
                    val bandBoost = 0.55f + (bands[bandIdx] * 0.75f)
                    val primaryWave = sin(x * 0.055f - wavePhase * 2.0f)
                    val harmonicWave = 0.42f * sin(x * 0.115f + wavePhase * 2.8f)
                    val y = cy + (primaryWave + harmonicWave) * maxAmp * envelope * bandBoost
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }

                // Soft luminous under-glow
                drawPath(
                    path = path,
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            accentColor.copy(alpha = 0.35f),
                            secondaryColor.copy(alpha = 0.40f),
                            AuraCyan.copy(alpha = 0.35f)
                        ),
                        startX = startX,
                        endX = thumbX.coerceAtLeast(startX + 1f)
                    ),
                    style = Stroke(
                        width = (6.5f + smoothEnergy * 3.0f).dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )

                // Crisp liquid-light core wave
                drawPath(
                    path = path,
                    brush = Brush.horizontalGradient(
                        colors = listOf(accentColor, secondaryColor, Color.White),
                        startX = startX,
                        endX = thumbX.coerceAtLeast(startX + 1f)
                    ),
                    style = Stroke(
                        width = 3.2.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
            }

            // Glowing liquid orb thumb
            val haloRadius = (10.5f + smoothEnergy * 5.0f).dp.toPx()
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.52f),
                        accentColor.copy(alpha = 0.32f),
                        Color.Transparent
                    ),
                    center = Offset(thumbX, cy),
                    radius = haloRadius
                ),
                radius = haloRadius,
                center = Offset(thumbX, cy)
            )
            drawCircle(
                color = Color.White,
                radius = 6.2.dp.toPx(),
                center = Offset(thumbX, cy)
            )
            drawCircle(
                color = accentColor.copy(alpha = 0.75f),
                radius = 6.2.dp.toPx(),
                center = Offset(thumbX, cy),
                style = Stroke(width = 1.4.dp.toPx())
            )
        }
    }
}

@Composable
private fun AudioOutputDevicePill(
    device: AudioOutputDevice,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val icon = when (device.type) {
        AudioOutputType.BLUETOOTH -> Icons.Default.BluetoothAudio
        AudioOutputType.WIRED_HEADSET -> Icons.Default.Headphones
        AudioOutputType.USB_AUDIO -> Icons.Default.Usb
        AudioOutputType.EXTERNAL_OTHER -> Icons.Default.Speaker
        AudioOutputType.SPEAKER -> Icons.Default.VolumeUp
    }
    val isExternal = device.type != AudioOutputType.SPEAKER

    GlassSurface(
        shape = RoundedCornerShape(18.dp),
        containerColor = if (isExternal) accent.copy(alpha = 0.20f) else GlassFillLight,
        borderColor = if (isExternal) accent.copy(alpha = 0.60f) else GlassBorderSubtle,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        modifier = modifier.tactilePressScale(
            pressedScale = 0.96f,
            enableHaptic = true,
            onClick = onClick
        )
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(if (isExternal) accent.copy(alpha = 0.35f) else Color.White.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = stringResource(R.string.audio_output_label),
                    tint = if (isExternal) Color.White else AuraCyan,
                    modifier = Modifier.size(16.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.audio_output_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = InkMuted
                )
                Text(
                    text = device.name,
                    style = MaterialTheme.typography.labelLarge,
                    color = InkPrimary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "Switch audio output",
                tint = InkSecondary,
                modifier = Modifier.size(20.dp)
            )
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
