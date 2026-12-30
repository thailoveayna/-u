package com.example

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.credentials.CredentialManager
import com.example.ai.configureAppCheck
import com.example.auth.onGoogleSignInClicked
import com.example.auth.signOutUser
import com.example.data.AppPreferences
import com.example.data.CloudLibraryRepository
import com.example.data.LocalGuestLibraryRepository
import com.example.data.LocalLibraryBackupManager
import com.example.data.RegionDetector
import com.example.model.AppExperienceMode
import com.example.model.DownloadStatus
import com.example.model.KaraokeSearchSource
import com.example.model.LocalAppLanguage
import com.example.model.Track
import com.example.model.UiState
import com.example.model.UserSettings
import com.example.model.isYouTubeVideo
import com.example.player.QueueContext
import com.example.player.VocalRemoverMode
import com.example.ui.components.AddToPlaylistModal
import com.example.ui.components.AmbientGlowBackground
import com.example.ui.components.AppUpdateModal
import com.example.ui.components.AudioOutputStudioModal
import com.example.ui.components.AuraAccountInfo
import com.example.ui.components.AuraAiDjModal
import com.example.ui.components.AuraMotion
import com.example.ui.components.BackupImportConfirmModal
import com.example.ui.components.ChristmasFairyLightsBar
import com.example.ui.components.DaylistDetailModal
import com.example.ui.components.EqualizerModal
import com.example.ui.components.FindOtherLyricsModal
import com.example.ui.components.FirstLaunchLanguageModal
import com.example.ui.components.FloatingBottomNavBar
import com.example.ui.components.FloatingMiniPlayer
import com.example.ui.components.FrostedToastOverlay
import com.example.ui.components.GlassNavigationRail
import com.example.ui.components.ListeningAnalyticsModal
import com.example.ui.components.SoundCloudPlaylistDetailModal
import com.example.ui.components.LocalLiquidBackdropState
import com.example.ui.components.LocalGlassTransparency
import com.example.ui.components.LocalLiquidGlassEnabled
import com.example.ui.components.LocationPermissionPromptModal
import com.example.ui.components.MainNavTab
import com.example.ui.components.NeonStageModeIntroOverlay
import com.example.ui.components.PlaybackSpeedModal
import com.example.ui.components.RegionPickerModal
import com.example.ui.components.ServerSettingsModal
import com.example.ui.components.ShareCardModal
import com.example.ui.components.SleepTimerModal
import com.example.ui.components.V29SettingsHubModal
import com.example.ui.components.liquidBackdropSource
import com.example.ui.components.rememberLiquidBackdropState
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.DiscoveryScreen
import com.example.ui.screens.FloatingHomeTopBar
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.NowPlayingScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.theme.AuraChampagne
import com.example.ui.theme.AuraMusicTheme
import com.example.viewmodel.AuraMusicViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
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
    val context = LocalContext.current
    val appContext = context.applicationContext
    val prefs = remember(appContext) { AppPreferences(appContext) }
    val auth = remember { runCatching { Firebase.auth }.getOrNull() }
    var currentUser by remember { mutableStateOf<FirebaseUser?>(auth?.currentUser) }
    // Only prompt login on the very first launch; once dismissed or signed in, never block startup again.
    var hasSeenAuthPrompt by rememberSaveable {
        mutableStateOf(prefs.hasSeenAuthPrompt || auth?.currentUser != null)
    }
    var sessionNonce by rememberSaveable { mutableIntStateOf(0) }

    // Observe Firebase Auth state reactively across sign-in, auto sign-in, and sign-out
    DisposableEffect(auth) {
        if (auth == null) {
            onDispose { }
        } else {
            val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
                val nextUser = firebaseAuth.currentUser
                if (nextUser?.uid != currentUser?.uid) {
                    sessionNonce += 1
                }
                currentUser = nextUser
                if (nextUser != null) {
                    prefs.hasSeenAuthPrompt = true
                    hasSeenAuthPrompt = true
                }
            }
            auth.addAuthStateListener(listener)
            onDispose {
                auth.removeAuthStateListener(listener)
            }
        }
    }

    val savedLanguage by prefs.selectedLanguage.collectAsStateWithLifecycle()
    LaunchedEffect(currentUser?.uid, hasSeenAuthPrompt) {
        prefs.refreshSelectedLanguage()
    }
    val baseConfig = LocalConfiguration.current
    val authLocalizedConfig = remember(baseConfig, savedLanguage) {
        Configuration(baseConfig).apply { setLocale(savedLanguage.locale) }
    }
    val authLocalizedContext = remember(context, authLocalizedConfig) {
        context.createConfigurationContext(authLocalizedConfig)
    }

    if (currentUser == null && !hasSeenAuthPrompt) {
        CompositionLocalProvider(
            LocalContext provides authLocalizedContext,
            LocalConfiguration provides authLocalizedConfig,
            LocalAppLanguage provides savedLanguage
        ) {
            AuraMusicTheme(accentColor = AuraChampagne) {
                AuthScreen(
                    hostContext = context,
                    onAuthSuccess = {
                        prefs.hasSeenAuthPrompt = true
                        hasSeenAuthPrompt = true
                        val nextUser = auth?.currentUser
                        if (nextUser?.uid != currentUser?.uid) {
                            sessionNonce += 1
                            currentUser = nextUser
                        } else if (auth == null) {
                            sessionNonce += 1
                        }
                    },
                    onContinueAsGuest = {
                        prefs.hasSeenAuthPrompt = true
                        hasSeenAuthPrompt = true
                        sessionNonce += 1
                    }
                )
            }
        }
    } else {
        val signedInUser = currentUser
        val baseSessionKey = signedInUser?.uid?.let { "google_$it" } ?: "guest_local_session"
        val sessionKey = "${baseSessionKey}_$sessionNonce"
        val account = remember(signedInUser) {
            AuraAccountInfo(
                uid = signedInUser?.uid,
                displayName = signedInUser?.displayName,
                email = signedInUser?.email,
                photoUrl = signedInUser?.photoUrl?.toString()
            )
        }

        key(sessionKey) {
            AuraMusicAppShell(
                sessionKey = sessionKey,
                account = account,
                useCloudSync = signedInUser != null,
                onSignedInFromShell = {
                    prefs.hasSeenAuthPrompt = true
                    hasSeenAuthPrompt = true
                    val nextUser = auth?.currentUser
                    if (nextUser?.uid != currentUser?.uid) {
                        sessionNonce += 1
                        currentUser = nextUser
                    }
                },
                onSignedOutToAuth = {
                    // Stay in Guest mode inside the app — never trap the user behind the first-launch login screen again
                    prefs.hasSeenAuthPrompt = true
                    hasSeenAuthPrompt = true
                    if (currentUser != null) {
                        sessionNonce += 1
                        currentUser = null
                    }
                }
            )
        }
    }
}

@Composable
private fun AuraMusicAppShell(
    sessionKey: String,
    account: AuraAccountInfo,
    useCloudSync: Boolean,
    onSignedInFromShell: () -> Unit,
    onSignedOutToAuth: () -> Unit
) {
    val context = LocalContext.current
    val hostActivity = remember(context) { context as? android.app.Activity }
    val appContext = context.applicationContext
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    var isAuthBusy by remember { mutableStateOf(false) }

    val viewModel: AuraMusicViewModel = viewModel(
        key = sessionKey,
        factory = viewModelFactory {
            initializer {
                AuraMusicViewModel(
                    appContext = appContext,
                    libraryRepo = if (useCloudSync) {
                        CloudLibraryRepository(appContext)
                    } else {
                        LocalGuestLibraryRepository(appContext)
                    }
                )
            }
        }
    )

    val playerState by viewModel.playerState.collectAsStateWithLifecycle()
    val appMode by viewModel.appMode.collectAsStateWithLifecycle()
    val modeIntroState by viewModel.modeIntroState.collectAsStateWithLifecycle()
    val isKaraokeMode = appMode == AppExperienceMode.KARAOKE
    val equalizerSettings by viewModel.equalizerSettings.collectAsStateWithLifecycle()
    val vocalRemoverSettings by viewModel.vocalRemoverSettings.collectAsStateWithLifecycle()
    val karaokeStageState by viewModel.karaokeStageState.collectAsStateWithLifecycle()
    val audioOutputDevice by viewModel.audioOutputDevice.collectAsStateWithLifecycle()
    val audioStudioState by viewModel.audioStudioState.collectAsStateWithLifecycle()
    val visualEffects by viewModel.visualEffects.collectAsStateWithLifecycle()
    val activeLanguage by viewModel.activeLanguage.collectAsStateWithLifecycle()
    val showLanguageOnboarding by viewModel.showLanguageOnboarding.collectAsStateWithLifecycle()
    val activeRegion by viewModel.activeRegion.collectAsStateWithLifecycle()
    val isDetectingRegion by viewModel.isDetectingRegion.collectAsStateWithLifecycle()
    val showLocationPrompt by viewModel.showLocationPrompt.collectAsStateWithLifecycle()
    val appUpdateState by viewModel.appUpdateState.collectAsStateWithLifecycle()
    val homeState by viewModel.homeState.collectAsStateWithLifecycle()
    val discoveryState by viewModel.discoveryState.collectAsStateWithLifecycle()
    val discoveryPreviewState by viewModel.discoveryPreviewState.collectAsStateWithLifecycle()
    val searchState by viewModel.searchState.collectAsStateWithLifecycle()
    val lyricsState by viewModel.lyricsState.collectAsStateWithLifecycle()
    val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()
    val localTracks by viewModel.localTracks.collectAsStateWithLifecycle()
    val listeningHistory by viewModel.listeningHistory.collectAsStateWithLifecycle()
    val offlineTracks by viewModel.offlineTracks.collectAsStateWithLifecycle()
    val downloadStates by viewModel.downloadStates.collectAsStateWithLifecycle()
    val offlineStorageBytes by viewModel.offlineStorageBytes.collectAsStateWithLifecycle()
    val pendingBackupImport by viewModel.pendingBackupImport.collectAsStateWithLifecycle()

    // SimpMusic v2.9 Pro Studio state flows
    val lyricsPrefs by viewModel.lyricsPrefs.collectAsStateWithLifecycle()
    val networkPrefs by viewModel.networkPrefs.collectAsStateWithLifecycle()
    val appTextScale by viewModel.appTextScale.collectAsStateWithLifecycle()
    val blocklistState by viewModel.blocklistState.collectAsStateWithLifecycle()
    val customEqPresets by viewModel.customEqPresets.collectAsStateWithLifecycle()
    val perOutputEqEnabled by viewModel.perOutputEqEnabled.collectAsStateWithLifecycle()
    val isBulkDownloadsPaused by viewModel.isBulkDownloadsPaused.collectAsStateWithLifecycle()
    val lyricsCandidates by viewModel.lyricsCandidates.collectAsStateWithLifecycle()
    val isSearchingLyricsCandidates by viewModel.isSearchingLyricsCandidates.collectAsStateWithLifecycle()
    val analyticsSnapshot by viewModel.analyticsSnapshot.collectAsStateWithLifecycle()
    val isRenderingShareCard by viewModel.isRenderingShareCard.collectAsStateWithLifecycle()
    val aiDjState by viewModel.aiDjState.collectAsStateWithLifecycle()
    val daylistState by viewModel.daylistState.collectAsStateWithLifecycle()

    val settingsUi by viewModel.userSettingsState.collectAsStateWithLifecycle()
    val likedSongsUi by viewModel.likedSongsState.collectAsStateWithLifecycle()
    val playlistsUi by viewModel.playlistsState.collectAsStateWithLifecycle()
    val searchHistoryUi by viewModel.searchHistoryState.collectAsStateWithLifecycle()

    val userSettings = (settingsUi as? UiState.Success)?.data ?: UserSettings(userId = sessionKey)
    val likedSongs = (likedSongsUi as? UiState.Success)?.data ?: emptyList()
    val playlists = (playlistsUi as? UiState.Success)?.data ?: emptyList()
    val searchHistory = (searchHistoryUi as? UiState.Success)?.data ?: emptyList()
    val likedTrackIds = remember(likedSongs) { likedSongs.map { it.id }.toSet() }

    val pagerState = rememberPagerState(initialPage = 0, pageCount = { MainNavTab.entries.size })
    val selectedTab = MainNavTab.entries[pagerState.currentPage]
    val navigateToTab: (MainNavTab) -> Unit = { tab ->
        scope.launch {
            if (abs(tab.ordinal - pagerState.currentPage) > 1) {
                // Jump cleanly without sweeping across intermediate tabs (e.g., Search -> Home skips Discover!)
                pagerState.scrollToPage(tab.ordinal)
            } else {
                pagerState.animateScrollToPage(
                    page = tab.ordinal,
                    animationSpec = AuraMotion.AppleTabSpring
                )
            }
        }
    }
    // Single continuous 0f..1f Apple Music sheet progress (0 = collapsed Mini-Player, 1 = expanded Now Playing)
    val sheetProgress = remember { Animatable(0f) }
    var isDraggingSheet by remember { mutableStateOf(false) }
    var showSleepTimerModal by remember { mutableStateOf(false) }
    var showSpeedModal by remember { mutableStateOf(false) }
    var showEqualizerModal by remember { mutableStateOf(false) }
    var showAudioOutputModal by remember { mutableStateOf(false) }
    var showSettingsModal by remember { mutableStateOf(false) }
    var showV29HubModal by remember { mutableStateOf(false) }
    var showFindOtherLyricsModal by remember { mutableStateOf(false) }
    var showAnalyticsModal by remember { mutableStateOf(false) }
    var trackForShareCardModal by remember { mutableStateOf<Track?>(null) }
    var showRegionModal by remember { mutableStateOf(false) }
    var trackForPlaylistModal by remember { mutableStateOf<Track?>(null) }
    var showAiDjModal by remember { mutableStateOf(false) }
    var showDaylistModal by remember { mutableStateOf(false) }

    // Runtime coarse location permission launcher for country-based music recommendations
    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.onLocationPermissionResult(granted)
    }

    val requestLocationForRegion: () -> Unit = {
        if (RegionDetector.hasLocationPermission(context)) {
            viewModel.detectRegionViaLocation()
        } else {
            locationPermissionLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
        }
    }

    // Android 13+ (API 33+) runtime notification permission ensures the Media3 foreground
    // playback notification stays visible on the lock screen so OEM battery savers don't kill audio.
    var hasPromptedNotificationPermission by rememberSaveable { mutableStateOf(false) }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        // Playback continues smoothly even if denied; user can enable anytime in system settings
    }

    var isIgnoringBatteryOptimizations by remember {
        mutableStateOf(
            runCatching {
                val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
                pm?.isIgnoringBatteryOptimizations(context.packageName) == true
            }.getOrDefault(false)
        )
    }

    val refreshBatteryOptimizationStatus: () -> Unit = {
        isIgnoringBatteryOptimizations = runCatching {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            pm?.isIgnoringBatteryOptimizations(context.packageName) == true
        }.getOrDefault(false)
    }

    val openBatteryOptimizationSettings: () -> Unit = {
        val batteryListIntent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val appDetailsIntent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null)
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching {
            context.startActivity(batteryListIntent)
        }.onFailure {
            runCatching { context.startActivity(appDetailsIntent) }
        }
    }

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

    // Zero-permission SAF launchers for Local Library JSON Backup Export & Import
    val exportLibraryBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            viewModel.exportLibraryToJsonUri(uri)
        }
    }

    val importLibraryBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.inspectBackupJsonUri(uri)
        }
    }

    val signInWithGoogleFromShell: () -> Unit = {
        if (!isAuthBusy) {
            isAuthBusy = true
            onGoogleSignInClicked(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = {
                    viewModel.prepareForSignOut()
                    isAuthBusy = false
                    onSignedInFromShell()
                },
                onAuthError = { msg ->
                    isAuthBusy = false
                    viewModel.showToast(msg)
                },
                scope = scope,
                onAuthCancelled = {
                    isAuthBusy = false
                }
            )
        }
    }

    val signOutFromShell: () -> Unit = {
        if (!isAuthBusy) {
            isAuthBusy = true
            signOutUser(
                credentialManager = credentialManager,
                scope = scope,
                onBeforeFirebaseSignOut = {
                    viewModel.prepareForSignOut()
                },
                onSignOutComplete = {
                    isAuthBusy = false
                    onSignedOutToAuth()
                }
            )
        }
    }

    val accentColor = playerState.ambientPalette.primary
    val shellBackdrop = rememberLiquidBackdropState()
    val statusBarTopPadding = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val homeTopContentPadding = statusBarTopPadding + 58.dp

    val baseConfiguration = LocalConfiguration.current
    val localizedConfig = remember(baseConfiguration, activeLanguage) {
        Configuration(baseConfiguration).apply {
            setLocale(activeLanguage.locale)
        }
    }
    val localizedContext = remember(context, localizedConfig) {
        context.createConfigurationContext(localizedConfig)
    }
    val baseDensity = LocalDensity.current
    val scaledDensity = remember(baseDensity, appTextScale) {
        Density(
            density = baseDensity.density,
            fontScale = baseDensity.fontScale * appTextScale.multiplier
        )
    }

    CompositionLocalProvider(
        LocalContext provides localizedContext,
        LocalConfiguration provides localizedConfig,
        LocalDensity provides scaledDensity,
        LocalAppLanguage provides activeLanguage,
        LocalLiquidGlassEnabled provides visualEffects.liquidGlassEnabled,
        LocalGlassTransparency provides visualEffects.glassTransparency,
        LocalLiquidBackdropState provides shellBackdrop
    ) {
        AuraMusicTheme(accentColor = accentColor) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val isExpandedScreen = maxWidth >= 840.dp
                val hasActiveTrack = playerState.currentTrack != null
                val density = LocalDensity.current
                val haptic = LocalHapticFeedback.current
                val containerHeightPx = with(density) { maxHeight.toPx().coerceAtLeast(1f) }

                LaunchedEffect(hasActiveTrack) {
                    if (!hasActiveTrack) {
                        isDraggingSheet = false
                        sheetProgress.snapTo(0f)
                    }
                }

                val ktvAddedTemplate = localizedContext.getString(R.string.ktv_added_toast)
                val ktvPrioritizedTemplate = localizedContext.getString(R.string.ktv_prioritized_toast)
                val ktvReplayedToast = localizedContext.getString(R.string.ktv_replayed_toast)
                val vocalOnToast = localizedContext.getString(R.string.karaoke_vocal_remove_on)
                val vocalOffToast = localizedContext.getString(R.string.karaoke_vocal_remove_off)
                val vocalStandardToast = localizedContext.getString(R.string.karaoke_vocal_preset_standard)
                val vocalUltraToast = localizedContext.getString(R.string.karaoke_vocal_preset_ultra)
                val vocalGuideToast = localizedContext.getString(R.string.karaoke_vocal_preset_guide)
                val tapSyncDoneTemplate = localizedContext.getString(R.string.karaoke_tap_sync_done_toast)
                val switchedBeatTemplate = localizedContext.getString(R.string.karaoke_switched_to_beat_toast)
                val beatNotFoundToast = localizedContext.getString(R.string.karaoke_beat_not_found_toast)
                val upcomingKtvCount = (playerState.queue.size - playerState.currentIndex - 1).coerceAtLeast(0)

                val selectKtvSong: (Track) -> Unit = { track ->
                    if (isKaraokeMode) {
                        viewModel.selectKtvSong(track, ktvAddedTemplate)
                    } else {
                        viewModel.addToQueue(track)
                    }
                }
                val prioritizeKtvSong: (Track) -> Unit = { track ->
                    viewModel.prioritizeKtvSong(track, ktvPrioritizedTemplate)
                }

                val expandPlayer: () -> Unit = {
                    if (hasActiveTrack) {
                        isDraggingSheet = false
                        scope.launch {
                            sheetProgress.animateTo(1f, AuraMotion.AppleSheetSpring)
                        }
                    }
                }
                val playTrackForActiveMode: (Track, List<Track>, QueueContext, Boolean?) -> Unit = { track, list, ctx, preferVideo ->
                    viewModel.playTrack(track, list, ctx, preferVideo = preferVideo)
                    if (isKaraokeMode) {
                        isDraggingSheet = false
                        scope.launch {
                            sheetProgress.animateTo(1f, AuraMotion.AppleSheetSpring)
                        }
                    }
                }
                val collapsePlayer: () -> Unit = {
                    isDraggingSheet = false
                    scope.launch {
                        sheetProgress.animateTo(0f, AuraMotion.AppleSheetSpring)
                    }
                }
                val onSwitchAppMode: (AppExperienceMode) -> Unit = { targetMode ->
                    collapsePlayer()
                    viewModel.switchAppMode(targetMode)
                }
                val onSheetDragStart: () -> Unit = {
                    if (hasActiveTrack) {
                        isDraggingSheet = true
                        scope.launch { sheetProgress.stop() }
                    }
                }
                val onSheetDragDelta: (Float) -> Unit = { deltaY ->
                    if (hasActiveTrack) {
                        val next = (sheetProgress.value - (deltaY / containerHeightPx)).coerceIn(0f, 1f)
                        scope.launch { sheetProgress.snapTo(next) }
                    }
                }
                val onSheetDragEnd: (Float) -> Unit = { velocityY ->
                    isDraggingSheet = false
                    val shouldOpen = when {
                        velocityY > 850f -> false
                        velocityY < -850f -> true
                        else -> sheetProgress.value >= 0.56f
                    }
                    scope.launch {
                        if (!shouldOpen && sheetProgress.value > 0.12f) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        sheetProgress.animateTo(
                            targetValue = if (shouldOpen) 1f else 0f,
                            initialVelocity = (-velocityY / containerHeightPx).coerceIn(-6f, 6f),
                            animationSpec = AuraMotion.AppleSheetSpring
                        )
                    }
                }

                val p = if (hasActiveTrack) sheetProgress.value.coerceIn(0f, 1f) else 0f
                val isNowPlayingVisible = hasActiveTrack && (p > 0.004f || isDraggingSheet)
                val isNowPlayingMostlyOpen = hasActiveTrack && p > 0.5f

                // Request POST_NOTIFICATIONS once on Android 13+ when playback begins so the
                // persistent lock-screen Media3 notification is granted by the OS.
                LaunchedEffect(hasActiveTrack, playerState.isPlaying) {
                    if (
                        hasActiveTrack &&
                        playerState.isPlaying &&
                        !hasPromptedNotificationPermission &&
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                    ) {
                        val granted = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.POST_NOTIFICATIONS
                        ) == PackageManager.PERMISSION_GRANTED
                        if (!granted) {
                            hasPromptedNotificationPermission = true
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            hasPromptedNotificationPermission = true
                        }
                    }
                }

                // SimpMusic-grade Back navigation:
                // 1) From Search/Discover/Library, Back returns smoothly to Home instead of exiting.
                // 2) On Home while music is active, Back minimizes to background (moveTaskToBack)
                //    so MainActivity & playback never get torn down or stutter.
                BackHandler(enabled = !isNowPlayingVisible && selectedTab != MainNavTab.HOME) {
                    navigateToTab(MainNavTab.HOME)
                }
                BackHandler(
                    enabled = !isNowPlayingVisible &&
                        selectedTab == MainNavTab.HOME &&
                        hasActiveTrack &&
                        (playerState.isPlaying || playerState.isBuffering)
                ) {
                    hostActivity?.moveTaskToBack(true)
                }

                // Keep Discovery chorus preview strictly active ONLY when settled on the Discover tab
                // (never transiently during Search -> Home / Home -> Library pager sweeps!).
                val isDiscoverSettled = pagerState.settledPage == MainNavTab.DISCOVER.ordinal &&
                    !pagerState.isScrollInProgress &&
                    !isNowPlayingVisible &&
                    !showLanguageOnboarding &&
                    !modeIntroState.isVisible
                LaunchedEffect(isDiscoverSettled) {
                    if (isDiscoverSettled) {
                        kotlinx.coroutines.delay(220L)
                        viewModel.setDiscoveryTabActive(active = true, allowResumeMain = true)
                    } else {
                        viewModel.setDiscoveryTabActive(active = false, allowResumeMain = true)
                    }
                }
                val lifecycleOwner = LocalLifecycleOwner.current
                DisposableEffect(lifecycleOwner, isDiscoverSettled) {
                    val observer = LifecycleEventObserver { _, event ->
                        when (event) {
                            Lifecycle.Event.ON_STOP -> {
                                viewModel.setDiscoveryTabActive(active = false, allowResumeMain = false)
                                viewModel.setUiInForeground(false)
                            }
                            Lifecycle.Event.ON_START -> {
                                viewModel.setUiInForeground(true)
                                refreshBatteryOptimizationStatus()
                                if (isDiscoverSettled) {
                                    viewModel.setDiscoveryTabActive(active = true, allowResumeMain = true)
                                }
                            }
                            else -> Unit
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose {
                        lifecycleOwner.lifecycle.removeObserver(observer)
                    }
                }

                val bottomContentPadding = if (isExpandedScreen) {
                    if (hasActiveTrack) 128.dp else 36.dp
                } else {
                    if (hasActiveTrack) 198.dp else 112.dp
                }
                val discoveryBottomPadding = if (isExpandedScreen) 20.dp else 94.dp

                // 1:1 Synchronized Apple Music recessed background deck (scales, rounds corners & dims smoothly)
                val shellDepthScale = 1f - (0.075f * p)
                val shellDepthAlpha = 1f - (0.38f * p)
                val shellCornerRadius = (26f * p).dp
                val shellTuckOffsetPx = with(density) { (10f * p).dp.toPx() }
                val shellChromeAlpha = (1f - (p * 2.2f)).coerceIn(0f, 1f)
                val shellChromeSlidePx = with(density) { (56f * p).dp.toPx() }

                // LAYER A: Backdrop Source (dark ambient canvas + snowfall + full-bleed scrollable pages)
                // Recorded into GraphicsLayer for sibling Liquid Glass chrome — zero render-feedback loops.
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = shellDepthScale
                            scaleY = shellDepthScale
                            alpha = shellDepthAlpha
                            translationY = shellTuckOffsetPx
                            shape = RoundedCornerShape(shellCornerRadius)
                            clip = p > 0.01f
                        }
                        .then(if (visualEffects.liquidGlassEnabled) Modifier.liquidBackdropSource(shellBackdrop) else Modifier)
                ) {
                    AmbientGlowBackground(
                        palette = playerState.ambientPalette,
                        intensity = 0.85f
                    )

                    Row(modifier = Modifier.fillMaxSize()) {
                        if (isExpandedScreen) {
                            GlassNavigationRail(
                                selectedTab = selectedTab,
                                accentColor = accentColor,
                                onSelectTab = navigateToTab
                            )
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxSize()
                        ) {
                            HorizontalPager(
                                state = pagerState,
                                beyondViewportPageCount = 0,
                                userScrollEnabled = selectedTab != MainNavTab.DISCOVER,
                                modifier = Modifier.fillMaxSize()
                            ) { page ->
                                val pageOffset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction)
                                    .coerceIn(-1f, 1f)
                                val pageAlpha = 1f - (abs(pageOffset) * 0.24f)
                                val pageScale = 1f - (abs(pageOffset) * 0.045f)
                                val pageParallaxPx = -pageOffset * 28f

                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .graphicsLayer {
                                            alpha = pageAlpha
                                            scaleX = pageScale
                                            scaleY = pageScale
                                            translationX = pageParallaxPx
                                        }
                                ) {
                                    when (MainNavTab.entries[page]) {
                                        MainNavTab.HOME -> HomeScreen(
                                            homeState = homeState,
                                            account = account,
                                            activeRegion = activeRegion,
                                            listeningHistory = listeningHistory,
                                            currentTrackId = playerState.currentTrack?.id,
                                            likedTrackIds = likedTrackIds,
                                            downloadStates = downloadStates,
                                            isChristmasDecorEnabled = visualEffects.snowfallEnabled,
                                            accentColor = accentColor,
                                            topContentPadding = homeTopContentPadding,
                                            bottomContentPadding = bottomContentPadding,
                                            onSelectMood = viewModel::selectMood,
                                            onOpenRegionPicker = { showRegionModal = true },
                                            onRefresh = viewModel::refreshHomeFeed,
                                            onClearListeningHistory = viewModel::clearListeningHistory,
                                            onSelectSeasonalEvent = viewModel::selectSeasonalEvent,
                                            onToggleChristmasDecor = {
                                                viewModel.setSnowfallEnabled(!visualEffects.snowfallEnabled)
                                            },
                                            onPlayTrack = { track, list ->
                                                playTrackForActiveMode(track, list, QueueContext.DISCOVERY, null)
                                            },
                                            onToggleLike = viewModel::toggleLike,
                                            onDownloadTrack = viewModel::downloadTrackForOffline,
                                            onRemoveOfflineTrack = viewModel::removeOfflineDownload,
                                            onAddToQueue = selectKtvSong,
                                            onPrioritizeKtvSong = prioritizeKtvSong,
                                            onAddToPlaylist = { trackForPlaylistModal = it },
                                            onOpenSoundCloudPlaylist = viewModel::openSoundCloudPlaylist,
                                            onQuickPlaySoundCloudPlaylist = viewModel::playSoundCloudPlaylistNow,
                                            aiDjState = aiDjState,
                                            daylistState = daylistState,
                                            onOpenAiDj = {
                                                showAiDjModal = true
                                                if (!aiDjState.isActive && !aiDjState.isGenerating) {
                                                    viewModel.startOrSwitchAiDj()
                                                }
                                            },
                                            onStartOrSwitchAiDj = {
                                                showAiDjModal = true
                                                viewModel.startOrSwitchAiDj()
                                            },
                                            onOpenDaylist = {
                                                viewModel.refreshDaylistIfNeeded(force = false)
                                                showDaylistModal = true
                                            },
                                            onPlayDaylist = { viewModel.playDaylist(0) },
                                            onSaveDaylist = viewModel::saveDaylistToLibrary,
                                            likedSongs = likedSongs,
                                            analyticsSnapshot = analyticsSnapshot,
                                            onOpenReplayStats = {
                                                viewModel.refreshAnalyticsSnapshot()
                                                showAnalyticsModal = true
                                            },
                                            isKaraokeMode = isKaraokeMode
                                        )

                                        MainNavTab.DISCOVER -> DiscoveryScreen(
                                            discoveryState = discoveryState,
                                            previewState = discoveryPreviewState,
                                            accentColor = accentColor,
                                            bottomContentPadding = discoveryBottomPadding,
                                            onSelectMood = viewModel::selectDiscoveryMood,
                                            onSwipeRightLikeQueue = viewModel::swipeDiscoveryRight,
                                            onSwipeLeftSkip = viewModel::swipeDiscoveryLeft,
                                            onSwipeUpPlayNow = { track ->
                                                viewModel.swipeDiscoveryUpPlayNow(track)
                                                isDraggingSheet = false
                                                scope.launch {
                                                    sheetProgress.animateTo(1f, AuraMotion.AppleSheetSpring)
                                                }
                                            },
                                            onUndoSwipe = viewModel::undoLastDiscoverySwipe,
                                            onReloadDeck = viewModel::reloadDiscoveryDeck,
                                            onToggleMute = viewModel::toggleDiscoveryMute,
                                            onTogglePausePreview = viewModel::toggleDiscoveryPausePreview
                                        )

                                        MainNavTab.LIBRARY -> LibraryScreen(
                                            account = account,
                                            isAuthBusy = isAuthBusy,
                                            likedSongs = likedSongs,
                                            playlists = playlists,
                                            localTracks = localTracks,
                                            offlineTracks = offlineTracks,
                                            offlineStorageBytes = offlineStorageBytes,
                                            downloadStates = downloadStates,
                                            currentTrackId = playerState.currentTrack?.id,
                                            likedTrackIds = likedTrackIds,
                                            isEqualizerEnabled = equalizerSettings.enabled,
                                            accentColor = accentColor,
                                            bottomContentPadding = bottomContentPadding,
                                            onSignInWithGoogle = signInWithGoogleFromShell,
                                            onSignOut = signOutFromShell,
                                            onPlayTrack = { track, list ->
                                                playTrackForActiveMode(track, list, QueueContext.LIBRARY_PLAYLIST, null)
                                            },
                                            onToggleLike = viewModel::toggleLike,
                                            onDownloadTrack = viewModel::downloadTrackForOffline,
                                            onRemoveOfflineTrack = viewModel::removeOfflineDownload,
                                            onAddToQueue = selectKtvSong,
                                            onPrioritizeKtvSong = prioritizeKtvSong,
                                            onAddToPlaylist = { trackForPlaylistModal = it },
                                            onCreatePlaylist = { name, desc -> viewModel.createPlaylist(name, desc) },
                                            onRenamePlaylist = viewModel::renamePlaylist,
                                            onDeletePlaylist = viewModel::deletePlaylist,
                                            onRemoveFromPlaylist = viewModel::toggleTrackInPlaylist,
                                            onImportLocalAudio = openLocalAudioPicker,
                                            onOpenEqualizer = { showEqualizerModal = true },
                                            isKaraokeMode = isKaraokeMode,
                                            downloadedOnlyMode = networkPrefs.downloadedOnlyMode,
                                            isBulkDownloadsPaused = isBulkDownloadsPaused,
                                            onOpenAnalytics = {
                                                viewModel.refreshAnalyticsSnapshot()
                                                showAnalyticsModal = true
                                            },
                                            onToggleDownloadedOnly = viewModel::setDownloadedOnlyMode,
                                            onPauseAllDownloads = viewModel::pauseAllDownloads,
                                            onResumeAllDownloads = viewModel::resumeAllDownloads,
                                            onRetryFailedDownloads = viewModel::retryFailedDownloads,
                                            listeningHistory = listeningHistory,
                                            modifier = Modifier.statusBarsPadding()
                                        )

                                        MainNavTab.SEARCH -> SearchScreen(
                                            searchState = searchState,
                                            activeRegion = activeRegion,
                                            history = searchHistory,
                                            currentTrackId = playerState.currentTrack?.id,
                                            likedTrackIds = likedTrackIds,
                                            downloadStates = downloadStates,
                                            accentColor = accentColor,
                                            bottomContentPadding = bottomContentPadding,
                                            onQueryChange = viewModel::updateSearchQuery,
                                            onApplySuggestion = viewModel::applySuggestionText,
                                            onSubmitSearch = viewModel::submitSearch,
                                            onDeleteHistory = viewModel::deleteSearchHistoryEntry,
                                            onOpenRegionPicker = { showRegionModal = true },
                                            onPlayTrack = { track, list ->
                                                val launchVideo = if (isKaraokeMode) {
                                                    val src = searchState.karaokeSearchSource
                                                    (src == KaraokeSearchSource.YOUTUBE_KARAOKE || src == KaraokeSearchSource.YOUTUBE_VIDEO) &&
                                                        track.isYouTubeVideo
                                                } else {
                                                    false
                                                }
                                                playTrackForActiveMode(track, list, QueueContext.DISCOVERY, launchVideo)
                                            },
                                            onToggleLike = viewModel::toggleLike,
                                            onDownloadTrack = viewModel::downloadTrackForOffline,
                                            onRemoveOfflineTrack = viewModel::removeOfflineDownload,
                                            onAddToQueue = selectKtvSong,
                                            onPrioritizeKtvSong = prioritizeKtvSong,
                                            onToggleBeatPriority = viewModel::toggleSearchBeatPriority,
                                            onAddToPlaylist = { trackForPlaylistModal = it },
                                            isKaraokeMode = isKaraokeMode,
                                            onSelectKaraokeSearchSource = viewModel::setKaraokeSearchSource,
                                            onSelectSearchFilter = viewModel::setSearchFilter,
                                            modifier = Modifier.statusBarsPadding()
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Delicate twinkling Christmas fairy-light garland along the top screen edge
                    ChristmasFairyLightsBar(
                        visible = visualEffects.snowfallEnabled && !isNowPlayingMostlyOpen,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                    )
                }

                // LAYER B: Sibling Floating Liquid Glass Top Bar (Home) — glides cleanly with sheet progress
                AnimatedVisibility(
                    visible = selectedTab == MainNavTab.HOME && p < 0.45f,
                    enter = fadeIn(tween(200)) + slideInVertically(tween(220)) { -it / 3 },
                    exit = fadeOut(tween(150)) + slideOutVertically(tween(160)) { -it / 3 },
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .padding(start = if (isExpandedScreen) 104.dp else 0.dp)
                        .graphicsLayer {
                            alpha = shellChromeAlpha
                            translationY = -shellChromeSlidePx * 0.45f
                        }
                ) {
                    FloatingHomeTopBar(
                        currentMode = appMode,
                        isEqualizerEnabled = equalizerSettings.enabled,
                        ktvQueueCount = upcomingKtvCount,
                        onSwitchMode = onSwitchAppMode,
                        onOpenEqualizer = { showEqualizerModal = true },
                        onImportLocalAudio = openLocalAudioPicker,
                        onOpenSettings = { showSettingsModal = true }
                    )
                }

                // LAYER B: Sibling Floating Obsidian Aurora Bottom Stack (Vinyl Mini-Player + Unified 4-Tab Aura Arc Dock)
                if (p < 0.55f || isDraggingSheet) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(start = if (isExpandedScreen) 104.dp else 0.dp)
                            .graphicsLayer {
                                alpha = shellChromeAlpha
                                translationY = shellChromeSlidePx
                            },
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        AnimatedVisibility(
                            visible = hasActiveTrack && selectedTab != MainNavTab.DISCOVER,
                            enter = fadeIn(tween(220)) + slideInVertically(
                                animationSpec = spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow)
                            ) { it / 2 },
                            exit = fadeOut(tween(180)) + slideOutVertically(tween(200)) { it / 2 }
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                FloatingMiniPlayer(
                                    playerState = playerState,
                                    isLiked = playerState.currentTrack?.id in likedTrackIds,
                                    isVocalRemoverEnabled = isKaraokeMode && vocalRemoverSettings.enabled,
                                    onExpand = expandPlayer,
                                    onDragExpandStart = onSheetDragStart,
                                    onDragExpandDelta = onSheetDragDelta,
                                    onDragExpandEnd = onSheetDragEnd,
                                    onTogglePlayPause = viewModel::togglePlayPause,
                                    onToggleLike = { playerState.currentTrack?.let(viewModel::toggleLike) },
                                    onSkipNext = viewModel::skipNext,
                                    onSkipPrevious = viewModel::skipPrevious,
                                    progressState = viewModel.playbackProgress,
                                    modifier = Modifier
                                        .padding(horizontal = 16.dp)
                                        .then(
                                            if (isExpandedScreen) Modifier.navigationBarsPadding().padding(bottom = 14.dp)
                                            else Modifier
                                        )
                                )
                                if (!isExpandedScreen) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                }
                            }
                        }

                        if (!isExpandedScreen) {
                            FloatingBottomNavBar(
                                selectedTab = selectedTab,
                                accentColor = accentColor,
                                onSelectTab = navigateToTab
                            )
                        }
                    }
                }

                // SoundCloud Popular Playlist Detail Overlay (sits cleanly beneath Now Playing Sheet)
                homeState.selectedSoundCloudPlaylist?.let { scPlaylist ->
                    val savedToastTemplate = context.getString(R.string.sc_playlists_saved_toast)
                    SoundCloudPlaylistDetailModal(
                        playlist = scPlaylist,
                        tracks = homeState.selectedSoundCloudTracks,
                        isLoading = homeState.isLoadingSelectedSoundCloudTracks,
                        currentTrackId = playerState.currentTrack?.id,
                        likedTrackIds = likedTrackIds,
                        downloadStates = downloadStates,
                        accentColor = accentColor,
                        isKaraokeMode = isKaraokeMode,
                        onDismiss = viewModel::closeSoundCloudPlaylist,
                        onPlayAll = { viewModel.playSoundCloudPlaylistNow(scPlaylist) },
                        onSaveToLibrary = {
                            viewModel.saveSoundCloudPlaylistToLibrary(
                                playlist = scPlaylist,
                                tracks = homeState.selectedSoundCloudTracks,
                                savedToastTemplate = savedToastTemplate
                            )
                        },
                        onPlayTrack = { track, list ->
                            playTrackForActiveMode(track, list, QueueContext.DISCOVERY, null)
                        },
                        onToggleLike = viewModel::toggleLike,
                        onDownloadTrack = viewModel::downloadTrackForOffline,
                        onRemoveOfflineTrack = viewModel::removeOfflineDownload,
                        onAddToQueue = selectKtvSong,
                        onPrioritizeKtvSong = prioritizeKtvSong,
                        onAddToPlaylist = { trackForPlaylistModal = it }
                    )
                }

                // LAYER C: Unified Apple Music Full-Screen Now Playing Sheet (zero double-exit jump!)
                if (isNowPlayingVisible) {
                    val sheetTopCorner = ((1f - p) * 34f).dp
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                translationY = (1f - p) * containerHeightPx
                                val popScale = 0.94f + (0.06f * p)
                                scaleX = popScale
                                scaleY = popScale
                                alpha = (p * 4.5f).coerceIn(0f, 1f)
                                shape = RoundedCornerShape(
                                    topStart = sheetTopCorner,
                                    topEnd = sheetTopCorner
                                )
                                clip = p < 0.995f
                            }
                    ) {
                        val currentTrackDownloadStatus = playerState.currentTrack?.id
                            ?.let { downloadStates[it] } ?: DownloadStatus.Idle
                        val isCurrentLiked = playerState.currentTrack?.id != null &&
                            playerState.currentTrack?.id in likedTrackIds
                        LaunchedEffect(playerState.currentTrack?.id, isCurrentLiked) {
                            com.example.player.AuraPlaybackHost.updateCurrentTrackLiked(isCurrentLiked)
                        }
                        NowPlayingScreen(
                            playerState = playerState,
                            lyricsState = lyricsState,
                            audioOutputDevice = audioOutputDevice,
                            snowfallEnabled = visualEffects.snowfallEnabled,
                            isLiked = isCurrentLiked,
                            downloadStatus = currentTrackDownloadStatus,
                            onCollapse = collapsePlayer,
                            onSheetDragStart = onSheetDragStart,
                            onSheetDragDelta = onSheetDragDelta,
                            onSheetDragEnd = onSheetDragEnd,
                            onTogglePlayPause = viewModel::togglePlayPause,
                            onSkipNext = viewModel::skipNext,
                            onSkipPrevious = viewModel::skipPrevious,
                            onSeekTo = viewModel::seekTo,
                            onToggleShuffle = viewModel::toggleShuffle,
                            onCycleRepeat = viewModel::cycleRepeatMode,
                            onToggleLike = { playerState.currentTrack?.let(viewModel::toggleLike) },
                            onDownloadTrack = viewModel::downloadTrackForOffline,
                            onRemoveOfflineTrack = viewModel::removeOfflineDownload,
                            onOpenAudioOutput = {
                                viewModel.refreshAudioOutput()
                                showAudioOutputModal = true
                            },
                            onOpenAddToPlaylist = { trackForPlaylistModal = playerState.currentTrack },
                            onOpenSleepTimer = { showSleepTimerModal = true },
                            onOpenPlaybackSpeed = { showSpeedModal = true },
                            onJumpToQueueIndex = viewModel::jumpToQueueIndex,
                            onMoveQueueItem = viewModel::moveQueueItem,
                            onRemoveQueueItem = viewModel::removeFromQueue,
                            onClearUpcomingQueue = viewModel::clearUpcomingQueue,
                            onRefreshRelatedQueue = viewModel::refreshRelatedQueue,
                            onRetryLyrics = viewModel::retryLyrics,
                            vocalRemoverSettings = vocalRemoverSettings,
                            karaokeStageState = karaokeStageState,
                            isKaraokeMode = isKaraokeMode,
                            onToggleVocalRemover = { viewModel.toggleVocalRemover(vocalOnToast, vocalOffToast) },
                            onVocalStrengthChange = viewModel::setVocalRemoverStrength,
                            onSelectVocalMode = { mode ->
                                val modeLabel = when (mode) {
                                    VocalRemoverMode.STANDARD_CUT -> vocalStandardToast
                                    VocalRemoverMode.ULTRA_CUT -> vocalUltraToast
                                    VocalRemoverMode.GUIDE_VOCAL -> vocalGuideToast
                                }
                                viewModel.setVocalRemoverMode(mode, modeLabel)
                            },
                            onFindBeat = { viewModel.findAndSwitchToBeat(switchedBeatTemplate, beatNotFoundToast) },
                            onReplaySong = { viewModel.replayCurrentSong(ktvReplayedToast) },
                            onPrioritizeQueueIndex = { idx -> viewModel.prioritizeQueueIndex(idx, ktvPrioritizedTemplate) },
                            onNudgeLyricOffset = viewModel::nudgeLyricOffset,
                            onResetLyricOffset = viewModel::resetLyricOffset,
                            onToggleTapSyncMode = viewModel::toggleTapSyncMode,
                            onSyncLineAt = { lineMs -> viewModel.syncLyricsToLine(lineMs, tapSyncDoneTemplate) },
                            isDisliked = playerState.currentTrack?.id in blocklistState.dislikedTrackIds,
                            showRomanization = lyricsPrefs.showRomanization,
                            onToggleRomanization = viewModel::setShowRomanization,
                            onOpenFindOtherLyrics = {
                                viewModel.searchOtherLyricsForCurrentTrack()
                                showFindOtherLyricsModal = true
                            },
                            onOpenShareCard = { trackForShareCardModal = playerState.currentTrack },
                            onToggleDislike = { playerState.currentTrack?.let(viewModel::toggleDislikeTrack) },
                            onBlockTrack = { playerState.currentTrack?.let(viewModel::blockTrack) },
                            onBlockArtist = { playerState.currentTrack?.artist?.let(viewModel::blockArtist) },
                            onToggleVideoMode = viewModel::toggleKaraokeVideoMode,
                            aiDjState = aiDjState,
                            onOpenAiDj = { showAiDjModal = true },
                            onSwitchAiDjVibe = { viewModel.startOrSwitchAiDj() },
                            onKeepSmartShuffleTrack = viewModel::keepSmartShuffleTrack,
                            onSwapSmartShuffleTrack = viewModel::swapSmartShuffleTrack,
                            onSingVocalLevelChange = viewModel::setAppleSingVocalLevel,
                            autoplayEnabled = playerState.autoplayEnabled,
                            onToggleAutoplay = {
                                viewModel.toggleAutoplay(
                                    context.getString(R.string.autoplay_on_toast),
                                    context.getString(R.string.autoplay_off_toast)
                                )
                            },
                            progressState = viewModel.playbackProgress,
                            onClearUserQueue = viewModel::clearUserQueue,
                            onRemoveFromUserQueue = viewModel::removeFromUserQueue,
                            onMoveUserQueueItem = viewModel::moveUserQueueItem,
                            onRemoveFromContextQueue = viewModel::removeFromContextQueue,
                            onMoveContextQueueItem = viewModel::moveContextQueueItem,
                            onPlayFromUserQueue = viewModel::playFromUserQueue,
                            onPlayFromContextQueue = viewModel::playFromContextQueue,
                            listeningHistory = listeningHistory,
                            onPlayHistoryTrack = { t, list ->
                                playTrackForActiveMode(t, list, QueueContext.DISCOVERY, null)
                            }
                        )
                    }
                }

                // Frosted Liquid Glass Toast Overlay — positioned cleanly below the floating top bar
                FrostedToastOverlay(
                    message = toastMessage,
                    onDismiss = viewModel::dismissToast,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(
                            top = if (isNowPlayingMostlyOpen) 78.dp else 68.dp,
                            start = 20.dp,
                            end = 20.dp
                        )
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

            if (showEqualizerModal) {
                EqualizerModal(
                    settings = equalizerSettings,
                    accentColor = accentColor,
                    onToggleEnabled = viewModel::setEqualizerEnabled,
                    onSelectPreset = viewModel::selectEqualizerPreset,
                    onChangeBandGain = viewModel::setEqualizerBandGain,
                    onChangeBassBoost = viewModel::setEqualizerBassBoost,
                    onChangeVirtualizer = viewModel::setEqualizerVirtualizer,
                    onChangePreampDb = viewModel::setEqualizerPreampDb,
                    onReset = viewModel::resetEqualizer,
                    onDismiss = { showEqualizerModal = false },
                    activeOutputName = audioOutputDevice.name,
                    perOutputEnabled = perOutputEqEnabled,
                    onTogglePerOutput = viewModel::setPerOutputEqEnabled,
                    customPresets = customEqPresets,
                    onSaveCustomPreset = viewModel::saveCustomEqPreset,
                    onApplyCustomPreset = viewModel::applyCustomEqPreset,
                    onDeleteCustomPreset = viewModel::deleteCustomEqPreset,
                    onToggleMonoAudio = viewModel::setEqualizerMonoAudio,
                    onChangeStereoBalance = viewModel::setEqualizerStereoBalance,
                    onToggleCrossfeed = viewModel::setEqualizerCrossfeed,
                    onToggleNightMode = viewModel::setEqualizerNightMode,
                    onToggleSoundCheck = viewModel::setEqualizerSoundCheck,
                    onChangeChorusDepth = viewModel::setEqualizerChorusDepth,
                    onChangeFlangerDepth = viewModel::setEqualizerFlangerDepth,
                    onChangeDistortionDrive = viewModel::setEqualizerDistortionDrive
                )
            }

            if (showAudioOutputModal) {
                AudioOutputStudioModal(
                    audioState = audioStudioState,
                    currentTrack = playerState.currentTrack,
                    isPlaying = playerState.isPlaying,
                    equalizerSettings = equalizerSettings,
                    isChristmasDecorEnabled = visualEffects.snowfallEnabled,
                    accentColor = accentColor,
                    onSetMediaVolume = viewModel::setMediaVolume,
                    onToggleMediaMute = viewModel::toggleMediaMute,
                    onSetNotificationVolume = viewModel::setNotificationVolume,
                    onSetAlarmVolume = viewModel::setAlarmVolume,
                    onSwitchSystemOutput = { viewModel.openAudioOutputSwitcher(context) },
                    onOpenBluetoothSettings = { viewModel.openBluetoothAudioSettings(context) },
                    onOpenEqualizer = {
                        showAudioOutputModal = false
                        showEqualizerModal = true
                    },
                    onOpenSystemSoundSettings = { viewModel.openSystemSoundSettings(context) },
                    onDismiss = { showAudioOutputModal = false }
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

            if (showLanguageOnboarding) {
                FirstLaunchLanguageModal(
                    selectedLanguage = activeLanguage,
                    accentColor = accentColor,
                    onPreviewLanguage = viewModel::previewLanguage,
                    onConfirmLanguage = viewModel::confirmOnboardingLanguage
                )
            }

            if (showLocationPrompt && !showLanguageOnboarding && !showRegionModal && !showSettingsModal) {
                LocationPermissionPromptModal(
                    accentColor = accentColor,
                    onAllowLocation = {
                        viewModel.dismissLocationPrompt()
                        requestLocationForRegion()
                    },
                    onChooseManually = {
                        viewModel.dismissLocationPrompt()
                        showRegionModal = true
                    },
                    onDismiss = viewModel::dismissLocationPrompt
                )
            }

            if (showRegionModal) {
                RegionPickerModal(
                    activeRegion = activeRegion,
                    isDetecting = isDetectingRegion,
                    accentColor = accentColor,
                    onDetectViaLocation = {
                        requestLocationForRegion()
                    },
                    onSelectRegion = viewModel::selectRegion,
                    onDismiss = { showRegionModal = false }
                )
            }

            if (showAiDjModal) {
                AuraAiDjModal(
                    aiDjState = aiDjState,
                    currentTrackId = playerState.currentTrack?.id,
                    onDismiss = { showAiDjModal = false },
                    onStartOrSwitchVibe = { pivot -> viewModel.startOrSwitchAiDj(pivot) },
                    onToggleVoiceMute = viewModel::toggleAiDjVoiceMute,
                    onReplayCommentary = viewModel::replayAiDjCommentary,
                    onStopDj = {
                        viewModel.stopAiDjSession()
                        showAiDjModal = false
                    },
                    onPlayDjTrack = { track, queue ->
                        playTrackForActiveMode(track, queue, QueueContext.DISCOVERY, false)
                    }
                )
            }

            if (showDaylistModal) {
                DaylistDetailModal(
                    daylistState = daylistState,
                    currentTrackId = playerState.currentTrack?.id,
                    onDismiss = { showDaylistModal = false },
                    onPlayTrackAt = { idx -> viewModel.playDaylist(idx) },
                    onRefreshDaylist = { viewModel.refreshDaylistIfNeeded(force = true) },
                    onSaveDaylist = viewModel::saveDaylistToLibrary
                )
            }

            if (showSettingsModal) {
                LaunchedEffect(Unit) { refreshBatteryOptimizationStatus() }
                ServerSettingsModal(
                    settings = userSettings,
                    account = account,
                    isAuthBusy = isAuthBusy,
                    visualEffects = visualEffects,
                    activeLanguage = activeLanguage,
                    activeRegion = activeRegion,
                    activeInstance = homeState.activeInstance,
                    appUpdateState = appUpdateState,
                    offlineTrackCount = offlineTracks.size,
                    offlineStorageBytes = offlineStorageBytes,
                    accentColor = accentColor,
                    onSignInWithGoogle = signInWithGoogleFromShell,
                    onSignOut = signOutFromShell,
                    onSelectLanguage = viewModel::selectLanguage,
                    onToggleSnowfall = viewModel::setSnowfallEnabled,
                    onToggleLiquidGlass = viewModel::setLiquidGlassEnabled,
                    onGlassTransparencyChange = viewModel::setGlassTransparency,
                    onToggleFadeTransition = viewModel::setFadeTransitionEnabled,
                    onSelectFadeDurationMs = viewModel::setFadeDurationMs,
                    onToggleAiCrossfade = viewModel::setAiCrossfadeEnabled,
                    onToggleAiLosslessUpscale = viewModel::setAiLosslessUpscaleEnabled,
                    onSelectAiLosslessMode = viewModel::setAiLosslessMode,
                    onToggleAutoCheckUpdates = viewModel::setAutoCheckUpdates,
                    onCheckUpdatesNow = { repo -> viewModel.checkForAppUpdate(manual = true, repoOverride = repo) },
                    onSaveGithubRepo = { repo -> viewModel.saveGithubUpdateRepo(repo, checkNow = false) },
                    onOpenUpdateModal = viewModel::openUpdateDialog,
                    onOpenRegionPicker = { showRegionModal = true },
                    onClearAllOfflineDownloads = viewModel::clearAllOfflineDownloads,
                    onExportLibraryJson = {
                        exportLibraryBackupLauncher.launch(LocalLibraryBackupManager.defaultBackupFileName())
                    },
                    onImportLibraryJson = {
                        importLibraryBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                    },
                    onSave = viewModel::saveServerSettings,
                    onDismiss = { showSettingsModal = false },
                    onOpenV29SettingsHub = {
                        showSettingsModal = false
                        showV29HubModal = true
                    },
                    isIgnoringBatteryOptimizations = isIgnoringBatteryOptimizations,
                    onOpenBatterySettings = openBatteryOptimizationSettings
                )
            }

            if (showV29HubModal) {
                V29SettingsHubModal(
                    lyricsPrefs = lyricsPrefs,
                    networkPrefs = networkPrefs,
                    textScale = appTextScale,
                    blocklist = blocklistState,
                    accentColor = accentColor,
                    onToggleLyricsProvider = viewModel::toggleLyricsProvider,
                    onMoveLyricsProvider = viewModel::moveLyricsProvider,
                    onTogglePreferWordByWord = viewModel::setPreferWordByWord,
                    onTogglePreferYoutubeTranscripts = viewModel::setPreferYoutubeTranscripts,
                    onToggleAllowAutoCaptions = viewModel::setAllowAutoCaptions,
                    onToggleRomanization = viewModel::setShowRomanization,
                    onSelectDnsPreset = viewModel::selectSecureDnsPreset,
                    onSaveCustomDnsUrl = viewModel::saveCustomDnsUrl,
                    onSelectWifiQuality = viewModel::setWifiQuality,
                    onSelectMobileQuality = viewModel::setMobileQuality,
                    onSelectDownloadQuality = viewModel::setDownloadQuality,
                    onToggleSmallArtworkMobile = viewModel::setSmallArtworkOnMobileData,
                    onToggleDownloadedOnly = viewModel::setDownloadedOnlyMode,
                    onToggleAutoDownloadPlaylists = viewModel::setAutoDownloadPlaylistTracks,
                    onSelectTextScale = viewModel::setAppTextScale,
                    onToggleSkipDisliked = viewModel::setSkipDislikedSongs,
                    onUnblockTrack = viewModel::unblockTrack,
                    onUnblockArtist = viewModel::unblockArtist,
                    onDismiss = { showV29HubModal = false }
                )
            }

            if (showFindOtherLyricsModal) {
                val activeTrack = playerState.currentTrack
                val hasPinnedOverride by produceState(initialValue = false, activeTrack?.id, lyricsState) {
                    value = if (activeTrack != null) {
                        withContext(Dispatchers.IO) {
                            viewModel.hasPinnedLyricsForTrack(activeTrack.id)
                        }
                    } else {
                        false
                    }
                }
                FindOtherLyricsModal(
                    trackTitle = activeTrack?.title.orEmpty(),
                    candidates = lyricsCandidates,
                    isLoading = isSearchingLyricsCandidates,
                    hasPinnedOverride = hasPinnedOverride,
                    accentColor = accentColor,
                    onSelectCandidate = { candidate ->
                        viewModel.pinLyricsCandidate(candidate)
                        showFindOtherLyricsModal = false
                    },
                    onRevertToAutomatic = {
                        viewModel.revertCurrentTrackLyricsToAutomatic()
                        showFindOtherLyricsModal = false
                    },
                    onRefresh = viewModel::searchOtherLyricsForCurrentTrack,
                    onDismiss = { showFindOtherLyricsModal = false }
                )
            }

            if (showAnalyticsModal) {
                ListeningAnalyticsModal(
                    snapshot = analyticsSnapshot,
                    accentColor = accentColor,
                    onSelectRange = viewModel::selectAnalyticsRange,
                    onDismiss = { showAnalyticsModal = false }
                )
            }

            trackForShareCardModal?.let { shareTrack ->
                val suggestedLine = remember(shareTrack.id, lyricsState) {
                    val livePosMs = viewModel.playbackProgress.value.positionMs
                    val synced = lyricsState as? com.example.model.LyricsState.Synced
                    if (synced != null && synced.lines.isNotEmpty()) {
                        synced.lines.lastOrNull { it.timeMs <= livePosMs }?.text
                            ?: synced.lines.firstOrNull()?.text
                    } else null
                }
                ShareCardModal(
                    track = shareTrack,
                    suggestedLyricLine = suggestedLine,
                    accentColor = accentColor,
                    isRendering = isRenderingShareCard,
                    onShareImageCard = { quote ->
                        viewModel.shareTrackAsImageCard(
                            track = shareTrack,
                            lyricQuote = quote,
                            accentArgb = accentColor.toArgb()
                        )
                    },
                    onShareTextLink = {
                        val shareUrl = shareTrack.streamUrl?.takeIf { it.startsWith("http") }
                            ?: "https://music.youtube.com/watch?v=${shareTrack.id}"
                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(
                                Intent.EXTRA_TEXT,
                                "${shareTrack.title} — ${shareTrack.artist}\n$shareUrl"
                            )
                        }
                        runCatching {
                            context.startActivity(Intent.createChooser(sendIntent, shareTrack.title))
                        }
                    },
                    onDismiss = { trackForShareCardModal = null }
                )
            }

            pendingBackupImport?.let { backup ->
                BackupImportConfirmModal(
                    backup = backup,
                    accentColor = accentColor,
                    onConfirmMode = viewModel::confirmApplyBackupImport,
                    onDismiss = viewModel::dismissPendingBackupImport
                )
            }

            val availableUpdate = (appUpdateState.status as? com.example.viewmodel.AppUpdateStatus.Available)?.info
            if (appUpdateState.showPromptDialog && availableUpdate != null) {
                AppUpdateModal(
                    currentVersionName = appUpdateState.currentVersionName,
                    updateInfo = availableUpdate,
                    accentColor = accentColor,
                    onDownloadNow = { viewModel.launchUpdateDownload(context, openReleasePageOnly = false) },
                    onViewOnGithub = { viewModel.launchUpdateDownload(context, openReleasePageOnly = true) },
                    onSkipVersion = viewModel::skipCurrentUpdateVersion,
                    onDismiss = viewModel::dismissUpdatePrompt
                )
            }

            // Full-screen Smooth Neon Stage Spotlight Intro when switching Music <-> Karaoke
            NeonStageModeIntroOverlay(
                introState = modeIntroState,
                modifier = Modifier.fillMaxSize()
            )
            }
        }
    }
}
