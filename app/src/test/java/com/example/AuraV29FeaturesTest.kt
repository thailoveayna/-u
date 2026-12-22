package com.example

import android.content.Context
import android.content.res.Configuration
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.data.AuraV29Preferences
import com.example.data.DemoCatalog
import com.example.data.LyricsRomanizer
import com.example.model.AnalyticsRange
import com.example.model.AppLanguage
import com.example.model.AppTextScale
import com.example.model.AudioQuality
import com.example.model.BlocklistState
import com.example.model.CustomEqPreset
import com.example.model.LyricWord
import com.example.model.LyricsCandidate
import com.example.model.LyricsLine
import com.example.model.LyricsPreferences
import com.example.model.LyricsProvider
import com.example.model.LyricsState
import com.example.data.RegionCatalog
import com.example.model.KaraokeSearchSource
import com.example.model.NetworkQualityPrefs
import com.example.model.SecureDnsPreset
import com.example.model.Track
import com.example.model.TrackSource
import com.example.model.isYouTubeVideo
import com.example.data.YouTubeMusicService
import com.example.model.UserSettings
import com.example.player.AuraPlaybackHost
import com.example.player.AuraVideoSurfaceHost
import com.example.player.EqualizerSettings
import com.example.player.VocalRemoverSettings
import com.example.ui.components.AuraAccountInfo
import com.example.ui.components.EqualizerModal
import com.example.ui.components.FindOtherLyricsModal
import com.example.ui.components.KaraokeStageControlDeck
import com.example.ui.components.KaraokeVideoStageView
import com.example.ui.components.ListeningAnalyticsModal
import com.example.ui.components.ServerSettingsModal
import com.example.ui.components.ShareCardModal
import com.example.ui.components.V29SettingsHubModal
import com.example.ui.screens.SearchScreen
import com.example.ui.theme.AuraChampagne
import com.example.ui.theme.AuraMusicTheme
import com.example.util.ShareTrackCardRenderer
import com.example.data.VisualEffectsPrefs
import com.example.viewmodel.AppUpdateUiState
import com.example.viewmodel.KaraokeStageState
import com.example.viewmodel.SearchUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AuraV29FeaturesTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun lyricsRomanizerTransliteratesAllEightNewScriptsPlusCjkAndCyrillic() {
        val samples = mapOf(
            "Bengali" to "বাংলা",
            "Gujarati" to "ગુજરાતી",
            "Tamil" to "தமிழ்",
            "Telugu" to "తెలుగు",
            "Kannada" to "ಕನ್ನಡ",
            "Malayalam" to "മലയാളം",
            "Greek" to "Ελλάδα",
            "Georgian" to "საქართველო",
            "Japanese" to "さくら",
            "Korean" to "사랑",
            "Cyrillic" to "привет"
        )
        samples.forEach { (script, text) ->
            assertTrue("$script should trigger needsRomanization", LyricsRomanizer.needsRomanization(text))
            val out = LyricsRomanizer.romanize(text)
            assertTrue("$script romanization should produce non-empty Latin output, got: $out", out.isNotBlank())
            assertTrue(
                "$script romanization should contain ASCII letters, got: $out",
                out.any { it in 'a'..'z' || it in 'A'..'Z' }
            )
        }
        assertFalse(LyricsRomanizer.needsRomanization("Hello AuraMusic 2.9"))
    }

    @Test
    fun v29PreferencesPersistsLyricsBlocklistPerOutputEqAndAnalytics() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = AuraV29Preferences(context)
        val sampleTrack = DemoCatalog.tracks.first()

        // 1. Pinned word-synced lyrics round-trip
        val synced = LyricsState.Synced(
            lines = listOf(
                LyricsLine(
                    timeMs = 1_500L,
                    text = "Midnight stars",
                    words = listOf(
                        LyricWord(startMs = 1_500L, endMs = 2_100L, text = "Midnight"),
                        LyricWord(startMs = 2_100L, endMs = 2_800L, text = "stars")
                    ),
                    hasNativeWordSync = true
                )
            ),
            source = "NetEase Music"
        )
        prefs.savePinnedLyrics(sampleTrack.id, synced)
        val restored = prefs.loadPinnedLyrics(sampleTrack.id) as? LyricsState.Synced
        assertNotNull(restored)
        assertEquals("NetEase Music (Pinned)", restored?.source)
        assertEquals(2, restored?.lines?.firstOrNull()?.words?.size)
        prefs.clearPinnedLyrics(sampleTrack.id)
        assertNull(prefs.loadPinnedLyrics(sampleTrack.id))

        // 2. Blocklist & dislikes
        prefs.blockTrack(sampleTrack)
        prefs.blockArtist("Blocked Artist")
        assertTrue(prefs.blocklist.value.isTrackBlocked(sampleTrack))
        assertTrue(prefs.blocklist.value.blockedArtists.contains("Blocked Artist"))
        val disliked = prefs.toggleDislikeTrack(sampleTrack.id)
        assertTrue(disliked)
        assertTrue(sampleTrack.id in prefs.blocklist.value.dislikedTrackIds)
        prefs.unblockTrack(sampleTrack.id)
        prefs.unblockArtist("Blocked Artist")
        assertFalse(prefs.blocklist.value.isTrackBlocked(sampleTrack))

        // 3. Per-output EQ profile & Custom EQ Preset with Studio DSP FX
        val studioEq = EqualizerSettings(
            enabled = true,
            bandGainsDb = listOf(3f, 1.5f, 0f, 2f, 4f),
            monoAudio = false,
            stereoBalance = 0.25f,
            headphoneCrossfeed = true,
            nightMode = true,
            chorusDepth = 0.35f,
            flangerDepth = 0.2f,
            distortionDrive = 0.15f
        )
        prefs.saveEqProfileForOutput("BLUETOOTH:AirPods Pro", studioEq)
        val restoredEq = prefs.loadEqProfileForOutput("BLUETOOTH:AirPods Pro")
        assertNotNull(restoredEq)
        assertTrue(restoredEq!!.headphoneCrossfeed)
        assertTrue(restoredEq.nightMode)
        assertEquals(0.25f, restoredEq.stereoBalance, 0.01f)
        assertEquals(0.35f, restoredEq.chorusDepth, 0.01f)

        val customPreset = prefs.saveCustomEqPreset("Late Night Studio", studioEq)
        assertTrue(prefs.customEqPresets.value.any { it.id == customPreset.id && it.name == "Late Night Studio" })
        prefs.deleteCustomEqPreset(customPreset.id)
        assertFalse(prefs.customEqPresets.value.any { it.id == customPreset.id })

        // 4. Listening Analytics aggregation
        prefs.recordListeningSession(sampleTrack, 125_000L)
        prefs.recordListeningSession(sampleTrack, 95_000L)
        val snapshot = prefs.computeAnalytics(AnalyticsRange.SEVEN_DAYS)
        assertTrue(snapshot.totalListenedMs >= 220_000L)
        assertTrue(snapshot.totalSessions >= 2)
        assertTrue(snapshot.topArtists.any { it.artist == sampleTrack.artist })
        assertTrue(snapshot.recentSessions.isNotEmpty())
    }

    @Test
    fun shareTrackCardRendererCreatesCrisp1080x1350PosterBitmap() {
        val sampleTrack = DemoCatalog.tracks.first()
        val bitmap = ShareTrackCardRenderer.renderCardBitmap(
            track = sampleTrack,
            artwork = null,
            lyricQuote = "Underneath the neon winter aurora.",
            accentArgb = 0xFFE8C88A.toInt()
        )
        assertEquals(1080, bitmap.width)
        assertEquals(1350, bitmap.height)
        bitmap.recycle()
    }

    @Test
    fun v29LocalizedStringsExistAcrossAllFourLanguages() {
        val baseContext = ApplicationProvider.getApplicationContext<Context>()
        AppLanguage.entries.forEach { lang ->
            val config = Configuration(baseContext.resources.configuration).apply {
                setLocale(lang.locale)
            }
            val localized = baseContext.createConfigurationContext(config)
            assertTrue(localized.getString(R.string.v29_hub_title).isNotBlank())
            assertTrue(localized.getString(R.string.v29_find_other_lyrics).isNotBlank())
            assertTrue(localized.getString(R.string.v29_analytics_title).isNotBlank())
            assertTrue(localized.getString(R.string.v29_share_card_title).isNotBlank())
            assertTrue(localized.getString(R.string.v29_studio_effects_title).isNotBlank())
            assertTrue(localized.getString(R.string.v29_secure_dns_title).isNotBlank())
        }
    }

    @Test
    fun equalizerModalV29RendersPerOutputAndStudioFxWithoutCrash() {
        composeRule.setContent {
            AuraMusicTheme(accentColor = AuraChampagne) {
                EqualizerModal(
                    settings = EqualizerSettings(enabled = true, headphoneCrossfeed = true),
                    accentColor = AuraChampagne,
                    onToggleEnabled = {},
                    onSelectPreset = {},
                    onChangeBandGain = { _, _ -> },
                    onChangeBassBoost = {},
                    onChangeVirtualizer = {},
                    onChangePreampDb = {},
                    onReset = {},
                    onDismiss = {},
                    activeOutputName = "AirPods Pro",
                    perOutputEnabled = true,
                    customPresets = listOf(CustomEqPreset("p1", "Warm Vinyl", EqualizerSettings()))
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("eq_per_output_switch").assertExists()
    }

    @Test
    fun findOtherLyricsModalSelectsCandidateWithoutCrash() {
        val sampleTrack = DemoCatalog.tracks.first()
        val candidate = LyricsCandidate(
            id = "cand_1",
            provider = LyricsProvider.NETEASE,
            sourceLabel = "NetEase Music",
            title = sampleTrack.title,
            artist = sampleTrack.artist,
            isWordSynced = true,
            isSynced = true,
            state = LyricsState.Synced(
                lines = listOf(LyricsLine(0L, "Midnight stars across the winter sky")),
                source = "NetEase Music"
            ),
            previewLine = "Midnight stars across the winter sky"
        )
        var selectedCandidateId: String? = null
        composeRule.setContent {
            AuraMusicTheme(accentColor = AuraChampagne) {
                FindOtherLyricsModal(
                    trackTitle = sampleTrack.title,
                    candidates = listOf(candidate),
                    isLoading = false,
                    hasPinnedOverride = true,
                    accentColor = AuraChampagne,
                    onSelectCandidate = { selectedCandidateId = it.id },
                    onRevertToAutomatic = {},
                    onRefresh = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("find_other_lyrics_modal", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag("lyrics_candidate_cand_1").performClick()
        composeRule.waitForIdle()
        assertEquals("cand_1", selectedCandidateId)
    }

    @Test
    fun listeningAnalyticsModalSwitchesRangeWithoutCrash() {
        val sampleTrack = DemoCatalog.tracks.first()
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = AuraV29Preferences(context)
        prefs.recordListeningSession(sampleTrack, 60_000L)
        val analytics = prefs.computeAnalytics(AnalyticsRange.ALL_TIME)
        var switchedRange: AnalyticsRange? = null
        composeRule.setContent {
            AuraMusicTheme(accentColor = AuraChampagne) {
                ListeningAnalyticsModal(
                    snapshot = analytics,
                    accentColor = AuraChampagne,
                    onSelectRange = { switchedRange = it },
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("listening_analytics_modal", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag("analytics_range_thirty_days").performClick()
        composeRule.waitForIdle()
        assertEquals(AnalyticsRange.THIRTY_DAYS, switchedRange)
    }

    @Test
    fun shareCardModalExportsQuoteWithoutCrash() {
        val sampleTrack = DemoCatalog.tracks.first()
        var sharedQuote: String? = null
        composeRule.setContent {
            AuraMusicTheme(accentColor = AuraChampagne) {
                ShareCardModal(
                    track = sampleTrack,
                    suggestedLyricLine = "Midnight stars across the winter sky",
                    accentColor = AuraChampagne,
                    isRendering = false,
                    onShareImageCard = { sharedQuote = it },
                    onShareTextLink = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("share_card_modal", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag("share_card_export_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals("Midnight stars across the winter sky", sharedQuote)
    }

    @Test
    fun v29SettingsHubModalSwitchesAllThreeTabsWithoutCrash() {
        composeRule.setContent {
            AuraMusicTheme(accentColor = AuraChampagne) {
                V29SettingsHubModal(
                    lyricsPrefs = LyricsPreferences(),
                    networkPrefs = NetworkQualityPrefs(
                        secureDnsPreset = SecureDnsPreset.CLOUDFLARE,
                        wifiQuality = AudioQuality.HIGH,
                        mobileQuality = AudioQuality.DATA_SAVER,
                        downloadQuality = AudioQuality.HIGH
                    ),
                    textScale = AppTextScale.DEFAULT,
                    blocklist = BlocklistState(),
                    accentColor = AuraChampagne,
                    onToggleLyricsProvider = { _, _ -> },
                    onMoveLyricsProvider = { _, _ -> },
                    onTogglePreferWordByWord = {},
                    onTogglePreferYoutubeTranscripts = {},
                    onToggleAllowAutoCaptions = {},
                    onToggleRomanization = {},
                    onSelectDnsPreset = {},
                    onSaveCustomDnsUrl = {},
                    onSelectWifiQuality = {},
                    onSelectMobileQuality = {},
                    onSelectDownloadQuality = {},
                    onToggleSmallArtworkMobile = {},
                    onToggleDownloadedOnly = {},
                    onToggleAutoDownloadPlaylists = {},
                    onSelectTextScale = {},
                    onToggleSkipDisliked = {},
                    onUnblockTrack = {},
                    onUnblockArtist = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("v29_settings_hub_modal", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag("v29_hub_tab_1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("v29_hub_tab_2").performClick()
        composeRule.waitForIdle()
    }

    @Test
    fun trackIsYouTubeVideoAndAuraVideoSurfaceHostStateBehaveCorrectly() {
        val ytTrack = Track(
            id = "dQw4w9WgXcQ",
            title = "Never Gonna Give You Up (Karaoke)",
            artist = "Rick Astley",
            thumbnailUrl = "https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg",
            durationSec = 213,
            sourceType = TrackSource.PIPED
        )
        val scTrack = ytTrack.copy(id = "sc_12345678", sourceType = TrackSource.SOUNDCLOUD)
        val demoTrack = DemoCatalog.tracks.first()

        assertTrue(ytTrack.isYouTubeVideo)
        assertFalse(scTrack.isYouTubeVideo)
        assertFalse(demoTrack.isYouTubeVideo)

        AuraVideoSurfaceHost.updateVideoMetricsForTest(width = 1920, height = 1080, rendered = true)
        assertTrue(AuraVideoSurfaceHost.state.value.hasVideoFrame)
        assertEquals(1920, AuraVideoSurfaceHost.state.value.videoWidth)
        assertEquals(1080, AuraVideoSurfaceHost.state.value.videoHeight)
        assertEquals(16f / 9f, AuraVideoSurfaceHost.state.value.aspectRatio, 0.01f)

        AuraVideoSurfaceHost.resetVideoFrame()
        assertFalse(AuraVideoSurfaceHost.state.value.hasVideoFrame)
    }

    @Test
    fun karaokeSearchScreenShowsThreeSourcesAndSelectsYouTubeVideo() {
        var selectedSource: KaraokeSearchSource? = null
        val ytTrack = Track(
            id = "dQw4w9WgXcQ",
            title = "Đi Giữa Trời Rực Rỡ - Karaoke",
            artist = "Ngô Lan Hương",
            thumbnailUrl = "https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg",
            durationSec = 225,
            sourceType = TrackSource.PIPED
        )
        composeRule.setContent {
            AuraMusicTheme(accentColor = AuraChampagne) {
                SearchScreen(
                    searchState = SearchUiState(
                        query = "Đi giữa trời rực rỡ",
                        results = listOf(ytTrack),
                        hasSearched = true,
                        karaokeSearchSource = KaraokeSearchSource.YOUTUBE_KARAOKE
                    ),
                    activeRegion = RegionCatalog.GLOBAL,
                    history = emptyList(),
                    currentTrackId = null,
                    likedTrackIds = emptySet(),
                    downloadStates = emptyMap(),
                    accentColor = AuraChampagne,
                    bottomContentPadding = 24.dp,
                    onQueryChange = {},
                    onApplySuggestion = {},
                    onSubmitSearch = {},
                    onDeleteHistory = {},
                    onOpenRegionPicker = {},
                    onPlayTrack = { _, _ -> },
                    onToggleLike = {},
                    onDownloadTrack = {},
                    onRemoveOfflineTrack = {},
                    onAddToQueue = {},
                    onAddToPlaylist = {},
                    isKaraokeMode = true,
                    onSelectKaraokeSearchSource = { selectedSource = it }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("search_source_studio_sync").assertExists()
        composeRule.onNodeWithTag("search_source_youtube_karaoke").assertExists()
        composeRule.onNodeWithTag("search_source_youtube_video").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(KaraokeSearchSource.YOUTUBE_VIDEO, selectedSource)
    }

    @Test
    fun karaokeVideoStageAndControlDeckTriggerVideoActionsWithoutCrash() {
        val ytTrack = Track(
            id = "dQw4w9WgXcQ",
            title = "Đi Giữa Trời Rực Rỡ (Official Video)",
            artist = "Ngô Lan Hương",
            thumbnailUrl = "https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg",
            durationSec = 240,
            sourceType = TrackSource.PIPED
        )
        var toggledPlayPause = false
        var toggledFullscreen = false
        var exitedVideo = false
        var seekedMs: Long? = null
        var deckVideoToggled = false

        AuraVideoSurfaceHost.updateVideoMetricsForTest(width = 1280, height = 720, rendered = true)
        composeRule.setContent {
            AuraMusicTheme(accentColor = AuraChampagne) {
                androidx.compose.foundation.layout.Column {
                    KaraokeVideoStageView(
                        track = ytTrack,
                        isPlaying = false,
                        isBuffering = false,
                        isLoadingVideoStream = false,
                        positionMs = 45_000L,
                        durationMs = 240_000L,
                        isFullscreen = false,
                        onTogglePlayPause = { toggledPlayPause = true },
                        onSeekTo = { seekedMs = it },
                        onToggleFullscreen = { toggledFullscreen = true },
                        onExitVideoMode = { exitedVideo = true }
                    )
                    KaraokeStageControlDeck(
                        track = ytTrack,
                        nextQueuedTrack = null,
                        isNextPrioritized = false,
                        upcomingCount = 0,
                        vocalRemover = VocalRemoverSettings(),
                        stageState = KaraokeStageState(),
                        showLyricSyncControls = true,
                        onToggleVocalRemover = {},
                        onSelectVocalMode = {},
                        onVocalStrengthChange = {},
                        onFindBeat = {},
                        onReplaySong = {},
                        onNextSong = {},
                        onOpenQueue = {},
                        onToggleTapSyncMode = {},
                        onNudgeLyricOffset = {},
                        onResetLyricOffset = {},
                        isVideoModeActive = true,
                        onToggleVideoMode = { deckVideoToggled = true }
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("karaoke_video_stage_container").assertExists()
        composeRule.onNodeWithTag("karaoke_video_play_pause_button").performClick()
        composeRule.onNodeWithTag("karaoke_video_forward_button").performClick()
        composeRule.onNodeWithTag("karaoke_video_fullscreen_toggle").performClick()
        composeRule.onNodeWithTag("karaoke_video_close_button").performClick()
        composeRule.onNodeWithTag("stage_video_mode_toggle").performClick()
        composeRule.waitForIdle()

        assertTrue(toggledPlayPause)
        assertEquals(55_000L, seekedMs)
        assertTrue(toggledFullscreen)
        assertTrue(exitedVideo)
        assertTrue(deckVideoToggled)
        AuraVideoSurfaceHost.resetVideoFrame()
    }

    @Test
    fun backgroundPlaybackHostSurvivesUiUnbindAndReattachesSameController() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        org.robolectric.Shadows.shadowOf(app).setComponentNameAndServiceForBindService(
            android.content.ComponentName(app, com.example.player.AuraPlaybackService::class.java),
            android.os.Binder()
        )
        val service = YouTubeMusicService()
        val firstController = AuraPlaybackHost.getOrCreate(app, service)
        val uiToken = Any()
        AuraPlaybackHost.bindUiCallbacks(
            token = uiToken,
            onToast = {},
            onTrackChanged = {},
            shouldAutoSkipTrack = { false },
            onListeningSessionRecorded = { _, _ -> }
        )
        firstController.setUiInForeground(true)

        // Simulate Android destroying MainActivity / ViewModel.onCleared() while minimized
        AuraPlaybackHost.unbindUiCallbacks(uiToken)

        val survivingController = AuraPlaybackHost.activeControllerOrNull()
        assertNotNull(survivingController)
        assertSame(firstController, survivingController)

        // Reopening the app should re-attach to the exact same process-scoped controller
        val reattachedController = AuraPlaybackHost.getOrCreate(app, service)
        assertSame(firstController, reattachedController)
        reattachedController.setUiInForeground(true)
    }

    @Test
    fun backgroundPlaybackStringsAndBatterySettingsCardWorkAcrossAllFourLanguages() {
        val baseContext = ApplicationProvider.getApplicationContext<Context>()
        AppLanguage.entries.forEach { lang ->
            val config = Configuration(baseContext.resources.configuration).apply {
                setLocale(lang.locale)
            }
            val localized = baseContext.createConfigurationContext(config)
            assertTrue(localized.getString(R.string.playback_notification_channel_name).isNotBlank())
            assertTrue(localized.getString(R.string.playback_notification_channel_desc).isNotBlank())
            assertTrue(localized.getString(R.string.settings_bg_playback_title).isNotBlank())
            assertTrue(localized.getString(R.string.settings_bg_playback_unrestricted).isNotBlank())
            assertTrue(localized.getString(R.string.settings_bg_playback_restricted_hint).isNotBlank())
            assertTrue(localized.getString(R.string.settings_bg_playback_action).isNotBlank())
            assertTrue(localized.getString(R.string.settings_bg_playback_active_badge).isNotBlank())
        }

        var batterySettingsOpened = false
        composeRule.setContent {
            AuraMusicTheme(accentColor = AuraChampagne) {
                ServerSettingsModal(
                    settings = UserSettings(userId = "guest_local"),
                    account = AuraAccountInfo(
                        uid = null,
                        displayName = null,
                        email = null,
                        photoUrl = null
                    ),
                    visualEffects = VisualEffectsPrefs(),
                    activeLanguage = AppLanguage.VIETNAMESE,
                    activeRegion = RegionCatalog.GLOBAL,
                    activeInstance = "YouTube + SoundCloud",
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
                    onDismiss = {},
                    isIgnoringBatteryOptimizations = false,
                    onOpenBatterySettings = { batterySettingsOpened = true }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_battery_optimization_card").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(batterySettingsOpened)
    }

    @Test
    fun firstLaunchAuthPromptPersistsAcrossRestartsAndNotificationIconExists() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val freshPrefs = com.example.data.AppPreferences(context)
        freshPrefs.hasSeenAuthPrompt = false
        assertFalse(freshPrefs.hasSeenAuthPrompt)

        // Simulate user continuing as guest or signing in on first open
        freshPrefs.hasSeenAuthPrompt = true

        // Cold restart reads persisted preference so AuthScreen is never shown again
        val reopenedPrefs = com.example.data.AppPreferences(context)
        assertTrue(reopenedPrefs.hasSeenAuthPrompt)

        // Verify crisp monochrome vector drawable exists for Media3 foreground notification
        val notifIcon = androidx.core.content.ContextCompat.getDrawable(context, R.drawable.ic_music_notification)
        assertNotNull(notifIcon)
    }

    @Test
    fun daylistCuratorCoversAllSixWindowsFourLanguagesAndFiltersBlockedTracks() {
        assertEquals(com.example.data.DaylistTimeSlot.DAWN, com.example.data.DaylistTimeSlot.forHour(5))
        assertEquals(com.example.data.DaylistTimeSlot.MORNING, com.example.data.DaylistTimeSlot.forHour(9))
        assertEquals(com.example.data.DaylistTimeSlot.AFTERNOON, com.example.data.DaylistTimeSlot.forHour(14))
        assertEquals(com.example.data.DaylistTimeSlot.SUNSET, com.example.data.DaylistTimeSlot.forHour(18))
        assertEquals(com.example.data.DaylistTimeSlot.EVENING, com.example.data.DaylistTimeSlot.forHour(21))
        assertEquals(com.example.data.DaylistTimeSlot.LATE_NIGHT, com.example.data.DaylistTimeSlot.forHour(1))

        AppLanguage.entries.forEach { lang ->
            com.example.data.DaylistTimeSlot.entries.forEach { slot ->
                val (title, subtitle, descriptors) = com.example.data.DaylistCurator.buildMetadata(
                    slot = slot,
                    language = lang,
                    region = RegionCatalog.GLOBAL,
                    history = emptyList()
                )
                assertTrue("Title blank for $lang/$slot", title.isNotBlank())
                assertTrue("Subtitle blank for $lang/$slot", subtitle.isNotBlank())
                assertTrue("Descriptors empty for $lang/$slot", descriptors.isNotEmpty())
            }
        }

        val blocked = DemoCatalog.tracks.first()
        val curated = com.example.data.DaylistCurator.buildCuratedTrackPool(
            slot = com.example.data.DaylistTimeSlot.SUNSET,
            remoteMatches = DemoCatalog.tracks,
            history = emptyList(),
            likedSongs = emptyList(),
            homePool = DemoCatalog.tracks,
            blockedFilter = { it.id == blocked.id }
        )
        assertTrue(curated.isNotEmpty())
        assertFalse(curated.any { it.id == blocked.id })
    }

    @Test
    fun spotifyExclusiveStringsAndModalsRenderAndRespondAcrossAllFourLanguages() {
        val baseContext = ApplicationProvider.getApplicationContext<Context>()
        AppLanguage.entries.forEach { lang ->
            val config = Configuration(baseContext.resources.configuration).apply {
                setLocale(lang.locale)
            }
            val localized = baseContext.createConfigurationContext(config)
            assertTrue(localized.getString(R.string.ai_dj_title).isNotBlank())
            assertTrue(localized.getString(R.string.ai_dj_switch_vibe).isNotBlank())
            assertTrue(localized.getString(R.string.daylist_badge).isNotBlank())
            assertTrue(localized.getString(R.string.smart_shuffle_badge).isNotBlank())
            assertTrue(localized.getString(R.string.instant_seek_ready).isNotBlank())
        }

        var switchedVibe = false
        var toggledMute = false
        var playedDaylist = false
        var savedDaylist = false
        var clickedShuffle = false

        val sampleTrack = DemoCatalog.tracks.first()
        val aiDjState = com.example.viewmodel.AiDjUiState(
            isActive = true,
            isGenerating = false,
            isSpeaking = true,
            vibeTitle = "Golden Hour Synth",
            vibeTag = "Chill",
            commentaryText = "Welcome back! Here is a smooth set tailored to your evening.",
            curatedTracks = listOf(sampleTrack)
        )
        val daylistState = com.example.data.DaylistUiState(
            slot = com.example.data.DaylistTimeSlot.SUNSET,
            title = "Golden Hour Friday",
            subtitle = "Dreamy R&B • Sunset Pop",
            nextUpdateLabel = "20:00",
            moodDescriptors = listOf("Dreamy R&B", "Sunset Pop"),
            tracks = listOf(sampleTrack)
        )

        composeRule.setContent {
            AuraMusicTheme(accentColor = AuraChampagne) {
                androidx.compose.foundation.layout.Column {
                    com.example.ui.components.DaylistHomeHeroCard(
                        daylistState = daylistState,
                        onOpenDetail = {},
                        onPlayDaylist = { playedDaylist = true },
                        onSaveDaylist = { savedDaylist = true }
                    )
                    com.example.ui.components.SmartShuffleControlButton(
                        shuffleMode = com.example.player.ShuffleMode.SMART,
                        isLoadingSmart = false,
                        onClick = { clickedShuffle = true }
                    )
                    com.example.ui.components.AuraAiDjModal(
                        aiDjState = aiDjState,
                        currentTrackId = sampleTrack.id,
                        onDismiss = {},
                        onStartOrSwitchVibe = { switchedVibe = true },
                        onToggleVoiceMute = { toggledMute = true },
                        onReplayCommentary = {},
                        onStopDj = {},
                        onPlayDjTrack = { _, _ -> }
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_daylist_play_button").performClick()
        composeRule.onNodeWithTag("home_daylist_save_button").performClick()
        composeRule.onNodeWithTag("shuffle_button").performClick()
        composeRule.onNodeWithTag("ai_dj_switch_vibe_button").performClick()
        composeRule.onNodeWithTag("ai_dj_voice_mute_button").performClick()
        composeRule.waitForIdle()

        assertTrue(playedDaylist)
        assertTrue(savedDaylist)
        assertTrue(clickedShuffle)
        assertTrue(switchedVibe)
        assertTrue(toggledMute)
    }
}

