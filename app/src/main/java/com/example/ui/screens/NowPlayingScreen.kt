package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BluetoothAudio
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speaker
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
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import com.example.R
import com.example.model.DownloadStatus
import com.example.model.LyricsLine
import com.example.model.LyricsState
import com.example.model.RepeatMode
import com.example.model.SleepTimerMode
import com.example.model.Track
import com.example.model.TrackSource
import com.example.model.formatDurationMs
import com.example.player.AudioOutputDevice
import com.example.player.AudioOutputType
import com.example.player.AudioSpectrumFrame
import com.example.player.PlayerState
import com.example.ui.components.AmbientGlowBackground
import com.example.ui.components.AppleMusicLyricsStage
import com.example.ui.components.ChristmasSnowfallOverlay
import com.example.ui.components.GlassSurface
import com.example.ui.components.LiveLyricsRibbon
import com.example.ui.components.LocalLiquidBackdropState
import com.example.ui.components.TrackArtwork
import com.example.ui.components.TrackSourceBadge
import com.example.ui.components.liquidBackdropGlass
import com.example.ui.components.liquidBackdropSource
import com.example.ui.components.rememberLiquidBackdropState
import com.example.ui.components.tactilePressScale
import com.example.ui.theme.AuraCyan
import com.example.ui.theme.AuraRose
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
    downloadStatus: DownloadStatus = DownloadStatus.Idle,
    onCollapse: () -> Unit,
    onSheetDragStart: () -> Unit = {},
    onSheetDragDelta: (Float) -> Unit = {},
    onSheetDragEnd: (Float) -> Unit = {},
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleLike: () -> Unit,
    onDownloadTrack: (Track) -> Unit = {},
    onRemoveOfflineTrack: (Track) -> Unit = {},
    onOpenAudioOutput: () -> Unit,
    onOpenAddToPlaylist: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onOpenPlaybackSpeed: () -> Unit,
    onJumpToQueueIndex: (Int) -> Unit,
    onMoveQueueItem: (Int, Int) -> Unit,
    onRemoveQueueItem: (Int) -> Unit,
    onClearUpcomingQueue: () -> Unit,
    onRefreshRelatedQueue: () -> Unit,
    onRetryLyrics: () -> Unit
) {
    var activeTab by remember { mutableStateOf(PlayerTab.PLAYER) }
    BackHandler {
        if (activeTab != PlayerTab.PLAYER) {
            activeTab = PlayerTab.PLAYER
        } else {
            onCollapse()
        }
    }

    val track = playerState.currentTrack ?: return
    val accent = playerState.ambientPalette.primary
    val haptic = LocalHapticFeedback.current
    val playerBackdrop = rememberLiquidBackdropState()

    // Tracks whether a nested downward overscroll is currently pulling the Apple Music sheet down
    var nestedSheetPulling by remember { mutableStateOf(false) }

    val sheetNestedScrollConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && nestedSheetPulling) {
                    // While already pulling the sheet, consume both down & up drag smoothly 1:1
                    onSheetDragDelta(available.y)
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                // When inner scroll (Player/Queue/Lyrics) is at top & user drags down, hand off to sheet
                if (source == NestedScrollSource.UserInput && available.y > 0f) {
                    if (!nestedSheetPulling) {
                        nestedSheetPulling = true
                        onSheetDragStart()
                    }
                    onSheetDragDelta(available.y)
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (nestedSheetPulling) {
                    nestedSheetPulling = false
                    onSheetDragEnd(available.y)
                    return available
                }
                return Velocity.Zero
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(sheetNestedScrollConnection)
    ) {
        // Dedicated Sibling Backdrop Source for Now Playing Liquid Glass chrome
        Box(
            modifier = Modifier
                .fillMaxSize()
                .liquidBackdropSource(playerBackdrop)
        ) {
            AmbientGlowBackground(
                palette = playerState.ambientPalette,
                intensity = 1.45f
            )

            // Soft Apple Music-style bottom vignette so white controls float crisply with zero heavy card
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0x28000000),
                                Color.Transparent,
                                Color(0x52050609),
                                Color(0xA6040508)
                            )
                        )
                    )
            )

            ChristmasSnowfallOverlay(
                visible = snowfallEnabled,
                flakeCount = 42,
                modifier = Modifier.fillMaxSize()
            )
        }

        CompositionLocalProvider(LocalLiquidBackdropState provides playerBackdrop) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 22.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Apple Music minimal drag handle pill (1:1 finger-tracked swipe down or tap to collapse)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pointerInput(Unit) {
                            val velocityTracker = VelocityTracker()
                            detectVerticalDragGestures(
                                onDragStart = {
                                    velocityTracker.resetTracking()
                                    onSheetDragStart()
                                },
                                onDragEnd = {
                                    val velocityY = velocityTracker.calculateVelocity().y
                                    onSheetDragEnd(velocityY)
                                },
                                onDragCancel = {
                                    onSheetDragEnd(0f)
                                },
                                onVerticalDrag = { change, dragAmount ->
                                    velocityTracker.addPosition(change.uptimeMillis, change.position)
                                    onSheetDragDelta(dragAmount)
                                }
                            )
                        }
                        .clickable { onCollapse() }
                        .padding(top = 8.dp, bottom = 12.dp)
                        .testTag("collapse_now_playing_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .width(42.dp)
                            .height(5.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.40f))
                    )
                }

                // Compact Mini Track Header when browsing Lyrics or Up Next (Apple Music pattern)
                AnimatedVisibility(
                    visible = activeTab != PlayerTab.PLAYER,
                    enter = fadeIn(tween(220)) + slideInVertically(tween(240)) { -it / 3 },
                    exit = fadeOut(tween(150)) + slideOutVertically(tween(160)) { -it / 3 }
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 560.dp)
                            .padding(bottom = 10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TrackArtwork(
                                track = track,
                                size = 48.dp,
                                cornerRadius = 10.dp,
                                modifier = Modifier
                                    .tactilePressScale(pressedScale = 0.94f, onClick = { activeTab = PlayerTab.PLAYER })
                                    .testTag("player_tab_player")
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { activeTab = PlayerTab.PLAYER }
                            ) {
                                Text(
                                    text = track.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = track.artist,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.68f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onTogglePlayPause()
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = if (playerState.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = if (playerState.isPlaying) "Pause" else "Play",
                                    tint = Color.White,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                            IconButton(
                                onClick = { activeTab = PlayerTab.PLAYER },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.KeyboardArrowDown,
                                    contentDescription = "Back to player",
                                    tint = Color.White.copy(alpha = 0.80f),
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }

                        if (activeTab == PlayerTab.LYRICS) {
                            Spacer(modifier = Modifier.height(8.dp))
                            val headerProgress = (playerState.positionMs.toFloat() / playerState.durationMs.coerceAtLeast(1L).toFloat())
                                .coerceIn(0f, 1f)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(2.5.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.16f))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(headerProgress)
                                        .height(2.5.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.88f))
                                )
                            }
                        }
                    }
                }

                // Main Content Area: Player / Lyrics / Up Next with Apple Music vertical slide-scale transition
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .widthIn(max = 560.dp)
                ) {
                    AnimatedContent(
                        targetState = activeTab,
                        transitionSpec = {
                            val enteringSubView = targetState != PlayerTab.PLAYER
                            if (enteringSubView) {
                                (fadeIn(tween(240)) + slideInVertically(tween(260)) { it / 10 } + scaleIn(initialScale = 0.96f, animationSpec = tween(260))) togetherWith
                                    (fadeOut(tween(160)) + scaleOut(targetScale = 0.95f, animationSpec = tween(180)))
                            } else {
                                (fadeIn(tween(240)) + scaleIn(initialScale = 0.95f, animationSpec = tween(260))) togetherWith
                                    (fadeOut(tween(160)) + slideOutVertically(tween(200)) { it / 10 } + scaleOut(targetScale = 0.96f, animationSpec = tween(180)))
                            }
                        },
                        label = "now_playing_tab_transition"
                    ) { tab ->
                        when (tab) {
                            PlayerTab.PLAYER -> AppleMinimalPlayerContent(
                                track = track,
                                playerState = playerState,
                                lyricsState = lyricsState,
                                audioSpectrum = audioSpectrum,
                                isLiked = isLiked,
                                downloadStatus = downloadStatus,
                                accent = accent,
                                onTogglePlayPause = onTogglePlayPause,
                                onSkipNext = onSkipNext,
                                onSkipPrevious = onSkipPrevious,
                                onSeekTo = onSeekTo,
                                onToggleShuffle = onToggleShuffle,
                                onCycleRepeat = onCycleRepeat,
                                onToggleLike = onToggleLike,
                                onDownloadTrack = { onDownloadTrack(track) },
                                onRemoveOfflineTrack = { onRemoveOfflineTrack(track) },
                                onOpenAddToPlaylist = onOpenAddToPlaylist,
                                onOpenLyrics = { activeTab = PlayerTab.LYRICS }
                            )

                            PlayerTab.UP_NEXT -> QueueTabContent(
                                queue = playerState.queue,
                                currentIndex = playerState.currentIndex,
                                relatedTrackIds = playerState.relatedTrackIds,
                                isLoadingRelated = playerState.isLoadingRelated,
                                relatedSeedTitle = playerState.relatedSeedTitle,
                                accent = accent,
                                onJumpTo = onJumpToQueueIndex,
                                onMoveItem = onMoveQueueItem,
                                onRemoveItem = onRemoveQueueItem,
                                onClearUpcoming = onClearUpcomingQueue,
                                onRefreshRelated = onRefreshRelatedQueue
                            )

                            PlayerTab.LYRICS -> AppleMusicLyricsStage(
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

                Spacer(modifier = Modifier.height(10.dp))

                // Apple Music Minimal Bottom Utility Dock (Lyrics • Timer • Audio Output Glass Pill • Speed • Queue)
                AppleBottomUtilityDock(
                    activeTab = activeTab,
                    audioOutputDevice = audioOutputDevice,
                    sleepTimerActive = playerState.sleepTimerMode != SleepTimerMode.OFF,
                    playbackSpeed = playerState.playbackSpeed,
                    accent = accent,
                    onToggleLyrics = {
                        activeTab = if (activeTab == PlayerTab.LYRICS) PlayerTab.PLAYER else PlayerTab.LYRICS
                    },
                    onOpenSleepTimer = onOpenSleepTimer,
                    onOpenAudioOutput = onOpenAudioOutput,
                    onOpenPlaybackSpeed = onOpenPlaybackSpeed,
                    onToggleQueue = {
                        activeTab = if (activeTab == PlayerTab.UP_NEXT) PlayerTab.PLAYER else PlayerTab.UP_NEXT
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 560.dp)
                )
            }
        }
    }
}

@Composable
private fun AppleMinimalPlayerContent(
    track: Track,
    playerState: PlayerState,
    lyricsState: LyricsState,
    audioSpectrum: AudioSpectrumFrame,
    isLiked: Boolean,
    downloadStatus: DownloadStatus,
    accent: Color,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleLike: () -> Unit,
    onDownloadTrack: () -> Unit,
    onRemoveOfflineTrack: () -> Unit,
    onOpenAddToPlaylist: () -> Unit,
    onOpenLyrics: () -> Unit
) {
    var isDraggingSlider by remember { mutableStateOf(false) }
    var sliderDragMs by remember { mutableFloatStateOf(0f) }
    var swipeDirection by remember { mutableIntStateOf(1) }
    val artworkDragX = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current

    val durationMs = playerState.durationMs.coerceAtLeast(1L)
    val displayedPosMs = if (isDraggingSlider) sliderDragMs.toLong() else playerState.positionMs.coerceIn(0L, durationMs)
    val remainingMs = (durationMs - displayedPosMs).coerceAtLeast(0L)

    val hasInlineLyrics = when (lyricsState) {
        is LyricsState.Synced -> lyricsState.lines.isNotEmpty()
        is LyricsState.Plain -> lyricsState.text.isNotBlank()
        LyricsState.Loading -> true
        else -> false
    }
    val artworkWidthFraction by animateFloatAsState(
        targetValue = if (hasInlineLyrics) 0.78f else 0.88f,
        animationSpec = spring(dampingRatio = 0.84f, stiffness = Spring.StiffnessMediumLow),
        label = "artwork_width_fraction"
    )

    val liveBass by animateFloatAsState(
        targetValue = if (playerState.isPlaying) audioSpectrum.bass else 0f,
        animationSpec = tween(durationMillis = 80),
        label = "live_bass"
    )
    val liveLevel by animateFloatAsState(
        targetValue = if (playerState.isPlaying) audioSpectrum.level else 0f,
        animationSpec = tween(durationMillis = 80),
        label = "live_level"
    )

    // Apple Music iconic artwork breathing: full proud size while playing, gently settles down when paused
    val playingArtworkScale by animateFloatAsState(
        targetValue = if (playerState.isPlaying) 1.0f else 0.88f,
        animationSpec = spring(
            dampingRatio = 0.78f,
            stiffness = Spring.StiffnessLow
        ),
        label = "artwork_playing_scale"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceEvenly
    ) {
        // Subtle Crossfade / 30s Preload Whisper Pill (only shown when preloaded or crossfading)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(26.dp),
            contentAlignment = Alignment.Center
        ) {
            val statusLabel = when {
                playerState.isCrossfading -> "Sync Crossfading…"
                !playerState.preloadedNextTrackTitle.isNullOrBlank() -> "Up Next Ready • ${playerState.preloadedNextTrackTitle}"
                else -> null
            }
            androidx.compose.animation.AnimatedVisibility(
                visible = statusLabel != null,
                enter = fadeIn(tween(300)),
                exit = fadeOut(tween(250))
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.10f))
                        .border(0.75.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(50))
                        .padding(horizontal = 10.dp, vertical = 3.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.GraphicEq,
                        contentDescription = null,
                        tint = if (playerState.isCrossfading) AuraCyan else Color.White.copy(alpha = 0.78f),
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = statusLabel.orEmpty(),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 240.dp)
                    )
                }
            }
        }

        // Large Apple Music Hero Album Artwork (crisp HD, black-bar trimmed, swipe left/right to skip)
        Box(
            modifier = Modifier
                .fillMaxWidth(artworkWidthFraction)
                .widthIn(max = if (hasInlineLyrics) 308.dp else 356.dp)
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
            AnimatedContent(
                targetState = track,
                transitionSpec = {
                    val dir = swipeDirection
                    (slideInHorizontally(
                        animationSpec = spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow)
                    ) { dir * (it / 2) } + fadeIn(tween(240)) + scaleIn(initialScale = 0.90f, animationSpec = tween(240))) togetherWith
                        (slideOutHorizontally(tween(180)) { -dir * (it / 2) } + fadeOut(tween(160)) + scaleOut(targetScale = 0.90f, animationSpec = tween(160)))
                },
                contentKey = { it.id },
                label = "artwork_track_switch"
            ) { animatedTrack ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            translationX = artworkDragX.value
                            rotationZ = (artworkDragX.value / 38f).coerceIn(-10f, 10f)
                            val dynamicScale = playingArtworkScale * (1f + liveBass * 0.014f - dragFraction * 0.06f)
                            scaleX = dynamicScale
                            scaleY = dynamicScale
                            alpha = 1f - (dragFraction * 0.30f)
                        }
                        .shadow(
                            elevation = if (playerState.isPlaying) 32.dp else 12.dp,
                            shape = RoundedCornerShape(20.dp),
                            ambientColor = Color.Black,
                            spotColor = accent.copy(alpha = 0.65f)
                        )
                        .clip(RoundedCornerShape(20.dp))
                ) {
                    TrackArtwork(
                        track = animatedTrack,
                        size = 340.dp,
                        cornerRadius = 20.dp,
                        isHero = true,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        // Apple Music Live Synced Lyrics Ribbon directly inside Now Playing (tap to open full screen)
        LiveLyricsRibbon(
            lyricsState = lyricsState,
            positionMs = displayedPosMs,
            accent = accent,
            onExpandLyrics = onOpenLyrics,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp, bottom = 4.dp)
        )

        Spacer(modifier = Modifier.height(if (hasInlineLyrics) 6.dp else 16.dp))

        // Floating Apple Music Typography & Minimal Glass Action Buttons (no heavy box!)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 22.sp,
                            letterSpacing = (-0.3).sp
                        ),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = track.artist,
                            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp),
                            color = Color.White.copy(alpha = 0.68f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        TrackSourceBadge(sourceType = track.sourceType, compact = true)
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                // Compact circular Liquid Glass Heart button
                val heartScale by animateFloatAsState(
                    targetValue = if (isLiked) 1.16f else 1.0f,
                    animationSpec = spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMedium),
                    label = "now_playing_heart_scale"
                )
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(40.dp)
                        .liquidBackdropGlass(
                            shape = CircleShape,
                            cornerRadius = 20.dp,
                            blurRadius = 16.dp,
                            refractionHeight = 10.dp,
                            refractionAmount = 14.dp,
                            surfaceTint = Color(0x5210121A),
                            fallbackColor = Color(0x99161924),
                            borderHighlightAlpha = 0.30f
                        )
                        .clip(CircleShape)
                        .tactilePressScale(
                            pressedScale = 0.88f,
                            enableHaptic = true,
                            onClick = onToggleLike
                        )
                        .testTag("now_playing_like_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isLiked) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                        contentDescription = if (isLiked) "Unlike song" else "Like song",
                        tint = if (isLiked) AuraRose else Color.White.copy(alpha = 0.90f),
                        modifier = Modifier
                            .size(20.dp)
                            .graphicsLayer {
                                scaleX = heartScale
                                scaleY = heartScale
                            }
                    )
                }

                Spacer(modifier = Modifier.width(4.dp))

                if (track.sourceType != TrackSource.LOCAL) {
                    // Compact circular Liquid Glass Offline Download button
                    val downloadEmerald = Color(0xFF10B981)
                    val downloadAmber = Color(0xFFF59E0B)
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(40.dp)
                            .liquidBackdropGlass(
                                shape = CircleShape,
                                cornerRadius = 20.dp,
                                blurRadius = 16.dp,
                                refractionHeight = 10.dp,
                                refractionAmount = 14.dp,
                                surfaceTint = Color(0x5210121A),
                                fallbackColor = Color(0x99161924),
                                borderHighlightAlpha = 0.30f,
                                accentBorderTint = if (downloadStatus is DownloadStatus.Downloaded) downloadEmerald else null
                            )
                            .clip(CircleShape)
                            .tactilePressScale(
                                pressedScale = 0.88f,
                                enableHaptic = true,
                                onClick = {
                                    when (downloadStatus) {
                                        is DownloadStatus.Downloaded -> onRemoveOfflineTrack()
                                        is DownloadStatus.Downloading -> Unit
                                        DownloadStatus.Idle, is DownloadStatus.Failed -> onDownloadTrack()
                                    }
                                }
                            )
                            .testTag("now_playing_download_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        when (downloadStatus) {
                            is DownloadStatus.Downloading -> {
                                CircularProgressIndicator(
                                    progress = { downloadStatus.progress.coerceIn(0.06f, 1f) },
                                    color = AuraCyan,
                                    trackColor = Color.White.copy(alpha = 0.16f),
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            is DownloadStatus.Downloaded -> {
                                Icon(
                                    imageVector = Icons.Default.DownloadDone,
                                    contentDescription = "Downloaded offline — tap to remove",
                                    tint = downloadEmerald,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            is DownloadStatus.Failed -> {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = "Retry offline download",
                                    tint = downloadAmber,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            DownloadStatus.Idle -> {
                                Icon(
                                    imageVector = Icons.Default.Download,
                                    contentDescription = "Download for offline playback",
                                    tint = Color.White.copy(alpha = 0.90f),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(4.dp))
                }

                // Compact circular Liquid Glass Add-to-Playlist button
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(40.dp)
                        .liquidBackdropGlass(
                            shape = CircleShape,
                            cornerRadius = 20.dp,
                            blurRadius = 16.dp,
                            refractionHeight = 10.dp,
                            refractionAmount = 14.dp,
                            surfaceTint = Color(0x5210121A),
                            fallbackColor = Color(0x99161924),
                            borderHighlightAlpha = 0.30f
                        )
                        .clip(CircleShape)
                        .tactilePressScale(
                            pressedScale = 0.88f,
                            enableHaptic = true,
                            onClick = onOpenAddToPlaylist
                        )
                        .testTag("now_playing_add_playlist_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.PlaylistAdd,
                        contentDescription = "Add to playlist",
                        tint = Color.White.copy(alpha = 0.90f),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Floating Resonant Waveform Seek Bar (clean & airy directly over canvas)
            ResonantWaveSeekBar(
                positionMs = displayedPosMs,
                durationMs = durationMs,
                isPlaying = playerState.isPlaying,
                audioSpectrum = audioSpectrum,
                accentColor = Color.White,
                secondaryColor = accent,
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
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = formatDurationMs(displayedPosMs),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                    color = Color.White.copy(alpha = 0.58f)
                )
                Text(
                    text = "-${formatDurationMs(remainingMs)}",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                    color = Color.White.copy(alpha = 0.58f)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Iconic Apple Music Airy Transport Row: Shuffle • Prev • Play/Pause Halo • Next • Repeat
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                MinimalToggleIcon(
                    icon = Icons.Default.Shuffle,
                    contentDescription = "Toggle shuffle",
                    active = playerState.shuffleEnabled,
                    onClick = onToggleShuffle,
                    modifier = Modifier.testTag("shuffle_button")
                )

                IconButton(
                    onClick = {
                        swipeDirection = -1
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSkipPrevious()
                    },
                    modifier = Modifier
                        .size(56.dp)
                        .testTag("prev_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.SkipPrevious,
                        contentDescription = "Previous track",
                        tint = Color.White,
                        modifier = Modifier.size(38.dp)
                    )
                }

                // Hero Play/Pause with Refined Resonant Audio Halo + Liquid Glass feel
                Box(
                    modifier = Modifier.size(90.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val baseRadius = 35.dp.toPx()
                        val energy = (liveBass * 0.65f + liveLevel * 0.35f).coerceIn(0f, 1f)
                        if (playerState.isPlaying || energy > 0.02f) {
                            val outerRadius = baseRadius + 4.dp.toPx() + energy * 9.dp.toPx()
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        Color.White.copy(alpha = 0.16f + energy * 0.18f),
                                        accent.copy(alpha = 0.14f + energy * 0.16f),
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
                                        Color.White.copy(alpha = 0.32f + energy * 0.42f),
                                        accent.copy(alpha = 0.42f + energy * 0.40f),
                                        AuraCyan.copy(alpha = 0.35f + energy * 0.35f),
                                        Color.White.copy(alpha = 0.32f + energy * 0.42f)
                                    ),
                                    center = center
                                ),
                                radius = outerRadius,
                                center = center,
                                style = Stroke(width = (1.4f + energy * 2.0f).dp.toPx())
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(70.dp)
                            .graphicsLayer {
                                val pulse = 1f + liveBass * 0.045f
                                scaleX = pulse
                                scaleY = pulse
                            }
                            .liquidBackdropGlass(
                                shape = CircleShape,
                                cornerRadius = 35.dp,
                                blurRadius = 20.dp,
                                refractionHeight = 14.dp,
                                refractionAmount = 18.dp,
                                surfaceTint = Color(0x36FFFFFF),
                                fallbackColor = Color(0xE8F8FAFC),
                                borderHighlightAlpha = 0.55f
                            )
                            .clip(CircleShape)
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
                                strokeWidth = 2.4.dp,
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
                                    modifier = Modifier.size(38.dp)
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
                        .size(56.dp)
                        .testTag("next_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.SkipNext,
                        contentDescription = "Next track",
                        tint = Color.White,
                        modifier = Modifier.size(38.dp)
                    )
                }

                MinimalToggleIcon(
                    icon = if (playerState.repeatMode == RepeatMode.ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                    contentDescription = "Cycle repeat mode",
                    active = playerState.repeatMode != RepeatMode.OFF,
                    onClick = onCycleRepeat,
                    modifier = Modifier.testTag("repeat_button")
                )
            }
        }
    }
}

@Composable
private fun MinimalToggleIcon(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .tactilePressScale(pressedScale = 0.90f, enableHaptic = true, onClick = onClick),
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (active) Color.White else Color.White.copy(alpha = 0.48f),
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.height(3.dp))
        Box(
            modifier = Modifier
                .size(4.dp)
                .clip(CircleShape)
                .background(if (active) Color.White else Color.Transparent)
        )
    }
}

/**
 * Single airy Apple Music-style bottom utility row:
 * Lyrics • Sleep Timer • Compact Liquid Glass Audio Output Pill • Speed • Up Next Queue
 */
@Composable
private fun AppleBottomUtilityDock(
    activeTab: PlayerTab,
    audioOutputDevice: AudioOutputDevice,
    sleepTimerActive: Boolean,
    playbackSpeed: Float,
    accent: Color,
    onToggleLyrics: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onOpenAudioOutput: () -> Unit,
    onOpenPlaybackSpeed: () -> Unit,
    onToggleQueue: () -> Unit,
    modifier: Modifier = Modifier
) {
    val deviceIcon = when (audioOutputDevice.type) {
        AudioOutputType.BLUETOOTH -> Icons.Default.BluetoothAudio
        AudioOutputType.WIRED_HEADSET -> Icons.Default.Headphones
        AudioOutputType.USB_AUDIO -> Icons.Default.Usb
        AudioOutputType.EXTERNAL_OTHER -> Icons.Default.Speaker
        AudioOutputType.SPEAKER -> Icons.Default.VolumeUp
    }
    val isExternalDevice = audioOutputDevice.type != AudioOutputType.SPEAKER
    val pillShape = RoundedCornerShape(50)

    Row(
        modifier = modifier.padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Lyrics button
        DockMinimalCircleButton(
            active = activeTab == PlayerTab.LYRICS,
            onClick = onToggleLyrics,
            modifier = Modifier.testTag("player_tab_lyrics")
        ) {
            Icon(
                imageVector = Icons.Default.Lyrics,
                contentDescription = "Lyrics",
                tint = if (activeTab == PlayerTab.LYRICS) Color.White else Color.White.copy(alpha = 0.68f),
                modifier = Modifier.size(21.dp)
            )
        }

        // Sleep Timer button
        DockMinimalCircleButton(
            active = sleepTimerActive,
            onClick = onOpenSleepTimer,
            modifier = Modifier.testTag("sleep_timer_button")
        ) {
            Icon(
                imageVector = Icons.Default.Timer,
                contentDescription = "Sleep Timer",
                tint = if (sleepTimerActive) AuraCyan else Color.White.copy(alpha = 0.68f),
                modifier = Modifier.size(20.dp)
            )
        }

        // Center Compact Apple AirPlay-style Liquid Glass Audio Output Pill
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier
                .weight(1f, fill = false)
                .padding(horizontal = 8.dp)
                .height(38.dp)
                .liquidBackdropGlass(
                    shape = pillShape,
                    cornerRadius = 19.dp,
                    blurRadius = 18.dp,
                    refractionHeight = 10.dp,
                    refractionAmount = 14.dp,
                    surfaceTint = if (isExternalDevice) accent.copy(alpha = 0.24f) else Color(0x540B0D14),
                    fallbackColor = Color(0xB8141722),
                    borderHighlightAlpha = 0.34f,
                    accentBorderTint = if (isExternalDevice) AuraCyan else null
                )
                .clip(pillShape)
                .tactilePressScale(pressedScale = 0.94f, enableHaptic = true, onClick = onOpenAudioOutput)
                .padding(horizontal = 13.dp)
                .testTag("audio_output_device_pill")
        ) {
            Icon(
                imageVector = deviceIcon,
                contentDescription = stringResource(R.string.audio_output_label),
                tint = if (isExternalDevice) AuraCyan else Color.White.copy(alpha = 0.85f),
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = audioOutputDevice.name,
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.90f),
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 126.dp)
            )
        }

        // Playback Speed minimal pill button
        DockMinimalCircleButton(
            active = playbackSpeed != 1.0f,
            onClick = onOpenPlaybackSpeed,
            modifier = Modifier.testTag("playback_speed_button")
        ) {
            Text(
                text = "${playbackSpeed}x",
                style = MaterialTheme.typography.labelSmall,
                color = if (playbackSpeed != 1.0f) AuraCyan else Color.White.copy(alpha = 0.72f),
                fontWeight = FontWeight.SemiBold
            )
        }

        // Up Next Queue button
        DockMinimalCircleButton(
            active = activeTab == PlayerTab.UP_NEXT,
            onClick = onToggleQueue,
            modifier = Modifier.testTag("player_tab_up_next")
        ) {
            Icon(
                imageVector = Icons.Default.QueueMusic,
                contentDescription = "Up Next Queue",
                tint = if (activeTab == PlayerTab.UP_NEXT) Color.White else Color.White.copy(alpha = 0.68f),
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun DockMinimalCircleButton(
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Box(
        modifier = modifier
            .size(44.dp)
            .then(
                if (active) {
                    Modifier
                        .liquidBackdropGlass(
                            shape = CircleShape,
                            cornerRadius = 22.dp,
                            blurRadius = 16.dp,
                            refractionHeight = 10.dp,
                            refractionAmount = 14.dp,
                            surfaceTint = Color(0x40FFFFFF),
                            fallbackColor = Color(0x55FFFFFF),
                            borderHighlightAlpha = 0.45f
                        )
                        .clip(CircleShape)
                } else {
                    Modifier.clip(CircleShape)
                }
            )
            .tactilePressScale(pressedScale = 0.88f, enableHaptic = true, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        content()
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
            .height(44.dp)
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
            val pad = 6.dp.toPx()
            val usableWidth = (size.width - pad * 2f).coerceAtLeast(1f)
            val startX = pad
            val endX = size.width - pad
            val thumbX = startX + usableWidth * fraction

            // Clean Apple Music translucent inactive track
            drawLine(
                color = Color.White.copy(alpha = 0.22f),
                start = Offset(thumbX, cy),
                end = Offset(endX, cy),
                strokeWidth = 3.dp.toPx(),
                cap = StrokeCap.Round
            )

            // Active resonant undulating waveform along played progress
            val activeWidth = (thumbX - startX).coerceAtLeast(0f)
            if (activeWidth > 1f) {
                val path = Path()
                val steps = (activeWidth / 4f).toInt().coerceIn(24, 140)
                val maxAmp = (1.8.dp.toPx() + smoothEnergy * 6.5.dp.toPx()) * waveActivity
                val bands = audioSpectrum.bands

                for (i in 0..steps) {
                    val t = i.toFloat() / steps.toFloat()
                    val x = startX + activeWidth * t
                    val envelope = sin(t * PI).toFloat().coerceIn(0f, 1f)
                    val bandIdx = ((t * (bands.size - 1)).toInt()).coerceIn(0, bands.lastIndex)
                    val bandBoost = 0.55f + (bands[bandIdx] * 0.70f)
                    val primaryWave = sin(x * 0.055f - wavePhase * 2.0f)
                    val harmonicWave = 0.38f * sin(x * 0.115f + wavePhase * 2.6f)
                    val y = cy + (primaryWave + harmonicWave) * maxAmp * envelope * bandBoost
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }

                // Soft under-glow
                drawPath(
                    path = path,
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            secondaryColor.copy(alpha = 0.30f),
                            accentColor.copy(alpha = 0.34f)
                        ),
                        startX = startX,
                        endX = thumbX.coerceAtLeast(startX + 1f)
                    ),
                    style = Stroke(
                        width = (5.5f + smoothEnergy * 2.4f).dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )

                // Crisp pure-white resonant wave line
                drawPath(
                    path = path,
                    brush = Brush.horizontalGradient(
                        colors = listOf(Color.White.copy(alpha = 0.85f), Color.White),
                        startX = startX,
                        endX = thumbX.coerceAtLeast(startX + 1f)
                    ),
                    style = Stroke(
                        width = 3.0.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
            }

            // Minimalist glowing thumb dot
            val haloRadius = (7.5f + smoothEnergy * 4.5f).dp.toPx()
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.45f),
                        secondaryColor.copy(alpha = 0.20f),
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
                radius = 5.5.dp.toPx(),
                center = Offset(thumbX, cy)
            )
        }
    }
}

@Composable
private fun QueueTabContent(
    queue: List<Track>,
    currentIndex: Int,
    relatedTrackIds: Set<String>,
    isLoadingRelated: Boolean,
    relatedSeedTitle: String?,
    accent: Color,
    onJumpTo: (Int) -> Unit,
    onMoveItem: (Int, Int) -> Unit,
    onRemoveItem: (Int) -> Unit,
    onClearUpcoming: () -> Unit,
    onRefreshRelated: () -> Unit
) {
    val firstUpcomingRelatedIndex = remember(queue, currentIndex, relatedTrackIds) {
        val start = (currentIndex + 1).coerceAtLeast(0)
        (start until queue.size).firstOrNull { queue[it].id in relatedTrackIds } ?: -1
    }

    val spinTransition = rememberInfiniteTransition(label = "related_refresh_spin")
    val refreshRotation by spinTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = LinearEasing),
            repeatMode = AnimRepeatMode.Restart
        ),
        label = "refresh_rotation"
    )

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${stringResource(R.string.up_next_title)} (${queue.size})",
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
                if (!relatedSeedTitle.isNullOrBlank()) {
                    Text(
                        text = "${stringResource(R.string.related_vibe_section)} • $relatedSeedTitle",
                        style = MaterialTheme.typography.labelSmall,
                        color = AuraCyan.copy(alpha = 0.90f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (queue.isNotEmpty()) {
                    IconButton(
                        onClick = onRefreshRelated,
                        enabled = !isLoadingRelated,
                        modifier = Modifier.testTag("refresh_related_queue_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = stringResource(R.string.related_vibe_refresh),
                            tint = if (isLoadingRelated) AuraCyan else Color.White.copy(alpha = 0.88f),
                            modifier = Modifier
                                .size(22.dp)
                                .graphicsLayer {
                                    rotationZ = if (isLoadingRelated) refreshRotation else 0f
                                }
                        )
                    }
                }
                if (queue.size > 1) {
                    TextButton(
                        onClick = onClearUpcoming,
                        modifier = Modifier.testTag("clear_upcoming_queue_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteSweep,
                            contentDescription = null,
                            tint = InkSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.up_next_clear), color = InkSecondary)
                    }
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
                contentPadding = PaddingValues(bottom = 12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                itemsIndexed(queue, key = { _, t -> t.id }) { index, track ->
                    val isCurrent = index == currentIndex
                    val isRelated = index > currentIndex && track.id in relatedTrackIds

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateItem()
                    ) {
                        if (index == firstUpcomingRelatedIndex) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .padding(top = 4.dp, bottom = 8.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(AuraCyan.copy(alpha = 0.14f))
                                    .border(0.75.dp, AuraCyan.copy(alpha = 0.36f), RoundedCornerShape(50))
                                    .padding(horizontal = 12.dp, vertical = 5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = null,
                                    tint = AuraCyan,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (!relatedSeedTitle.isNullOrBlank()) {
                                        "${stringResource(R.string.related_vibe_section)} • $relatedSeedTitle"
                                    } else {
                                        stringResource(R.string.related_vibe_section)
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White.copy(alpha = 0.94f),
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        GlassSurface(
                            shape = RoundedCornerShape(16.dp),
                            containerColor = when {
                                isCurrent -> accent.copy(alpha = 0.24f)
                                isRelated -> AuraCyan.copy(alpha = 0.09f)
                                else -> GlassFillLight
                            },
                            borderColor = when {
                                isCurrent -> accent.copy(alpha = 0.72f)
                                isRelated -> AuraCyan.copy(alpha = 0.32f)
                                else -> GlassBorderSubtle
                            },
                            contentPadding = PaddingValues(start = 10.dp, end = 2.dp, top = 6.dp, bottom = 6.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onJumpTo(index) }
                                .testTag("queue_item_$index")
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
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = if (isCurrent) "Đang phát • ${track.artist}" else track.artist,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isCurrent) AuraCyan else InkSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (isRelated) {
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(50))
                                                    .background(AuraCyan.copy(alpha = 0.18f))
                                                    .border(0.6.dp, AuraCyan.copy(alpha = 0.45f), RoundedCornerShape(50))
                                                    .padding(horizontal = 6.dp, vertical = 1.dp)
                                            ) {
                                                Text(
                                                    text = stringResource(R.string.related_vibe_chip),
                                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                    color = AuraCyan,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }
                                }
                                if (index > 0) {
                                    IconButton(
                                        onClick = { onMoveItem(index, index - 1) },
                                        modifier = Modifier.testTag("queue_move_up_$index")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.ArrowUpward,
                                            contentDescription = "Move up",
                                            tint = InkSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                if (index < queue.lastIndex) {
                                    IconButton(
                                        onClick = { onMoveItem(index, index + 1) },
                                        modifier = Modifier.testTag("queue_move_down_$index")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.ArrowDownward,
                                            contentDescription = "Move down",
                                            tint = InkSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { onRemoveItem(index) },
                                    modifier = Modifier.testTag("queue_remove_$index")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Remove from queue",
                                        tint = InkMuted,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                if (isLoadingRelated) {
                    item(key = "related_loading_indicator") {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 10.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(GlassFillLight)
                                .border(0.75.dp, AuraCyan.copy(alpha = 0.28f), RoundedCornerShape(16.dp))
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            CircularProgressIndicator(
                                color = AuraCyan,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = stringResource(R.string.related_vibe_loading),
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                        }
                    }
                }
            }
        }
    }
}
