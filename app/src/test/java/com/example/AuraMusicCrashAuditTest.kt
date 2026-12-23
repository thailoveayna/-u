package com.example

import android.content.Context
import android.content.res.Configuration
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.core.content.res.ResourcesCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.example.data.DemoCatalog
import com.example.data.RegionCatalog
import com.example.data.VisualEffectsPrefs
import com.example.model.AppExperienceMode
import com.example.model.AppLanguage
import com.example.model.AmbientPalette
import com.example.model.Track
import com.example.model.UserPlaylist
import com.example.model.UserSettings
import com.example.player.AudioOutputDevice
import com.example.player.AudioOutputType
import com.example.player.AudioStudioState
import com.example.player.EqualizerSettings
import com.example.player.PlayerState
import com.example.ui.components.AccountSyncStatusCard
import com.example.ui.components.AmbientGlowBackground
import com.example.ui.components.AudioOutputStudioModal
import com.example.ui.components.AuraAccountInfo
import com.example.ui.components.FestiveSnowflakeClusterCanvas
import com.example.ui.components.FirstLaunchLanguageModal
import com.example.ui.components.FloatingBottomNavBar
import com.example.ui.components.FloatingMiniPlayer
import com.example.ui.components.GlassNavigationRail
import com.example.ui.components.HandDrawnChristmasTreeCanvas
import com.example.ui.components.HandDrawnSnowflakeEmblem
import com.example.ui.components.MainNavTab
import com.example.ui.components.RegionPickerModal
import com.example.ui.components.ServerSettingsModal
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.FloatingHomeTopBar
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.theme.AuraChampagne
import com.example.ui.theme.AuraMusicTheme
import com.example.viewmodel.AppUpdateUiState
import com.example.viewmodel.HomeFeedState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AuraMusicCrashAuditTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun verifyFontsDrawablesAndLocalizedStringsAcrossAllLocales() {
        val baseContext = ApplicationProvider.getApplicationContext<Context>()

        // Verify custom bundled fonts load cleanly without Resources.NotFoundException
        assertNotNull(ResourcesCompat.getFont(baseContext, R.font.playfair_display))
        assertNotNull(ResourcesCompat.getFont(baseContext, R.font.be_vietnam_pro))

        // Verify AuthScreen launcher artwork drawable loads cleanly
        assertNotNull(ResourcesCompat.getDrawable(baseContext.resources, R.drawable.ic_aura_launcher_art_1797306503917, null))
        assertNotNull(ResourcesCompat.getDrawable(baseContext.resources, R.drawable.ic_notif_heart_filled, null))
        assertNotNull(ResourcesCompat.getDrawable(baseContext.resources, R.drawable.ic_notif_heart_outline, null))

        // Verify Firebase strings exist (default_web_client_id is generated only when google-services.json is present)
        assertTrue(baseContext.getString(R.string.firestore_database_id).isNotBlank())
        val webClientIdRes = baseContext.resources.getIdentifier(
            "default_web_client_id",
            "string",
            baseContext.packageName
        )
        if (webClientIdRes != 0) {
            assertTrue(baseContext.getString(webClientIdRes).isNotBlank())
        }

        // Verify every localized string and format string across en, vi, zh, ja
        AppLanguage.entries.forEach { lang ->
            val config = Configuration(baseContext.resources.configuration).apply {
                setLocale(lang.locale)
            }
            val localized = baseContext.createConfigurationContext(config)

            assertEquals("AuraMusic", localized.getString(R.string.app_name))
            assertTrue(localized.getString(R.string.auth_winter_badge).isNotBlank())
            assertTrue(localized.getString(R.string.sign_in_with_google).isNotBlank())
            assertTrue(localized.getString(R.string.continue_as_guest).isNotBlank())
            assertTrue(localized.getString(R.string.home_editorial_eyebrow).isNotBlank())
            assertTrue(localized.getString(R.string.home_greeting_signed_in, "Minh").contains("Minh"))
            assertTrue(localized.getString(R.string.home_greeting_guest).isNotBlank())
            assertTrue(localized.getString(R.string.home_greeting_karaoke).isNotBlank())
            assertTrue(localized.getString(R.string.home_spotlight_badge).isNotBlank())
            assertTrue(localized.getString(R.string.listening_history_plays, 7).contains("7"))
            assertTrue(localized.getString(R.string.account_synced_badge).isNotBlank())
            assertTrue(localized.getString(R.string.account_guest_badge).isNotBlank())
            assertTrue(localized.getString(R.string.audio_studio_title).isNotBlank())
            assertTrue(localized.getString(R.string.audio_studio_media_volume).isNotBlank())
            assertTrue(localized.getString(R.string.audio_studio_done).isNotBlank())
            assertTrue(localized.getString(R.string.apple_sing_label).isNotBlank())
            assertTrue(localized.getString(R.string.autoplay_infinite_label).isNotBlank())
            assertTrue(localized.getString(R.string.listen_now_mixes_title).isNotBlank())
            assertTrue(localized.getString(R.string.smart_playlists_title).isNotBlank())
        }
    }

    @Test
    fun authScreenRendersFestiveCanvasAndGuestActionWithoutCrash() {
        var guestClicked = false
        composeRule.setContent {
            AuraMusicTheme(accentColor = AuraChampagne) {
                AuthScreen(
                    onAuthSuccess = {},
                    onContinueAsGuest = { guestClicked = true }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("auth_selection_card").assertIsDisplayed()
        composeRule.onNodeWithTag("auth_christmas_tree_canvas").assertExists()
        composeRule.onNodeWithTag("auth_snowflake_canvas").assertExists()
        composeRule.onNodeWithTag("google_sign_in_button").assertExists()
        composeRule.onNodeWithTag("continue_as_guest_button")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        assertTrue("Guest mode button should invoke callback", guestClicked)
    }

    @Test
    fun homeScreenAndNavigationDockRenderCleanlyWithPopulatedAndEmptyState() {
        var selectedTab = MainNavTab.HOME
        val sampleTrack = DemoCatalog.tracks.first()
        val signedInAccount = AuraAccountInfo(
            uid = "test_uid_123",
            displayName = "Minh Nguyen",
            email = "minh@example.com",
            photoUrl = null
        )

        composeRule.setContent {
            AuraMusicTheme(accentColor = AuraChampagne) {
                Box(modifier = Modifier.fillMaxSize()) {
                    HomeScreen(
                        homeState = HomeFeedState(
                            quickPicks = DemoCatalog.tracks.take(6),
                            trendingTracks = DemoCatalog.tracks
                        ),
                        account = signedInAccount,
                        activeRegion = RegionCatalog.fromCode("VN"),
                        listeningHistory = emptyList(),
                        currentTrackId = sampleTrack.id,
                        likedTrackIds = setOf(sampleTrack.id),
                        downloadStates = emptyMap(),
                        isChristmasDecorEnabled = true,
                        accentColor = AuraChampagne,
                        topContentPadding = 64.dp,
                        bottomContentPadding = 160.dp,
                        onSelectMood = {},
                        onOpenRegionPicker = {},
                        onRefresh = {},
                        onClearListeningHistory = {},
                        onSelectSeasonalEvent = {},
                        onToggleChristmasDecor = {},
                        onPlayTrack = { _, _ -> },
                        onToggleLike = {},
                        onDownloadTrack = {},
                        onRemoveOfflineTrack = {},
                        onAddToQueue = {},
                        onAddToPlaylist = {}
                    )

                    FloatingHomeTopBar(
                        currentMode = AppExperienceMode.MUSIC,
                        isEqualizerEnabled = true,
                        ktvQueueCount = 2,
                        onSwitchMode = {},
                        onOpenEqualizer = {},
                        onImportLocalAudio = {},
                        onOpenSettings = {}
                    )

                    Column {
                        FloatingMiniPlayer(
                            playerState = PlayerState(
                                currentTrack = sampleTrack,
                                isPlaying = true,
                                positionMs = 45_000L,
                                durationMs = 180_000L
                            ),
                            isLiked = true,
                            onExpand = {},
                            onTogglePlayPause = {},
                            onToggleLike = {},
                            onSkipNext = {},
                            onSkipPrevious = {}
                        )
                        FloatingBottomNavBar(
                            selectedTab = selectedTab,
                            accentColor = AuraChampagne,
                            onSelectTab = { selectedTab = it }
                        )
                    }
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_winter_editorial_hero").assertExists()
        composeRule.onNodeWithTag("home_christmas_tree_canvas").assertExists()
        composeRule.onNodeWithTag("aura_unified_nav_dock").assertExists()
        composeRule.onNodeWithTag("nav_tab_search").performClick()
        composeRule.waitForIdle()
        assertEquals(MainNavTab.SEARCH, selectedTab)
    }

    @Test
    fun libraryScreenAccountCardAndAllSelectionModalsRenderWithoutCrash() {
        val sampleTrack = DemoCatalog.tracks.first()
        val guestAccount = AuraAccountInfo(uid = null, displayName = null, email = null, photoUrl = null)
        val signedInAccount = AuraAccountInfo(uid = "uid_1", displayName = "Lan Tran", email = "lan@example.com", photoUrl = null)

        composeRule.setContent {
            AuraMusicTheme(accentColor = AuraChampagne) {
                Box(modifier = Modifier.fillMaxSize()) {
                    // Edge case: 0.dp Canvas should never crash RadialGradient
                    AmbientGlowBackground(
                        palette = AmbientPalette(AuraChampagne, AuraChampagne, AuraChampagne),
                        modifier = Modifier.size(0.dp)
                    )
                    HandDrawnChristmasTreeCanvas(modifier = Modifier.size(0.dp), animate = false)
                    HandDrawnSnowflakeEmblem(size = 0.dp, animate = false)
                    FestiveSnowflakeClusterCanvas(modifier = Modifier.size(0.dp), animate = false)

                    LibraryScreen(
                        account = signedInAccount,
                        likedSongs = listOf(sampleTrack),
                        playlists = listOf(
                            UserPlaylist(
                                id = "pl_1",
                                name = "Winter Chill",
                                description = "Cozy beats",
                                tracks = listOf(sampleTrack)
                            )
                        ),
                        localTracks = emptyList(),
                        offlineTracks = emptyList(),
                        offlineStorageBytes = 0L,
                        downloadStates = emptyMap(),
                        currentTrackId = sampleTrack.id,
                        likedTrackIds = setOf(sampleTrack.id),
                        isEqualizerEnabled = false,
                        accentColor = AuraChampagne,
                        bottomContentPadding = 120.dp,
                        onPlayTrack = { _, _ -> },
                        onToggleLike = {},
                        onDownloadTrack = {},
                        onRemoveOfflineTrack = {},
                        onAddToQueue = {},
                        onAddToPlaylist = {},
                        onCreatePlaylist = { _, _ -> },
                        onRenamePlaylist = { _, _ -> },
                        onDeletePlaylist = {},
                        onRemoveFromPlaylist = { _, _ -> },
                        onImportLocalAudio = {},
                        onOpenEqualizer = {}
                    )

                    AccountSyncStatusCard(
                        account = guestAccount,
                        isAuthBusy = false,
                        onSignInWithGoogle = {},
                        onSignOut = {}
                    )

                    GlassNavigationRail(
                        selectedTab = MainNavTab.LIBRARY,
                        accentColor = AuraChampagne,
                        onSelectTab = {}
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onAllNodesWithTag("account_sync_status_card").assertCountEquals(2)
    }

    @Test
    fun languageRegionAndSettingsModalsRenderWithoutCrash() {
        val guestAccount = AuraAccountInfo(uid = null, displayName = null, email = null, photoUrl = null)
        composeRule.setContent {
            AuraMusicTheme(accentColor = AuraChampagne) {
                FirstLaunchLanguageModal(
                    selectedLanguage = AppLanguage.VIETNAMESE,
                    accentColor = AuraChampagne,
                    onPreviewLanguage = {},
                    onConfirmLanguage = {}
                )
                RegionPickerModal(
                    activeRegion = RegionCatalog.fromCode("VN"),
                    isDetecting = false,
                    accentColor = AuraChampagne,
                    onDetectViaLocation = {},
                    onSelectRegion = {},
                    onDismiss = {}
                )
                ServerSettingsModal(
                    settings = UserSettings(userId = "guest"),
                    account = guestAccount,
                    visualEffects = VisualEffectsPrefs(),
                    activeLanguage = AppLanguage.VIETNAMESE,
                    activeRegion = RegionCatalog.fromCode("VN"),
                    activeInstance = "InnerTube",
                    appUpdateState = AppUpdateUiState(),
                    offlineTrackCount = 0,
                    offlineStorageBytes = 0L,
                    accentColor = AuraChampagne,
                    onSignInWithGoogle = {},
                    onSignOut = {},
                    onSelectLanguage = {},
                    onToggleSnowfall = {},
                    onToggleLiquidGlass = {},
                    onToggleFadeTransition = {},
                    onSelectFadeDurationMs = {},
                    onToggleAutoCheckUpdates = {},
                    onCheckUpdatesNow = {},
                    onSaveGithubRepo = {},
                    onOpenUpdateModal = {},
                    onOpenRegionPicker = {},
                    onClearAllOfflineDownloads = {},
                    onExportLibraryJson = {},
                    onImportLibraryJson = {},
                    onSave = { _, _ -> },
                    onDismiss = {}
                )
            }
        }

        composeRule.waitForIdle()
    }

    @Test
    fun audioOutputStudioModalRendersAndInteractsWithoutCrash() {
        var muteToggled = false
        var eqOpened = false
        val sampleTrack = DemoCatalog.tracks.first()
        val studioState = AudioStudioState(
            activeDevice = AudioOutputDevice("AirPods Pro", AudioOutputType.BLUETOOTH, id = 1, isActive = true),
            connectedDevices = listOf(
                AudioOutputDevice("AirPods Pro", AudioOutputType.BLUETOOTH, id = 1, isActive = true),
                AudioOutputDevice("Phone Speaker", AudioOutputType.SPEAKER, id = 2, isActive = false)
            ),
            mediaVolume = 10,
            mediaMax = 15,
            notificationVolume = 4,
            notificationMax = 15,
            alarmVolume = 8,
            alarmMax = 15,
            isMediaMuted = false
        )

        composeRule.setContent {
            AuraMusicTheme(accentColor = AuraChampagne) {
                AudioOutputStudioModal(
                    audioState = studioState,
                    currentTrack = sampleTrack,
                    isPlaying = true,
                    equalizerSettings = EqualizerSettings(enabled = true),
                    isChristmasDecorEnabled = true,
                    accentColor = AuraChampagne,
                    onSetMediaVolume = {},
                    onToggleMediaMute = { muteToggled = true },
                    onSetNotificationVolume = {},
                    onSetAlarmVolume = {},
                    onSwitchSystemOutput = {},
                    onOpenBluetoothSettings = {},
                    onOpenEqualizer = { eqOpened = true },
                    onOpenSystemSoundSettings = {},
                    onDismiss = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("audio_output_studio_sheet").assertExists()
        composeRule.onNodeWithTag("audio_studio_media_fader").assertExists()
        composeRule.onNodeWithTag("audio_studio_mute_button").performClick()
        composeRule.onNodeWithTag("audio_studio_eq_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(muteToggled)
        assertTrue(eqOpened)
    }

    @Test
    fun mainActivityColdStartLaunchesWithoutCrash() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                assertNotNull(activity)
            }
        }
    }
}
