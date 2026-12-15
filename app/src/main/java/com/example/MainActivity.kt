package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.signOutUser
import com.example.data.CloudLibraryRepository
import com.example.data.LocalGuestLibraryRepository
import com.example.model.Track
import com.example.model.UiState
import com.example.model.UserSettings
import com.example.ui.components.AddToPlaylistModal
import com.example.ui.components.AmbientGlowBackground
import com.example.ui.components.FloatingBottomNavBar
import com.example.ui.components.FloatingMiniPlayer
import com.example.ui.components.FrostedToastOverlay
import com.example.ui.components.GlassNavigationRail
import com.example.ui.components.MainNavTab
import com.example.ui.components.PlaybackSpeedModal
import com.example.ui.components.ServerSettingsModal
import com.example.ui.components.SleepTimerModal
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.NowPlayingScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.theme.AuraMusicTheme
import com.example.viewmodel.AuraMusicViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            AuraMusicRoot()
        }
    }
}

@Composable
fun AuraMusicRoot() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    var isGuestMode by rememberSaveable { mutableStateOf(false) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
            if (auth.currentUser != null) {
                isGuestMode = false
            }
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    if (currentUser == null && !isGuestMode) {
        AuraMusicTheme {
            AuthScreen(
                onAuthSuccess = {
                    isGuestMode = false
                    currentUser = Firebase.auth.currentUser
                },
                onContinueAsGuest = {
                    isGuestMode = true
                }
            )
        }
    } else {
        val isGuest = currentUser == null
        val sessionKey = currentUser?.uid ?: "guest_local_session"
        val email = currentUser?.email
        key(sessionKey) {
            AuraMusicAppShell(
                sessionKey = sessionKey,
                isGuest = isGuest,
                userEmail = email,
                onExitGuestToSignIn = { isGuestMode = false }
            )
        }
    }
}

@Composable
private fun AuraMusicAppShell(
    sessionKey: String,
    isGuest: Boolean,
    userEmail: String?,
    onExitGuestToSignIn: () -> Unit
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: AuraMusicViewModel = viewModel(
        key = sessionKey,
        factory = viewModelFactory {
            initializer {
                val repo = if (isGuest) {
                    LocalGuestLibraryRepository(appContext)
                } else {
                    CloudLibraryRepository(appContext)
                }
                AuraMusicViewModel(
                    appContext = appContext,
                    libraryRepo = repo
                )
            }
        }
    )

    val playerState by viewModel.playerState.collectAsStateWithLifecycle()
    val homeState by viewModel.homeState.collectAsStateWithLifecycle()
    val searchState by viewModel.searchState.collectAsStateWithLifecycle()
    val lyricsState by viewModel.lyricsState.collectAsStateWithLifecycle()
    val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()
    val localTracks by viewModel.localTracks.collectAsStateWithLifecycle()

    val settingsUi by viewModel.userSettingsState.collectAsStateWithLifecycle()
    val likedSongsUi by viewModel.likedSongsState.collectAsStateWithLifecycle()
    val playlistsUi by viewModel.playlistsState.collectAsStateWithLifecycle()
    val searchHistoryUi by viewModel.searchHistoryState.collectAsStateWithLifecycle()

    val userSettings = (settingsUi as? UiState.Success)?.data ?: UserSettings(userId = sessionKey)
    val likedSongs = (likedSongsUi as? UiState.Success)?.data ?: emptyList()
    val playlists = (playlistsUi as? UiState.Success)?.data ?: emptyList()
    val searchHistory = (searchHistoryUi as? UiState.Success)?.data ?: emptyList()
    val likedTrackIds = remember(likedSongs) { likedSongs.map { it.id }.toSet() }

    var selectedTab by remember { mutableStateOf(MainNavTab.HOME) }
    var nowPlayingExpanded by remember { mutableStateOf(false) }
    var showSleepTimerModal by remember { mutableStateOf(false) }
    var showSpeedModal by remember { mutableStateOf(false) }
    var showSettingsModal by remember { mutableStateOf(false) }
    var trackForPlaylistModal by remember { mutableStateOf<Track?>(null) }

    // Zero-permission Storage Access Framework launcher for local .mp3/.m4a/.wav/.flac files
    val localAudioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Exception) {
                // Temporary permission still works for immediate playback
            }
            viewModel.importAndPlayLocalAudio(uri)
        }
    }

    val openLocalAudioPicker: () -> Unit = {
        localAudioPicker.launch(arrayOf("audio/*"))
    }

    val accentColor = playerState.ambientPalette.primary

    AuraMusicTheme(accentColor = accentColor) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isExpandedScreen = maxWidth >= 840.dp
            val hasActiveTrack = playerState.currentTrack != null
            val bottomContentPadding = if (isExpandedScreen) {
                if (hasActiveTrack) 124.dp else 32.dp
            } else {
                if (hasActiveTrack) 186.dp else 108.dp
            }

            AmbientGlowBackground(
                palette = playerState.ambientPalette,
                intensity = 1.0f
            )

            Row(modifier = Modifier.fillMaxSize()) {
                if (isExpandedScreen) {
                    GlassNavigationRail(
                        selectedTab = selectedTab,
                        accentColor = accentColor,
                        onSelectTab = { selectedTab = it }
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .statusBarsPadding()
                ) {
                    when (selectedTab) {
                        MainNavTab.HOME -> HomeScreen(
                            homeState = homeState,
                            currentTrackId = playerState.currentTrack?.id,
                            likedTrackIds = likedTrackIds,
                            accentColor = accentColor,
                            bottomContentPadding = bottomContentPadding,
                            onSelectMood = viewModel::selectMood,
                            onRefresh = viewModel::refreshHomeFeed,
                            onOpenSettings = { showSettingsModal = true },
                            onImportLocalAudio = openLocalAudioPicker,
                            onPlayTrack = { track, list -> viewModel.playTrack(track, list) },
                            onToggleLike = viewModel::toggleLike,
                            onAddToQueue = viewModel::addToQueue,
                            onAddToPlaylist = { trackForPlaylistModal = it }
                        )

                        MainNavTab.SEARCH -> SearchScreen(
                            searchState = searchState,
                            history = searchHistory,
                            currentTrackId = playerState.currentTrack?.id,
                            likedTrackIds = likedTrackIds,
                            accentColor = accentColor,
                            bottomContentPadding = bottomContentPadding,
                            onQueryChange = viewModel::updateSearchQuery,
                            onSubmitSearch = viewModel::submitSearch,
                            onDeleteHistory = viewModel::deleteSearchHistoryEntry,
                            onPlayTrack = { track, list -> viewModel.playTrack(track, list) },
                            onToggleLike = viewModel::toggleLike,
                            onAddToQueue = viewModel::addToQueue,
                            onAddToPlaylist = { trackForPlaylistModal = it }
                        )

                        MainNavTab.LIBRARY -> LibraryScreen(
                            likedSongs = likedSongs,
                            playlists = playlists,
                            localTracks = localTracks,
                            currentTrackId = playerState.currentTrack?.id,
                            likedTrackIds = likedTrackIds,
                            accentColor = accentColor,
                            bottomContentPadding = bottomContentPadding,
                            onPlayTrack = { track, list -> viewModel.playTrack(track, list) },
                            onToggleLike = viewModel::toggleLike,
                            onAddToQueue = viewModel::addToQueue,
                            onAddToPlaylist = { trackForPlaylistModal = it },
                            onCreatePlaylist = { name, desc -> viewModel.createPlaylist(name, desc) },
                            onRenamePlaylist = viewModel::renamePlaylist,
                            onDeletePlaylist = viewModel::deletePlaylist,
                            onRemoveFromPlaylist = viewModel::toggleTrackInPlaylist,
                            onImportLocalAudio = openLocalAudioPicker
                        )
                    }

                    // Bottom Dock: Floating Mini-Player hovering above Floating Bottom Navigation Bar
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        AnimatedVisibility(
                            visible = hasActiveTrack && !nowPlayingExpanded,
                            enter = fadeIn() + slideInVertically { it / 2 },
                            exit = fadeOut() + slideOutVertically { it / 2 }
                        ) {
                            FloatingMiniPlayer(
                                playerState = playerState,
                                isLiked = playerState.currentTrack?.id in likedTrackIds,
                                onExpand = { nowPlayingExpanded = true },
                                onTogglePlayPause = viewModel::togglePlayPause,
                                onToggleLike = { playerState.currentTrack?.let(viewModel::toggleLike) },
                                onSkipNext = viewModel::skipNext,
                                onSkipPrevious = viewModel::skipPrevious,
                                modifier = Modifier
                                    .padding(horizontal = 16.dp)
                                    .then(if (isExpandedScreen) Modifier.navigationBarsPadding().padding(bottom = 14.dp) else Modifier)
                            )
                        }

                        if (!isExpandedScreen) {
                            FloatingBottomNavBar(
                                selectedTab = selectedTab,
                                accentColor = accentColor,
                                onSelectTab = { selectedTab = it }
                            )
                        }
                    }
                }
            }

            // Full-Screen Now Playing Sheet Overlay
            AnimatedVisibility(
                visible = nowPlayingExpanded && hasActiveTrack,
                enter = slideInVertically(animationSpec = spring(dampingRatio = 0.88f, stiffness = 360f)) { it } + fadeIn(),
                exit = slideOutVertically(animationSpec = spring(dampingRatio = 0.92f, stiffness = 420f)) { it } + fadeOut()
            ) {
                NowPlayingScreen(
                    playerState = playerState,
                    lyricsState = lyricsState,
                    isLiked = playerState.currentTrack?.id in likedTrackIds,
                    onCollapse = { nowPlayingExpanded = false },
                    onTogglePlayPause = viewModel::togglePlayPause,
                    onSkipNext = viewModel::skipNext,
                    onSkipPrevious = viewModel::skipPrevious,
                    onSeekTo = viewModel::seekTo,
                    onToggleShuffle = viewModel::toggleShuffle,
                    onCycleRepeat = viewModel::cycleRepeatMode,
                    onToggleLike = { playerState.currentTrack?.let(viewModel::toggleLike) },
                    onOpenAddToPlaylist = { trackForPlaylistModal = playerState.currentTrack },
                    onOpenSleepTimer = { showSleepTimerModal = true },
                    onOpenPlaybackSpeed = { showSpeedModal = true },
                    onJumpToQueueIndex = viewModel::jumpToQueueIndex,
                    onMoveQueueItem = viewModel::moveQueueItem,
                    onRemoveQueueItem = viewModel::removeFromQueue,
                    onClearUpcomingQueue = viewModel::clearUpcomingQueue,
                    onRetryLyrics = viewModel::retryLyrics
                )
            }

            // Frosted Glass Toast Overlay
            FrostedToastOverlay(
                message = toastMessage,
                onDismiss = viewModel::dismissToast,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 12.dp, start = 20.dp, end = 20.dp)
            )

            // Frosted Glass Modals
            if (showSleepTimerModal) {
                SleepTimerModal(
                    currentMode = playerState.sleepTimerMode,
                    remainingMs = playerState.sleepTimerRemainingMs,
                    accentColor = accentColor,
                    onSelectMode = viewModel::setSleepTimer,
                    onDismiss = { showSleepTimerModal = false }
                )
            }

            if (showSpeedModal) {
                PlaybackSpeedModal(
                    currentSpeed = playerState.playbackSpeed,
                    accentColor = accentColor,
                    onSelectSpeed = viewModel::setPlaybackSpeed,
                    onDismiss = { showSpeedModal = false }
                )
            }

            trackForPlaylistModal?.let { track ->
                AddToPlaylistModal(
                    track = track,
                    playlists = playlists,
                    accentColor = accentColor,
                    onToggleTrackInPlaylist = viewModel::toggleTrackInPlaylist,
                    onCreatePlaylistWithTrack = { name, t -> viewModel.createPlaylist(name, "", t) },
                    onDismiss = { trackForPlaylistModal = null }
                )
            }

            if (showSettingsModal) {
                ServerSettingsModal(
                    isGuest = isGuest,
                    userEmail = userEmail,
                    settings = userSettings,
                    activeInstance = homeState.activeInstance,
                    accentColor = accentColor,
                    onSave = viewModel::saveServerSettings,
                    onSignOut = {
                        if (isGuest) {
                            viewModel.prepareForSignOut()
                            onExitGuestToSignIn()
                        } else {
                            signOutUser(
                                credentialManager = credentialManager,
                                scope = scope,
                                onBeforeFirebaseSignOut = { viewModel.prepareForSignOut() }
                            )
                        }
                    },
                    onDismiss = { showSettingsModal = false }
                )
            }
        }
    }
}
