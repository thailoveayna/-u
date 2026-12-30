package com.example.viewmodel

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.ai.AiDjVoiceHost
import com.example.ai.AuraAiDjEngine
import com.example.data.AppPreferences
import com.example.data.AppUpdateCheckResult
import com.example.data.AppUpdateInfo
import com.example.data.AppUpdateService
import com.example.data.AuraV29Preferences
import com.example.data.BackupImportMode
import com.example.data.DaylistCurator
import com.example.data.DaylistUiState
import com.example.data.DemoCatalog
import com.example.data.LibraryRepository
import com.example.data.LocalGuestLibraryRepository
import com.example.data.LocalLibraryBackupManager
import com.example.data.LyricsService
import com.example.data.MusicRegion
import com.example.data.NetworkQualityHelper
import com.example.data.OfflineDownloadManager
import com.example.data.ParsedLibraryBackup
import com.example.data.RegionCatalog
import com.example.data.RegionDetector
import com.example.data.SecureDnsBus
import com.example.data.VisualEffectsPrefs
import com.example.data.YouTubeMusicService
import com.example.model.AnalyticsRange
import com.example.model.AnalyticsSnapshot
import com.example.model.AppExperienceMode
import com.example.model.AppLanguage
import com.example.model.AppTextScale
import com.example.model.AudioQuality
import com.example.model.BlocklistState
import com.example.model.CuratedSoundCloudPlaylist
import com.example.model.CustomEqPreset
import com.example.model.DownloadStatus
import com.example.model.KaraokeSearchSource
import com.example.model.LyricsCandidate
import com.example.model.LyricsPreferences
import com.example.model.LyricsProvider
import com.example.model.LyricsState
import com.example.model.MoodCategory
import com.example.model.NetworkQualityPrefs
import com.example.model.OfflineTrackRecord
import com.example.model.SearchHistoryEntry
import com.example.model.SecureDnsPreset
import com.example.model.SleepTimerMode
import com.example.model.Track
import com.example.model.TrackSource
import com.example.model.UiState
import com.example.model.UserPlaylist
import com.example.model.UserSettings
import com.example.model.formatFileSize
import com.example.model.isKaraokeBeat
import com.example.model.isYouTubeVideo
import com.example.model.sanitizeFirestoreId
import com.example.player.AudioOutputDevice
import com.example.player.AudioOutputMonitor
import com.example.player.AudioSpectrumBus
import com.example.player.AudioSpectrumFrame
import com.example.player.AudioStudioState
import com.example.player.AuraEqualizerBus
import com.example.player.AuraMediaCache
import com.example.player.AuraPlaybackHost
import com.example.player.AuraPlayerController
import com.example.player.DiscoveryChorusPreviewPlayer
import com.example.player.DiscoveryPreviewState
import com.example.player.EqualizerPreset
import com.example.player.EqualizerSettings
import com.example.player.KaraokeVocalRemoverBus
import com.example.player.PlayerState
import com.example.player.QueueContext
import com.example.player.VocalRemoverMode
import com.example.player.VocalRemoverSettings
import com.example.util.ShareTrackCardRenderer
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

import com.example.data.SeasonalEventInfo
import com.example.data.SeasonalTrendEngine
import com.example.model.ListeningHistoryEntry

data class HomeFeedState(
    val selectedMood: MoodCategory = MoodCategory.ALL,
    val quickPicks: List<Track> = DemoCatalog.tracks.take(6),
    val isQuickPicksPersonalized: Boolean = false,
    val trendingTracks: List<Track> = DemoCatalog.tracks,
    val seasonalEvents: List<SeasonalEventInfo> = emptyList(),
    val selectedSeasonalEvent: SeasonalEventInfo? = null,
    val hotTrendTracks: List<Track> = emptyList(),
    val isLoadingHotTrend: Boolean = false,
    val soundCloudPlaylists: List<CuratedSoundCloudPlaylist> = emptyList(),
    val isLoadingSoundCloudPlaylists: Boolean = false,
    val selectedSoundCloudPlaylist: CuratedSoundCloudPlaylist? = null,
    val selectedSoundCloudTracks: List<Track> = emptyList(),
    val isLoadingSelectedSoundCloudTracks: Boolean = false,
    val isLoading: Boolean = false,
    val activeInstance: String? = null,
    val isFallbackMode: Boolean = false
)

data class ModeIntroState(
    val isVisible: Boolean = false,
    val targetMode: AppExperienceMode = AppExperienceMode.MUSIC,
    val triggerId: Int = 0
)

data class SearchUiState(
    val query: String = "",
    val suggestions: List<String> = emptyList(),
    val instantTracks: List<Track> = emptyList(),
    val isPredicting: Boolean = false,
    val results: List<Track> = emptyList(),
    val isSearching: Boolean = false,
    val hasSearched: Boolean = false,
    val beatPriorityOnly: Boolean = false,
    val karaokeSearchSource: KaraokeSearchSource = KaraokeSearchSource.STUDIO_SYNC,
    val searchFilter: com.example.model.SearchFilterTab = com.example.model.SearchFilterTab.ALL,
    val activeInstance: String? = null
)

data class KaraokeStageState(
    val lyricOffsetMs: Long = 0L,
    val largeLyrics: Boolean = true,
    val isFindingBeat: Boolean = false,
    val isTapSyncMode: Boolean = false
)

data class DiscoveryDeckState(
    val cards: List<Track> = emptyList(),
    val selectedMood: MoodCategory = MoodCategory.ALL,
    val isLoading: Boolean = false,
    val canUndo: Boolean = false,
    val likedSessionCount: Int = 0
)

sealed class AppUpdateStatus {
    data object Idle : AppUpdateStatus()
    data object Checking : AppUpdateStatus()
    data class UpToDate(val latestLabel: String? = null) : AppUpdateStatus()
    data class Available(val info: AppUpdateInfo) : AppUpdateStatus()
    data object NotConfigured : AppUpdateStatus()
    data class Error(val message: String) : AppUpdateStatus()
}

data class AppUpdateUiState(
    val currentVersionName: String = BuildConfig.VERSION_NAME,
    val githubRepo: String = "",
    val autoCheckEnabled: Boolean = true,
    val status: AppUpdateStatus = AppUpdateStatus.Idle,
    val showPromptDialog: Boolean = false
)

data class AiDjUiState(
    val isActive: Boolean = false,
    val isGenerating: Boolean = false,
    val isSpeaking: Boolean = false,
    val isVoiceMuted: Boolean = false,
    val vibeTitle: String = "",
    val vibeTag: String = "",
    val commentaryText: String = "",
    val curatedTracks: List<Track> = emptyList(),
    val previousVibes: List<String> = emptyList(),
    val errorMessage: String? = null
)

class AuraMusicViewModel(
    private val appContext: Context,
    private val libraryRepo: LibraryRepository,
    private val youtubeService: YouTubeMusicService = AuraPlaybackHost.sharedYouTubeService(),
    private val lyricsService: LyricsService = LyricsService(appContext),
    private val appUpdateService: AppUpdateService = AppUpdateService()
) : ViewModel() {

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()
    private var toastJob: Job? = null

    private val _lyricsState = MutableStateFlow<LyricsState>(LyricsState.Idle)
    val lyricsState: StateFlow<LyricsState> = _lyricsState.asStateFlow()
    private var lyricsJob: Job? = null

    private val _localTracks = MutableStateFlow<List<Track>>(emptyList())
    val localTracks: StateFlow<List<Track>> = _localTracks.asStateFlow()

    private val appPreferences = AppPreferences(appContext)
    private val v29Preferences = AuraV29Preferences(appContext)
    private val audioOutputMonitor = AudioOutputMonitor(appContext)
    private val offlineManager = OfflineDownloadManager(appContext)

    val offlineTracks: StateFlow<List<OfflineTrackRecord>> = offlineManager.offlineTracks
    val downloadStates: StateFlow<Map<String, DownloadStatus>> = offlineManager.downloadStates
    val offlineStorageBytes: StateFlow<Long> = offlineManager.totalStorageBytes
    val isBulkDownloadsPaused: StateFlow<Boolean> = offlineManager.isBulkPaused

    // SimpMusic v2.9 State Flows
    val lyricsPrefs: StateFlow<LyricsPreferences> = v29Preferences.lyricsPrefs
    val networkPrefs: StateFlow<NetworkQualityPrefs> = v29Preferences.networkPrefs
    val appTextScale: StateFlow<AppTextScale> = v29Preferences.textScale
    val blocklistState: StateFlow<BlocklistState> = v29Preferences.blocklist
    val customEqPresets: StateFlow<List<CustomEqPreset>> = v29Preferences.customEqPresets
    val perOutputEqEnabled: StateFlow<Boolean> = v29Preferences.perOutputEqEnabled

    private val _lyricsCandidates = MutableStateFlow<List<LyricsCandidate>>(emptyList())
    val lyricsCandidates: StateFlow<List<LyricsCandidate>> = _lyricsCandidates.asStateFlow()
    private val _isSearchingLyricsCandidates = MutableStateFlow(false)
    val isSearchingLyricsCandidates: StateFlow<Boolean> = _isSearchingLyricsCandidates.asStateFlow()
    private var lyricsCandidatesJob: Job? = null

    private val _analyticsRange = MutableStateFlow(AnalyticsRange.THIRTY_DAYS)
    private val _analyticsSnapshot = MutableStateFlow(AnalyticsSnapshot(range = AnalyticsRange.THIRTY_DAYS))
    val analyticsSnapshot: StateFlow<AnalyticsSnapshot> = _analyticsSnapshot.asStateFlow()

    private val _isRenderingShareCard = MutableStateFlow(false)
    val isRenderingShareCard: StateFlow<Boolean> = _isRenderingShareCard.asStateFlow()

    private val _pendingBackupImport = MutableStateFlow<ParsedLibraryBackup?>(null)
    val pendingBackupImport: StateFlow<ParsedLibraryBackup?> = _pendingBackupImport.asStateFlow()

    private val _listeningHistory = MutableStateFlow<List<ListeningHistoryEntry>>(emptyList())
    val listeningHistory: StateFlow<List<ListeningHistoryEntry>> = _listeningHistory.asStateFlow()

    val playerController: AuraPlayerController = AuraPlaybackHost.getOrCreate(
        appContext = appContext,
        youtubeService = youtubeService
    )

    private val discoveryPreviewPlayer = DiscoveryChorusPreviewPlayer(
        appContext = appContext,
        youtubeService = youtubeService,
        scope = viewModelScope
    )

    val playerState: StateFlow<PlayerState> = playerController.state
    val playbackProgress: StateFlow<com.example.player.PlaybackProgress> = playerController.progressState
    val discoveryPreviewState: StateFlow<DiscoveryPreviewState> = discoveryPreviewPlayer.state
    private val _discoveryState = MutableStateFlow(DiscoveryDeckState())
    val discoveryState: StateFlow<DiscoveryDeckState> = _discoveryState.asStateFlow()
    private val discoverySeenIds = LinkedHashSet<String>()
    private val discoveryUndoStack = ArrayDeque<Track>()
    private var discoveryDeckJob: Job? = null
    private var discoverySeedCounter: Int = 1
    @Volatile private var isDiscoveryTabVisible: Boolean = false
    @Volatile private var resumeMainAfterDiscover: Boolean = false
    val audioSpectrum: StateFlow<AudioSpectrumFrame> = AudioSpectrumBus.spectrum
    val equalizerSettings: StateFlow<EqualizerSettings> = AuraEqualizerBus.settings
    val vocalRemoverSettings: StateFlow<VocalRemoverSettings> = KaraokeVocalRemoverBus.settings
    private val _karaokeStageState = MutableStateFlow(KaraokeStageState())
    val karaokeStageState: StateFlow<KaraokeStageState> = _karaokeStageState.asStateFlow()
    private val _appMode = MutableStateFlow(AppExperienceMode.MUSIC)
    val appMode: StateFlow<AppExperienceMode> = _appMode.asStateFlow()
    private val _modeIntroState = MutableStateFlow(ModeIntroState())
    val modeIntroState: StateFlow<ModeIntroState> = _modeIntroState.asStateFlow()
    private var modeSwitchJob: Job? = null
    private var findBeatJob: Job? = null
    val audioOutputDevice: StateFlow<AudioOutputDevice> = audioOutputMonitor.activeDevice
    val audioStudioState: StateFlow<AudioStudioState> = audioOutputMonitor.studioState
    val visualEffects: StateFlow<VisualEffectsPrefs> = appPreferences.visualEffects
    val activeLanguage: StateFlow<AppLanguage> = appPreferences.selectedLanguage

    private val _showLanguageOnboarding = MutableStateFlow(!appPreferences.hasSelectedLanguage)
    val showLanguageOnboarding: StateFlow<Boolean> = _showLanguageOnboarding.asStateFlow()

    private val _activeRegion = MutableStateFlow(
        appPreferences.selectedRegionCode.value
            .takeIf { it.isNotBlank() }
            ?.let { RegionCatalog.fromCode(it) }
            ?: RegionCatalog.defaultDeviceRegion(appContext)
    )
    val activeRegion: StateFlow<MusicRegion> = _activeRegion.asStateFlow()

    private val _isDetectingRegion = MutableStateFlow(false)
    val isDetectingRegion: StateFlow<Boolean> = _isDetectingRegion.asStateFlow()

    private val _showLocationPrompt = MutableStateFlow(
        !appPreferences.hasPromptedLocation && !RegionDetector.hasLocationPermission(appContext)
    )
    val showLocationPrompt: StateFlow<Boolean> = _showLocationPrompt.asStateFlow()

    private val initialGithubRepo = appPreferences.githubUpdateRepo.ifBlank {
        AppUpdateService.normalizeRepoSlug(BuildConfig.DEFAULT_GITHUB_REPO)
    }

    private val _appUpdateState = MutableStateFlow(
        AppUpdateUiState(
            currentVersionName = BuildConfig.VERSION_NAME,
            githubRepo = initialGithubRepo,
            autoCheckEnabled = appPreferences.autoCheckUpdates,
            status = if (initialGithubRepo.isBlank()) AppUpdateStatus.NotConfigured else AppUpdateStatus.Idle
        )
    )
    val appUpdateState: StateFlow<AppUpdateUiState> = _appUpdateState.asStateFlow()
    private var updateCheckJob: Job? = null

    // --- Spotify Exclusives: Gemini AI DJ + Dynamic Daylist ---
    private val aiDjEngine = AuraAiDjEngine()
    private val _aiDjState = MutableStateFlow(AiDjUiState())
    val aiDjState: StateFlow<AiDjUiState> = _aiDjState.asStateFlow()
    private var aiDjJob: Job? = null

    private val aiDjVoiceHost = AiDjVoiceHost(
        appContext = appContext,
        onSpeechStart = {
            _aiDjState.update { it.copy(isSpeaking = true) }
            playerController.setDjVoiceDucking(true)
        },
        onSpeechDone = {
            _aiDjState.update { it.copy(isSpeaking = false) }
            playerController.setDjVoiceDucking(false)
        }
    )

    private val _daylistState = MutableStateFlow(DaylistUiState())
    val daylistState: StateFlow<DaylistUiState> = _daylistState.asStateFlow()
    private var daylistJob: Job? = null

    fun previewLanguage(language: AppLanguage) {
        appPreferences.setSelectedLanguage(language, markOnboardingComplete = false)
    }

    fun confirmOnboardingLanguage(language: AppLanguage) {
        appPreferences.setSelectedLanguage(language, markOnboardingComplete = true)
        _showLanguageOnboarding.value = false
    }

    fun selectLanguage(language: AppLanguage) {
        appPreferences.setSelectedLanguage(language, markOnboardingComplete = true)
        _showLanguageOnboarding.value = false
        val msg = when (language) {
            AppLanguage.VIETNAMESE -> "Đã chuyển sang ${language.nativeName}"
            AppLanguage.ENGLISH -> "Language switched to ${language.nativeName}"
            AppLanguage.CHINESE -> "语言已切换为 ${language.nativeName}"
            AppLanguage.JAPANESE -> "言語を ${language.nativeName} に変更しました"
        }
        showToast(msg)
        refreshDaylistIfNeeded(force = true)
    }

    fun setSnowfallEnabled(enabled: Boolean) {
        appPreferences.setSnowfallEnabled(enabled)
    }

    fun setLiquidGlassEnabled(enabled: Boolean) {
        appPreferences.setLiquidGlassEnabled(enabled)
    }

    fun setFadeTransitionEnabled(enabled: Boolean) {
        appPreferences.setFadeTransitionEnabled(enabled)
        playerController.fadeTransitionEnabled = enabled
    }

    fun setFadeDurationMs(durationMs: Int) {
        appPreferences.setFadeDurationMs(durationMs)
        playerController.fadeDurationMs = durationMs
    }

    fun setAiCrossfadeEnabled(enabled: Boolean) {
        appPreferences.setAiCrossfadeEnabled(enabled)
        playerController.aiCrossfadeEnabled = enabled
    }

    fun setAiLosslessUpscaleEnabled(enabled: Boolean) {
        appPreferences.setAiLosslessUpscaleEnabled(enabled)
        com.example.player.AiLosslessUpscalerBus.setEnabled(enabled)
    }

    fun setAiLosslessMode(mode: com.example.player.AiLosslessMode) {
        appPreferences.setAiLosslessMode(mode)
        com.example.player.AiLosslessUpscalerBus.setMode(mode)
    }

    fun setGlassTransparency(transparency: Float) {
        appPreferences.setGlassTransparency(transparency)
    }

    fun setUiInForeground(inForeground: Boolean) {
        playerController.setUiInForeground(inForeground)
        if (inForeground) {
            refreshDaylistIfNeeded(force = false)
        }
    }

    // --- Studio Equalizer & v2.9 Per-Output / Studio DSP Controls ---

    private fun currentOutputProfileKey(): String {
        val dev = audioOutputDevice.value
        return "${dev.type.name}_${dev.name.trim().lowercase()}"
    }

    private fun applyAndSaveEqualizer(updated: EqualizerSettings) {
        AuraEqualizerBus.update(updated)
        val normalized = AuraEqualizerBus.current
        appPreferences.saveEqualizerSettings(normalized)
        if (v29Preferences.perOutputEqEnabled.value) {
            v29Preferences.saveEqProfileForOutput(currentOutputProfileKey(), normalized)
        }
    }

    fun setPerOutputEqEnabled(enabled: Boolean) {
        v29Preferences.setPerOutputEqEnabled(enabled)
        if (enabled) {
            v29Preferences.saveEqProfileForOutput(currentOutputProfileKey(), AuraEqualizerBus.current)
        }
    }

    fun saveCustomEqPreset(name: String) {
        val saved = v29Preferences.saveCustomEqPreset(name, AuraEqualizerBus.current)
        showToast("Saved EQ preset \"${saved.name}\"")
    }

    fun applyCustomEqPreset(preset: CustomEqPreset) {
        applyAndSaveEqualizer(preset.settings.copy(enabled = true, preset = EqualizerPreset.CUSTOM))
        showToast("Applied \"${preset.name}\"")
    }

    fun deleteCustomEqPreset(id: String) {
        v29Preferences.deleteCustomEqPreset(id)
    }

    fun setEqualizerEnabled(enabled: Boolean) {
        applyAndSaveEqualizer(AuraEqualizerBus.current.copy(enabled = enabled))
    }

    fun selectEqualizerPreset(preset: EqualizerPreset) {
        applyAndSaveEqualizer(
            AuraEqualizerBus.current.copy(
                enabled = true,
                preset = preset,
                bandGainsDb = preset.bandsDb,
                bassBoost = preset.bassBoost,
                virtualizer = preset.virtualizer,
                preampDb = preset.preampDb
            )
        )
    }

    fun setEqualizerBandGain(bandIndex: Int, gainDb: Float) {
        val current = AuraEqualizerBus.current
        if (bandIndex !in 0..4) return
        val updatedBands = current.bandGainsDb.toMutableList().apply {
            this[bandIndex] = gainDb.coerceIn(EqualizerSettings.MIN_GAIN_DB, EqualizerSettings.MAX_GAIN_DB)
        }
        applyAndSaveEqualizer(
            current.copy(
                enabled = true,
                preset = EqualizerPreset.CUSTOM,
                bandGainsDb = updatedBands
            )
        )
    }

    fun setEqualizerBassBoost(value: Float) {
        val current = AuraEqualizerBus.current
        applyAndSaveEqualizer(
            current.copy(
                enabled = true,
                preset = EqualizerPreset.CUSTOM,
                bassBoost = value.coerceIn(0f, 1f)
            )
        )
    }

    fun setEqualizerVirtualizer(value: Float) {
        val current = AuraEqualizerBus.current
        applyAndSaveEqualizer(
            current.copy(
                enabled = true,
                preset = EqualizerPreset.CUSTOM,
                virtualizer = value.coerceIn(0f, 1f)
            )
        )
    }

    fun setEqualizerPreampDb(db: Float) {
        val current = AuraEqualizerBus.current
        applyAndSaveEqualizer(
            current.copy(
                enabled = true,
                preset = EqualizerPreset.CUSTOM,
                preampDb = db.coerceIn(-6f, 6f)
            )
        )
    }

    fun setEqualizerMonoAudio(enabled: Boolean) {
        applyAndSaveEqualizer(AuraEqualizerBus.current.copy(enabled = true, monoAudio = enabled))
    }

    fun setEqualizerStereoBalance(balance: Float) {
        applyAndSaveEqualizer(
            AuraEqualizerBus.current.copy(enabled = true, stereoBalance = balance.coerceIn(-1f, 1f))
        )
    }

    fun setEqualizerCrossfeed(enabled: Boolean) {
        applyAndSaveEqualizer(AuraEqualizerBus.current.copy(enabled = true, headphoneCrossfeed = enabled))
    }

    fun setEqualizerNightMode(enabled: Boolean) {
        applyAndSaveEqualizer(AuraEqualizerBus.current.copy(enabled = true, nightMode = enabled))
    }

    fun setEqualizerSoundCheck(enabled: Boolean) {
        applyAndSaveEqualizer(AuraEqualizerBus.current.copy(soundCheck = enabled))
    }

    fun setEqualizerChorusDepth(depth: Float) {
        applyAndSaveEqualizer(
            AuraEqualizerBus.current.copy(enabled = true, preset = EqualizerPreset.CUSTOM, chorusDepth = depth.coerceIn(0f, 1f))
        )
    }

    fun setEqualizerFlangerDepth(depth: Float) {
        applyAndSaveEqualizer(
            AuraEqualizerBus.current.copy(enabled = true, preset = EqualizerPreset.CUSTOM, flangerDepth = depth.coerceIn(0f, 1f))
        )
    }

    fun setEqualizerDistortionDrive(drive: Float) {
        applyAndSaveEqualizer(
            AuraEqualizerBus.current.copy(enabled = true, preset = EqualizerPreset.CUSTOM, distortionDrive = drive.coerceIn(0f, 1f))
        )
    }

    fun resetEqualizer() {
        applyAndSaveEqualizer(
            EqualizerSettings(
                enabled = AuraEqualizerBus.current.enabled,
                preset = EqualizerPreset.FLAT
            )
        )
        showToast("Equalizer reset to Flat")
    }

    fun dismissLocationPrompt() {
        appPreferences.hasPromptedLocation = true
        _showLocationPrompt.value = false
    }

    fun onLocationPermissionResult(granted: Boolean) {
        appPreferences.hasPromptedLocation = true
        _showLocationPrompt.value = false
        if (granted) {
            detectRegionViaLocation()
        } else {
            val fallback = _activeRegion.value
            showToast("Location declined — recommending ${fallback.flag} ${fallback.name}")
        }
    }

    fun detectRegionViaLocation() {
        if (_isDetectingRegion.value) return
        viewModelScope.launch {
            _isDetectingRegion.value = true
            try {
                val result = RegionDetector.detectRegionFromLocation(appContext)
                appPreferences.setSelectedRegionCode(result.region.code)
                _activeRegion.value = result.region
                youtubeService.activeRegion = result.region
                showToast(result.message)
                syncSeasonalEventsForRegion(result.region, forceRefresh = false)
                loadSoundCloudPlaylists(result.region, forceRefresh = false)
                loadHomeFeed(_homeState.value.selectedMood, result.region)
                refreshDaylistIfNeeded(force = true)
            } finally {
                _isDetectingRegion.value = false
            }
        }
    }

    fun selectRegion(region: MusicRegion) {
        appPreferences.hasPromptedLocation = true
        _showLocationPrompt.value = false
        appPreferences.setSelectedRegionCode(region.code)
        _activeRegion.value = region
        youtubeService.activeRegion = region
        showToast("Recommendations set to ${region.flag} ${region.name}")
        syncSeasonalEventsForRegion(region, forceRefresh = false)
        loadSoundCloudPlaylists(region, forceRefresh = false)
        loadHomeFeed(_homeState.value.selectedMood, region)
        refreshDaylistIfNeeded(force = true)
    }

    fun refreshAudioOutput() {
        audioOutputMonitor.refresh()
    }

    fun setMediaVolume(level: Int) {
        audioOutputMonitor.setMediaVolume(level)
    }

    fun toggleMediaMute() {
        audioOutputMonitor.toggleMediaMute()
    }

    fun setNotificationVolume(level: Int) {
        audioOutputMonitor.setNotificationVolume(level)
    }

    fun setAlarmVolume(level: Int) {
        audioOutputMonitor.setAlarmVolume(level)
    }

    fun openAudioOutputSwitcher(uiContext: Context) {
        audioOutputMonitor.refresh()
        audioOutputMonitor.openSystemOutputSwitcher(uiContext)
    }

    fun openBluetoothAudioSettings(uiContext: Context) {
        audioOutputMonitor.openBluetoothSettings(uiContext)
    }

    fun openSystemSoundSettings(uiContext: Context) {
        audioOutputMonitor.openSystemSoundSettings(uiContext)
    }

    // --- Cloud-Synced Firestore Flows with Synchronous Sign-Out Detach & Two-Tier Error Unwrapping ---

    private val _cloudSyncActive = MutableStateFlow(true)
    @Volatile private var sessionResourcesReleased = false

    @OptIn(ExperimentalCoroutinesApi::class)
    val userSettingsState: StateFlow<UiState<UserSettings>> = _cloudSyncActive
        .flatMapLatest { active ->
            if (!active) emptyFlow() else libraryRepo.observeUserSettings()
                .map<UserSettings, UiState<UserSettings>> { settings ->
                    youtubeService.customInstanceUrl = settings.customInstanceUrl
                    playerController.audioQuality = settings.preferredQuality
                    UiState.Success(settings)
                }
                .catch { error ->
                    val fsError = unwrapFirestoreErrorOrRethrow(error)
                    emit(UiState.Error(fsError.message ?: "Unable to sync user settings"))
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), UiState.Loading)

    @OptIn(ExperimentalCoroutinesApi::class)
    val likedSongsState: StateFlow<UiState<List<Track>>> = _cloudSyncActive
        .flatMapLatest { active ->
            if (!active) emptyFlow() else libraryRepo.observeLikedSongs()
                .map<List<Track>, UiState<List<Track>>> { UiState.Success(it) }
                .catch { error ->
                    val fsError = unwrapFirestoreErrorOrRethrow(error)
                    emit(UiState.Error(fsError.message ?: "Unable to sync liked songs"))
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), UiState.Loading)

    @OptIn(ExperimentalCoroutinesApi::class)
    val playlistsState: StateFlow<UiState<List<UserPlaylist>>> = _cloudSyncActive
        .flatMapLatest { active ->
            if (!active) emptyFlow() else libraryRepo.observePlaylists()
                .map<List<UserPlaylist>, UiState<List<UserPlaylist>>> { UiState.Success(it) }
                .catch { error ->
                    val fsError = unwrapFirestoreErrorOrRethrow(error)
                    emit(UiState.Error(fsError.message ?: "Unable to sync playlists"))
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), UiState.Loading)

    @OptIn(ExperimentalCoroutinesApi::class)
    val searchHistoryState: StateFlow<UiState<List<SearchHistoryEntry>>> = _cloudSyncActive
        .flatMapLatest { active ->
            if (!active) emptyFlow() else libraryRepo.observeSearchHistory()
                .map<List<SearchHistoryEntry>, UiState<List<SearchHistoryEntry>>> { UiState.Success(it) }
                .catch { error ->
                    val fsError = unwrapFirestoreErrorOrRethrow(error)
                    emit(UiState.Error(fsError.message ?: "Unable to sync search history"))
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), UiState.Loading)

    // --- Home & Search Discovery State ---

    private val _homeState = MutableStateFlow(HomeFeedState())
    val homeState: StateFlow<HomeFeedState> = _homeState.asStateFlow()

    private val _searchState = MutableStateFlow(SearchUiState())
    val searchState: StateFlow<SearchUiState> = _searchState.asStateFlow()

    private var homeJob: Job? = null
    private var hotTrendJob: Job? = null
    private var scPlaylistsJob: Job? = null
    private var scPlaylistDetailJob: Job? = null
    private var historyPicksJob: Job? = null
    private var searchJob: Job? = null
    private var suggestionJob: Job? = null
    private var instantSearchJob: Job? = null
    private var diversitySeed: Int = 0
    private var lastHomeBaseTracks: List<Track> = DemoCatalog.tracks
    private var historyRecommendedTracks: List<Track> = emptyList()
    private var lastHistoryRecommendationSeedId: String? = null

    init {
        val initialVisual = appPreferences.visualEffects.value
        playerController.fadeTransitionEnabled = initialVisual.fadeTransitionEnabled
        playerController.fadeDurationMs = initialVisual.fadeDurationMs
        playerController.aiCrossfadeEnabled = initialVisual.aiCrossfadeEnabled
        youtubeService.activeRegion = _activeRegion.value

        // Hydrate saved Studio Equalizer & AI Lossless Audio Upscaler settings immediately into live DSP buses
        AuraEqualizerBus.update(appPreferences.loadEqualizerSettings())
        com.example.player.AiLosslessUpscalerBus.update(
            com.example.player.AiLosslessUpscalerSettings(
                enabled = initialVisual.aiLosslessUpscaleEnabled,
                mode = initialVisual.aiLosslessMode
            )
        )

        // Hydrate SimpMusic v2.9 Secure DNS, Granular Quality, Auto-Skip & Listening Analytics
        val initialNet = v29Preferences.networkPrefs.value
        SecureDnsBus.configure(initialNet.secureDnsPreset, initialNet.customDnsUrl)
        NetworkQualityHelper.smallArtworkOnMobileData = initialNet.smallArtworkOnMobileData
        playerController.audioQuality = NetworkQualityHelper.effectiveStreamingQuality(appContext, initialNet)
        playerController.setAutoplayEnabled(appPreferences.autoplayEnabled)
        AuraPlaybackHost.bindUiCallbacks(
            token = this,
            onToast = ::showToast,
            onTrackChanged = ::onActiveTrackChanged,
            shouldAutoSkipTrack = { track ->
                val bl = v29Preferences.blocklist.value
                bl.isTrackBlocked(track) || (bl.skipDislikedSongs && bl.isTrackDisliked(track.id))
            },
            onListeningSessionRecorded = { track, listenedMs ->
                v29Preferences.recordListeningSession(track, listenedMs)
                _analyticsSnapshot.value = v29Preferences.computeAnalytics(_analyticsRange.value)
            },
            onToggleLikeCurrent = {
                playerController.state.value.currentTrack?.let(::toggleLike)
            }
        )
        // Re-hydrate lyrics immediately if re-attaching to a track already playing in background
        playerController.state.value.currentTrack?.let { activeTrack ->
            loadLyricsForTrack(activeTrack)
        }

        // Auto-switch per-output Equalizer profile at boot and whenever audio output device changes
        viewModelScope.launch {
            var lastDeviceKey: String? = null
            audioOutputMonitor.activeDevice.collect { dev ->
                val nextKey = "${dev.type.name}_${dev.name.trim().lowercase()}"
                if (nextKey != lastDeviceKey) {
                    val isInitial = lastDeviceKey == null
                    lastDeviceKey = nextKey
                    if (v29Preferences.perOutputEqEnabled.value) {
                        val savedForDevice = v29Preferences.loadEqProfileForOutput(nextKey)
                        if (savedForDevice != null) {
                            AuraEqualizerBus.update(savedForDevice)
                            if (!isInitial) {
                                showToast("EQ profile loaded for ${dev.name}")
                            }
                        }
                    }
                }
            }
        }

        // Hydrate persisted stream URL cache and hook auto-persistence + pre-warm NewPipe off main thread
        youtubeService.onStreamCacheUpdated = { snapshot ->
            appPreferences.savePersistedStreamUrls(snapshot)
        }
        viewModelScope.launch(Dispatchers.IO) {
            youtubeService.hydratePersistedStreamCache(appPreferences.loadPersistedStreamUrls())
            youtubeService.prewarmConnections()
            runCatching { com.example.data.NewPipeDownloaderImpl.ensureInitialized() }
        }

        // Hydrate Home feed immediately from disk cache off the main thread & stagger top audio head prefetch
        val startupRegionCode = _activeRegion.value.code
        viewModelScope.launch(Dispatchers.IO) {
            val cachedStartup = appPreferences.loadCachedHomeTracks(startupRegionCode, MoodCategory.ALL.name)
            if (cachedStartup.isNotEmpty()) {
                withContext(Dispatchers.Main) {
                    if (_homeState.value.quickPicks.isEmpty() && _homeState.value.trendingTracks.isEmpty()) {
                        applyHomeTracks(
                            mood = MoodCategory.ALL,
                            allTracks = cachedStartup,
                            activeInstance = "Cached",
                            usedFallback = false,
                            stillLoading = false
                        )
                    }
                }
                delay(2_200L)
                youtubeService.prefetchAudioStreams(
                    tracks = cachedStartup.take(3),
                    quality = playerController.audioQuality,
                    appContext = appContext,
                    audioBytePreCacheCount = 0,
                    headPreCacheCount = 2
                )
            }
        }

        // Hydrate listening history & analytics off the main thread, then seed personalized Quick Picks
        viewModelScope.launch(Dispatchers.IO) {
            val loadedHistory = appPreferences.loadListeningHistory()
            val shouldSeedQuickPicks = loadedHistory.isNotEmpty() && _listeningHistory.value.isEmpty()
            if (shouldSeedQuickPicks) {
                _listeningHistory.value = loadedHistory
            }
            val initialAnalytics = v29Preferences.computeAnalytics(_analyticsRange.value)
            _analyticsSnapshot.value = initialAnalytics
            if (shouldSeedQuickPicks) {
                withContext(Dispatchers.Main) {
                    refreshHistorySeededQuickPicks(force = true)
                }
            }
        }

        // Initialize calendar-aware Seasonal Hot Trends (Christmas / Tết / Top Streams)
        syncSeasonalEventsForRegion(_activeRegion.value, forceRefresh = false)
        loadSoundCloudPlaylists(_activeRegion.value, forceRefresh = false)

        if (RegionDetector.hasLocationPermission(appContext) && appPreferences.selectedRegionCode.value.isBlank()) {
            detectRegionViaLocation()
        } else {
            loadHomeFeed(MoodCategory.ALL, _activeRegion.value, forceRefresh = false)
        }

        // Initialize Dynamic Daylist for the current time window
        refreshDaylistIfNeeded(force = false)

        // Automatically check GitHub Releases for a newer build on launch without delaying startup
        if (appPreferences.autoCheckUpdates && initialGithubRepo.isNotBlank()) {
            viewModelScope.launch {
                delay(1200L)
                checkForAppUpdate(manual = false)
            }
        }
    }

    // --- App Updates (GitHub Releases) ---

    fun setAutoCheckUpdates(enabled: Boolean) {
        appPreferences.autoCheckUpdates = enabled
        _appUpdateState.update { it.copy(autoCheckEnabled = enabled) }
    }

    fun saveGithubUpdateRepo(rawRepo: String, checkNow: Boolean = false) {
        val trimmed = rawRepo.trim()
        if (trimmed.isEmpty()) {
            appPreferences.githubUpdateRepo = ""
            val fallback = AppUpdateService.normalizeRepoSlug(BuildConfig.DEFAULT_GITHUB_REPO)
            _appUpdateState.update {
                it.copy(
                    githubRepo = fallback,
                    status = if (fallback.isBlank()) AppUpdateStatus.NotConfigured else AppUpdateStatus.Idle
                )
            }
            if (checkNow && fallback.isNotBlank()) {
                checkForAppUpdate(manual = true)
            }
            return
        }

        val normalized = AppUpdateService.normalizeRepoSlug(trimmed)
        if (normalized.isBlank()) {
            showToast("Use format owner/repo or paste a GitHub repo link")
            return
        }
        appPreferences.githubUpdateRepo = normalized
        _appUpdateState.update { it.copy(githubRepo = normalized) }
        if (checkNow) {
            checkForAppUpdate(manual = true)
        }
    }

    fun checkForAppUpdate(manual: Boolean = true, repoOverride: String? = null) {
        val targetRaw = repoOverride ?: _appUpdateState.value.githubRepo
        val repoSlug = AppUpdateService.normalizeRepoSlug(targetRaw)

        if (repoOverride != null && repoSlug.isNotBlank()) {
            appPreferences.githubUpdateRepo = repoSlug
            _appUpdateState.update { it.copy(githubRepo = repoSlug) }
        }

        if (repoSlug.isBlank()) {
            _appUpdateState.update {
                it.copy(status = AppUpdateStatus.NotConfigured, showPromptDialog = false)
            }
            if (manual) {
                showToast("Enter your GitHub repository (owner/repo) in Settings first")
            }
            return
        }

        updateCheckJob?.cancel()
        _appUpdateState.update { it.copy(status = AppUpdateStatus.Checking) }
        updateCheckJob = viewModelScope.launch {
            val result = appUpdateService.checkLatestRelease(
                rawRepo = repoSlug,
                currentVersionName = BuildConfig.VERSION_NAME,
                currentBuildTimeMs = BuildConfig.BUILD_TIME_MS
            )
            appPreferences.lastUpdateCheckTimeMs = System.currentTimeMillis()
            when (result) {
                is AppUpdateCheckResult.UpdateAvailable -> {
                    val skipped = appPreferences.skippedUpdateSignature == result.info.releaseSignature
                    val shouldPrompt = manual || !skipped
                    _appUpdateState.update {
                        it.copy(
                            status = AppUpdateStatus.Available(result.info),
                            showPromptDialog = shouldPrompt
                        )
                    }
                }
                is AppUpdateCheckResult.UpToDate -> {
                    _appUpdateState.update {
                        it.copy(
                            status = AppUpdateStatus.UpToDate(result.latestTag),
                            showPromptDialog = false
                        )
                    }
                    if (manual) {
                        showToast("AuraMusic is up to date (v${BuildConfig.VERSION_NAME})")
                    }
                }
                AppUpdateCheckResult.NotConfigured -> {
                    _appUpdateState.update {
                        it.copy(status = AppUpdateStatus.NotConfigured, showPromptDialog = false)
                    }
                }
                is AppUpdateCheckResult.Error -> {
                    _appUpdateState.update {
                        it.copy(status = AppUpdateStatus.Error(result.message), showPromptDialog = false)
                    }
                    if (manual) {
                        showToast("Update check failed: ${result.message}")
                    }
                }
            }
        }
    }

    fun openUpdateDialog() {
        if (_appUpdateState.value.status is AppUpdateStatus.Available) {
            _appUpdateState.update { it.copy(showPromptDialog = true) }
        }
    }

    fun dismissUpdatePrompt() {
        _appUpdateState.update { it.copy(showPromptDialog = false) }
    }

    fun skipCurrentUpdateVersion() {
        val info = (_appUpdateState.value.status as? AppUpdateStatus.Available)?.info ?: return
        appPreferences.skippedUpdateSignature = info.releaseSignature
        _appUpdateState.update { it.copy(showPromptDialog = false) }
        showToast("Skipped this build — you can still update anytime in Settings")
    }

    fun launchUpdateDownload(uiContext: Context, openReleasePageOnly: Boolean = false) {
        val info = (_appUpdateState.value.status as? AppUpdateStatus.Available)?.info ?: return
        val targetUrl = if (openReleasePageOnly) info.releasePageUrl else info.primaryActionUrl
        val launched = AppUpdateService.openUpdateLink(uiContext, targetUrl)
        _appUpdateState.update { it.copy(showPromptDialog = false) }
        if (launched) {
            val label = if (openReleasePageOnly) "GitHub Releases" else (info.apkAssetName ?: info.versionLabel)
            showToast("Opening $label…")
        } else {
            showToast("Could not open browser for update link")
        }
    }

    fun showToast(message: String) {
        toastJob?.cancel()
        _toastMessage.value = message
        toastJob = viewModelScope.launch {
            delay(3400L)
            _toastMessage.value = null
        }
    }

    fun dismissToast() {
        toastJob?.cancel()
        _toastMessage.value = null
    }

    // --- Home Discovery & Seasonal Hot Trends ---

    private fun syncSeasonalEventsForRegion(region: MusicRegion, forceRefresh: Boolean) {
        val events = SeasonalTrendEngine.activeSeasonalEvents(region)
        val currentType = _homeState.value.selectedSeasonalEvent?.type
        val selected = events.firstOrNull { it.type == currentType } ?: events.first()
        _homeState.update {
            it.copy(
                seasonalEvents = events,
                selectedSeasonalEvent = selected
            )
        }
        loadHotTrends(selected, region, forceRefresh = forceRefresh)
    }

    fun selectSeasonalEvent(event: SeasonalEventInfo) {
        if (_homeState.value.selectedSeasonalEvent?.type == event.type &&
            _homeState.value.hotTrendTracks.isNotEmpty() &&
            !_homeState.value.isLoadingHotTrend
        ) {
            return
        }
        _homeState.update { it.copy(selectedSeasonalEvent = event) }
        loadHotTrends(event, _activeRegion.value, forceRefresh = false)
    }

    private fun loadHotTrends(
        event: SeasonalEventInfo,
        region: MusicRegion = _activeRegion.value,
        forceRefresh: Boolean = false
    ) {
        hotTrendJob?.cancel()
        if (!forceRefresh) {
            val cached = youtubeService.getCachedSeasonalHotTrends(event.type, region)
            if (cached != null && cached.tracks.isNotEmpty()) {
                _homeState.update {
                    it.copy(
                        selectedSeasonalEvent = event,
                        hotTrendTracks = cached.tracks,
                        isLoadingHotTrend = false
                    )
                }
                return
            }
        }
        _homeState.update { it.copy(selectedSeasonalEvent = event, isLoadingHotTrend = true) }
        hotTrendJob = viewModelScope.launch {
            val result = youtubeService.fetchSeasonalHotTrends(
                event = event,
                region = region,
                forceRefresh = forceRefresh
            )
            _homeState.update {
                it.copy(
                    selectedSeasonalEvent = event,
                    hotTrendTracks = result.tracks,
                    isLoadingHotTrend = false
                )
            }
            if (!result.usedFallback && result.tracks.isNotEmpty()) {
                viewModelScope.launch(Dispatchers.IO) {
                    youtubeService.prefetchAudioStreams(
                        tracks = result.tracks.take(6),
                        quality = playerController.audioQuality,
                        appContext = appContext,
                        audioBytePreCacheCount = 0,
                        headPreCacheCount = 2
                    )
                }
            }
        }
    }

    fun selectMood(mood: MoodCategory) {
        if (_homeState.value.selectedMood == mood && !_homeState.value.isLoading) return
        loadHomeFeed(mood, _activeRegion.value, forceRefresh = false)
    }

    fun refreshHomeFeed() {
        diversitySeed++
        loadHomeFeed(_homeState.value.selectedMood, _activeRegion.value, forceRefresh = true)
        _homeState.value.selectedSeasonalEvent?.let { activeEvent ->
            loadHotTrends(activeEvent, _activeRegion.value, forceRefresh = true)
        }
        loadSoundCloudPlaylists(_activeRegion.value, forceRefresh = true)
        if (_listeningHistory.value.isNotEmpty()) {
            refreshHistorySeededQuickPicks(force = true)
        }
    }

    // --- Curated Popular SoundCloud Playlists ---

    private fun loadSoundCloudPlaylists(
        region: MusicRegion = _activeRegion.value,
        forceRefresh: Boolean = false
    ) {
        scPlaylistsJob?.cancel()
        if (!forceRefresh) {
            val cached = youtubeService.getCachedSoundCloudPlaylists(region)
            if (!cached.isNullOrEmpty()) {
                _homeState.update {
                    it.copy(
                        soundCloudPlaylists = cached,
                        isLoadingSoundCloudPlaylists = false
                    )
                }
                return
            }
        }
        _homeState.update { it.copy(isLoadingSoundCloudPlaylists = true) }
        scPlaylistsJob = viewModelScope.launch {
            val playlists = youtubeService.fetchPopularSoundCloudPlaylists(
                region = region,
                forceRefresh = forceRefresh
            )
            _homeState.update { state ->
                state.copy(
                    soundCloudPlaylists = if (playlists.isNotEmpty()) playlists else state.soundCloudPlaylists,
                    isLoadingSoundCloudPlaylists = false
                )
            }
        }
    }

    fun openSoundCloudPlaylist(playlist: CuratedSoundCloudPlaylist) {
        scPlaylistDetailJob?.cancel()
        val cachedTracks = youtubeService.getCachedSoundCloudPlaylistTracks(playlist.playlistUrl)
        if (!cachedTracks.isNullOrEmpty()) {
            _homeState.update {
                it.copy(
                    selectedSoundCloudPlaylist = playlist,
                    selectedSoundCloudTracks = cachedTracks,
                    isLoadingSelectedSoundCloudTracks = false
                )
            }
            return
        }
        _homeState.update {
            it.copy(
                selectedSoundCloudPlaylist = playlist,
                selectedSoundCloudTracks = emptyList(),
                isLoadingSelectedSoundCloudTracks = true
            )
        }
        scPlaylistDetailJob = viewModelScope.launch {
            val tracks = youtubeService.fetchSoundCloudPlaylistTracks(playlist.playlistUrl)
            _homeState.update { state ->
                if (state.selectedSoundCloudPlaylist?.id == playlist.id) {
                    state.copy(
                        selectedSoundCloudTracks = tracks,
                        isLoadingSelectedSoundCloudTracks = false
                    )
                } else {
                    state
                }
            }
        }
    }

    fun closeSoundCloudPlaylist() {
        scPlaylistDetailJob?.cancel()
        _homeState.update {
            it.copy(
                selectedSoundCloudPlaylist = null,
                selectedSoundCloudTracks = emptyList(),
                isLoadingSelectedSoundCloudTracks = false
            )
        }
    }

    fun playSoundCloudPlaylistNow(playlist: CuratedSoundCloudPlaylist) {
        val currentState = _homeState.value
        val readyTracks = when {
            currentState.selectedSoundCloudPlaylist?.id == playlist.id && currentState.selectedSoundCloudTracks.isNotEmpty() ->
                currentState.selectedSoundCloudTracks
            else -> youtubeService.getCachedSoundCloudPlaylistTracks(playlist.playlistUrl).orEmpty()
        }
        if (readyTracks.isNotEmpty()) {
            playerController.playTrack(readyTracks.first(), readyTracks, QueueContext.DISCOVERY)
            return
        }
        showToast("Đang tải playlist ${playlist.title}…")
        viewModelScope.launch {
            val tracks = youtubeService.fetchSoundCloudPlaylistTracks(playlist.playlistUrl)
            if (tracks.isNotEmpty()) {
                _homeState.update { state ->
                    if (state.selectedSoundCloudPlaylist?.id == playlist.id) {
                        state.copy(
                            selectedSoundCloudTracks = tracks,
                            isLoadingSelectedSoundCloudTracks = false
                        )
                    } else {
                        state
                    }
                }
                playerController.playTrack(tracks.first(), tracks, QueueContext.DISCOVERY)
            } else {
                showToast("Không thể tải bài hát từ SoundCloud lúc này")
            }
        }
    }

    fun saveSoundCloudPlaylistToLibrary(
        playlist: CuratedSoundCloudPlaylist,
        tracks: List<Track>,
        savedToastTemplate: String? = null
    ) {
        if (tracks.isEmpty()) return
        val desc = "SoundCloud · ${playlist.curator}"
        viewModelScope.launch {
            libraryRepo.createPlaylist(
                name = playlist.title,
                description = desc,
                initialTrack = tracks.first()
            ).onSuccess { newId ->
                if (tracks.size > 1) {
                    val created = UserPlaylist(
                        id = newId,
                        name = playlist.title,
                        description = desc,
                        coverUrl = playlist.thumbnailUrl.ifBlank { tracks.first().thumbnailUrl },
                        tracks = listOf(tracks.first())
                    )
                    libraryRepo.updatePlaylistTracks(created, tracks)
                }
                val msg = if (!savedToastTemplate.isNullOrBlank()) {
                    savedToastTemplate.format(playlist.title)
                } else {
                    "Đã lưu \"${playlist.title}\" vào Thư viện"
                }
                showToast(msg)
            }.onFailure {
                showToast("Could not save playlist")
            }
        }
    }

    fun clearListeningHistory() {
        _listeningHistory.value = emptyList()
        historyRecommendedTracks = emptyList()
        lastHistoryRecommendationSeedId = null
        historyPicksJob?.cancel()
        viewModelScope.launch(Dispatchers.IO) {
            appPreferences.clearListeningHistory()
        }
        rebuildCurrentQuickPicks()
        showToast("Đã xoá lịch sử nghe")
    }

    fun switchAppMode(targetMode: AppExperienceMode) {
        if (_appMode.value == targetMode && !_modeIntroState.value.isVisible) return
        modeSwitchJob?.cancel()

        // Pause active music & discovery preview cleanly before entering the new stage
        playerController.pauseIfPlaying()
        discoveryPreviewPlayer.stopPreview()

        val nextTrigger = _modeIntroState.value.triggerId + 1
        _modeIntroState.value = ModeIntroState(
            isVisible = true,
            targetMode = targetMode,
            triggerId = nextTrigger
        )

        modeSwitchJob = viewModelScope.launch {
            // Swap mode cleanly at peak neon spotlight bloom (~440ms)
            delay(440L)
            _appMode.value = targetMode
            _karaokeStageState.update { it.copy(isTapSyncMode = false, isFindingBeat = false) }

            if (targetMode == AppExperienceMode.MUSIC) {
                KaraokeVocalRemoverBus.setEnabled(false)
                playerController.setVideoPlaybackEnabled(enabled = false, reloadCurrentIfYouTube = false)
                _searchState.update {
                    it.copy(
                        beatPriorityOnly = false,
                        karaokeSearchSource = KaraokeSearchSource.STUDIO_SYNC
                    )
                }
            } else {
                val activeTrack = playerState.value.currentTrack
                if (activeTrack != null && !activeTrack.isKaraokeBeat) {
                    KaraokeVocalRemoverBus.setMode(VocalRemoverMode.STANDARD_CUT)
                } else {
                    KaraokeVocalRemoverBus.setEnabled(false)
                }
                _searchState.update {
                    it.copy(
                        beatPriorityOnly = false,
                        karaokeSearchSource = KaraokeSearchSource.STUDIO_SYNC
                    )
                }
            }

            loadHomeFeed(MoodCategory.ALL, _activeRegion.value, forceRefresh = false)

            // Hold neon stage outro smoothly to complete ~1.42s cinematic transition
            delay(980L)
            _modeIntroState.update { state ->
                if (state.triggerId == nextTrigger) state.copy(isVisible = false) else state
            }
        }
    }

    private var lyricOffsetJob: Job? = null

    private fun onActiveTrackChanged(track: Track) {
        _karaokeStageState.update {
            it.copy(
                lyricOffsetMs = 0L,
                isFindingBeat = false,
                isTapSyncMode = false
            )
        }
        lyricOffsetJob?.cancel()
        lyricOffsetJob = viewModelScope.launch(Dispatchers.IO) {
            val savedOffsetMs = appPreferences.loadLyricOffsetMs(track.id)
            if (savedOffsetMs != 0L && playerState.value.currentTrack?.id == track.id) {
                _karaokeStageState.update { it.copy(lyricOffsetMs = savedOffsetMs) }
            }
        }
        if (_appMode.value == AppExperienceMode.KARAOKE) {
            if (track.isKaraokeBeat) {
                KaraokeVocalRemoverBus.setEnabled(false)
            } else {
                val currentMode = KaraokeVocalRemoverBus.current.mode
                KaraokeVocalRemoverBus.setMode(currentMode)
            }
        } else {
            if (KaraokeVocalRemoverBus.current.enabled) {
                KaraokeVocalRemoverBus.setEnabled(false)
            }
        }
        loadLyricsForTrack(track)
        recordListeningHistory(track)
    }

    private fun recordListeningHistory(track: Track) {
        if (track.sourceType == TrackSource.DEMO || track.id.isBlank()) return
        val now = System.currentTimeMillis()
        val updated = buildList<ListeningHistoryEntry> {
            val existing = _listeningHistory.value.firstOrNull { it.track.id == track.id }
            add(
                ListeningHistoryEntry(
                    track = track,
                    playCount = (existing?.playCount ?: 0) + 1,
                    lastPlayedAtMs = now
                )
            )
            _listeningHistory.value.forEach { entry ->
                if (entry.track.id != track.id && size < 50) {
                    add(entry)
                }
            }
        }
        _listeningHistory.value = updated
        viewModelScope.launch(Dispatchers.IO) {
            appPreferences.saveListeningHistory(updated)
        }
        rebuildCurrentQuickPicks()
        refreshHistorySeededQuickPicks(force = false)
    }

    private fun refreshHistorySeededQuickPicks(force: Boolean) {
        val history = _listeningHistory.value
        val seedEntries = history
            .filter { it.track.sourceType == TrackSource.PIPED || it.track.sourceType == TrackSource.SOUNDCLOUD }
            .take(3)
        val primarySeed = seedEntries.firstOrNull()?.track ?: return
        if (!force && primarySeed.id == lastHistoryRecommendationSeedId && historyRecommendedTracks.isNotEmpty()) {
            return
        }
        lastHistoryRecommendationSeedId = primarySeed.id
        historyPicksJob?.cancel()
        historyPicksJob = viewModelScope.launch(Dispatchers.IO) {
            // Yield strictly to active audio stream extraction & initial ExoPlayer buffering!
            if (!force) {
                delay(3_200L)
                AuraMediaCache.yieldForPrimaryPlaybackIfNeeded()
            }
            val excludeIds = history.take(12).map { it.track.id }.toSet()
            val seedsToQuery = seedEntries.take(2)
            val gathered = mutableListOf<Track>()
            for (entry in seedsToQuery) {
                AuraMediaCache.yieldForPrimaryPlaybackIfNeeded()
                val related = runCatching {
                    youtubeService.fetchRelatedTracks(
                        seedTrack = entry.track,
                        excludeIds = excludeIds + gathered.map { it.id },
                        forceRefresh = force
                    )
                }.getOrDefault(emptyList())
                gathered.addAll(related.take(5).map { it.copy(vibeBadge = "Hợp gu nghe") })
            }
            if (gathered.isNotEmpty()) {
                withContext(Dispatchers.Main) {
                    historyRecommendedTracks = gathered.distinctBy { it.id }
                    rebuildCurrentQuickPicks()
                }
            }
        }
    }

    private fun buildPersonalizedQuickPicks(
        mood: MoodCategory,
        baseTracks: List<Track>
    ): Pair<List<Track>, Boolean> {
        val history = _listeningHistory.value
        if (mood != MoodCategory.ALL || history.isEmpty()) {
            return baseTracks.take(6) to false
        }

        val picks = ArrayList<Track>(6)
        val seenIds = HashSet<String>()
        val seenArtists = HashSet<String>()

        fun tryAdd(candidate: Track, allowSameArtist: Boolean = false): Boolean {
            if (picks.size >= 6) return false
            if (candidate.id in seenIds) return false
            val artistKey = candidate.artist.trim().lowercase()
            if (!allowSameArtist && artistKey.isNotEmpty() && artistKey in seenArtists) return false
            seenIds.add(candidate.id)
            if (artistKey.isNotEmpty()) seenArtists.add(artistKey)
            picks.add(candidate)
            return true
        }

        // 1. Up to 2 favorite / recently replayed tracks from listening history
        val historyRanked = history.sortedWith(
            compareByDescending<ListeningHistoryEntry> { it.playCount.coerceAtMost(5) * 3 + if (System.currentTimeMillis() - it.lastPlayedAtMs < 6 * 3600_000L) 4 else 0 }
                .thenByDescending { it.lastPlayedAtMs }
        )
        var addedFromHistory = 0
        for (entry in historyRanked) {
            if (addedFromHistory >= 2) break
            if (tryAdd(entry.track.copy(vibeBadge = "Nghe gần đây"))) {
                addedFromHistory++
            }
        }

        // 2. Up to 3 fresh taste-matched tracks recommended from the user's listening history
        var addedFromRelated = 0
        for (rec in historyRecommendedTracks) {
            if (addedFromRelated >= 3) break
            if (tryAdd(rec)) {
                addedFromRelated++
            }
        }

        // 3. Fill remaining slots up to 6 with diverse discovery tracks
        for (track in baseTracks) {
            if (picks.size >= 6) break
            tryAdd(track)
        }
        if (picks.size < 6) {
            for (track in baseTracks) {
                if (picks.size >= 6) break
                tryAdd(track, allowSameArtist = true)
            }
        }
        return picks to true
    }

    private fun rebuildCurrentQuickPicks() {
        val current = _homeState.value
        val (picks, personalized) = buildPersonalizedQuickPicks(current.selectedMood, lastHomeBaseTracks)
        _homeState.update {
            it.copy(
                quickPicks = picks,
                isQuickPicksPersonalized = personalized
            )
        }
    }

    private fun applyHomeTracks(
        mood: MoodCategory,
        allTracks: List<Track>,
        activeInstance: String?,
        usedFallback: Boolean,
        stillLoading: Boolean
    ) {
        val bl = v29Preferences.blocklist.value
        val filteredAll = allTracks.filterNot { bl.isTrackBlocked(it) }.ifEmpty { allTracks }
        if (mood == MoodCategory.ALL && filteredAll.isNotEmpty()) {
            lastHomeBaseTracks = filteredAll
        }
        val (quickPicks, isPersonalized) = buildPersonalizedQuickPicks(mood, filteredAll)
        val quickPickIds = quickPicks.map { it.id }.toSet()
        val remaining = filteredAll.filterNot { it.id in quickPickIds }
        val trending = if (remaining.size >= 6) remaining + filteredAll.filter { it.id in quickPickIds } else filteredAll
        _homeState.update {
            it.copy(
                selectedMood = mood,
                quickPicks = quickPicks,
                isQuickPicksPersonalized = isPersonalized,
                trendingTracks = trending,
                isLoading = stillLoading,
                activeInstance = activeInstance,
                isFallbackMode = usedFallback
            )
        }
    }

    private fun loadHomeFeed(
        mood: MoodCategory,
        region: MusicRegion = _activeRegion.value,
        forceRefresh: Boolean = false
    ) {
        homeJob?.cancel()

        val isKaraoke = _appMode.value == AppExperienceMode.KARAOKE
        val diskMoodKey = if (isKaraoke) "${mood.name}_KARAOKE" else mood.name

        // 1. Instant 0ms in-memory cache hit when switching mood chips
        if (!forceRefresh) {
            val memCached = youtubeService.getCachedHomeFeed(mood, region, karaokeMode = isKaraoke)
            if (memCached != null && memCached.tracks.isNotEmpty()) {
                applyHomeTracks(mood, memCached.tracks, memCached.activeInstance, memCached.usedFallback, stillLoading = false)
                viewModelScope.launch(Dispatchers.IO) {
                    youtubeService.prefetchAudioStreams(
                        tracks = memCached.tracks.take(5),
                        quality = playerController.audioQuality,
                        appContext = appContext,
                        audioBytePreCacheCount = 0,
                        headPreCacheCount = 1
                    )
                }
                return
            }

            // 2. Instant disk cache hydration while live network refresh runs quietly
            val diskCached = appPreferences.loadCachedHomeTracks(region.code, diskMoodKey)
            if (diskCached.isNotEmpty()) {
                applyHomeTracks(mood, diskCached, activeInstance = "Cached", usedFallback = false, stillLoading = false)
                viewModelScope.launch(Dispatchers.IO) {
                    youtubeService.prefetchAudioStreams(
                        tracks = diskCached.take(4),
                        quality = playerController.audioQuality,
                        appContext = appContext,
                        audioBytePreCacheCount = 0,
                        headPreCacheCount = 1
                    )
                }
            } else {
                _homeState.update { it.copy(selectedMood = mood, isLoading = true) }
            }
        } else {
            _homeState.update { it.copy(selectedMood = mood, isLoading = true) }
        }

        val currentSeed = diversitySeed
        homeJob = viewModelScope.launch {
            var prefetchedInitial = false
            val result = youtubeService.fetchHomeFeed(
                mood = mood,
                region = region,
                forceRefresh = forceRefresh,
                diversitySeed = currentSeed,
                karaokeMode = isKaraoke,
                onPartialResult = { partial ->
                    if (partial.tracks.isNotEmpty()) {
                        applyHomeTracks(
                            mood = mood,
                            allTracks = partial.tracks,
                            activeInstance = partial.activeInstance,
                            usedFallback = false,
                            stillLoading = false
                        )
                        if (!prefetchedInitial) {
                            prefetchedInitial = true
                            viewModelScope.launch(Dispatchers.IO) {
                                youtubeService.prefetchAudioStreams(
                                    tracks = partial.tracks.take(5),
                                    quality = playerController.audioQuality,
                                    appContext = appContext,
                                    audioBytePreCacheCount = 0,
                                    headPreCacheCount = 1
                                )
                            }
                        }
                    }
                }
            )

            applyHomeTracks(
                mood = mood,
                allTracks = result.tracks,
                activeInstance = result.activeInstance,
                usedFallback = result.usedFallback,
                stillLoading = false
            )

            if (!result.usedFallback && result.tracks.isNotEmpty()) {
                viewModelScope.launch(Dispatchers.IO) {
                    appPreferences.saveCachedHomeTracks(region.code, diskMoodKey, result.tracks)
                    if (!prefetchedInitial) {
                        youtubeService.prefetchAudioStreams(
                            tracks = result.tracks.take(5),
                            quality = playerController.audioQuality,
                            appContext = appContext,
                            audioBytePreCacheCount = 0,
                            headPreCacheCount = 1
                        )
                    }
                }
            }

            if (result.usedFallback && !result.notice.isNullOrBlank()) {
                showToast(result.notice)
            }
        }
    }

    // --- Live Predictive Search ---

    fun updateSearchQuery(query: String) {
        val trimmed = query.trim()
        suggestionJob?.cancel()
        instantSearchJob?.cancel()
        searchJob?.cancel()

        if (trimmed.isEmpty()) {
            _searchState.update {
                it.copy(
                    query = query,
                    suggestions = emptyList(),
                    instantTracks = emptyList(),
                    isPredicting = false,
                    results = emptyList(),
                    hasSearched = false,
                    isSearching = false
                )
            }
            return
        }

        // Stage 0 (0ms): Local search history + Listening History matches (accent-insensitive, prefix-first)
        val normTrimmed = YouTubeMusicService.normalizeSearchText(trimmed)
        val searchHistoryMatches = (searchHistoryState.value as? UiState.Success)?.data
            ?.map { it.query }
            ?.filter { candidate ->
                val normCand = YouTubeMusicService.normalizeSearchText(candidate)
                normTrimmed.isNotEmpty() && normCand.contains(normTrimmed) && normCand != normTrimmed
            }
            ?.sortedBy { candidate ->
                val normCand = YouTubeMusicService.normalizeSearchText(candidate)
                if (normCand.startsWith(normTrimmed)) 0 else 1
            }
            ?.take(2)
            .orEmpty()
        val listeningHistoryMatches = _listeningHistory.value
            .mapNotNull { entry ->
                val normTitle = YouTubeMusicService.normalizeSearchText(entry.track.title)
                val normArtist = YouTubeMusicService.normalizeSearchText(entry.track.artist)
                when {
                    normTrimmed.isNotEmpty() && normTitle.contains(normTrimmed) -> entry.track.title
                    normTrimmed.isNotEmpty() && normArtist.contains(normTrimmed) -> entry.track.artist
                    else -> null
                }
            }
            .distinctBy { YouTubeMusicService.normalizeSearchText(it) }
            .filterNot { YouTubeMusicService.normalizeSearchText(it) == normTrimmed }
            .sortedBy { candidate ->
                val normCand = YouTubeMusicService.normalizeSearchText(candidate)
                if (normCand.startsWith(normTrimmed)) 0 else 1
            }
            .take(2)
        val localHistoryMatches = (searchHistoryMatches + listeningHistoryMatches)
            .distinctBy { YouTubeMusicService.normalizeSearchText(it) }
            .take(3)

        val activeRegionSnapshot = _activeRegion.value
        val seasonalSpotlightHints = com.example.data.SeasonalTrendEngine
            .matchingSeasonalSpotlights(trimmed, activeRegionSnapshot)
            .map { it.displaySuggestion }
            .filterNot { YouTubeMusicService.normalizeSearchText(it) == normTrimmed }
        val instantSuggestions = buildList<String> {
            seasonalSpotlightHints.forEach { if (none { ex -> YouTubeMusicService.normalizeSearchText(ex) == YouTubeMusicService.normalizeSearchText(it) }) add(it) }
            localHistoryMatches.forEach { if (none { ex -> YouTubeMusicService.normalizeSearchText(ex) == YouTubeMusicService.normalizeSearchText(it) }) add(it) }
        }.take(5)

        _searchState.update {
            it.copy(
                query = query,
                suggestions = instantSuggestions.ifEmpty {
                    it.suggestions.filter { s ->
                        normTrimmed.isNotEmpty() && YouTubeMusicService.normalizeSearchText(s).contains(normTrimmed)
                    }
                },
                hasSearched = false,
                isSearching = false,
                isPredicting = true
            )
        }

        // Stage 1 (150ms debounce): Location-aware YouTube Suggest predictive autocomplete keywords
        suggestionJob = viewModelScope.launch {
            delay(150L)
            val remote = youtubeService.fetchSearchSuggestions(trimmed, activeRegionSnapshot)
            if (_searchState.value.query.trim() != trimmed) return@launch
            val merged = buildList<String> {
                seasonalSpotlightHints.forEach { if (none { ex -> YouTubeMusicService.normalizeSearchText(ex) == YouTubeMusicService.normalizeSearchText(it) }) add(it) }
                localHistoryMatches.forEach { if (none { ex -> YouTubeMusicService.normalizeSearchText(ex) == YouTubeMusicService.normalizeSearchText(it) }) add(it) }
                remote.forEach { if (none { ex -> YouTubeMusicService.normalizeSearchText(ex) == YouTubeMusicService.normalizeSearchText(it) }) add(it) }
            }.take(7)
            _searchState.update {
                it.copy(
                    suggestions = merged,
                    isPredicting = if (trimmed.length < 2) false else it.isPredicting
                )
            }
        }

        // Stage 2 (320ms debounce): Region-prioritized instant live track previews while typing
        if (trimmed.length >= 2) {
            instantSearchJob = viewModelScope.launch {
                delay(320L)
                if (_searchState.value.query.trim() != trimmed) return@launch
                val isKaraoke = _appMode.value == AppExperienceMode.KARAOKE
                val useYoutubeKaraoke = isKaraoke &&
                    _searchState.value.karaokeSearchSource == KaraokeSearchSource.YOUTUBE_KARAOKE
                val useYoutubeVideo = isKaraoke &&
                    _searchState.value.karaokeSearchSource == KaraokeSearchSource.YOUTUBE_VIDEO
                val activeFilter = _searchState.value.searchFilter
                val preview = youtubeService.searchMusic(
                    query = trimmed,
                    region = activeRegionSnapshot,
                    prioritizeKaraokeBeat = useYoutubeKaraoke,
                    youtubeVideoMode = useYoutubeVideo,
                    searchFilter = activeFilter,
                    onPartialResult = { partial ->
                        if (_searchState.value.query.trim() == trimmed && !_searchState.value.hasSearched) {
                            val topInstant = partial.tracks.take(6)
                            _searchState.update {
                                it.copy(
                                    instantTracks = topInstant,
                                    isPredicting = false
                                )
                            }
                            if (topInstant.isNotEmpty()) {
                                viewModelScope.launch(Dispatchers.IO) {
                                    youtubeService.prefetchAudioStreams(
                                        tracks = topInstant.take(2),
                                        quality = playerController.audioQuality,
                                        appContext = appContext,
                                        audioBytePreCacheCount = 0,
                                        headPreCacheCount = 0
                                    )
                                }
                            }
                        }
                    }
                )
                if (_searchState.value.query.trim() == trimmed && !_searchState.value.hasSearched) {
                    val topInstant = preview.tracks.take(6)
                    _searchState.update {
                        it.copy(
                            instantTracks = topInstant,
                            isPredicting = false
                        )
                    }
                    if (topInstant.isNotEmpty()) {
                        viewModelScope.launch(Dispatchers.IO) {
                            youtubeService.prefetchAudioStreams(
                                tracks = topInstant.take(2),
                                quality = playerController.audioQuality,
                                appContext = appContext,
                                audioBytePreCacheCount = 0,
                                headPreCacheCount = 0
                            )
                        }
                    }
                }
            }
        }
    }

    fun applySuggestionText(term: String) {
        updateSearchQuery(term)
    }

    fun setSearchFilter(filter: com.example.model.SearchFilterTab) {
        if (_searchState.value.searchFilter == filter) return
        val currentQuery = _searchState.value.query.trim()
        val hadSearched = _searchState.value.hasSearched
        _searchState.update { it.copy(searchFilter = filter) }
        if (currentQuery.isNotEmpty()) {
            if (hadSearched) {
                submitSearch(currentQuery)
            } else {
                updateSearchQuery(currentQuery)
            }
        }
    }

    fun submitSearch(queryOverride: String? = null) {
        val q = (queryOverride ?: _searchState.value.query).trim()
        if (q.isEmpty()) return
        val activeRegionSnapshot = _activeRegion.value
        val activeFilter = _searchState.value.searchFilter
        suggestionJob?.cancel()
        instantSearchJob?.cancel()
        _searchState.update {
            it.copy(
                query = q,
                suggestions = emptyList(),
                isPredicting = false,
                isSearching = true,
                hasSearched = true
            )
        }
        viewModelScope.launch {
            libraryRepo.recordSearchQuery(q)
        }
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            var prefetched = false
            val isKaraoke = _appMode.value == AppExperienceMode.KARAOKE
            val useYoutubeKaraoke = isKaraoke &&
                _searchState.value.karaokeSearchSource == KaraokeSearchSource.YOUTUBE_KARAOKE
            val useYoutubeVideo = isKaraoke &&
                _searchState.value.karaokeSearchSource == KaraokeSearchSource.YOUTUBE_VIDEO
            val result = youtubeService.searchMusic(
                query = q,
                region = activeRegionSnapshot,
                prioritizeKaraokeBeat = useYoutubeKaraoke,
                youtubeVideoMode = useYoutubeVideo,
                searchFilter = activeFilter,
                onPartialResult = { partial ->
                    if (partial.tracks.isNotEmpty()) {
                        _searchState.update {
                            it.copy(
                                results = partial.tracks,
                                isSearching = false,
                                hasSearched = true,
                                activeInstance = partial.activeInstance
                            )
                        }
                        if (!prefetched) {
                            prefetched = true
                            viewModelScope.launch(Dispatchers.IO) {
                                youtubeService.prefetchAudioStreams(
                                    tracks = partial.tracks.take(4),
                                    quality = playerController.audioQuality,
                                    appContext = appContext,
                                    audioBytePreCacheCount = 0,
                                    headPreCacheCount = 1
                                )
                            }
                        }
                    }
                }
            )
            _searchState.update {
                it.copy(
                    results = result.tracks,
                    isSearching = false,
                    hasSearched = true,
                    activeInstance = result.activeInstance
                )
            }
            if (!result.usedFallback && result.tracks.isNotEmpty() && !prefetched) {
                viewModelScope.launch(Dispatchers.IO) {
                    youtubeService.prefetchAudioStreams(
                        tracks = result.tracks.take(4),
                        quality = playerController.audioQuality,
                        appContext = appContext,
                        audioBytePreCacheCount = 0,
                        headPreCacheCount = 1
                    )
                }
            }
            if (result.usedFallback && !result.notice.isNullOrBlank()) {
                showToast(result.notice)
            }
        }
    }

    fun deleteSearchHistoryEntry(entryId: String) {
        viewModelScope.launch {
            libraryRepo.deleteSearchHistoryItem(entryId).onFailure {
                showToast("Could not remove search history item")
            }
        }
    }

    // --- Lyrics & v2.9 Multi-Source Lyrics / Find Other Lyrics ---

    private fun loadLyricsForTrack(track: Track, forceRefresh: Boolean = false) {
        lyricsJob?.cancel()
        _lyricsState.value = LyricsState.Loading
        lyricsJob = viewModelScope.launch(Dispatchers.IO) {
            val pinned = if (!forceRefresh) v29Preferences.loadPinnedLyrics(track.id) else null
            if (pinned == null && !forceRefresh) {
                // Brief 200ms yield so audio stream extraction gets uncontested first network/DNS priority
                delay(200L)
            }
            val resolved = lyricsService.fetchLyrics(
                track = track,
                forceRefresh = forceRefresh,
                preferences = v29Preferences.lyricsPrefs.value,
                pinnedOverride = pinned
            )
            if (playerState.value.currentTrack?.id == track.id) {
                _lyricsState.value = resolved
            }
        }
    }

    fun retryLyrics() {
        playerState.value.currentTrack?.let { loadLyricsForTrack(it, forceRefresh = true) }
    }

    fun hasPinnedLyricsForTrack(trackId: String): Boolean {
        return v29Preferences.loadPinnedLyrics(trackId) != null
    }

    fun searchOtherLyricsForCurrentTrack() {
        val track = playerState.value.currentTrack ?: return
        lyricsCandidatesJob?.cancel()
        _isSearchingLyricsCandidates.value = true
        _lyricsCandidates.value = emptyList()
        lyricsCandidatesJob = viewModelScope.launch {
            val list = lyricsService.searchAllLyricsCandidates(track, v29Preferences.lyricsPrefs.value)
            _lyricsCandidates.value = list
            _isSearchingLyricsCandidates.value = false
        }
    }

    fun pinLyricsCandidate(candidate: LyricsCandidate) {
        val track = playerState.value.currentTrack ?: return
        v29Preferences.savePinnedLyrics(track.id, candidate.state)
        lyricsService.invalidateCache(track.id)
        _lyricsState.value = candidate.state
        showToast("Pinned lyrics from ${candidate.provider.displayName}")
    }

    fun revertCurrentTrackLyricsToAutomatic() {
        val track = playerState.value.currentTrack ?: return
        v29Preferences.clearPinnedLyrics(track.id)
        lyricsService.invalidateCache(track.id)
        loadLyricsForTrack(track, forceRefresh = true)
        showToast("Reverted to automatic lyrics")
    }

    fun toggleLyricsProvider(provider: LyricsProvider, enabled: Boolean) {
        v29Preferences.updateLyricsPrefs { cur ->
            cur.copy(
                sources = cur.sources.map {
                    if (it.provider == provider) it.copy(enabled = enabled) else it
                }
            )
        }
        lyricsService.invalidateCache()
    }

    fun moveLyricsProvider(provider: LyricsProvider, delta: Int) {
        v29Preferences.updateLyricsPrefs { cur ->
            val list = cur.sources.toMutableList()
            val idx = list.indexOfFirst { it.provider == provider }
            val target = idx + delta
            if (idx in list.indices && target in list.indices) {
                val item = list.removeAt(idx)
                list.add(target, item)
            }
            cur.copy(sources = list)
        }
        lyricsService.invalidateCache()
    }

    fun setPreferWordByWord(enabled: Boolean) {
        v29Preferences.updateLyricsPrefs { it.copy(preferWordByWord = enabled) }
        lyricsService.invalidateCache()
    }

    fun setPreferYoutubeTranscripts(enabled: Boolean) {
        v29Preferences.updateLyricsPrefs { it.copy(preferYoutubeTranscripts = enabled) }
        lyricsService.invalidateCache()
    }

    fun setAllowAutoCaptions(enabled: Boolean) {
        v29Preferences.updateLyricsPrefs { it.copy(allowAutoCaptions = enabled) }
        lyricsService.invalidateCache()
    }

    fun setShowRomanization(enabled: Boolean) {
        v29Preferences.updateLyricsPrefs { it.copy(showRomanization = enabled) }
    }

    // --- SimpMusic v2.9 Network, Secure DNS, Quality, Text Size, Blocklist, Analytics & Share Card ---

    fun selectSecureDnsPreset(preset: SecureDnsPreset) {
        v29Preferences.updateNetworkPrefs { it.copy(secureDnsPreset = preset) }
        val prefs = v29Preferences.networkPrefs.value
        SecureDnsBus.configure(prefs.secureDnsPreset, prefs.customDnsUrl)
        showToast("Secure DNS: ${preset.displayName}")
    }

    fun saveCustomDnsUrl(url: String) {
        v29Preferences.updateNetworkPrefs { it.copy(secureDnsPreset = SecureDnsPreset.CUSTOM, customDnsUrl = url.trim()) }
        SecureDnsBus.configure(SecureDnsPreset.CUSTOM, url.trim())
        showToast("Saved custom Secure DNS")
    }

    fun setWifiQuality(quality: AudioQuality) {
        v29Preferences.updateNetworkPrefs { it.copy(wifiQuality = quality) }
        playerController.audioQuality = NetworkQualityHelper.effectiveStreamingQuality(appContext, v29Preferences.networkPrefs.value)
    }

    fun setMobileQuality(quality: AudioQuality) {
        v29Preferences.updateNetworkPrefs { it.copy(mobileQuality = quality) }
        playerController.audioQuality = NetworkQualityHelper.effectiveStreamingQuality(appContext, v29Preferences.networkPrefs.value)
    }

    fun setDownloadQuality(quality: AudioQuality) {
        v29Preferences.updateNetworkPrefs { it.copy(downloadQuality = quality) }
    }

    fun setSmallArtworkOnMobileData(enabled: Boolean) {
        v29Preferences.updateNetworkPrefs { it.copy(smallArtworkOnMobileData = enabled) }
        NetworkQualityHelper.smallArtworkOnMobileData = enabled
    }

    fun setDownloadedOnlyMode(enabled: Boolean) {
        v29Preferences.updateNetworkPrefs { it.copy(downloadedOnlyMode = enabled) }
        showToast(if (enabled) "Downloaded Music Only enabled" else "Online streaming restored")
    }

    fun setAutoDownloadPlaylistTracks(enabled: Boolean) {
        v29Preferences.updateNetworkPrefs { it.copy(autoDownloadPlaylistTracks = enabled) }
    }

    fun setAppTextScale(scale: AppTextScale) {
        v29Preferences.setTextScale(scale)
    }

    fun blockTrack(track: Track) {
        v29Preferences.blockTrack(track)
        if (playerState.value.currentTrack?.id == track.id) {
            playerController.skipNext()
        }
        _homeState.update { state ->
            state.copy(
                quickPicks = state.quickPicks.filterNot { it.id == track.id },
                trendingTracks = state.trendingTracks.filterNot { it.id == track.id }
            )
        }
        showToast("Blocked \"${track.title}\"")
    }

    fun unblockTrack(trackId: String) {
        v29Preferences.unblockTrack(trackId)
    }

    fun blockArtist(artist: String) {
        v29Preferences.blockArtist(artist)
        val norm = artist.trim().lowercase()
        if (playerState.value.currentTrack?.artist?.lowercase()?.contains(norm) == true) {
            playerController.skipNext()
        }
        _homeState.update { state ->
            state.copy(
                quickPicks = state.quickPicks.filterNot { it.artist.lowercase().contains(norm) },
                trendingTracks = state.trendingTracks.filterNot { it.artist.lowercase().contains(norm) }
            )
        }
        showToast("Blocked artist \"$artist\"")
    }

    fun unblockArtist(artist: String) {
        v29Preferences.unblockArtist(artist)
    }

    fun toggleDislikeTrack(track: Track) {
        val nowDisliked = v29Preferences.toggleDislikeTrack(track.id)
        if (nowDisliked) {
            showToast("Disliked \"${track.title}\"")
            if (v29Preferences.blocklist.value.skipDislikedSongs && playerState.value.currentTrack?.id == track.id) {
                playerController.skipNext()
            }
        } else {
            showToast("Removed dislike")
        }
    }

    fun setSkipDislikedSongs(enabled: Boolean) {
        v29Preferences.setSkipDislikedSongs(enabled)
    }

    fun selectAnalyticsRange(range: AnalyticsRange) {
        _analyticsRange.value = range
        _analyticsSnapshot.value = v29Preferences.computeAnalytics(range)
    }

    fun refreshAnalyticsSnapshot() {
        _analyticsSnapshot.value = v29Preferences.computeAnalytics(_analyticsRange.value)
    }

    fun shareTrackAsImageCard(track: Track, lyricQuote: String?, accentArgb: Int) {
        if (_isRenderingShareCard.value) return
        _isRenderingShareCard.value = true
        viewModelScope.launch {
            ShareTrackCardRenderer.renderAndShareCard(
                context = appContext,
                track = track,
                lyricQuote = lyricQuote,
                accentArgb = accentArgb
            ).onFailure {
                showToast("Could not create share card image")
            }
            _isRenderingShareCard.value = false
        }
    }

    fun pauseAllDownloads() {
        val count = offlineManager.pauseAllDownloads()
        showToast(if (count > 0) "Paused $count active downloads" else "Downloads paused")
    }

    fun resumeAllDownloads() {
        val count = offlineManager.resumeAllDownloads(
            scope = viewModelScope,
            youtubeService = youtubeService,
            lyricsService = lyricsService,
            preferredQuality = v29Preferences.networkPrefs.value.downloadQuality
        )
        showToast(if (count > 0) "Resumed $count downloads" else "Downloads resumed")
    }

    fun retryFailedDownloads() {
        val count = offlineManager.retryFailedDownloads(
            scope = viewModelScope,
            youtubeService = youtubeService,
            lyricsService = lyricsService,
            preferredQuality = v29Preferences.networkPrefs.value.downloadQuality
        )
        showToast(if (count > 0) "Retrying $count failed downloads" else "No failed downloads to retry")
    }

    // --- Playback Actions ---

    @Volatile
    private var lastPlaybackTransportSig: String = ""

    fun playTrack(
        track: Track,
        queueContext: List<Track>? = null,
        origin: QueueContext = QueueContext.DISCOVERY,
        preferVideo: Boolean? = null
    ) {
        val netPrefs = v29Preferences.networkPrefs.value
        if (netPrefs.downloadedOnlyMode &&
            track.sourceType != TrackSource.LOCAL &&
            track.sourceType != TrackSource.DEMO &&
            offlineTracks.value.none { it.track.id == track.id } &&
            !offlineManager.isDownloaded(track.id)
        ) {
            showToast("Downloaded Music Only mode is active")
            return
        }
        val onMobile = NetworkQualityHelper.isOnMobileData(appContext)
        val currentTransportSig = if (onMobile) "CELL" else "WIFI_OR_OTHER"
        if (lastPlaybackTransportSig.isNotEmpty() && lastPlaybackTransportSig != currentTransportSig) {
            // Wi-Fi <-> Cellular handoff changes client public IP, invalidating IP-bound googlevideo URLs
            youtubeService.invalidateAllStreamCaches()
        }
        lastPlaybackTransportSig = currentTransportSig

        playerController.audioQuality = if (onMobile) netPrefs.mobileQuality else netPrefs.wifiQuality
        resumeMainAfterDiscover = false
        discoveryPreviewPlayer.stopPreview()
        val bl = v29Preferences.blocklist.value
        val filteredQueue = queueContext?.filterNot { it.id != track.id && bl.isTrackBlocked(it) }
        val resolvedPreferVideo = when {
            _appMode.value != AppExperienceMode.KARAOKE -> false
            preferVideo != null -> preferVideo && track.isYouTubeVideo
            else -> null
        }
        playerController.playTrack(
            track = track,
            newQueue = filteredQueue,
            context = origin,
            preferVideo = resolvedPreferVideo
        )
    }

    fun toggleKaraokeVideoMode() {
        val active = playerState.value.currentTrack ?: return
        if (!active.isYouTubeVideo) {
            showToast("Video YouTube chỉ hỗ trợ cho bài hát từ YouTube")
            return
        }
        val nextEnabled = !playerState.value.isVideoModeActive
        playerController.setVideoPlaybackEnabled(enabled = nextEnabled, reloadCurrentIfYouTube = true)
    }

    fun setKaraokeVideoMode(enabled: Boolean) {
        playerController.setVideoPlaybackEnabled(enabled = enabled, reloadCurrentIfYouTube = true)
    }

    fun setKaraokeSearchSource(source: KaraokeSearchSource) {
        if (_searchState.value.karaokeSearchSource == source) return
        val useBeat = source == KaraokeSearchSource.YOUTUBE_KARAOKE
        _searchState.update {
            it.copy(
                karaokeSearchSource = source,
                beatPriorityOnly = useBeat
            )
        }
        val q = _searchState.value.query.trim()
        if (q.isNotEmpty()) {
            if (_searchState.value.hasSearched) {
                submitSearch(q)
            } else {
                updateSearchQuery(q)
            }
        }
    }

    fun toggleSearchBeatPriority() {
        val nextSource = if (_searchState.value.karaokeSearchSource == KaraokeSearchSource.YOUTUBE_KARAOKE) {
            KaraokeSearchSource.STUDIO_SYNC
        } else {
            KaraokeSearchSource.YOUTUBE_KARAOKE
        }
        setKaraokeSearchSource(nextSource)
    }

    fun addToQueue(track: Track) {
        selectKtvSong(track)
    }

    fun selectKtvSong(track: Track, addedToastTemplate: String? = null) {
        discoveryPreviewPlayer.stopPreview()
        val slot = playerController.selectKtvSong(track)
        if (slot > 0) {
            val msg = if (!addedToastTemplate.isNullOrBlank()) {
                addedToastTemplate.format(track.title, slot)
            } else {
                "Đã chọn \"${track.title}\" (#$slot)"
            }
            showToast(msg)
        }
    }

    fun prioritizeKtvSong(track: Track, prioritizedToastTemplate: String? = null) {
        discoveryPreviewPlayer.stopPreview()
        val prioritized = playerController.prioritizeKtvSong(track)
        if (prioritized) {
            val msg = if (!prioritizedToastTemplate.isNullOrBlank()) {
                prioritizedToastTemplate.format(track.title)
            } else {
                "Đã ưu tiên \"${track.title}\" lên vị trí #1!"
            }
            showToast(msg)
        }
    }

    fun prioritizeQueueIndex(index: Int, prioritizedToastTemplate: String? = null) {
        val promoted = playerController.prioritizeQueueIndex(index) ?: return
        val msg = if (!prioritizedToastTemplate.isNullOrBlank()) {
            prioritizedToastTemplate.format(promoted.title)
        } else {
            "Đã ưu tiên \"${promoted.title}\" lên vị trí #1!"
        }
        showToast(msg)
    }

    fun replayCurrentSong(toastText: String? = null) {
        playerController.replayCurrentSong()
        if (!toastText.isNullOrBlank()) {
            showToast(toastText)
        }
    }

    fun toggleVocalRemover(onLabel: String? = null, offLabel: String? = null) {
        val updated = KaraokeVocalRemoverBus.toggle()
        val label = if (updated.enabled) onLabel else offLabel
        if (!label.isNullOrBlank()) {
            showToast(label)
        }
    }

    fun setVocalRemoverMode(mode: VocalRemoverMode, toastLabel: String? = null) {
        KaraokeVocalRemoverBus.setMode(mode)
        if (!toastLabel.isNullOrBlank()) {
            showToast(toastLabel)
        }
    }

    fun setVocalRemoverStrength(strength: Float) {
        KaraokeVocalRemoverBus.setStrength(strength)
    }

    fun toggleAutoplay(onLabel: String? = null, offLabel: String? = null) {
        val next = playerController.toggleAutoplay(onLabel, offLabel)
        appPreferences.autoplayEnabled = next
    }

    fun setAppleSingVocalLevel(level: Float) {
        val clamped = level.coerceIn(0f, 1f)
        if (clamped >= 0.96f) {
            if (KaraokeVocalRemoverBus.current.enabled) {
                KaraokeVocalRemoverBus.setEnabled(false)
            }
        } else {
            if (!KaraokeVocalRemoverBus.current.enabled) {
                KaraokeVocalRemoverBus.setEnabled(true)
            }
            KaraokeVocalRemoverBus.setStrength((1f - clamped).coerceIn(0.15f, 1.0f))
        }
    }

    fun toggleTapSyncMode() {
        _karaokeStageState.update { it.copy(isTapSyncMode = !it.isTapSyncMode) }
    }

    fun syncLyricsToLine(lineTimeMs: Long, toastTemplate: String? = null) {
        val currentPos = playerState.value.positionMs
        val newOffset = (lineTimeMs - currentPos).coerceIn(-25_000L, 25_000L)
        _karaokeStageState.update {
            it.copy(
                lyricOffsetMs = newOffset,
                isTapSyncMode = false
            )
        }
        playerState.value.currentTrack?.id?.let { trackId ->
            appPreferences.saveLyricOffsetMs(trackId, newOffset)
        }
        val sign = if (newOffset >= 0L) "+" else ""
        val formattedOffset = "$sign${String.format(java.util.Locale.US, "%.1fs", newOffset / 1000f)}"
        val msg = if (!toastTemplate.isNullOrBlank()) {
            toastTemplate.format(formattedOffset)
        } else {
            "Đã khớp lời chuẩn ($formattedOffset)"
        }
        showToast(msg)
    }

    fun nudgeLyricOffset(deltaMs: Long) {
        val nextOffset = (_karaokeStageState.value.lyricOffsetMs + deltaMs).coerceIn(-25_000L, 25_000L)
        _karaokeStageState.update { state ->
            state.copy(lyricOffsetMs = nextOffset)
        }
        playerState.value.currentTrack?.id?.let { trackId ->
            appPreferences.saveLyricOffsetMs(trackId, nextOffset)
        }
    }

    fun resetLyricOffset() {
        _karaokeStageState.update { it.copy(lyricOffsetMs = 0L, isTapSyncMode = false) }
        playerState.value.currentTrack?.id?.let { trackId ->
            appPreferences.saveLyricOffsetMs(trackId, 0L)
        }
    }

    fun toggleLargeLyrics() {
        _karaokeStageState.update { it.copy(largeLyrics = !it.largeLyrics) }
    }

    fun findAndSwitchToBeat(switchedToastTemplate: String, fallbackToast: String) {
        val active = playerState.value.currentTrack ?: return
        if (_karaokeStageState.value.isFindingBeat) return
        findBeatJob?.cancel()
        findBeatJob = viewModelScope.launch {
            _karaokeStageState.update { it.copy(isFindingBeat = true) }
            val beatTrack = youtubeService.findKaraokeBeatAlternative(active, _activeRegion.value)
            _karaokeStageState.update { it.copy(isFindingBeat = false) }
            if (beatTrack != null && beatTrack.id != active.id) {
                KaraokeVocalRemoverBus.setEnabled(false)
                playerController.replaceActiveTrackWithBeat(beatTrack, preferVideo = beatTrack.isYouTubeVideo)
                showToast(switchedToastTemplate.format(beatTrack.title))
            } else {
                KaraokeVocalRemoverBus.setEnabled(true)
                showToast(fallbackToast)
            }
        }
    }

    // --- Tinder-Style Music Discovery Card Deck ---

    fun setDiscoveryTabActive(active: Boolean, allowResumeMain: Boolean = true) {
        if (isDiscoveryTabVisible == active) return
        isDiscoveryTabVisible = active
        if (active) {
            val shouldPauseMain = !discoveryPreviewPlayer.state.value.isMuted && playerState.value.isPlaying
            if (shouldPauseMain) {
                resumeMainAfterDiscover = true
                playerController.pauseIfPlaying()
            }
            val currentCards = _discoveryState.value.cards
            if (currentCards.isEmpty()) {
                loadDiscoveryDeck(forceRefresh = false)
            } else {
                startPreviewForTopDiscoveryCard(currentCards)
            }
        } else {
            discoveryPreviewPlayer.stopPreview()
            if (allowResumeMain && resumeMainAfterDiscover) {
                resumeMainAfterDiscover = false
                playerController.resumeIfPaused()
            } else if (!allowResumeMain) {
                resumeMainAfterDiscover = false
            }
        }
    }

    fun selectDiscoveryMood(mood: MoodCategory) {
        if (_discoveryState.value.selectedMood == mood && _discoveryState.value.cards.isNotEmpty() && !_discoveryState.value.isLoading) {
            return
        }
        discoveryPreviewPlayer.stopPreview()
        _discoveryState.update {
            it.copy(
                selectedMood = mood,
                cards = emptyList(),
                isLoading = true
            )
        }
        loadDiscoveryDeck(forceRefresh = true)
    }

    fun reloadDiscoveryDeck() {
        discoverySeenIds.clear()
        discoveryUndoStack.clear()
        discoveryPreviewPlayer.stopPreview()
        _discoveryState.update { it.copy(cards = emptyList(), canUndo = false, isLoading = true) }
        loadDiscoveryDeck(forceRefresh = true)
    }

    private fun loadDiscoveryDeck(forceRefresh: Boolean) {
        discoveryDeckJob?.cancel()
        val targetMood = _discoveryState.value.selectedMood
        val region = _activeRegion.value
        val existingIds = _discoveryState.value.cards.map { it.id }.toSet()

        // Instant zero-latency seed from already loaded Home + Hot Trend tracks when Mood == ALL
        if (_discoveryState.value.cards.isEmpty() && targetMood == MoodCategory.ALL && !forceRefresh) {
            val instantPool = buildList {
                addAll(_homeState.value.hotTrendTracks)
                addAll(_homeState.value.trendingTracks)
                addAll(_homeState.value.quickPicks)
            }
                .filter { it.sourceType != TrackSource.DEMO && it.id !in discoverySeenIds && it.id !in existingIds }
                .distinctBy { it.id }
                .shuffled()

            if (instantPool.size >= 5) {
                _discoveryState.update { it.copy(cards = instantPool, isLoading = false) }
                prefetchDiscoveryCards(instantPool)
                if (isDiscoveryTabVisible) {
                    startPreviewForTopDiscoveryCard(instantPool)
                }
                return
            }
        }

        _discoveryState.update { it.copy(isLoading = it.cards.isEmpty()) }
        val nextSeed = discoverySeedCounter++
        discoveryDeckJob = viewModelScope.launch {
            val fetched = withContext(Dispatchers.IO) {
                val combined = mutableListOf<Track>()
                // Mix in taste-matched related tracks from the user's listening history or liked songs
                val tasteSeed = _listeningHistory.value.firstOrNull()?.track
                    ?: (likedSongsState.value as? UiState.Success)?.data?.firstOrNull()
                if (targetMood == MoodCategory.ALL && tasteSeed != null) {
                    runCatching {
                        youtubeService.fetchRelatedTracks(
                            seedTrack = tasteSeed,
                            excludeIds = discoverySeenIds,
                            forceRefresh = forceRefresh,
                            desiredCount = 10
                        )
                    }.getOrNull()?.let { combined.addAll(it) }
                }
                val feed = runCatching {
                    youtubeService.fetchHomeFeed(
                        mood = targetMood,
                        region = region,
                        forceRefresh = forceRefresh,
                        diversitySeed = nextSeed
                    )
                }.getOrNull()
                if (feed != null) {
                    combined.addAll(feed.tracks)
                }
                combined
                    .filter { it.id !in discoverySeenIds && it.id !in existingIds }
                    .distinctBy { it.id }
                    .shuffled()
            }

            val merged = (_discoveryState.value.cards + fetched).distinctBy { it.id }
            val finalCards = if (merged.isNotEmpty()) {
                merged
            } else {
                DemoCatalog.tracks.shuffled()
            }

            val wasEmpty = _discoveryState.value.cards.isEmpty()
            _discoveryState.update {
                it.copy(
                    cards = finalCards,
                    isLoading = false
                )
            }
            prefetchDiscoveryCards(finalCards)
            if (isDiscoveryTabVisible && wasEmpty) {
                startPreviewForTopDiscoveryCard(finalCards)
            }
        }
    }

    fun swipeDiscoveryRight(track: Track, toastText: String) {
        advanceDiscoveryDeck(track)
        _discoveryState.update { it.copy(likedSessionCount = it.likedSessionCount + 1) }

        if (!isTrackLiked(track.id)) {
            viewModelScope.launch {
                libraryRepo.toggleLikedSong(track, currentlyLiked = false)
            }
        }
        playerController.addToQueueSilent(track)
        showToast(toastText)
    }

    fun swipeDiscoveryLeft(track: Track) {
        advanceDiscoveryDeck(track)
    }

    fun swipeDiscoveryUpPlayNow(track: Track) {
        resumeMainAfterDiscover = false
        discoveryPreviewPlayer.stopPreview()
        val remaining = _discoveryState.value.cards.filterNot { it.id == track.id }
        pushUndoAndMarkSeen(track)
        _discoveryState.update {
            it.copy(
                cards = remaining,
                canUndo = discoveryUndoStack.isNotEmpty()
            )
        }
        val playQueue = (listOf(track) + remaining.take(10)).distinctBy { it.id }
        playerController.playTrack(track, playQueue, QueueContext.DISCOVERY)
        if (remaining.size < 5) {
            loadDiscoveryDeck(forceRefresh = true)
        }
    }

    fun undoLastDiscoverySwipe() {
        val last = discoveryUndoStack.removeLastOrNull() ?: return
        discoverySeenIds.remove(last.id)
        val restored = listOf(last) + _discoveryState.value.cards.filterNot { it.id == last.id }
        _discoveryState.update {
            it.copy(
                cards = restored,
                canUndo = discoveryUndoStack.isNotEmpty()
            )
        }
        if (isDiscoveryTabVisible) {
            startPreviewForTopDiscoveryCard(restored)
        }
    }

    fun toggleDiscoveryMute() {
        discoveryPreviewPlayer.toggleMute()
    }

    fun toggleDiscoveryPausePreview() {
        val top = _discoveryState.value.cards.firstOrNull() ?: return
        if (discoveryPreviewPlayer.state.value.activeTrackId != top.id) {
            playerController.pauseIfPlaying()
            discoveryPreviewPlayer.previewTrack(top, playerController.audioQuality)
        } else {
            discoveryPreviewPlayer.togglePausePreview()
        }
    }

    private fun advanceDiscoveryDeck(swipedTrack: Track) {
        pushUndoAndMarkSeen(swipedTrack)
        val remaining = _discoveryState.value.cards.filterNot { it.id == swipedTrack.id }
        _discoveryState.update {
            it.copy(
                cards = remaining,
                canUndo = discoveryUndoStack.isNotEmpty()
            )
        }
        if (isDiscoveryTabVisible) {
            startPreviewForTopDiscoveryCard(remaining)
        }
        prefetchDiscoveryCards(remaining)
        if (remaining.size < 5 && discoveryDeckJob?.isActive != true) {
            loadDiscoveryDeck(forceRefresh = true)
        }
    }

    private fun pushUndoAndMarkSeen(track: Track) {
        discoverySeenIds.add(track.id)
        if (discoverySeenIds.size > 200) {
            discoverySeenIds.iterator().let { if (it.hasNext()) { it.next(); it.remove() } }
        }
        discoveryUndoStack.addLast(track)
        if (discoveryUndoStack.size > 15) {
            discoveryUndoStack.removeFirst()
        }
    }

    private fun startPreviewForTopDiscoveryCard(cards: List<Track>) {
        val top = cards.firstOrNull()
        if (top == null) {
            discoveryPreviewPlayer.stopPreview()
            return
        }
        playerController.pauseIfPlaying()
        discoveryPreviewPlayer.previewTrack(top, playerController.audioQuality)
    }

    private fun prefetchDiscoveryCards(cards: List<Track>) {
        val upcoming = cards.take(5)
        if (upcoming.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            youtubeService.prefetchAudioStreams(
                tracks = upcoming,
                quality = playerController.audioQuality,
                appContext = appContext,
                audioBytePreCacheCount = 0,
                headPreCacheCount = 2
            )
        }
    }

    fun togglePlayPause() = playerController.togglePlayPause()
    fun skipNext() = playerController.skipNext()
    fun skipPrevious() = playerController.skipPrevious()
    fun seekTo(ms: Long) = playerController.seekTo(ms)
    fun toggleShuffle() = playerController.toggleShuffle()
    fun keepSmartShuffleTrack(trackId: String) {
        playerController.keepSmartShuffleTrack(trackId)
        showToast(
            when (activeLanguage.value) {
                AppLanguage.VIETNAMESE -> "Đã giữ bài hát này trong hàng đợi"
                AppLanguage.CHINESE -> "已将该推荐保留在播放队列中"
                AppLanguage.JAPANESE -> "このおすすめ曲をキューにキープしました"
                AppLanguage.ENGLISH -> "Kept Smart Shuffle pick in your queue"
            }
        )
    }
    fun swapSmartShuffleTrack(trackId: String) {
        playerController.swapSmartShuffleTrack(trackId)
        showToast(
            when (activeLanguage.value) {
                AppLanguage.VIETNAMESE -> "Đang đổi bài gợi ý mới…"
                AppLanguage.CHINESE -> "正在更换新的推荐曲目…"
                AppLanguage.JAPANESE -> "新しいおすすめ曲に入れ替えています…"
                AppLanguage.ENGLISH -> "Swapping in a fresh Smart Shuffle pick…"
            }
        )
    }
    fun cycleRepeatMode() = playerController.cycleRepeatMode()
    fun setPlaybackSpeed(speed: Float) = playerController.setPlaybackSpeed(speed)
    fun setSleepTimer(mode: SleepTimerMode) = playerController.setSleepTimer(mode)
    fun jumpToQueueIndex(index: Int) = playerController.jumpToQueueIndex(index)
    fun moveQueueItem(from: Int, to: Int) = playerController.moveQueueItem(from, to)
    fun removeFromQueue(index: Int) = playerController.removeFromQueue(index)
    fun clearUpcomingQueue() = playerController.clearUpcomingQueue()
    fun refreshRelatedQueue() = playerController.refreshRelatedQueue()
    fun addToUserQueue(track: Track) = playerController.addToUserQueue(track)
    fun removeFromUserQueue(index: Int) = playerController.removeFromUserQueue(index)
    fun moveUserQueueItem(fromIndex: Int, toIndex: Int) = playerController.moveUserQueueItem(fromIndex, toIndex)
    fun clearUserQueue() = playerController.clearUserQueue()
    fun removeFromContextQueue(index: Int) = playerController.removeFromContextQueue(index)
    fun moveContextQueueItem(fromIndex: Int, toIndex: Int) = playerController.moveContextQueueItem(fromIndex, toIndex)
    fun playFromUserQueue(index: Int) = playerController.playFromUserQueue(index)
    fun playFromContextQueue(index: Int) = playerController.playFromContextQueue(index)
    fun setPlaybackContextName(name: String) = playerController.setPlaybackContextName(name)

    // --- Spotify Exclusives: Real Gemini AI DJ + Voice Ducking ---

    fun startOrSwitchAiDj(moodPivot: String? = null) {
        aiDjJob?.cancel()
        aiDjVoiceHost.stop()
        val lang = activeLanguage.value
        val region = _activeRegion.value
        val slot = DaylistCurator.currentTimeSlot()
        val recentHistory = _listeningHistory.value
        val liked = (likedSongsState.value as? UiState.Success)?.data.orEmpty()

        val recentArtists = (recentHistory.map { it.track.artist } + liked.map { it.artist })
            .map { it.trim() }
            .filter { it.isNotBlank() && !it.equals("AuraMusic Studio", ignoreCase = true) }
            .distinct()
            .take(8)
        val recentTitles = (recentHistory.map { it.track.title } + liked.map { it.title })
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .take(6)
        val prevVibes = _aiDjState.value.previousVibes

        _aiDjState.update {
            it.copy(
                isActive = true,
                isGenerating = true,
                errorMessage = null
            )
        }

        aiDjJob = viewModelScope.launch {
            try {
                val plan = aiDjEngine.curateNextSet(
                    language = lang,
                    regionName = region.name,
                    timeOfDayLabel = DaylistCurator.timeOfDayPromptLabel(slot),
                    recentArtists = recentArtists,
                    recentTitles = recentTitles,
                    previousVibes = prevVibes,
                    requestedMoodPivot = moodPivot
                )

                val bl = v29Preferences.blocklist.value
                val resolvedTracks = coroutineScope {
                    plan.trackQueries.map { query ->
                        async(Dispatchers.IO) {
                            runCatching {
                                youtubeService.searchMusic(
                                    query = query,
                                    region = region,
                                    prioritizeKaraokeBeat = false,
                                    youtubeVideoMode = false
                                ).tracks.firstOrNull { track ->
                                    track.sourceType != TrackSource.DEMO && !bl.isTrackBlocked(track)
                                }
                            }.getOrNull()
                        }
                    }.awaitAll().filterNotNull().distinctBy { it.id }
                }

                if (resolvedTracks.isEmpty()) {
                    throw IllegalStateException(
                        when (lang) {
                            AppLanguage.VIETNAMESE -> "Không tìm thấy bài hát phù hợp cho set nhạc này. Hãy thử đổi gu lại."
                            AppLanguage.CHINESE -> "未找到可播放的匹配歌曲，请点击切换风格重试。"
                            AppLanguage.JAPANESE -> "再生できる曲が見つかりませんでした。もう一度お試しください。"
                            AppLanguage.ENGLISH -> "Could not resolve playable tracks for this DJ set. Please try switching vibes."
                        }
                    )
                }

                val taggedTracks = resolvedTracks.map {
                    it.copy(vibeBadge = "AI DJ • ${plan.vibeTag}")
                }
                val updatedHistoryVibes = (prevVibes + plan.vibeTitle).distinct().takeLast(6)

                _aiDjState.update {
                    it.copy(
                        isActive = true,
                        isGenerating = false,
                        vibeTitle = plan.vibeTitle,
                        vibeTag = plan.vibeTag,
                        commentaryText = plan.djCommentary,
                        curatedTracks = taggedTracks,
                        previousVibes = updatedHistoryVibes,
                        errorMessage = null
                    )
                }

                playerController.playTrack(
                    track = taggedTracks.first(),
                    newQueue = taggedTracks,
                    context = QueueContext.DISCOVERY,
                    preferVideo = false
                )

                if (!_aiDjState.value.isVoiceMuted && plan.djCommentary.isNotBlank()) {
                    delay(450L)
                    aiDjVoiceHost.speak(plan.djCommentary, lang)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val friendlyError = e.localizedMessage?.take(180)?.ifBlank { null }
                    ?: when (lang) {
                        AppLanguage.VIETNAMESE -> "AI DJ tạm thời không phản hồi. Hãy kiểm tra kết nối và thử lại."
                        AppLanguage.CHINESE -> "AI DJ 暂时无响应，请检查网络后重试。"
                        AppLanguage.JAPANESE -> "AI DJ が一時的に応答できませんでした。接続を確認して再試行してください。"
                        AppLanguage.ENGLISH -> "AI DJ could not reach Gemini right now. Please check your connection and try again."
                    }
                _aiDjState.update {
                    it.copy(
                        isGenerating = false,
                        isSpeaking = false,
                        errorMessage = friendlyError
                    )
                }
                playerController.setDjVoiceDucking(false)
            }
        }
    }

    fun toggleAiDjVoiceMute() {
        val nextMuted = !_aiDjState.value.isVoiceMuted
        _aiDjState.update { it.copy(isVoiceMuted = nextMuted) }
        if (nextMuted) {
            aiDjVoiceHost.stop()
        } else {
            val commentary = _aiDjState.value.commentaryText
            if (_aiDjState.value.isActive && commentary.isNotBlank()) {
                aiDjVoiceHost.speak(commentary, activeLanguage.value)
            }
        }
    }

    fun replayAiDjCommentary() {
        val commentary = _aiDjState.value.commentaryText
        if (commentary.isBlank()) return
        _aiDjState.update { it.copy(isVoiceMuted = false) }
        aiDjVoiceHost.speak(commentary, activeLanguage.value)
    }

    fun stopAiDjSession() {
        aiDjJob?.cancel()
        aiDjVoiceHost.stop()
        playerController.setDjVoiceDucking(false)
        _aiDjState.update {
            it.copy(
                isActive = false,
                isGenerating = false,
                isSpeaking = false,
                errorMessage = null
            )
        }
    }

    // --- Spotify Exclusives: Dynamic Time-of-Day Daylist ---

    fun refreshDaylistIfNeeded(force: Boolean = false) {
        val slot = DaylistCurator.currentTimeSlot()
        val region = _activeRegion.value
        val lang = activeLanguage.value
        val key = DaylistCurator.slotKey(slot, region.code, lang)

        val current = _daylistState.value
        if (!force && current.generatedKey == key && current.tracks.size >= 6) {
            return
        }

        val (title, subtitle, descriptors) = DaylistCurator.buildMetadata(
            slot = slot,
            language = lang,
            region = region,
            history = _listeningHistory.value
        )
        val bl = v29Preferences.blocklist.value
        val liked = (likedSongsState.value as? UiState.Success)?.data.orEmpty()
        val homePool = _homeState.value.trendingTracks + _homeState.value.quickPicks
        val immediatePool = DaylistCurator.buildCuratedTrackPool(
            slot = slot,
            remoteMatches = emptyList(),
            history = _listeningHistory.value,
            likedSongs = liked,
            homePool = homePool,
            blockedFilter = { bl.isTrackBlocked(it) }
        )

        _daylistState.update {
            it.copy(
                slot = slot,
                title = title,
                subtitle = subtitle,
                nextUpdateLabel = DaylistCurator.nextUpdateHourLabel(slot),
                moodDescriptors = descriptors,
                tracks = if (immediatePool.isNotEmpty()) immediatePool else it.tracks,
                isLoading = true,
                isSavedToLibrary = if (current.generatedKey != key) false else it.isSavedToLibrary,
                generatedKey = key
            )
        }

        daylistJob?.cancel()
        daylistJob = viewModelScope.launch(Dispatchers.IO) {
            val query = DaylistCurator.buildSearchQuery(slot, region, _listeningHistory.value)
            val remote = runCatching {
                youtubeService.searchMusic(
                    query = query,
                    region = region,
                    prioritizeKaraokeBeat = false,
                    youtubeVideoMode = false
                ).tracks
            }.getOrDefault(emptyList())

            val latestLiked = (likedSongsState.value as? UiState.Success)?.data.orEmpty()
            val latestHome = _homeState.value.trendingTracks + _homeState.value.quickPicks
            val latestBlocklist = v29Preferences.blocklist.value
            val curated = DaylistCurator.buildCuratedTrackPool(
                slot = slot,
                remoteMatches = remote,
                history = _listeningHistory.value,
                likedSongs = latestLiked,
                homePool = latestHome,
                blockedFilter = { latestBlocklist.isTrackBlocked(it) }
            )

            _daylistState.update { state ->
                state.copy(
                    tracks = curated.ifEmpty { state.tracks },
                    isLoading = false,
                    generatedKey = key
                )
            }
        }
    }

    fun playDaylist(startIndex: Int = 0) {
        val tracks = _daylistState.value.tracks
        if (tracks.isEmpty()) {
            refreshDaylistIfNeeded(force = true)
            return
        }
        val target = tracks.getOrElse(startIndex.coerceIn(0, tracks.lastIndex)) { tracks.first() }
        playerController.playTrack(
            track = target,
            newQueue = tracks,
            context = QueueContext.LIBRARY_PLAYLIST,
            preferVideo = false
        )
    }

    fun saveDaylistToLibrary() {
        val state = _daylistState.value
        if (state.tracks.isEmpty()) return
        val playlistName = "Daylist • ${state.title}"
        viewModelScope.launch {
            libraryRepo.createPlaylist(
                name = playlistName,
                description = state.subtitle,
                initialTrack = state.tracks.first()
            ).onSuccess { newPlaylistId ->
                val targetPlaylist = UserPlaylist(
                    id = newPlaylistId,
                    name = playlistName,
                    description = state.subtitle,
                    tracks = listOf(state.tracks.first())
                )
                libraryRepo.updatePlaylistTracks(targetPlaylist, state.tracks)
                _daylistState.update { it.copy(isSavedToLibrary = true) }
                showToast(
                    when (activeLanguage.value) {
                        AppLanguage.VIETNAMESE -> "Đã lưu \"$playlistName\" vào Thư viện"
                        AppLanguage.CHINESE -> "已将 \"$playlistName\" 保存至音乐库"
                        AppLanguage.JAPANESE -> "「$playlistName」をライブラリに保存しました"
                        AppLanguage.ENGLISH -> "Saved \"$playlistName\" to your Library"
                    }
                )
            }.onFailure {
                showToast(
                    when (activeLanguage.value) {
                        AppLanguage.VIETNAMESE -> "Không thể lưu Daylist lúc này"
                        AppLanguage.CHINESE -> "暂时无法保存 Daylist"
                        AppLanguage.JAPANESE -> "Daylist を保存できませんでした"
                        AppLanguage.ENGLISH -> "Could not save Daylist right now"
                    }
                )
            }
        }
    }

    // --- Cloud Library Mutations ---

    fun isTrackLiked(trackId: String): Boolean {
        val current = (likedSongsState.value as? UiState.Success)?.data ?: return false
        return current.any { it.id == trackId }
    }

    fun toggleLike(track: Track) {
        val currentlyLiked = isTrackLiked(track.id)
        viewModelScope.launch {
            libraryRepo.toggleLikedSong(track, currentlyLiked)
                .onSuccess { nowLiked ->
                    showToast(if (nowLiked) "Added to Liked Songs" else "Removed from Liked Songs")
                }
                .onFailure {
                    showToast("Failed to sync like — check connection")
                }
        }
    }

    fun createPlaylist(name: String, description: String = "", initialTrack: Track? = null) {
        val clean = name.trim()
        if (clean.isEmpty()) {
            showToast("Enter a playlist name")
            return
        }
        viewModelScope.launch {
            libraryRepo.createPlaylist(clean, description, initialTrack)
                .onSuccess {
                    showToast(
                        if (initialTrack != null) "Created \"$clean\" with track"
                        else "Created playlist \"$clean\""
                    )
                }
                .onFailure {
                    showToast("Could not create playlist")
                }
        }
    }

    fun toggleTrackInPlaylist(playlist: UserPlaylist, track: Track) {
        val exists = playlist.tracks.any { it.id == track.id }
        val updated = if (exists) {
            playlist.tracks.filterNot { it.id == track.id }
        } else {
            if (playlist.tracks.size >= 100) {
                showToast("Playlist reached the 100-track cloud sync limit")
                return
            }
            playlist.tracks + track
        }
        viewModelScope.launch {
            libraryRepo.updatePlaylistTracks(playlist, updated)
                .onSuccess {
                    showToast(
                        if (exists) "Removed from ${playlist.name}"
                        else "Added to ${playlist.name}"
                    )
                    if (!exists && v29Preferences.networkPrefs.value.autoDownloadPlaylistTracks) {
                        downloadTrackForOffline(track)
                    }
                }
                .onFailure {
                    showToast("Could not update playlist")
                }
        }
    }

    fun renamePlaylist(playlistId: String, newName: String) {
        val clean = newName.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            libraryRepo.renamePlaylist(playlistId, clean)
                .onSuccess { showToast("Playlist renamed") }
                .onFailure { showToast("Could not rename playlist") }
        }
    }

    fun deletePlaylist(playlistId: String) {
        viewModelScope.launch {
            libraryRepo.deletePlaylist(playlistId)
                .onSuccess { showToast("Playlist deleted") }
                .onFailure { showToast("Could not delete playlist") }
        }
    }

    fun saveServerSettings(customInstanceUrl: String, preferredQuality: AudioQuality) {
        val cleanUrl = customInstanceUrl.trim().trimEnd('/')
        if (cleanUrl.isNotEmpty() && !cleanUrl.startsWith("http://") && !cleanUrl.startsWith("https://")) {
            showToast("Instance URL must start with https:// or http://")
            return
        }
        youtubeService.customInstanceUrl = cleanUrl
        playerController.audioQuality = preferredQuality
        viewModelScope.launch {
            libraryRepo.saveUserSettings(cleanUrl, preferredQuality)
                .onSuccess {
                    showToast("Settings saved & synced")
                    refreshHomeFeed()
                }
                .onFailure {
                    showToast("Settings applied locally (cloud sync failed)")
                }
        }
    }

    // --- Local Device Audio Picker (Zero-Permission SAF OpenDocument) ---

    fun importAndPlayLocalAudio(uri: Uri) {
        viewModelScope.launch {
            val track = withContext(Dispatchers.IO) {
                extractLocalAudioTrack(uri)
            }
            _localTracks.update { existing ->
                (listOf(track) + existing.filterNot { it.id == track.id }).take(30)
            }
            val queue = _localTracks.value
            playerController.playTrack(track, queue, QueueContext.LIBRARY_PLAYLIST)
            showToast("Playing local file: ${track.title}")
        }
    }

    private fun extractLocalAudioTrack(uri: Uri): Track {
        var title: String? = null
        var artist: String? = null
        var durationSec = 0
        var embeddedArtBytes: ByteArray? = null

        try {
            val retriever = MediaMetadataRetriever()
            retriever.setDataSource(appContext, uri)
            title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
            artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
            val durMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            durationSec = (durMs / 1000L).toInt().coerceAtLeast(0)
            embeddedArtBytes = retriever.embeddedPicture
            retriever.release()
        } catch (_: Exception) {
            // Fall back to display name from ContentResolver
        }

        if (title.isNullOrBlank()) {
            try {
                appContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (nameIdx >= 0) {
                            title = cursor.getString(nameIdx)?.substringBeforeLast(".")
                        }
                    }
                }
            } catch (_: Exception) {
            }
        }

        val finalTitle = title?.trim().orEmpty().ifBlank { "Local Audio Track" }
        val finalArtist = artist?.trim().orEmpty().ifBlank { "On This Device" }
        val id = sanitizeFirestoreId("local_${uri.toString().hashCode().toUInt()}")

        var localCoverPath = ""
        if (embeddedArtBytes != null && embeddedArtBytes.isNotEmpty()) {
            try {
                val coversDir = java.io.File(appContext.cacheDir, "local_covers")
                if (!coversDir.exists()) coversDir.mkdirs()
                val coverFile = java.io.File(coversDir, "$id.jpg")
                coverFile.writeBytes(embeddedArtBytes)
                localCoverPath = coverFile.absolutePath
            } catch (_: Exception) {
            }
        }

        return Track(
            id = id,
            title = finalTitle,
            artist = finalArtist,
            thumbnailUrl = localCoverPath,
            durationSec = durationSec,
            sourceType = TrackSource.LOCAL,
            streamUrl = uri.toString()
        )
    }

    // --- Offline Music Downloads (App-Scoped filesDir/offline_tracks) ---

    fun downloadTrackForOffline(track: Track) {
        if (track.sourceType == TrackSource.LOCAL) {
            showToast("Tệp này đã nằm sẵn trên thiết bị")
            return
        }
        val current = downloadStates.value[track.id]
        if (current is DownloadStatus.Downloading) {
            showToast("Đang tải \"${track.title}\"…")
            return
        }
        if (current is DownloadStatus.Downloaded || offlineManager.isDownloaded(track.id)) {
            showToast("\"${track.title}\" đã có sẵn offline")
            return
        }
        val dlQuality = v29Preferences.networkPrefs.value.downloadQuality
        showToast("Downloading (${dlQuality.name.lowercase()}): ${track.title}")
        val job = viewModelScope.launch {
            offlineManager.downloadTrack(
                track = track,
                youtubeService = youtubeService,
                lyricsService = lyricsService,
                preferredQuality = dlQuality
            ).onSuccess { rec ->
                val lyricsNote = if (rec.hasCachedLyrics) " + lyrics" else ""
                showToast("Downloaded (${formatFileSize(rec.fileSizeBytes)}$lyricsNote): ${track.title}")
            }.onFailure {
                showToast("Download failed \"${track.title}\" — tap to retry")
            }
        }
        offlineManager.registerActiveDownloadJob(track, job)
    }

    fun removeOfflineDownload(track: Track) {
        viewModelScope.launch {
            offlineManager.removeOfflineTrack(track.id)
            showToast("Đã xóa bản offline: ${track.title}")
        }
    }

    fun clearAllOfflineDownloads() {
        viewModelScope.launch {
            val removed = offlineManager.clearAllOfflineDownloads()
            if (removed > 0) {
                showToast("Đã xóa toàn bộ $removed bài hát offline")
            } else {
                showToast("Không có bài hát offline nào để xóa")
            }
        }
    }

    // --- Local Device Mode JSON Library Export / Import (Zero-Permission SAF) ---

    fun exportLibraryToJsonUri(uri: Uri) {
        viewModelScope.launch {
            val liked = (likedSongsState.value as? UiState.Success)?.data ?: emptyList()
            val playlists = (playlistsState.value as? UiState.Success)?.data ?: emptyList()
            val history = _listeningHistory.value
            val settings = (userSettingsState.value as? UiState.Success)?.data ?: UserSettings()
            val effects = visualEffects.value
            val regionCode = _activeRegion.value.code

            val json = LocalLibraryBackupManager.serializeToJson(
                likedSongs = liked,
                playlists = playlists,
                listeningHistory = history,
                userSettings = settings,
                visualEffects = effects,
                regionCode = regionCode
            )

            LocalLibraryBackupManager.exportToUri(appContext, uri, json)
                .onSuccess {
                    showToast("Đã xuất backup JSON (${liked.size} yêu thích, ${playlists.size} playlist, ${history.size} lịch sử)")
                }
                .onFailure { err ->
                    showToast("Xuất backup thất bại: ${err.message ?: "Không thể ghi tệp"}")
                }
        }
    }

    fun inspectBackupJsonUri(uri: Uri) {
        viewModelScope.launch {
            LocalLibraryBackupManager.parseAndValidateFromUri(appContext, uri)
                .onSuccess { parsed ->
                    _pendingBackupImport.value = parsed
                }
                .onFailure { err ->
                    showToast("Tệp JSON không hợp lệ: ${err.message ?: "Sai định dạng backup"}")
                }
        }
    }

    fun dismissPendingBackupImport() {
        _pendingBackupImport.value = null
    }

    fun confirmApplyBackupImport(mode: BackupImportMode) {
        val backup = _pendingBackupImport.value ?: return
        _pendingBackupImport.value = null

        viewModelScope.launch {
            // 1. Restore Liked Songs & Playlists into LocalGuestLibraryRepository
            val guestRepo = libraryRepo as? LocalGuestLibraryRepository
            if (guestRepo != null) {
                guestRepo.restoreLibraryData(
                    likedSongs = backup.likedSongs,
                    playlists = backup.playlists,
                    mode = mode
                )
            }

            // 2. Restore Listening History (Merge or Replace)
            val updatedHistory = when (mode) {
                BackupImportMode.REPLACE -> backup.listeningHistory.take(50)
                BackupImportMode.MERGE -> {
                    val combined = LinkedHashMap<String, ListeningHistoryEntry>()
                    (_listeningHistory.value + backup.listeningHistory).forEach { entry ->
                        val existing = combined[entry.track.id]
                        if (existing == null) {
                            combined[entry.track.id] = entry
                        } else {
                            combined[entry.track.id] = existing.copy(
                                playCount = maxOf(existing.playCount, entry.playCount),
                                lastPlayedAtMs = maxOf(existing.lastPlayedAtMs, entry.lastPlayedAtMs)
                            )
                        }
                    }
                    combined.values.sortedByDescending { it.lastPlayedAtMs }.take(50)
                }
            }
            _listeningHistory.value = updatedHistory
            appPreferences.saveListeningHistory(updatedHistory)

            // 3. Restore Preferences (Region, Audio Quality/Bitrate, Custom Instance, Crossfade, Hi-Res DSP, Glass)
            val prefs = backup.preferences
            appPreferences.setFadeTransitionEnabled(prefs.fadeTransitionEnabled)
            appPreferences.setFadeDurationMs(prefs.fadeDurationMs)
            appPreferences.setAiCrossfadeEnabled(prefs.aiCrossfadeEnabled)
            appPreferences.setAiLosslessMode(prefs.hiResDspMode)
            appPreferences.setAiLosslessUpscaleEnabled(prefs.hiResDspEnabled)
            appPreferences.setLiquidGlassEnabled(prefs.liquidGlassEnabled)
            appPreferences.setGlassTransparency(prefs.glassTransparency)
            appPreferences.setSnowfallEnabled(prefs.snowfallEnabled)
            playerController.fadeTransitionEnabled = prefs.fadeTransitionEnabled
            playerController.fadeDurationMs = prefs.fadeDurationMs
            playerController.aiCrossfadeEnabled = prefs.aiCrossfadeEnabled
            com.example.player.AiLosslessUpscalerBus.update(
                com.example.player.AiLosslessUpscalerSettings(
                    enabled = prefs.hiResDspEnabled,
                    mode = prefs.hiResDspMode
                )
            )
            playerController.audioQuality = prefs.preferredQuality
            youtubeService.customInstanceUrl = prefs.customInstanceUrl
            libraryRepo.saveUserSettings(prefs.customInstanceUrl, prefs.preferredQuality)

            val regionChanged = if (prefs.regionCode.isNotBlank()) {
                val restoredRegion = RegionCatalog.fromCode(prefs.regionCode)
                if (restoredRegion.code != _activeRegion.value.code) {
                    selectRegion(restoredRegion)
                    true
                } else {
                    false
                }
            } else {
                false
            }
            if (!regionChanged) {
                // Rebuild personalized Quick Picks with restored history immediately
                _homeState.update { current ->
                    val rebuilt = buildPersonalizedQuickPicks(current.selectedMood, current.trendingTracks)
                    current.copy(
                        quickPicks = rebuilt.first,
                        isQuickPicksPersonalized = rebuilt.second
                    )
                }
            }

            val modeLabel = if (mode == BackupImportMode.MERGE) "Đã gộp" else "Đã thay thế"
            showToast(
                "$modeLabel thư viện: ${backup.likedSongs.size} yêu thích, ${backup.playlists.size} playlist, ${backup.listeningHistory.size} lịch sử"
            )
        }
    }

    fun prepareForSignOut(stopPlayback: Boolean = false) {
        _cloudSyncActive.value = false
        releaseSessionResourcesIfNeeded(stopBackgroundPlayback = stopPlayback)
    }

    private fun releaseSessionResourcesIfNeeded(stopBackgroundPlayback: Boolean) {
        if (sessionResourcesReleased) return
        sessionResourcesReleased = true
        aiDjJob?.cancel()
        daylistJob?.cancel()
        runCatching { aiDjVoiceHost.release() }
        runCatching { playerController.setDjVoiceDucking(false) }
        runCatching { discoveryPreviewPlayer.stopPreview() }
        runCatching { discoveryPreviewPlayer.release() }
        runCatching { audioOutputMonitor.release() }
        if (stopBackgroundPlayback) {
            runCatching { AuraPlaybackHost.stopForSignOut(this) }
        } else {
            // Keep AuraPlaybackHost & AuraPlaybackService running uninterrupted in background!
            runCatching { AuraPlaybackHost.unbindUiCallbacks(this) }
        }
    }

    override fun onCleared() {
        _cloudSyncActive.value = false
        releaseSessionResourcesIfNeeded(stopBackgroundPlayback = false)
        super.onCleared()
    }

    private fun unwrapFirestoreErrorOrRethrow(error: Throwable): Throwable {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        return firestoreError ?: error
    }
}
