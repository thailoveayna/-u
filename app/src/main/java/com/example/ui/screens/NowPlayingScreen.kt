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
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.items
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
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.BluetoothAudio
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircleOutline
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PersonOff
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
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material.icons.filled.VerticalAlignTop
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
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
import com.example.model.isKaraokeBeat
import com.example.model.isYouTubeVideo
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.player.AudioOutputDevice
import com.example.player.AudioOutputType
import com.example.player.AudioSpectrumBus
import com.example.player.AudioSpectrumFrame
import com.example.player.PlayerState
import com.example.player.VocalRemoverMode
import com.example.player.VocalRemoverSettings
import androidx.compose.ui.graphics.lerp
import com.example.ui.components.AmbientGlowBackground
import com.example.ui.components.AppleMusicLyricsStage
import com.example.ui.components.AudioSpecTelemetryBadge
import com.example.ui.components.FullBleedDissolvedArtwork
import com.example.ui.components.GlassSurface
import com.example.ui.components.InlineMinimalLyricLine
import com.example.ui.components.LocalLiquidGlassEnabled
import com.example.ui.components.KaraokeBeatBadge
import com.example.ui.components.KaraokeStageControlDeck
import com.example.ui.components.KaraokeVideoStageView
import com.example.ui.components.KtvPriorityAmber
import com.example.ui.components.KtvStageCyan
import com.example.ui.components.LocalLiquidBackdropState
import com.example.ui.components.MediaVolumeControlRow
import com.example.ui.components.NowPlayingAiDjPill
import com.example.ui.components.SmartShuffleControlButton
import com.example.ui.components.SpotifyEmerald
import com.example.ui.components.TrackArtwork
import com.example.ui.components.TrackSourceBadge
import com.example.ui.components.liquidBackdropGlass
import com.example.ui.components.liquidBackdropSource
import com.example.ui.components.rememberLiquidBackdropState
import com.example.ui.components.tactilePressScale
import com.example.viewmodel.AiDjUiState
import com.example.viewmodel.KaraokeStageState
import com.example.ui.theme.AuraChampagne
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
    onRetryLyrics: () -> Unit,
    isKaraokeMode: Boolean = false,
    vocalRemoverSettings: VocalRemoverSettings = VocalRemoverSettings(),
    karaokeStageState: KaraokeStageState = KaraokeStageState(),
    onToggleVocalRemover: () -> Unit = {},
    onSelectVocalMode: (VocalRemoverMode) -> Unit = {},
    onVocalStrengthChange: (Float) -> Unit = {},
    onFindBeat: () -> Unit = {},
    onReplaySong: () -> Unit = {},
    onPrioritizeQueueIndex: (Int) -> Unit = {},
    onToggleTapSyncMode: () -> Unit = {},
    onSyncLineAt: (Long) -> Unit = {},
    onNudgeLyricOffset: (Long) -> Unit = {},
    onResetLyricOffset: () -> Unit = {},
    isDisliked: Boolean = false,
    showRomanization: Boolean = false,
    onToggleRomanization: (Boolean) -> Unit = {},
    onOpenFindOtherLyrics: () -> Unit = {},
    onOpenShareCard: () -> Unit = {},
    onToggleDislike: () -> Unit = {},
    onBlockTrack: () -> Unit = {},
    onBlockArtist: () -> Unit = {},
    onToggleVideoMode: () -> Unit = {},
    aiDjState: AiDjUiState = AiDjUiState(),
    onOpenAiDj: () -> Unit = {},
    onSwitchAiDjVibe: () -> Unit = {},
    onKeepSmartShuffleTrack: (String) -> Unit = {},
    onSwapSmartShuffleTrack: (String) -> Unit = {},
    onSingVocalLevelChange: (Float) -> Unit = {},
    autoplayEnabled: Boolean = true,
    onToggleAutoplay: () -> Unit = {},
    listeningHistory: List<com.example.model.ListeningHistoryEntry> = emptyList(),
    onPlayHistoryTrack: (Track, List<Track>) -> Unit = { _, _ -> },
    progressState: kotlinx.coroutines.flow.StateFlow<com.example.player.PlaybackProgress>? = null,
    onClearUserQueue: (() -> Unit)? = null,
    onRemoveFromUserQueue: ((Int) -> Unit)? = null,
    onMoveUserQueueItem: ((Int, Int) -> Unit)? = null,
    onRemoveFromContextQueue: ((Int) -> Unit)? = null,
    onMoveContextQueueItem: ((Int, Int) -> Unit)? = null,
    onPlayFromUserQueue: ((Int) -> Unit)? = null,
    onPlayFromContextQueue: ((Int) -> Unit)? = null
) {
    val defaultTab = if (isKaraokeMode) PlayerTab.LYRICS else PlayerTab.PLAYER
    var activeTab by remember(isKaraokeMode) { mutableStateOf(defaultTab) }
    var isVideoFullscreen by remember(playerState.currentTrack?.id) { mutableStateOf(false) }
    LaunchedEffect(playerState.isVideoModeActive) {
        if (!playerState.isVideoModeActive) {
            isVideoFullscreen = false
        }
    }
    BackHandler {
        if (isVideoFullscreen) {
            isVideoFullscreen = false
        } else if (activeTab != defaultTab) {
            activeTab = defaultTab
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

    val artworkDragX = remember { Animatable(0f) }
    var artworkSwipeDirection by remember { mutableIntStateOf(1) }
    val artworkScope = rememberCoroutineScope()

    val richTintTop = remember(playerState.ambientPalette.primary) {
        lerp(playerState.ambientPalette.primary, Color(0xFF0B0F18), 0.36f)
    }
    val richTintMid = remember(playerState.ambientPalette.secondary) {
        lerp(playerState.ambientPalette.secondary, Color(0xFF090D16), 0.44f)
    }
    val richTintBottom = remember(playerState.ambientPalette.secondary) {
        lerp(playerState.ambientPalette.secondary, Color(0xFF070A12), 0.62f)
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(sheetNestedScrollConnection)
    ) {
        val fullBleedHeight = (maxHeight * 0.55f).coerceIn(280.dp, 500.dp)
        val lowerGradientHeight = maxHeight * 0.62f

        // Dedicated Sibling Backdrop Source for Now Playing Liquid Glass chrome (only when enabled)
        val useGlassBackdrop = LocalLiquidGlassEnabled.current
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (useGlassBackdrop) Modifier.liquidBackdropSource(playerBackdrop) else Modifier)
        ) {
            AmbientGlowBackground(
                palette = playerState.ambientPalette,
                intensity = 1.42f
            )

            // Luminous album-tinted tonal wash so lower controls stay vibrant and legible
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to richTintTop.copy(alpha = 0.52f),
                            0.44f to richTintMid.copy(alpha = 0.62f),
                            0.74f to richTintBottom.copy(alpha = 0.80f),
                            1.0f to Color(0xD605070D)
                        )
                    )
            )

            // Edge-to-edge full-bleed album artwork dissolving smoothly downward into the ambient canvas
            AnimatedVisibility(
                visible = activeTab == PlayerTab.PLAYER,
                enter = fadeIn(tween(260)),
                exit = fadeOut(tween(180)),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(fullBleedHeight)
                    .align(Alignment.TopCenter)
            ) {
                val dragFraction = (abs(artworkDragX.value) / 360f).coerceIn(0f, 1f)
                val heroPlayScale by animateFloatAsState(
                    targetValue = if (playerState.isPlaying) 1.0f else 0.945f,
                    animationSpec = spring(dampingRatio = 0.80f, stiffness = 340f),
                    label = "apple_hero_breath_scale"
                )
                AnimatedContent(
                    targetState = track,
                    transitionSpec = {
                        val dir = artworkSwipeDirection
                        (slideInHorizontally(
                            animationSpec = spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow)
                        ) { dir * (it / 3) } + fadeIn(tween(260))) togetherWith
                            (slideOutHorizontally(tween(190)) { -dir * (it / 3) } + fadeOut(tween(180)))
                    },
                    contentKey = { it.id },
                    label = "full_bleed_artwork_switch"
                ) { animatedTrack ->
                    FullBleedDissolvedArtwork(
                        track = animatedTrack,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                translationX = artworkDragX.value * 0.65f
                                scaleX = heroPlayScale
                                scaleY = heroPlayScale
                                alpha = 1f - (dragFraction * 0.35f)
                            }
                    )
                }
            }

            // Subtle top status-bar glaze so status bar icons & drag pill stay legible over bright art
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(92.dp)
                    .align(Alignment.TopCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.34f),
                                Color.Black.copy(alpha = 0.12f),
                                Color.Transparent
                            )
                        )
                    )
            )

            // Soft lower readability gradient starting at the artwork dissolve seam
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(lowerGradientHeight)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color.Transparent,
                            0.24f to richTintMid.copy(alpha = 0.36f),
                            0.62f to richTintBottom.copy(alpha = 0.68f),
                            1.0f to Color(0xB804060C)
                        )
                    )
            )
        }

        CompositionLocalProvider(LocalLiquidBackdropState provides playerBackdrop) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 22.dp, vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Minimal drag handle pill (1:1 finger-tracked swipe down or tap to collapse)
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
                        .padding(top = 6.dp, bottom = 8.dp)
                        .testTag("collapse_now_playing_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .width(42.dp)
                            .height(4.5.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.46f))
                    )
                }

                // Compact Mini Track Header when browsing Lyrics or Up Next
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
                            IsolatedHeaderProgressBar(
                                progressState = progressState,
                                fallbackPositionMs = playerState.positionMs,
                                fallbackDurationMs = playerState.durationMs
                            )
                        }
                    }
                }

                // Main Content Area: Player / Lyrics / Up Next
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
                            PlayerTab.PLAYER -> {
                                AppleMinimalPlayerContent(
                                    track = track,
                                    playerState = playerState,
                                    lyricsState = lyricsState,
                                    audioSpectrum = AudioSpectrumFrame(),
                                    isLiked = isLiked,
                                    downloadStatus = downloadStatus,
                                    accent = accent,
                                    artworkDragX = artworkDragX,
                                    onSwipeDirectionChange = { artworkSwipeDirection = it },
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
                                    onOpenAudioOutput = onOpenAudioOutput,
                                    onOpenSleepTimer = onOpenSleepTimer,
                                    onOpenPlaybackSpeed = onOpenPlaybackSpeed,
                                    onOpenLyrics = { activeTab = PlayerTab.LYRICS },
                                    isDisliked = isDisliked,
                                    onOpenFindOtherLyrics = onOpenFindOtherLyrics,
                                    onOpenShareCard = onOpenShareCard,
                                    onToggleDislike = onToggleDislike,
                                    onBlockTrack = onBlockTrack,
                                    onBlockArtist = onBlockArtist,
                                    aiDjState = aiDjState,
                                    onOpenAiDj = onOpenAiDj,
                                    onSwitchAiDjVibe = onSwitchAiDjVibe,
                                    onSheetDragStart = onSheetDragStart,
                                    onSheetDragDelta = onSheetDragDelta,
                                    onSheetDragEnd = onSheetDragEnd,
                                    progressState = progressState
                                )
                            }

                            PlayerTab.UP_NEXT -> QueueTabContent(
                                queue = playerState.queue,
                                currentIndex = playerState.currentIndex,
                                userQueue = playerState.userQueue,
                                contextQueue = playerState.contextQueue,
                                contextName = playerState.contextName,
                                priorityTrackIds = playerState.priorityTrackIds,
                                relatedTrackIds = playerState.relatedTrackIds,
                                smartShuffleTrackIds = playerState.smartShuffleTrackIds,
                                isLoadingRelated = playerState.isLoadingRelated,
                                relatedSeedTitle = playerState.relatedSeedTitle,
                                accent = accent,
                                isKaraokeMode = isKaraokeMode,
                                autoplayEnabled = autoplayEnabled,
                                onToggleAutoplay = onToggleAutoplay,
                                listeningHistory = listeningHistory,
                                onPlayHistoryTrack = onPlayHistoryTrack,
                                onJumpTo = onJumpToQueueIndex,
                                onPrioritizeItem = onPrioritizeQueueIndex,
                                onKeepSmartItem = onKeepSmartShuffleTrack,
                                onSwapSmartItem = onSwapSmartShuffleTrack,
                                onMoveItem = onMoveQueueItem,
                                onRemoveItem = onRemoveQueueItem,
                                onClearUpcoming = onClearUpcomingQueue,
                                onRefreshRelated = onRefreshRelatedQueue,
                                onClearUserQueue = onClearUserQueue,
                                onRemoveFromUserQueue = onRemoveFromUserQueue,
                                onMoveUserQueueItem = onMoveUserQueueItem,
                                onRemoveFromContextQueue = onRemoveFromContextQueue,
                                onMoveContextQueueItem = onMoveContextQueueItem,
                                onPlayFromUserQueue = onPlayFromUserQueue,
                                onPlayFromContextQueue = onPlayFromContextQueue
                            )

                            PlayerTab.LYRICS -> IsolatedLiveLyricsAndVideoStage(
                                track = track,
                                playerState = playerState,
                                lyricsState = lyricsState,
                                accent = accent,
                                isKaraokeMode = isKaraokeMode,
                                vocalRemoverSettings = vocalRemoverSettings,
                                karaokeStageState = karaokeStageState,
                                isVideoFullscreen = isVideoFullscreen,
                                showRomanization = showRomanization,
                                progressState = progressState,
                                onTogglePlayPause = onTogglePlayPause,
                                onSeekTo = onSeekTo,
                                onRetryLyrics = onRetryLyrics,
                                onToggleFullscreen = { isVideoFullscreen = it },
                                onToggleVideoMode = onToggleVideoMode,
                                onSyncLineAt = onSyncLineAt,
                                onToggleRomanization = onToggleRomanization,
                                onOpenFindOtherLyrics = onOpenFindOtherLyrics,
                                onToggleVocalRemover = onToggleVocalRemover,
                                onSingVocalLevelChange = onSingVocalLevelChange
                            )
                        }
                    }
                }

                val nextQueuedTrack = playerState.queue.getOrNull(playerState.currentIndex + 1)
                val isNextPrioritized = nextQueuedTrack != null && nextQueuedTrack.id in playerState.priorityTrackIds
                val upcomingQueueCount = (playerState.queue.size - playerState.currentIndex - 1).coerceAtLeast(0)

                // Neon Stage Karaoke Control Deck — active only in AuraKaraoke Mode
                if (isKaraokeMode && activeTab != PlayerTab.UP_NEXT) {
                    Spacer(modifier = Modifier.height(6.dp))
                    KaraokeStageControlDeck(
                        track = track,
                        nextQueuedTrack = nextQueuedTrack,
                        isNextPrioritized = isNextPrioritized,
                        upcomingCount = upcomingQueueCount,
                        vocalRemover = vocalRemoverSettings,
                        stageState = karaokeStageState,
                        showLyricSyncControls = activeTab == PlayerTab.LYRICS && !isVideoFullscreen,
                        onToggleVocalRemover = onToggleVocalRemover,
                        onSelectVocalMode = onSelectVocalMode,
                        onVocalStrengthChange = onVocalStrengthChange,
                        onFindBeat = onFindBeat,
                        onReplaySong = onReplaySong,
                        onNextSong = onSkipNext,
                        onOpenQueue = { activeTab = PlayerTab.UP_NEXT },
                        onToggleTapSyncMode = onToggleTapSyncMode,
                        onNudgeLyricOffset = onNudgeLyricOffset,
                        onResetLyricOffset = onResetLyricOffset,
                        isVideoModeActive = playerState.isVideoModeActive,
                        onToggleVideoMode = {
                            if (!playerState.isVideoModeActive) {
                                activeTab = PlayerTab.LYRICS
                            }
                            onToggleVideoMode()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 560.dp)
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Bottom Utility Dock (Lyrics • Timer • Crystal Liquid Glass Audio Output Pill • Speed • Queue)
                AppleBottomUtilityDock(
                    activeTab = activeTab,
                    audioOutputDevice = audioOutputDevice,
                    sleepTimerActive = playerState.sleepTimerMode != SleepTimerMode.OFF,
                    playbackSpeed = playerState.playbackSpeed,
                    upcomingQueueCount = upcomingQueueCount,
                    accent = accent,
                    onToggleLyrics = {
                        activeTab = if (activeTab == PlayerTab.LYRICS) PlayerTab.PLAYER else PlayerTab.LYRICS
                    },
                    onOpenSleepTimer = onOpenSleepTimer,
                    onOpenAudioOutput = onOpenAudioOutput,
                    onOpenPlaybackSpeed = onOpenPlaybackSpeed,
                    onToggleQueue = {
                        activeTab = if (activeTab == PlayerTab.UP_NEXT) defaultTab else PlayerTab.UP_NEXT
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
    artworkDragX: Animatable<Float, *>,
    onSwipeDirectionChange: (Int) -> Unit,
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
    onOpenAudioOutput: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onOpenPlaybackSpeed: () -> Unit,
    onOpenLyrics: () -> Unit,
    isDisliked: Boolean,
    onOpenFindOtherLyrics: () -> Unit,
    onOpenShareCard: () -> Unit,
    onToggleDislike: () -> Unit,
    onBlockTrack: () -> Unit,
    onBlockArtist: () -> Unit,
    aiDjState: AiDjUiState,
    onOpenAiDj: () -> Unit,
    onSwitchAiDjVibe: () -> Unit,
    onSheetDragStart: () -> Unit,
    onSheetDragDelta: (Float) -> Unit,
    onSheetDragEnd: (Float) -> Unit,
    progressState: kotlinx.coroutines.flow.StateFlow<com.example.player.PlaybackProgress>? = null
) {
    var isDraggingSlider by remember { mutableStateOf(false) }
    var sliderDragMs by remember { mutableFloatStateOf(0f) }
    var lastLiveSeekCommitMs by remember { mutableStateOf(0L) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current

    val durationMs = playerState.durationMs.coerceAtLeast(1L)
    val displayedPosMs = if (isDraggingSlider) sliderDragMs.toLong() else playerState.positionMs.coerceIn(0L, durationMs)
    val remainingMs = (durationMs - displayedPosMs).coerceAtLeast(0L)

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Transparent full-bleed hero artwork showcase & swipe zone
        // Vertical swipe dismisses sheet 1:1; horizontal swipe skips tracks smoothly
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .pointerInput(track.id) {
                    val velocityTracker = VelocityTracker()
                    detectVerticalDragGestures(
                        onDragStart = {
                            velocityTracker.resetTracking()
                            onSheetDragStart()
                        },
                        onDragEnd = {
                            onSheetDragEnd(velocityTracker.calculateVelocity().y)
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
                .pointerInput(track.id) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            val dx = artworkDragX.value
                            scope.launch {
                                when {
                                    dx < -105f -> {
                                        onSwipeDirectionChange(1)
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        artworkDragX.animateTo(-420f, tween(140))
                                        onSkipNext()
                                        artworkDragX.snapTo(0f)
                                    }
                                    dx > 105f -> {
                                        onSwipeDirectionChange(-1)
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        artworkDragX.animateTo(420f, tween(140))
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
                                artworkDragX.snapTo((artworkDragX.value + delta).coerceIn(-340f, 340f))
                            }
                        }
                    )
                },
            contentAlignment = Alignment.TopCenter
        ) {
            // Subtle Crossfade / 30s Preload Whisper Pill at top of artwork
            val statusLabel = when {
                playerState.isCrossfading -> playerState.activeAiMixBadge ?: "✨ AI Crossfading…"
                !playerState.preloadedNextTrackTitle.isNullOrBlank() -> "Up Next • ${playerState.preloadedNextTrackTitle}"
                else -> null
            }
            androidx.compose.animation.AnimatedVisibility(
                visible = statusLabel != null,
                enter = fadeIn(tween(260)),
                exit = fadeOut(tween(220)),
                modifier = Modifier.padding(top = 4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color.Black.copy(alpha = 0.34f))
                        .border(0.75.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(50))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.GraphicEq,
                        contentDescription = null,
                        tint = if (playerState.isCrossfading) AuraCyan else Color.White.copy(alpha = 0.88f),
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = statusLabel.orEmpty(),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.92f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 240.dp)
                    )
                }
            }
        }

        // Lower Editorial Metadata, Inline Lyrics, Wave Seek Bar, Telemetry, Transport & Hardware Volume
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp)
        ) {
            if (aiDjState.isActive) {
                NowPlayingAiDjPill(
                    aiDjState = aiDjState,
                    onOpenDjModal = onOpenAiDj,
                    onSwitchVibe = onSwitchAiDjVibe,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            }

            // 1. Editorial Track Title & Artist + Clean Minimal Actions (Download, Heart, Overflow)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 23.sp,
                            letterSpacing = (-0.35).sp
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
                            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.5.sp),
                            color = Color.White.copy(alpha = 0.78f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        TrackSourceBadge(sourceType = track.sourceType, compact = true)
                    }
                }

                Spacer(modifier = Modifier.width(4.dp))

                // Minimal Offline Download button (48.dp touch target)
                if (track.sourceType != TrackSource.LOCAL) {
                    val downloadEmerald = Color(0xFF10B981)
                    val downloadAmber = Color(0xFFF59E0B)
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            when (downloadStatus) {
                                is DownloadStatus.Downloaded -> onRemoveOfflineTrack()
                                is DownloadStatus.Downloading -> Unit
                                DownloadStatus.Idle, is DownloadStatus.Failed -> onDownloadTrack()
                            }
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("now_playing_download_button")
                    ) {
                        when (downloadStatus) {
                            is DownloadStatus.Downloading -> {
                                CircularProgressIndicator(
                                    progress = { downloadStatus.progress.coerceIn(0.06f, 1f) },
                                    color = AuraCyan,
                                    trackColor = Color.White.copy(alpha = 0.22f),
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            is DownloadStatus.Downloaded -> {
                                Icon(
                                    imageVector = Icons.Default.DownloadDone,
                                    contentDescription = "Downloaded offline — tap to remove",
                                    tint = downloadEmerald,
                                    modifier = Modifier.size(23.dp)
                                )
                            }
                            is DownloadStatus.Failed -> {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = "Retry offline download",
                                    tint = downloadAmber,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            DownloadStatus.Idle -> {
                                Icon(
                                    imageVector = Icons.Default.Download,
                                    contentDescription = "Download for offline playback",
                                    tint = Color.White.copy(alpha = 0.90f),
                                    modifier = Modifier.size(23.dp)
                                )
                            }
                        }
                    }
                }

                // Minimal Heart / Favorite button (48.dp touch target)
                val heartScale by animateFloatAsState(
                    targetValue = if (isLiked) 1.16f else 1.0f,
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
                        tint = if (isLiked) AuraRose else Color.White.copy(alpha = 0.92f),
                        modifier = Modifier
                            .size(24.dp)
                            .graphicsLayer {
                                scaleX = heartScale
                                scaleY = heartScale
                            }
                    )
                }

                // Overflow Menu (⋮) keeping playlist & audio options clean and accessible
                Box {
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            showOverflowMenu = true
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("now_playing_more_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = "More options",
                            tint = Color.White.copy(alpha = 0.92f),
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    DropdownMenu(
                        expanded = showOverflowMenu,
                        onDismissRequest = { showOverflowMenu = false },
                        containerColor = Color(0xEB141824)
                    ) {
                        DropdownMenuItem(
                            text = { Text("Add to playlist", color = Color.White) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.PlaylistAdd,
                                    contentDescription = null,
                                    tint = Color.White.copy(alpha = 0.90f)
                                )
                            },
                            onClick = {
                                showOverflowMenu = false
                                onOpenAddToPlaylist()
                            },
                            modifier = Modifier.testTag("now_playing_add_playlist_button")
                        )
                        DropdownMenuItem(
                            text = { Text("Audio output", color = Color.White) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Headphones,
                                    contentDescription = null,
                                    tint = Color.White.copy(alpha = 0.90f)
                                )
                            },
                            onClick = {
                                showOverflowMenu = false
                                onOpenAudioOutput()
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                val speedLabel = if (playerState.playbackSpeed == 1.0f) "1x" else "${playerState.playbackSpeed}x"
                                Text("Playback speed ($speedLabel)", color = Color.White)
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.GraphicEq,
                                    contentDescription = null,
                                    tint = Color.White.copy(alpha = 0.90f)
                                )
                            },
                            onClick = {
                                showOverflowMenu = false
                                onOpenPlaybackSpeed()
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = if (playerState.sleepTimerMode != SleepTimerMode.OFF) "Sleep timer (On)" else "Sleep timer",
                                    color = Color.White
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Timer,
                                    contentDescription = null,
                                    tint = Color.White.copy(alpha = 0.90f)
                                )
                            },
                            onClick = {
                                showOverflowMenu = false
                                onOpenSleepTimer()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.v29_share_card_title), color = AuraCyan) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Image,
                                    contentDescription = null,
                                    tint = AuraCyan
                                )
                            },
                            onClick = {
                                showOverflowMenu = false
                                onOpenShareCard()
                            },
                            modifier = Modifier.testTag("now_playing_share_card_button")
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.v29_find_other_lyrics), color = Color.White) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Lyrics,
                                    contentDescription = null,
                                    tint = Color.White.copy(alpha = 0.90f)
                                )
                            },
                            onClick = {
                                showOverflowMenu = false
                                onOpenFindOtherLyrics()
                            },
                            modifier = Modifier.testTag("now_playing_find_other_lyrics_menu")
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = if (isDisliked) stringResource(R.string.v29_remove_dislike) else stringResource(R.string.v29_dislike_song),
                                    color = if (isDisliked) Color(0xFFF59E0B) else Color.White
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.ThumbDown,
                                    contentDescription = null,
                                    tint = if (isDisliked) Color(0xFFF59E0B) else Color.White.copy(alpha = 0.90f)
                                )
                            },
                            onClick = {
                                showOverflowMenu = false
                                onToggleDislike()
                            },
                            modifier = Modifier.testTag("now_playing_dislike_button")
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.v29_block_song), color = AuraRose) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Block,
                                    contentDescription = null,
                                    tint = AuraRose
                                )
                            },
                            onClick = {
                                showOverflowMenu = false
                                onBlockTrack()
                            },
                            modifier = Modifier.testTag("now_playing_block_track_button")
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.v29_block_artist), color = AuraRose) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.PersonOff,
                                    contentDescription = null,
                                    tint = AuraRose
                                )
                            },
                            onClick = {
                                showOverflowMenu = false
                                onBlockArtist()
                            },
                            modifier = Modifier.testTag("now_playing_block_artist_button")
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // 2. Single-Line Inline Live Synced Lyric Preview directly above seek bar (isolated leaf)
            IsolatedInlineMinimalLyricLine(
                progressState = progressState,
                fallbackPositionMs = playerState.positionMs,
                lyricsState = lyricsState,
                onExpandLyrics = onOpenLyrics,
                isPlaying = playerState.isPlaying,
                isBuffering = playerState.isBuffering,
                playbackSpeed = playerState.playbackSpeed,
                accent = accent,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(2.dp))

            // 3-4. Isolated Progress Seekbar + Timestamps Leaf (ticks NEVER recompose full NowPlayingScreen)
            IsolatedSeekBarAndTimestamps(
                progressState = progressState,
                fallbackPositionMs = playerState.positionMs,
                fallbackBufferedPositionMs = playerState.bufferedPositionMs,
                fallbackDurationMs = durationMs,
                isPlaying = playerState.isPlaying,
                isInstantSeekReady = playerState.isLocalInstantSeekReady,
                bitrateKbps = playerState.audioBitrateKbps,
                sampleRateHz = playerState.audioSampleRateHz,
                isOffline = downloadStatus is DownloadStatus.Downloaded || track.sourceType == TrackSource.LOCAL,
                accentColor = Color.White,
                secondaryColor = accent,
                onSeekTo = onSeekTo,
                onOpenAudioOutput = onOpenAudioOutput
            )

            // 4b. Upcoming Track Transition Notification Banner (isolated leaf collecting progressState)
            IsolatedUpcomingTrackBanner(
                progressState = progressState,
                fallbackPositionMs = playerState.positionMs,
                fallbackDurationMs = durationMs,
                queue = playerState.queue,
                currentIndex = playerState.currentIndex,
                repeatMode = playerState.repeatMode,
                isCrossfading = playerState.isCrossfading,
                activeAiMixBadge = playerState.activeAiMixBadge,
                preloadedNextTrackTitle = playerState.preloadedNextTrackTitle,
                onSkipNext = {
                    onSwipeDirectionChange(1)
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSkipNext()
                }
            )

            Spacer(modifier = Modifier.height(10.dp))

            // 5. Liquid Glass Transport Row (3-State Smart Shuffle • Prev • Liquid Play/Pause • Next • Repeat)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SmartShuffleControlButton(
                    shuffleMode = playerState.shuffleMode,
                    isLoadingSmart = playerState.isLoadingSmartShuffle,
                    onClick = onToggleShuffle
                )

                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .liquidBackdropGlass(
                            shape = CircleShape,
                            cornerRadius = 28.dp,
                            blurRadius = 5.dp,
                            refractionHeight = 11.dp,
                            refractionAmount = 18.dp,
                            surfaceTint = Color(0x28101420),
                            fallbackColor = Color(0xB8141824),
                            borderHighlightAlpha = 0.50f,
                            accentBorderTint = Color.White,
                            overscanMargin = 10.dp
                        )
                        .clip(CircleShape)
                        .tactilePressScale(
                            pressedScale = 0.88f,
                            enableHaptic = true,
                            onClick = {
                                onSwipeDirectionChange(-1)
                                onSkipPrevious()
                            }
                        )
                        .testTag("prev_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.SkipPrevious,
                        contentDescription = "Previous track",
                        tint = Color.White,
                        modifier = Modifier.size(32.dp)
                    )
                }

                val useGlassTransport = LocalLiquidGlassEnabled.current
                val playContainerModifier = if (useGlassTransport) {
                    Modifier.liquidBackdropGlass(
                        shape = CircleShape,
                        cornerRadius = 36.dp,
                        blurRadius = 5.dp,
                        refractionHeight = 12.dp,
                        refractionAmount = 18.dp,
                        surfaceTint = accent.copy(alpha = 0.24f),
                        fallbackColor = Color.White,
                        borderHighlightAlpha = 0.56f,
                        accentBorderTint = accent,
                        overscanMargin = 10.dp
                    )
                } else {
                    Modifier.background(Color.White, CircleShape)
                }
                val playIconTint = if (useGlassTransport) Color.White else Color(0xFF121212)

                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .then(playContainerModifier)
                        .clip(CircleShape)
                        .tactilePressScale(
                            pressedScale = 0.90f,
                            enableHaptic = true,
                            onClick = onTogglePlayPause
                        )
                        .testTag("now_playing_play_pause_button"),
                    contentAlignment = Alignment.Center
                ) {
                    if (playerState.isBuffering) {
                        CircularProgressIndicator(
                            color = playIconTint,
                            strokeWidth = 2.6.dp,
                            modifier = Modifier.size(28.dp)
                        )
                    } else {
                        AnimatedContent(
                            targetState = playerState.isPlaying,
                            transitionSpec = {
                                (scaleIn(spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium)) + fadeIn(tween(130))) togetherWith
                                    (scaleOut(tween(110)) + fadeOut(tween(110)))
                            },
                            label = "play_pause_icon_morph"
                        ) { playing ->
                            Icon(
                                imageVector = if (playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = if (playing) "Pause" else "Play",
                                tint = playIconTint,
                                modifier = Modifier.size(38.dp)
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .liquidBackdropGlass(
                            shape = CircleShape,
                            cornerRadius = 28.dp,
                            blurRadius = 5.dp,
                            refractionHeight = 11.dp,
                            refractionAmount = 18.dp,
                            surfaceTint = Color(0x28101420),
                            fallbackColor = Color(0xB8141824),
                            borderHighlightAlpha = 0.50f,
                            accentBorderTint = Color.White,
                            overscanMargin = 10.dp
                        )
                        .clip(CircleShape)
                        .tactilePressScale(
                            pressedScale = 0.88f,
                            enableHaptic = true,
                            onClick = {
                                onSwipeDirectionChange(1)
                                onSkipNext()
                            }
                        )
                        .testTag("next_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.SkipNext,
                        contentDescription = "Next track",
                        tint = Color.White,
                        modifier = Modifier.size(32.dp)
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

            Spacer(modifier = Modifier.height(6.dp))

            // 6. Real Hardware-Synced Media Volume Control Slider (AudioManager.STREAM_MUSIC)
            MediaVolumeControlRow(
                modifier = Modifier.fillMaxWidth()
            )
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
    upcomingQueueCount: Int = 0,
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
                .height(40.dp)
                .liquidBackdropGlass(
                    shape = pillShape,
                    cornerRadius = 20.dp,
                    blurRadius = 4.5.dp,
                    refractionHeight = 14.dp,
                    refractionAmount = 24.dp,
                    surfaceTint = if (isExternalDevice) accent.copy(alpha = 0.24f) else Color(0x2EFFFFFF),
                    fallbackColor = Color(0x991C222D),
                    borderHighlightAlpha = 0.50f,
                    accentBorderTint = if (isExternalDevice) AuraCyan else null,
                    overscanMargin = 14.dp
                )
                .clip(pillShape)
                .tactilePressScale(pressedScale = 0.94f, enableHaptic = true, onClick = onOpenAudioOutput)
                .padding(horizontal = 13.dp)
                .testTag("audio_output_device_pill")
        ) {
            Icon(
                imageVector = deviceIcon,
                contentDescription = stringResource(R.string.audio_output_label),
                tint = if (isExternalDevice) AuraCyan else Color.White.copy(alpha = 0.92f),
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = audioOutputDevice.name,
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.92f),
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
                color = if (playbackSpeed != 1.0f) AuraCyan else Color.White.copy(alpha = 0.78f),
                fontWeight = FontWeight.SemiBold
            )
        }

        // KTV Room Queue button with live count badge
        DockMinimalCircleButton(
            active = activeTab == PlayerTab.UP_NEXT,
            onClick = onToggleQueue,
            modifier = Modifier.testTag("player_tab_up_next")
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Default.QueueMusic,
                    contentDescription = stringResource(R.string.ktv_queue_title),
                    tint = if (activeTab == PlayerTab.UP_NEXT) KtvStageCyan else Color.White.copy(alpha = 0.78f),
                    modifier = Modifier.size(22.dp)
                )
                if (upcomingQueueCount > 0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .clip(CircleShape)
                            .background(KtvStageCyan)
                            .padding(horizontal = 4.dp, vertical = 0.5.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (upcomingQueueCount > 9) "9+" else "$upcomingQueueCount",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp),
                            color = Color(0xFF06131C),
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }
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
            .minimumInteractiveComponentSize()
            .size(44.dp)
            .then(
                if (active) {
                    Modifier
                        .liquidBackdropGlass(
                            shape = CircleShape,
                            cornerRadius = 22.dp,
                            blurRadius = 4.5.dp,
                            refractionHeight = 14.dp,
                            refractionAmount = 22.dp,
                            surfaceTint = Color(0x36FFFFFF),
                            fallbackColor = Color(0x55FFFFFF),
                            borderHighlightAlpha = 0.56f,
                            overscanMargin = 14.dp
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
private fun IsolatedHeaderProgressBar(
    progressState: kotlinx.coroutines.flow.StateFlow<com.example.player.PlaybackProgress>?,
    fallbackPositionMs: Long,
    fallbackDurationMs: Long
) {
    val liveProgress = progressState?.collectAsStateWithLifecycle()?.value
    val posMs = liveProgress?.positionMs ?: fallbackPositionMs
    val durMs = (liveProgress?.durationMs?.takeIf { it > 0L } ?: fallbackDurationMs).coerceAtLeast(1L)
    val trackBgColor = Color.White.copy(alpha = 0.16f)
    val fillColor = Color.White.copy(alpha = 0.88f)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(2.5.dp)
            .drawBehind {
                val r = size.height / 2f
                drawRoundRect(
                    color = trackBgColor,
                    cornerRadius = CornerRadius(r, r)
                )
                val progress = (posMs.toFloat() / durMs.toFloat()).coerceIn(0f, 1f)
                if (progress > 0f) {
                    drawRoundRect(
                        color = fillColor,
                        size = Size(width = size.width * progress, height = size.height),
                        cornerRadius = CornerRadius(r, r)
                    )
                }
            }
    )
}

@Composable
private fun IsolatedLiveLyricsAndVideoStage(
    track: Track,
    playerState: PlayerState,
    lyricsState: LyricsState,
    accent: Color,
    isKaraokeMode: Boolean,
    vocalRemoverSettings: VocalRemoverSettings,
    karaokeStageState: KaraokeStageState,
    isVideoFullscreen: Boolean,
    showRomanization: Boolean,
    progressState: kotlinx.coroutines.flow.StateFlow<com.example.player.PlaybackProgress>?,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onRetryLyrics: () -> Unit,
    onToggleFullscreen: (Boolean) -> Unit,
    onToggleVideoMode: () -> Unit,
    onSyncLineAt: (Long) -> Unit,
    onToggleRomanization: (Boolean) -> Unit,
    onOpenFindOtherLyrics: () -> Unit,
    onToggleVocalRemover: () -> Unit,
    onSingVocalLevelChange: (Float) -> Unit
) {
    val liveProgress = progressState?.collectAsStateWithLifecycle()?.value
    val livePositionMs = liveProgress?.positionMs ?: playerState.positionMs
    val liveDurationMs = (liveProgress?.durationMs?.takeIf { it > 0L } ?: playerState.durationMs).coerceAtLeast(0L)

    val singVocalLevel = if (vocalRemoverSettings.enabled) {
        (1f - vocalRemoverSettings.strength).coerceIn(0f, 0.85f)
    } else {
        1f
    }
    val showYouTubeVideoStage = isKaraokeMode &&
        playerState.isVideoModeActive &&
        track.isYouTubeVideo
    if (showYouTubeVideoStage) {
        if (isVideoFullscreen) {
            KaraokeVideoStageView(
                track = track,
                isPlaying = playerState.isPlaying,
                isBuffering = playerState.isBuffering,
                isLoadingVideoStream = playerState.isLoadingVideoStream,
                positionMs = livePositionMs,
                durationMs = liveDurationMs,
                isFullscreen = true,
                onTogglePlayPause = onTogglePlayPause,
                onSeekTo = onSeekTo,
                onToggleFullscreen = { onToggleFullscreen(false) },
                onExitVideoMode = onToggleVideoMode,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                KaraokeVideoStageView(
                    track = track,
                    isPlaying = playerState.isPlaying,
                    isBuffering = playerState.isBuffering,
                    isLoadingVideoStream = playerState.isLoadingVideoStream,
                    positionMs = livePositionMs,
                    durationMs = liveDurationMs,
                    isFullscreen = false,
                    onTogglePlayPause = onTogglePlayPause,
                    onSeekTo = onSeekTo,
                    onToggleFullscreen = { onToggleFullscreen(true) },
                    onExitVideoMode = onToggleVideoMode,
                    modifier = Modifier.fillMaxWidth()
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    AppleMusicLyricsStage(
                        track = track,
                        lyricsState = lyricsState,
                        positionMs = (livePositionMs + karaokeStageState.lyricOffsetMs).coerceAtLeast(0L),
                        accent = accent,
                        onSeekTo = onSeekTo,
                        onRetry = onRetryLyrics,
                        isPlaying = playerState.isPlaying,
                        isBuffering = playerState.isBuffering,
                        playbackSpeed = playerState.playbackSpeed,
                        isTapSyncMode = karaokeStageState.isTapSyncMode,
                        onSyncLineAt = onSyncLineAt,
                        showRomanization = showRomanization,
                        onToggleRomanization = onToggleRomanization,
                        onFindOtherLyrics = onOpenFindOtherLyrics,
                        singEnabled = vocalRemoverSettings.enabled,
                        singVocalLevel = singVocalLevel,
                        onToggleSing = onToggleVocalRemover,
                        onSingVocalLevelChange = onSingVocalLevelChange
                    )
                }
            }
        }
    } else {
        AppleMusicLyricsStage(
            track = track,
            lyricsState = lyricsState,
            positionMs = (livePositionMs + if (isKaraokeMode) karaokeStageState.lyricOffsetMs else 0L).coerceAtLeast(0L),
            accent = accent,
            onSeekTo = onSeekTo,
            onRetry = onRetryLyrics,
            isPlaying = playerState.isPlaying,
            isBuffering = playerState.isBuffering,
            playbackSpeed = playerState.playbackSpeed,
            isTapSyncMode = isKaraokeMode && karaokeStageState.isTapSyncMode,
            onSyncLineAt = if (isKaraokeMode) onSyncLineAt else null,
            showRomanization = showRomanization,
            onToggleRomanization = onToggleRomanization,
            onFindOtherLyrics = onOpenFindOtherLyrics,
            singEnabled = vocalRemoverSettings.enabled,
            singVocalLevel = singVocalLevel,
            onToggleSing = onToggleVocalRemover,
            onSingVocalLevelChange = onSingVocalLevelChange
        )
    }
}

@Composable
private fun IsolatedInlineMinimalLyricLine(
    progressState: kotlinx.coroutines.flow.StateFlow<com.example.player.PlaybackProgress>?,
    fallbackPositionMs: Long,
    lyricsState: LyricsState,
    onExpandLyrics: () -> Unit,
    isPlaying: Boolean,
    isBuffering: Boolean,
    playbackSpeed: Float,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val liveProgress = progressState?.collectAsStateWithLifecycle()?.value
    val livePositionMs = liveProgress?.positionMs ?: fallbackPositionMs
    InlineMinimalLyricLine(
        lyricsState = lyricsState,
        positionMs = livePositionMs,
        onExpandLyrics = onExpandLyrics,
        isPlaying = isPlaying,
        isBuffering = isBuffering,
        playbackSpeed = playbackSpeed,
        accent = accent,
        modifier = modifier
    )
}

@Composable
private fun IsolatedUpcomingTrackBanner(
    progressState: kotlinx.coroutines.flow.StateFlow<com.example.player.PlaybackProgress>?,
    fallbackPositionMs: Long,
    fallbackDurationMs: Long,
    queue: List<Track>,
    currentIndex: Int,
    repeatMode: RepeatMode,
    isCrossfading: Boolean,
    activeAiMixBadge: String?,
    preloadedNextTrackTitle: String?,
    onSkipNext: () -> Unit
) {
    val liveProgress = progressState?.collectAsStateWithLifecycle()?.value
    val durationMs = (liveProgress?.durationMs?.takeIf { it > 0L } ?: fallbackDurationMs).coerceAtLeast(1L)
    val posMs = (liveProgress?.positionMs ?: fallbackPositionMs).coerceIn(0L, durationMs)
    val remainingMs = (durationMs - posMs).coerceAtLeast(0L)

    val upcomingNextTrack = remember(queue, currentIndex, repeatMode) {
        if (repeatMode == RepeatMode.ONE || queue.isEmpty()) {
            null
        } else {
            val nextIdx = currentIndex + 1
            when {
                nextIdx in queue.indices -> queue[nextIdx]
                repeatMode == RepeatMode.ALL && queue.isNotEmpty() -> queue.first()
                else -> null
            }
        }
    }
    val upcomingRemainingSec = ((remainingMs + 999L) / 1000L).toInt().coerceAtLeast(1)
    val showUpcomingBanner = isCrossfading ||
        (durationMs > 15_000L && remainingMs in 1L..25_000L &&
            (upcomingNextTrack != null || !preloadedNextTrackTitle.isNullOrBlank()))
    val upcomingDisplayTitle = upcomingNextTrack?.title
        ?: preloadedNextTrackTitle.orEmpty()
    val upcomingDisplayArtist = upcomingNextTrack?.artist.orEmpty()

    androidx.compose.animation.AnimatedVisibility(
        visible = showUpcomingBanner && upcomingDisplayTitle.isNotBlank(),
        enter = fadeIn(tween(260)) + androidx.compose.animation.expandVertically(tween(260)),
        exit = fadeOut(tween(200)) + androidx.compose.animation.shrinkVertically(tween(200)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp)
    ) {
        val bannerText = when {
            isCrossfading && !activeAiMixBadge.isNullOrBlank() ->
                "$activeAiMixBadge • $upcomingDisplayTitle"
            isCrossfading ->
                stringResource(R.string.upcoming_crossfading_notice, upcomingDisplayTitle)
            else ->
                stringResource(R.string.upcoming_next_track_notice, upcomingRemainingSec, upcomingDisplayTitle)
        }
        val badgeTint = if (isCrossfading) Color(0xFFFFD54F) else AuraChampagne
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .liquidBackdropGlass(
                    shape = RoundedCornerShape(16.dp),
                    cornerRadius = 16.dp,
                    blurRadius = 6.dp,
                    refractionHeight = 10.dp,
                    refractionAmount = 18.dp,
                    surfaceTint = if (isCrossfading) {
                        Color(0x4AD91E2A)
                    } else {
                        Color(0x30101420)
                    },
                    fallbackColor = Color(0xCC161822),
                    borderHighlightAlpha = if (isCrossfading) 0.70f else 0.52f,
                    accentBorderTint = badgeTint,
                    overscanMargin = 10.dp
                )
                .clip(RoundedCornerShape(16.dp))
                .clickable(onClick = onSkipNext)
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .testTag("upcoming_track_transition_banner")
        ) {
            Icon(
                imageVector = if (isCrossfading) Icons.Default.AutoAwesome else Icons.Default.SkipNext,
                contentDescription = null,
                tint = badgeTint,
                modifier = Modifier.size(16.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = bannerText,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (upcomingDisplayArtist.isNotBlank()) {
                    Text(
                        text = upcomingDisplayArtist,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.76f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Icon(
                imageVector = Icons.Default.SkipNext,
                contentDescription = null,
                tint = badgeTint.copy(alpha = 0.90f),
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun IsolatedSeekBarAndTimestamps(
    progressState: kotlinx.coroutines.flow.StateFlow<com.example.player.PlaybackProgress>?,
    fallbackPositionMs: Long,
    fallbackBufferedPositionMs: Long,
    fallbackDurationMs: Long,
    isPlaying: Boolean,
    isInstantSeekReady: Boolean,
    bitrateKbps: Int?,
    sampleRateHz: Int?,
    isOffline: Boolean,
    accentColor: Color,
    secondaryColor: Color,
    onSeekTo: (Long) -> Unit,
    onOpenAudioOutput: () -> Unit
) {
    val liveProgress = progressState?.collectAsStateWithLifecycle()?.value
    val rawPosMs = liveProgress?.positionMs ?: fallbackPositionMs
    val bufferedMs = liveProgress?.bufferedPositionMs ?: fallbackBufferedPositionMs
    val durationMs = (liveProgress?.durationMs?.takeIf { it > 0L } ?: fallbackDurationMs).coerceAtLeast(1L)

    var isDraggingSlider by remember { mutableStateOf(false) }
    var sliderDragMs by remember { mutableFloatStateOf(0f) }
    var lastLiveSeekCommitMs by remember { mutableStateOf(0L) }
    val haptic = LocalHapticFeedback.current

    val displayedPosMs = if (isDraggingSlider) sliderDragMs.toLong() else rawPosMs.coerceIn(0L, durationMs)
    val remainingMs = (durationMs - displayedPosMs).coerceAtLeast(0L)

    ResonantWaveSeekBar(
        positionMs = displayedPosMs,
        bufferedPositionMs = bufferedMs,
        durationMs = durationMs,
        isPlaying = isPlaying,
        isDragging = isDraggingSlider,
        isInstantSeekReady = isInstantSeekReady,
        audioSpectrum = AudioSpectrumFrame(),
        accentColor = accentColor,
        secondaryColor = secondaryColor,
        onScrub = { targetMs ->
            isDraggingSlider = true
            sliderDragMs = targetMs.toFloat()
            val nowMs = android.os.SystemClock.elapsedRealtime()
            val isInsideBuffered = isInstantSeekReady || targetMs <= bufferedMs
            if (isInsideBuffered && nowMs - lastLiveSeekCommitMs >= 120L) {
                lastLiveSeekCommitMs = nowMs
                onSeekTo(targetMs)
            }
        },
        onScrubFinished = { targetMs ->
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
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
            .padding(horizontal = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = formatDurationMs(displayedPosMs),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                color = if (isDraggingSlider) SpotifyEmerald else Color.White.copy(alpha = 0.72f),
                fontWeight = if (isDraggingSlider) FontWeight.Bold else FontWeight.Normal
            )
            if (isInstantSeekReady) {
                Icon(
                    imageVector = Icons.Default.Bolt,
                    contentDescription = stringResource(R.string.instant_seek_ready),
                    tint = SpotifyEmerald,
                    modifier = Modifier.size(12.dp)
                )
            }
        }

        AudioSpecTelemetryBadge(
            bitrateKbps = bitrateKbps,
            sampleRateHz = sampleRateHz,
            isOffline = isOffline,
            onClick = onOpenAudioOutput
        )

        Text(
            text = "-${formatDurationMs(remainingMs)}",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
            color = Color.White.copy(alpha = 0.72f)
        )
    }
}

@Composable
private fun ResonantWaveSeekBar(
    positionMs: Long,
    bufferedPositionMs: Long,
    durationMs: Long,
    isPlaying: Boolean,
    isDragging: Boolean,
    isInstantSeekReady: Boolean,
    audioSpectrum: AudioSpectrumFrame,
    accentColor: Color,
    secondaryColor: Color,
    onScrub: (Long) -> Unit,
    onScrubFinished: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val safeDuration = durationMs.coerceAtLeast(1L).toFloat()
    val fraction = (positionMs.toFloat() / safeDuration).coerceIn(0f, 1f)
    val bufferedFraction = if (isInstantSeekReady) 1f else (bufferedPositionMs.toFloat() / safeDuration).coerceIn(fraction, 1f)
    var barWidthPx by remember { mutableFloatStateOf(1f) }
    var lastDraggedMs by remember { mutableFloatStateOf(positionMs.toFloat()) }

    fun xToMs(x: Float): Long {
        val ratio = (x / barWidthPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
        return (ratio * durationMs).toLong()
    }

    Box(
        modifier = modifier
            .height(36.dp)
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
        // Floating live timestamp preview pill while scrubbing
        AnimatedVisibility(
            visible = isDragging,
            enter = fadeIn(tween(110)),
            exit = fadeOut(tween(130)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 0.dp)
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = 0.78f))
                    .border(0.75.dp, SpotifyEmerald.copy(alpha = 0.72f), RoundedCornerShape(50))
                    .padding(horizontal = 10.dp, vertical = 2.dp)
            ) {
                Text(
                    text = formatDurationMs(positionMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = SpotifyEmerald,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }

        Canvas(modifier = Modifier.fillMaxSize()) {
            val cy = size.height / 2f + 2.dp.toPx()
            val pad = 6.dp.toPx()
            val usableWidth = (size.width - pad * 2f).coerceAtLeast(1f)
            val startX = pad
            val endX = size.width - pad
            val thumbX = startX + usableWidth * fraction
            val bufferedX = startX + usableWidth * bufferedFraction
            val trackStroke = if (isDragging) 4.5.dp.toPx() else 3.2.dp.toPx()

            // 1. Base translucent unbuffered rail
            drawLine(
                color = Color.White.copy(alpha = 0.22f),
                start = Offset(startX, cy),
                end = Offset(endX, cy),
                strokeWidth = trackStroke,
                cap = StrokeCap.Round
            )

            // 2. Buffered / instant-seek rail ahead of thumb
            if (bufferedX > thumbX + 1f) {
                drawLine(
                    color = if (isInstantSeekReady) {
                        SpotifyEmerald.copy(alpha = 0.42f)
                    } else {
                        Color.White.copy(alpha = 0.40f)
                    },
                    start = Offset(thumbX, cy),
                    end = Offset(bufferedX, cy),
                    strokeWidth = trackStroke,
                    cap = StrokeCap.Round
                )
            }

            // 3. Crisp flat played track (Spotify-style, zero per-frame wave allocation)
            if (thumbX > startX + 0.5f) {
                drawLine(
                    color = if (isDragging) SpotifyEmerald else Color.White,
                    start = Offset(startX, cy),
                    end = Offset(thumbX, cy),
                    strokeWidth = trackStroke,
                    cap = StrokeCap.Round
                )
            }

            // 4. Clean circular thumb dot
            drawCircle(
                color = if (isDragging) SpotifyEmerald else Color.White,
                radius = (if (isDragging) 7.0f else 5.2f).dp.toPx(),
                center = Offset(thumbX, cy)
            )
        }
    }
}

@Composable
private fun QueueTabContent(
    queue: List<Track>,
    currentIndex: Int,
    userQueue: List<Track> = emptyList(),
    contextQueue: List<Track> = emptyList(),
    contextName: String = "",
    priorityTrackIds: Set<String> = emptySet(),
    relatedTrackIds: Set<String>,
    smartShuffleTrackIds: Set<String> = emptySet(),
    isLoadingRelated: Boolean,
    relatedSeedTitle: String?,
    accent: Color,
    isKaraokeMode: Boolean = false,
    autoplayEnabled: Boolean = true,
    onToggleAutoplay: () -> Unit = {},
    listeningHistory: List<com.example.model.ListeningHistoryEntry> = emptyList(),
    onPlayHistoryTrack: (Track, List<Track>) -> Unit = { _, _ -> },
    onJumpTo: (Int) -> Unit,
    onPrioritizeItem: (Int) -> Unit = {},
    onKeepSmartItem: (String) -> Unit = {},
    onSwapSmartItem: (String) -> Unit = {},
    onMoveItem: (Int, Int) -> Unit,
    onRemoveItem: (Int) -> Unit,
    onClearUpcoming: () -> Unit,
    onRefreshRelated: () -> Unit,
    onClearUserQueue: (() -> Unit)? = null,
    onRemoveFromUserQueue: ((Int) -> Unit)? = null,
    onMoveUserQueueItem: ((Int, Int) -> Unit)? = null,
    onRemoveFromContextQueue: ((Int) -> Unit)? = null,
    onMoveContextQueueItem: ((Int, Int) -> Unit)? = null,
    onPlayFromUserQueue: ((Int) -> Unit)? = null,
    onPlayFromContextQueue: ((Int) -> Unit)? = null
) {
    var showHistoryTab by remember { mutableStateOf(false) }

    val firstUpcomingRelatedIndex = remember(queue, currentIndex, relatedTrackIds) {
        val start = (currentIndex + 1).coerceAtLeast(0)
        (start until queue.size).firstOrNull { queue[it].id in relatedTrackIds } ?: -1
    }
    val visibleIndexed = remember(queue, currentIndex) {
        val start = currentIndex.coerceAtLeast(0)
        queue.withIndex().filter { it.index >= start }
    }
    val playedInQueue = remember(queue, currentIndex) {
        if (currentIndex > 0) {
            queue.subList(0, currentIndex.coerceAtMost(queue.size)).withIndex().reversed()
        } else {
            emptyList()
        }
    }
    val extraHistoryEntries = remember(listeningHistory, playedInQueue) {
        val playedIds = playedInQueue.map { it.value.id }.toSet()
        listeningHistory.filter { it.track.id !in playedIds }.take(25)
    }

    val refreshRotation: Float = if (isLoadingRelated) {
        val spinTransition = rememberInfiniteTransition(label = "related_refresh_spin")
        spinTransition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 900, easing = LinearEasing),
                repeatMode = AnimRepeatMode.Restart
            ),
            label = "refresh_rotation"
        ).value
    } else 0f

    Column(
        modifier = Modifier
            .fillMaxSize()
            .liquidBackdropGlass(
                shape = RoundedCornerShape(24.dp),
                cornerRadius = 24.dp,
                blurRadius = 8.dp,
                refractionHeight = 14.dp,
                refractionAmount = 22.dp,
                surfaceTint = Color(0x320B0E16),
                fallbackColor = Color(0xC810131C),
                borderHighlightAlpha = 0.52f,
                accentBorderTint = accent,
                overscanMargin = 12.dp
            )
            .clip(RoundedCornerShape(24.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${stringResource(if (isKaraokeMode) R.string.ktv_queue_title else R.string.queue_playing_next_tab)} (${visibleIndexed.size})",
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
                if (!relatedSeedTitle.isNullOrBlank() && autoplayEnabled) {
                    Text(
                        text = "${stringResource(R.string.related_vibe_section)} • $relatedSeedTitle",
                        style = MaterialTheme.typography.labelSmall,
                        color = AuraCyan.copy(alpha = 0.90f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (autoplayEnabled) AuraCyan.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.08f))
                        .border(
                            0.75.dp,
                            if (autoplayEnabled) AuraCyan.copy(alpha = 0.80f) else Color.White.copy(alpha = 0.20f),
                            RoundedCornerShape(50)
                        )
                        .clickable(onClick = onToggleAutoplay)
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .testTag("queue_autoplay_toggle")
                ) {
                    Text(
                        text = "∞ ${stringResource(R.string.autoplay_infinite_label)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (autoplayEnabled) AuraCyan else Color.White.copy(alpha = 0.78f),
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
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
                if (queue.size > 1 && !showHistoryTab) {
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
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (!showHistoryTab) accent.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.08f))
                    .border(
                        0.75.dp,
                        if (!showHistoryTab) accent.copy(alpha = 0.75f) else Color.White.copy(alpha = 0.16f),
                        RoundedCornerShape(50)
                    )
                    .clickable { showHistoryTab = false }
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .testTag("queue_tab_playing_next")
            ) {
                Text(
                    text = stringResource(R.string.queue_playing_next_tab),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (!showHistoryTab) Color.White else InkSecondary,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (showHistoryTab) accent.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.08f))
                    .border(
                        0.75.dp,
                        if (showHistoryTab) accent.copy(alpha = 0.75f) else Color.White.copy(alpha = 0.16f),
                        RoundedCornerShape(50)
                    )
                    .clickable { showHistoryTab = true }
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .testTag("queue_tab_history")
            ) {
                Text(
                    text = stringResource(R.string.queue_history_tab),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (showHistoryTab) Color.White else InkSecondary,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        if (showHistoryTab) {
            if (playedInQueue.isEmpty() && extraHistoryEntries.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.empty_queue), color = InkSecondary)
                }
            } else {
                val historyTrackList = remember(listeningHistory) { listeningHistory.map { it.track } }
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(playedInQueue, key = { "qhist_${it.index}_${it.value.id}" }) { indexed ->
                        val realIdx = indexed.index
                        val track = indexed.value
                        GlassSurface(
                            shape = RoundedCornerShape(16.dp),
                            containerColor = GlassFillLight,
                            borderColor = GlassBorderSubtle,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onJumpTo(realIdx)
                                    showHistoryTab = false
                                }
                                .testTag("queue_history_item_$realIdx")
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TrackArtwork(track = track, size = 42.dp, cornerRadius = 10.dp)
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = track.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = InkPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = track.artist,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = InkSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                    items(extraHistoryEntries, key = { "lhist_${it.track.id}" }) { entry ->
                        GlassSurface(
                            shape = RoundedCornerShape(16.dp),
                            containerColor = GlassFillLight,
                            borderColor = GlassBorderSubtle,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onPlayHistoryTrack(entry.track, historyTrackList)
                                    showHistoryTab = false
                                }
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TrackArtwork(track = entry.track, size = 42.dp, cornerRadius = 10.dp)
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = entry.track.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = InkPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${entry.track.artist} • ${stringResource(R.string.listening_history_plays, entry.playCount)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = InkSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else if (visibleIndexed.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.empty_queue), color = InkSecondary)
            }
        } else {
            val userQueueStartIndex = currentIndex + 1
            val contextQueueStartIndex = userQueueStartIndex + userQueue.size
            val resolvedContextLabel = contextName.ifBlank {
                relatedSeedTitle?.takeIf { it.isNotBlank() } ?: stringResource(R.string.queue_playing_next_tab)
            }
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(
                    visibleIndexed,
                    key = { indexed ->
                        when {
                            indexed.index == currentIndex -> "now_${indexed.value.id}"
                            indexed.index in userQueueStartIndex until contextQueueStartIndex ->
                                "user_${indexed.index - userQueueStartIndex}_${indexed.value.id}"
                            else -> "ctx_${indexed.index - contextQueueStartIndex}_${indexed.value.id}"
                        }
                    }
                ) { indexed ->
                    val index = indexed.index
                    val track = indexed.value
                    val isCurrent = index == currentIndex
                    val isInUserTier = userQueue.isNotEmpty() && index in userQueueStartIndex until contextQueueStartIndex
                    val isFirstContextTier = (contextQueue.isNotEmpty() && index == contextQueueStartIndex) ||
                        (userQueue.isEmpty() && index == currentIndex + 1 && queue.size > currentIndex + 1)
                    val ktvSlot = index - currentIndex
                    val isPrioritized = ktvSlot > 0 && track.id in priorityTrackIds
                    val isSmartPick = index > currentIndex && track.id in smartShuffleTrackIds
                    val isRelated = index > currentIndex && track.id in relatedTrackIds && !isSmartPick

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateItem()
                    ) {
                        if (isCurrent) {
                            Text(
                                text = stringResource(R.string.queue_tier_now_playing),
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .padding(top = 2.dp, bottom = 6.dp)
                                    .testTag("queue_header_now_playing")
                            )
                        } else if (userQueue.isNotEmpty() && index == userQueueStartIndex) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 8.dp, bottom = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.queue_tier_next_in_queue),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.testTag("queue_header_next_in_queue")
                                )
                                Text(
                                    text = stringResource(R.string.queue_tier_clear_queue),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = InkSecondary,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .clickable { (onClearUserQueue ?: onClearUpcoming).invoke() }
                                        .padding(horizontal = 8.dp, vertical = 2.dp)
                                        .testTag("queue_clear_user_queue_button")
                                )
                            }
                        } else if (isFirstContextTier && !isInUserTier) {
                            Text(
                                text = stringResource(R.string.queue_tier_next_from, resolvedContextLabel),
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .padding(top = 8.dp, bottom = 6.dp)
                                    .testTag("queue_header_next_from_context")
                            )
                        }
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
                                isSmartPick -> SpotifyEmerald.copy(alpha = 0.14f)
                                isPrioritized -> KtvPriorityAmber.copy(alpha = 0.14f)
                                isRelated -> AuraCyan.copy(alpha = 0.09f)
                                else -> GlassFillLight
                            },
                            borderColor = when {
                                isCurrent -> accent.copy(alpha = 0.72f)
                                isSmartPick -> SpotifyEmerald.copy(alpha = 0.56f)
                                isPrioritized -> KtvPriorityAmber.copy(alpha = 0.62f)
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
                                // KTV Slot Number (#1, #2, ...) or Artwork
                                if (ktvSlot > 0) {
                                    Box(
                                        modifier = Modifier
                                            .width(28.dp)
                                            .padding(end = 6.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "#$ktvSlot",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = when {
                                                isSmartPick -> SpotifyEmerald
                                                ktvSlot == 1 || isPrioritized -> KtvPriorityAmber
                                                else -> KtvStageCyan
                                            },
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                    }
                                }
                                TrackArtwork(track = track, size = 42.dp, cornerRadius = 10.dp)
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = track.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (isCurrent) Color.White else InkPrimary,
                                        fontWeight = if (isCurrent || ktvSlot == 1) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        if (isSmartPick) {
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(50))
                                                    .background(SpotifyEmerald.copy(alpha = 0.20f))
                                                    .border(0.6.dp, SpotifyEmerald.copy(alpha = 0.65f), RoundedCornerShape(50))
                                                    .padding(horizontal = 6.dp, vertical = 1.dp)
                                            ) {
                                                Text(
                                                    text = stringResource(R.string.smart_shuffle_badge),
                                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                                                    color = SpotifyEmerald,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                        KaraokeBeatBadge(isBeat = track.isKaraokeBeat, compact = true)
                                        if (isPrioritized) {
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(50))
                                                    .background(KtvPriorityAmber.copy(alpha = 0.22f))
                                                    .border(0.6.dp, KtvPriorityAmber.copy(alpha = 0.65f), RoundedCornerShape(50))
                                                    .padding(horizontal = 6.dp, vertical = 1.dp)
                                            ) {
                                                Text(
                                                    text = stringResource(R.string.ktv_priority_badge),
                                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                                                    color = KtvPriorityAmber,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                        Text(
                                            text = track.artist,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isCurrent) AuraCyan else InkSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                    }
                                }
                                if (isSmartPick) {
                                    IconButton(
                                        onClick = { onKeepSmartItem(track.id) },
                                        modifier = Modifier.testTag("queue_smart_keep_${track.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.CheckCircleOutline,
                                            contentDescription = stringResource(R.string.smart_shuffle_keep),
                                            tint = SpotifyEmerald,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { onSwapSmartItem(track.id) },
                                        modifier = Modifier.testTag("queue_smart_swap_${track.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.SwapHoriz,
                                            contentDescription = stringResource(R.string.smart_shuffle_swap),
                                            tint = AuraCyan,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                } else {
                                    // 1-tap KTV Promote to #1 (Priority) for any song behind #1
                                    if (ktvSlot > 1) {
                                        IconButton(
                                            onClick = { onPrioritizeItem(index) },
                                            modifier = Modifier.testTag("queue_prioritize_$index")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.VerticalAlignTop,
                                                contentDescription = stringResource(R.string.ktv_prioritize_song),
                                                tint = KtvPriorityAmber,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                    if (index > currentIndex + 1) {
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
