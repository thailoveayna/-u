package com.example.player

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.compose.ui.graphics.Color
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.palette.graphics.Palette
import coil.Coil
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.example.data.DemoCatalog
import com.example.data.OfflineDownloadManager
import com.example.data.YouTubeMusicService
import com.example.model.AmbientPalette
import com.example.model.AudioQuality
import com.example.model.RepeatMode
import com.example.model.SleepTimerMode
import com.example.model.Track
import com.example.model.TrackSource
import com.example.model.isYouTubeVideo
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class QueueContext {
    /** Playing from Home or Search: play the current list first, then auto-append same-genre related tracks. */
    DISCOVERY,
    /** Playing from Liked Songs, a personal Playlist, or Local audio: prioritize same-genre tracks immediately after the active track. */
    LIBRARY_PLAYLIST
}

enum class ShuffleMode {
    OFF,
    STANDARD,
    SMART
}

data class PlayerState(
    val currentTrack: Track? = null,
    val queue: List<Track> = emptyList(),
    val currentIndex: Int = -1,
    val queueContext: QueueContext = QueueContext.DISCOVERY,
    val relatedTrackIds: Set<String> = emptySet(),
    val priorityTrackIds: Set<String> = emptySet(),
    val smartShuffleTrackIds: Set<String> = emptySet(),
    val isLoadingRelated: Boolean = false,
    val isLoadingSmartShuffle: Boolean = false,
    val relatedSeedTitle: String? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val bufferedPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val isLocalInstantSeekReady: Boolean = false,
    val shuffleEnabled: Boolean = false,
    val shuffleMode: ShuffleMode = ShuffleMode.OFF,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val playbackSpeed: Float = 1.0f,
    val sleepTimerMode: SleepTimerMode = SleepTimerMode.OFF,
    val sleepTimerRemainingMs: Long? = null,
    val ambientPalette: AmbientPalette = AmbientPalette(),
    val preloadedNextTrackTitle: String? = null,
    val isCrossfading: Boolean = false,
    val activeAiMixBadge: String? = null,
    val audioBitrateKbps: Int? = null,
    val audioSampleRateHz: Int? = null,
    val audioCodecLabel: String? = null,
    val isVideoModeActive: Boolean = false,
    val isLoadingVideoStream: Boolean = false,
    val autoplayEnabled: Boolean = true,
    val lastError: String? = null
)

private data class ResolvedTrackMedia(
    val uri: Uri,
    val fallbackUrls: List<String>,
    val mediaItem: MediaItem,
    val usedDemoFallback: Boolean = false,
    val isVideoStream: Boolean = false,
    val notice: String? = null,
    val cacheableCandidateUrls: List<String> = emptyList()
)

private data class PreloadedDeck(
    val track: Track,
    val queueIndex: Int,
    val mediaItem: MediaItem,
    val fallbackUrls: List<String>,
    val player: ExoPlayer,
    @Volatile var isReady: Boolean = false
)

class AuraPlayerController(
    private val appContext: Context,
    private val youtubeService: YouTubeMusicService,
    private val scope: CoroutineScope,
    private val onToast: (String) -> Unit,
    private val onTrackChanged: (Track) -> Unit
) {
    companion object {
        private const val TAG = "AuraPlayerController"
        private const val PRELOAD_LEAD_TIME_MS = 20_000L
        private const val PRELOAD_PROGRESS_RATIO = 0.70f
        private val EXPIRED_URL_BACKOFF_MS = longArrayOf(250L, 800L, 1_800L)
        private val TRANSIENT_NET_BACKOFF_MS = longArrayOf(400L, 1_000L, 2_200L)
        private val HTTP_CODE_REGEX = Regex("""\bHTTP\s+(\d{3})\b""", RegexOption.IGNORE_CASE)
        private const val HTTP_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

        @OptIn(UnstableApi::class)
        internal fun extractHttpStatusCode(error: Throwable?): Int? {
            var cursor: Throwable? = error
            var depth = 0
            while (cursor != null && depth < 7) {
                if (cursor is HttpDataSource.InvalidResponseCodeException) {
                    return cursor.responseCode
                }
                val msg = cursor.message
                if (!msg.isNullOrBlank()) {
                    val matched = HTTP_CODE_REGEX.find(msg)?.groupValues?.getOrNull(1)?.toIntOrNull()
                    if (matched != null) return matched
                }
                cursor = cursor.cause
                depth++
            }
            return null
        }

        internal fun isExpiredOrForbiddenHttpCode(code: Int?): Boolean =
            code == 403 || code == 404 || code == 410 || code == 416

        internal fun isBehindLiveWindowError(error: PlaybackException): Boolean {
            if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) return true
            var cursor: Throwable? = error
            var depth = 0
            while (cursor != null && depth < 7) {
                if (cursor is androidx.media3.exoplayer.source.BehindLiveWindowException) return true
                cursor = cursor.cause
                depth++
            }
            return false
        }

        internal fun isTransientNetworkFailure(error: PlaybackException, httpCode: Int?): Boolean {
            if (httpCode == 429 || (httpCode != null && httpCode in 500..599)) return true
            if (error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
                error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ||
                error.errorCode == PlaybackException.ERROR_CODE_IO_UNSPECIFIED
            ) {
                return true
            }
            var cursor: Throwable? = error
            var depth = 0
            while (cursor != null && depth < 7) {
                if (cursor is SocketTimeoutException ||
                    cursor is UnknownHostException ||
                    cursor is ConnectException ||
                    cursor is SSLException ||
                    cursor is EOFException ||
                    (httpCode == null && cursor is java.io.IOException)
                ) {
                    return true
                }
                cursor = cursor.cause
                depth++
            }
            return false
        }
    }

    private val _state = MutableStateFlow(PlayerState())
    val state: StateFlow<PlayerState> = _state.asStateFlow()

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controllerReadyDeferred: CompletableDeferred<MediaController?>? = null
    private var mediaController: MediaController? = null
    private var progressJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var loadTrackJob: Job? = null
    private var errorRecoveryJob: Job? = null
    private var fadeJob: Job? = null
    private var preloadJob: Job? = null
    private var nextTrackCachePrewarmJob: Job? = null
    private var crossfadeJob: Job? = null
    private var relatedQueueJob: Job? = null
    private var smartShuffleJob: Job? = null
    private var upcomingPrefetchJob: Job? = null
    private var backgroundCacheJob: Job? = null
    private var djDuckJob: Job? = null
    private var ambientPaletteJob: Job? = null
    private var localReadyCheckJob: Job? = null
    @Volatile private var activeMediaTrackId: String? = null
    @Volatile private var cachedLocalReadyKey: String? = null
    @Volatile private var cachedLocalReadyValue: Boolean = false
    @Volatile private var lastLocalReadyCheckMs: Long = 0L
    private val sessionPlayedIds = LinkedHashSet<String>()
    private var preSmartShuffleUpcomingSnapshot: List<Track>? = null

    private var pendingFadeIn: Boolean = false
    private var isFadingOutForSwitch: Boolean = false
    @Volatile private var isDuckedForDj: Boolean = false
    @Volatile private var isCrossfadingActive: Boolean = false
    @Volatile private var plannedShuffleNextIndex: Int? = null
    @Volatile private var preloadedDeck: PreloadedDeck? = null
    @Volatile private var preloadingTrackId: String? = null
    @Volatile private var cachePrewarmedNextTrackId: String? = null

    private var pendingTrack: Track? = null
    private var errorTrackingTrackId: String? = null
    private var transientRetryCount: Int = 0
    private var urlRefreshRetryCount: Int = 0
    private var prematureEofRetryTrackId: String? = null
    private var stallTrackId: String? = null
    private var stallStartElapsedMs: Long = 0L
    private var stallLastBufferedMs: Long = -1L
    private var stallRecoveryCount: Int = 0
    private var fallbackAttemptedTrackId: String? = null
    private var backupEngineAttemptedTrackId: String? = null
    private var freshReextractAttemptedTrackId: String? = null
    private var videoAudioFallbackTrackId: String? = null
    private var remainingCandidateUrls: ArrayDeque<String> = ArrayDeque()

    private val aiCrossfadeEngine = com.example.ai.AiCrossfadeEngine()
    private var aiCrossfadePlanJob: Job? = null
    @Volatile private var activeAiCrossfadePlan: com.example.ai.AiCrossfadePlan? = null
    @Volatile private var aiPlanningPairKey: String? = null

    @Volatile
    var audioQuality: AudioQuality = AudioQuality.HIGH

    @Volatile
    var preferVideoPlayback: Boolean = false

    @Volatile
    var fadeTransitionEnabled: Boolean = true

    @Volatile
    var fadeDurationMs: Int = 3000

    @Volatile
    var aiCrossfadeEnabled: Boolean = true

    /**
     * Tracks whether the Activity UI is visible in foreground.
     * In background (screen off or minimized), AuraPlayerController drops polling frequency by 10x
     * and avoids spawning unattached secondary crossfade ExoPlayers so Android/OEM battery managers
     * never throttle or kill the playback process.
     */
    @Volatile
    private var isUiInForeground: Boolean = true

    fun setUiInForeground(inForeground: Boolean) {
        val changed = isUiInForeground != inForeground
        isUiInForeground = inForeground
        if (!inForeground) {
            if (!isCrossfadingActive) {
                releasePreloadedDeck()
            }
        } else if (changed) {
            val ctrl = mediaController
            if (ctrl == null) {
                connectToService()
            } else {
                val pos = ctrl.currentPosition.coerceAtLeast(0L)
                val dur = ctrl.duration.takeIf { it > 0L }
                    ?: ((_state.value.currentTrack?.durationSec ?: 0) * 1000L)
                _state.update {
                    it.copy(
                        positionMs = pos,
                        durationMs = dur,
                        isPlaying = ctrl.isPlaying
                    )
                }
            }
        }
    }

    /** v2.9: Skip disliked/blocked tracks automatically during queue/radio advancement. */
    @Volatile
    var shouldAutoSkipTrack: ((Track) -> Boolean)? = null

    /** v2.9: Reports real listened duration (ms) when a track session ends or switches. */
    @Volatile
    var onListeningSessionRecorded: ((Track, Long) -> Unit)? = null

    private var activeAnalyticsTrack: Track? = null
    private var activeAnalyticsListenedMs: Long = 0L
    private var lastAnalyticsPollMs: Long = 0L

    private fun flushListeningSession() {
        val track = activeAnalyticsTrack
        val ms = activeAnalyticsListenedMs
        activeAnalyticsTrack = null
        activeAnalyticsListenedMs = 0L
        lastAnalyticsPollMs = 0L
        if (track != null && ms >= 5_000L) {
            onListeningSessionRecorded?.invoke(track, ms)
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isCrossfadingActive) return
            _state.update { it.copy(isPlaying = isPlaying) }
            if (isPlaying && pendingFadeIn) {
                pendingFadeIn = false
                if (fadeTransitionEnabled) {
                    startVolumeFadeIn(fadeDurationMs.toLong().coerceAtMost(2400L))
                } else {
                    mediaController?.volume = 1.0f
                }
            }
            if (!isPlaying) {
                AudioSpectrumBus.reset()
            }
        }

        override fun onTracksChanged(tracks: Tracks) {
            if (isCrossfadingActive) return
            updateAudioFormatTelemetry(tracks)
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (isCrossfadingActive) return
            val buffering = playbackState == Player.STATE_BUFFERING
            if (buffering) {
                AuraMediaCache.boostPrimaryPlaybackPriority(3_000L)
            }
            _state.update { it.copy(isBuffering = buffering) }
            if (playbackState == Player.STATE_READY) {
                // Stream recovered cleanly -> reset transient network backoff & stall watchdog counters
                transientRetryCount = 0
                stallStartElapsedMs = 0L
                stallLastBufferedMs = -1L
                val ctrl = mediaController
                if (ctrl != null && ctrl.volume < 0.98f && !pendingFadeIn && !isCrossfadingActive &&
                    !isFadingOutForSwitch && !isDuckedForDj && fadeJob?.isActive != true
                ) {
                    ctrl.volume = 1.0f
                }
                val dur = ctrl?.duration?.takeIf { it > 0L }
                if (dur != null) {
                    _state.update { it.copy(durationMs = dur) }
                }
                ctrl?.currentTracks?.let { updateAudioFormatTelemetry(it) }
            }
            if (playbackState == Player.STATE_ENDED) {
                val active = _state.value.currentTrack
                val expectedId = active?.id
                if (activeMediaTrackId != null && expectedId != null && activeMediaTrackId != expectedId) {
                    return
                }
                // Premature-EOF guard: if a remote song abruptly hits STATE_ENDED > 8s before its known
                // duration (e.g. CDN cut connection mid-song), evict corrupt SimpleCache, refresh the URL,
                // and resume seamlessly at the exact position instead of dropping the rest of the track!
                val ctrl = mediaController
                val posMs = (ctrl?.currentPosition ?: _state.value.positionMs).coerceAtLeast(0L)
                val knownDurMs = maxOf(
                    ctrl?.duration?.takeIf { it > 0L } ?: 0L,
                    _state.value.durationMs,
                    (active?.durationSec ?: 0) * 1000L
                )
                val isRemote = active != null &&
                    (active.sourceType == TrackSource.PIPED || active.sourceType == TrackSource.SOUNDCLOUD)
                val isPrematureEof = isRemote &&
                    knownDurMs > 30_000L &&
                    posMs in 5_000L until (knownDurMs - 8_000L) &&
                    prematureEofRetryTrackId != active.id
                if (isPrematureEof && active != null) {
                    prematureEofRetryTrackId = active.id
                    Log.w(TAG, "Premature EOF at ${posMs}ms / ${knownDurMs}ms for ${active.id} — evicting cache and resuming")
                    val trackCacheKey = if (active.sourceType == TrackSource.SOUNDCLOUD) active.streamUrl else active.id
                    scope.launch(Dispatchers.IO) {
                        AuraMediaCache.evictTrackFromSimpleCache(appContext, active.id, audioQuality)
                        youtubeService.invalidateStreamCache(trackCacheKey)
                        withContext(Dispatchers.Main) {
                            if (_state.value.currentTrack?.id == active.id) {
                                loadAndPlayTrack(
                                    track = active,
                                    resumePositionMs = posMs,
                                    preserveRecoveryCounters = true
                                )
                            }
                        }
                    }
                    return
                }
                AudioSpectrumBus.reset()
                handleTrackEnded()
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            if (isCrossfadingActive) return
            val httpCode = extractHttpStatusCode(error)
            Log.e(TAG, "ExoPlayer error (http=$httpCode, code=${error.errorCode}): ${error.message}", error)
            val active = _state.value.currentTrack
            val resumePosMs = (mediaController?.currentPosition ?: _state.value.positionMs).coerceAtLeast(0L)
            val currentUriScheme = mediaController?.currentMediaItem?.localConfiguration?.uri?.scheme
            if (active != null && (active.sourceType == TrackSource.PIPED || active.sourceType == TrackSource.SOUNDCLOUD)) {
                handleRemotePlaybackError(
                    active = active,
                    error = error,
                    httpCode = httpCode,
                    resumePosMs = resumePosMs,
                    currentUriScheme = currentUriScheme
                )
                return
            }
            failPlaybackCleanly(error, resumePosMs)
        }
    }

    private fun handleRemotePlaybackError(
        active: Track,
        error: PlaybackException,
        httpCode: Int?,
        resumePosMs: Long,
        currentUriScheme: String?
    ) {
        if (errorTrackingTrackId != active.id) {
            errorTrackingTrackId = active.id
            transientRetryCount = 0
            urlRefreshRetryCount = 0
        }
        errorRecoveryJob?.cancel()
        // Keep seekhead anchored at resumePosMs and show smooth buffering state during auto-recovery
        _state.update {
            it.copy(
                isBuffering = true,
                positionMs = if (resumePosMs > 0L) resumePosMs else it.positionMs,
                lastError = null
            )
        }
        AuraMediaCache.boostPrimaryPlaybackPriority(
            durationMs = 5_000L,
            activeCacheKey = AuraMediaCache.audioCacheKey(active.id, audioQuality)
        )

        val activeVideoMode = preferVideoPlayback && active.isYouTubeVideo
        val trackCacheKey = if (active.sourceType == TrackSource.SOUNDCLOUD) active.streamUrl else active.id

        errorRecoveryJob = scope.launch {
            // 0. If error happened on a corrupted local file, purge it; otherwise check if a completed local cache exists
            val readyLocal = withContext(Dispatchers.IO) {
                if (currentUriScheme == "file") {
                    AuraMediaCache.deleteCompletedTrackFile(appContext, active.id, audioQuality)
                    null
                } else if (!activeVideoMode) {
                    AuraMediaCache.getCompletedTrackFile(appContext, active.id, audioQuality)
                } else {
                    null
                }
            }
            if (!isActive || _state.value.currentTrack?.id != active.id) return@launch
            if (readyLocal != null) {
                Log.d(TAG, "Mid-song recovery handoff to completed local cache at ${resumePosMs}ms for ${active.id}")
                loadAndPlayTrack(
                    track = active,
                    overrideUri = Uri.fromFile(readyLocal),
                    resumePositionMs = resumePosMs,
                    preserveRecoveryCounters = true
                )
                return@launch
            }

            // 1. HTTP 403 / 404 / 410 / 416 or BehindLiveWindowException (Expired stream URL or Wi-Fi <-> 5G IP change):
            //    Immediately discard stale cached URLs and extract a fresh signed stream URL with exponential backoff,
            //    resuming seamlessly at exact currentPosition!
            if (isExpiredOrForbiddenHttpCode(httpCode) || isBehindLiveWindowError(error)) {
                withContext(Dispatchers.IO) {
                    AuraMediaCache.evictTrackFromSimpleCache(appContext, active.id, audioQuality)
                }
                youtubeService.invalidateStreamCache(trackCacheKey)
                remainingCandidateUrls.clear()
                if (urlRefreshRetryCount < EXPIRED_URL_BACKOFF_MS.size) {
                    val attemptIdx = urlRefreshRetryCount++
                    val backoffMs = EXPIRED_URL_BACKOFF_MS[attemptIdx]
                    val tryBackupEngine = attemptIdx == 1 && active.sourceType == TrackSource.PIPED
                    Log.w(
                        TAG,
                        "HTTP $httpCode expired/forbidden URL for ${active.id} — auto-refresh #${attemptIdx + 1} " +
                            "after ${backoffMs}ms (backup=$tryBackupEngine) at ${resumePosMs}ms"
                    )
                    delay(backoffMs)
                    if (!isActive || _state.value.currentTrack?.id != active.id) return@launch
                    loadAndPlayTrack(
                        track = active,
                        useBackupExtractor = tryBackupEngine,
                        resumePositionMs = resumePosMs,
                        preserveRecoveryCounters = true
                    )
                    return@launch
                }
            }

            // 2. Transient network drop / timeout / DNS blip:
            //    Exponential backoff retry keeping SimpleCache intact and seeking back to resumePosMs!
            if (isTransientNetworkFailure(error, httpCode) && transientRetryCount < TRANSIENT_NET_BACKOFF_MS.size) {
                val attemptIdx = transientRetryCount++
                val backoffMs = TRANSIENT_NET_BACKOFF_MS[attemptIdx]
                Log.w(
                    TAG,
                    "Transient network drop for ${active.id} — exponential retry #${attemptIdx + 1} " +
                        "after ${backoffMs}ms at ${resumePosMs}ms"
                )
                delay(backoffMs)
                if (!isActive || _state.value.currentTrack?.id != active.id) return@launch
                val ctrl = mediaController?.takeIf { it.isConnected }
                if (attemptIdx < 2 && ctrl != null && ctrl.mediaItemCount > 0) {
                    withContext(Dispatchers.Main) {
                        if (!isActive || _state.value.currentTrack?.id != active.id) return@withContext
                        if (resumePosMs > 0L) ctrl.seekTo(resumePosMs)
                        ctrl.playWhenReady = true
                        ctrl.prepare()
                    }
                    return@launch
                } else {
                    withContext(Dispatchers.IO) {
                        AuraMediaCache.evictTrackFromSimpleCache(appContext, active.id, audioQuality)
                    }
                    youtubeService.invalidateStreamCache(trackCacheKey)
                    loadAndPlayTrack(
                        track = active,
                        resumePositionMs = resumePosMs,
                        preserveRecoveryCounters = true
                    )
                    return@launch
                }
            }

            // 3. Codec / container / other stream failure: evict possibly corrupt SimpleCache, try alternate format, backup engine, then fresh re-extract
            withContext(Dispatchers.IO) {
                AuraMediaCache.evictTrackFromSimpleCache(appContext, active.id, audioQuality)
            }
            youtubeService.invalidateStreamCache(trackCacheKey)
            val nextUrl = remainingCandidateUrls.removeFirstOrNull()
            if (!nextUrl.isNullOrBlank()) {
                Log.w(TAG, "Retrying alternate extracted format at ${resumePosMs}ms for ${active.id}")
                loadAndPlayTrack(
                    track = active,
                    overrideUri = Uri.parse(nextUrl),
                    resumePositionMs = resumePosMs,
                    preserveRecoveryCounters = true
                )
                return@launch
            }
            if (active.sourceType == TrackSource.PIPED && backupEngineAttemptedTrackId != active.id) {
                backupEngineAttemptedTrackId = active.id
                Log.w(TAG, "Trying backup extraction engine at ${resumePosMs}ms for ${active.id}")
                delay(300L)
                if (!isActive || _state.value.currentTrack?.id != active.id) return@launch
                loadAndPlayTrack(
                    track = active,
                    useBackupExtractor = true,
                    resumePositionMs = resumePosMs,
                    preserveRecoveryCounters = true
                )
                return@launch
            }
            if (freshReextractAttemptedTrackId != active.id) {
                freshReextractAttemptedTrackId = active.id
                Log.w(TAG, "Performing fresh stream re-extraction recovery at ${resumePosMs}ms for ${active.id}")
                delay(500L)
                if (!isActive || _state.value.currentTrack?.id != active.id) return@launch
                loadAndPlayTrack(
                    track = active,
                    resumePositionMs = resumePosMs,
                    preserveRecoveryCounters = true
                )
                return@launch
            }

            // 4. Video -> Audio graceful degradation
            if (activeVideoMode && videoAudioFallbackTrackId != active.id) {
                videoAudioFallbackTrackId = active.id
                preferVideoPlayback = false
                backupEngineAttemptedTrackId = null
                remainingCandidateUrls.clear()
                AuraVideoSurfaceHost.resetVideoFrame()
                _state.update { it.copy(isVideoModeActive = false, isLoadingVideoStream = false) }
                onToast("Không phát được video YouTube — chuyển sang nhạc nền")
                loadAndPlayTrack(
                    track = active,
                    resumePositionMs = resumePosMs,
                    preserveRecoveryCounters = true
                )
                return@launch
            }

            // 5. Never hijack a mid-song track (> 5s listened) with an unrelated DemoCatalog ambient song!
            //    Only use DemoCatalog fallback if initial track startup (<= 5s) could not reach any remote source.
            if (resumePosMs <= 5_000L && fallbackAttemptedTrackId != active.id) {
                fallbackAttemptedTrackId = active.id
                onToast("Remote stream blocked — playing AuraMusic ambient fallback")
                loadAndPlayTrack(
                    track = active,
                    forceDemoFallback = true,
                    preserveRecoveryCounters = true
                )
                return@launch
            }

            failPlaybackCleanly(error, resumePosMs)
        }
    }

    private fun failPlaybackCleanly(error: PlaybackException, resumePosMs: Long) {
        AudioSpectrumBus.reset()
        _state.update {
            it.copy(
                isPlaying = false,
                isBuffering = false,
                isLoadingVideoStream = false,
                positionMs = if (resumePosMs > 0L) resumePosMs else it.positionMs,
                lastError = error.localizedMessage
            )
        }
        onToast("Mạng gián đoạn — bấm Phát để tiếp tục tại đúng vị trí đang nghe")
    }

    init {
        connectToService()
        startProgressTicker()
    }

    @OptIn(UnstableApi::class)
    private fun updateAudioFormatTelemetry(tracks: Tracks) {
        var selectedFormat: Format? = null
        for (group in tracks.groups) {
            if (group.type == C.TRACK_TYPE_AUDIO && group.isSelected) {
                for (i in 0 until group.length) {
                    if (group.isTrackSelected(i)) {
                        selectedFormat = group.getTrackFormat(i)
                        break
                    }
                }
            }
            if (selectedFormat != null) break
        }

        val rawBitrateBps = selectedFormat?.let { fmt ->
            when {
                fmt.averageBitrate > 0 -> fmt.averageBitrate
                fmt.peakBitrate > 0 -> fmt.peakBitrate
                fmt.bitrate > 0 -> fmt.bitrate
                else -> -1
            }
        } ?: -1

        val kbps = if (rawBitrateBps > 0) {
            (rawBitrateBps / 1000).coerceIn(32, 3200)
        } else {
            // Estimate from active offline file size or configured quality tier when container omits bitrate
            val active = _state.value.currentTrack
            val offlineFile = active?.let { OfflineDownloadManager.getOfflineAudioFile(appContext, it.id) }
            val durSec = (_state.value.durationMs / 1000L).takeIf { it > 10L }
                ?: active?.durationSec?.toLong()?.takeIf { it > 10L }
            if (offlineFile != null && durSec != null) {
                ((offlineFile.length() * 8L) / (durSec * 1000L)).toInt().coerceIn(64, 1411)
            } else {
                when (audioQuality) {
                    AudioQuality.HIGH -> 160
                    AudioQuality.MEDIUM -> 128
                    AudioQuality.DATA_SAVER -> 64
                }
            }
        }

        val sampleHz = selectedFormat?.sampleRate?.takeIf { it > 0 } ?: 48_000
        val mime = selectedFormat?.sampleMimeType.orEmpty().lowercase()
        val codec = when {
            mime.contains("opus") -> "OPUS"
            mime.contains("mp4a") || mime.contains("aac") -> "AAC"
            mime.contains("flac") -> "FLAC"
            mime.contains("mpeg") -> "MP3"
            mime.contains("vorbis") -> "OGG"
            else -> null
        }

        _state.update {
            it.copy(
                audioBitrateKbps = kbps,
                audioSampleRateHz = sampleHz,
                audioCodecLabel = codec
            )
        }
    }

    /**
     * Converts [AuraPlaybackService] from a bound-only service into a started + bound service
     * while the UI is in the foreground so exiting/finishing the Activity never tears down audio.
     */
    private fun ensureServiceStarted() {
        if (!isUiInForeground) return
        runCatching {
            appContext.startService(Intent(appContext, AuraPlaybackService::class.java))
        }.onFailure {
            Log.d(TAG, "Skipping foreground startService promotion: ${it.message}")
        }
    }

    private fun connectToService() {
        val existing = mediaController
        if (existing != null && existing.isConnected) {
            controllerReadyDeferred?.complete(existing)
            return
        }
        val inFlight = controllerFuture
        if (inFlight != null && !inFlight.isDone) return
        if (controllerReadyDeferred == null || controllerReadyDeferred?.isCompleted == true) {
            controllerReadyDeferred = CompletableDeferred()
        }
        val deferredRef = controllerReadyDeferred
        try {
            val sessionToken = SessionToken(appContext, ComponentName(appContext, AuraPlaybackService::class.java))
            val future = MediaController.Builder(appContext, sessionToken)
                .setListener(object : MediaController.Listener {
                    override fun onDisconnected(controller: MediaController) {
                        if (mediaController === controller) {
                            mediaController = null
                            controllerFuture = null
                            controllerReadyDeferred = null
                        }
                    }
                })
                .buildAsync()
            controllerFuture = future
            future.addListener(
                {
                    try {
                        val controller = future.get()
                        mediaController = controller
                        controller.removeListener(playerListener)
                        controller.addListener(playerListener)
                        controller.playbackParameters = PlaybackParameters(_state.value.playbackSpeed)
                        deferredRef?.complete(controller)
                        pendingTrack?.let { track ->
                            pendingTrack = null
                            if (loadTrackJob?.isActive != true) {
                                loadAndPlayTrack(track)
                            }
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "Failed to connect MediaController", e)
                        controllerFuture = null
                        deferredRef?.complete(null)
                    }
                },
                ContextCompat.getMainExecutor(appContext)
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initiate MediaController connection", e)
            controllerFuture = null
            deferredRef?.complete(null)
        }
    }

    /**
     * Suspends until [MediaController] finishes connecting to [AuraPlaybackService], allowing
     * [resolvePlayableMedia] to extract the audio stream URL in parallel during cold start!
     */
    private suspend fun awaitMediaController(timeoutMs: Long = 5_000L): MediaController? {
        mediaController?.takeIf { it.isConnected }?.let { return it }
        withContext(Dispatchers.Main) {
            ensureServiceStarted()
            connectToService()
        }
        val deferred = controllerReadyDeferred ?: return mediaController?.takeIf { it.isConnected }
        return withTimeoutOrNull(timeoutMs) { deferred.await() }
            ?: mediaController?.takeIf { it.isConnected }
    }

    private fun isCachedLocalTrackReady(trackId: String): Boolean {
        val key = "${trackId}_${audioQuality.name}"
        val now = android.os.SystemClock.elapsedRealtime()
        if (cachedLocalReadyKey != key) {
            cachedLocalReadyKey = key
            cachedLocalReadyValue = false
            lastLocalReadyCheckMs = 0L
        }
        if (now - lastLocalReadyCheckMs >= 2_500L && localReadyCheckJob?.isActive != true) {
            lastLocalReadyCheckMs = now
            val qualitySnapshot = audioQuality
            localReadyCheckJob = scope.launch(Dispatchers.IO) {
                val ready = AuraMediaCache.getCompletedTrackFile(appContext, trackId, qualitySnapshot) != null
                if (cachedLocalReadyKey == "${trackId}_${qualitySnapshot.name}") {
                    cachedLocalReadyValue = ready
                }
            }
        }
        return cachedLocalReadyValue
    }

    private fun startProgressTicker() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (isActive) {
                val ctrl = mediaController
                val foreground = isUiInForeground
                if (ctrl != null && !isCrossfadingActive) {
                    val active = _state.value.currentTrack
                    val pos = ctrl.currentPosition.coerceAtLeast(0L)
                    val dur = ctrl.duration.takeIf { it > 0L }
                        ?: ((active?.durationSec ?: 0) * 1000L)
                    val localReady = active != null && (
                        active.sourceType == TrackSource.LOCAL ||
                            active.sourceType == TrackSource.DEMO ||
                            ctrl.currentMediaItem?.localConfiguration?.uri?.scheme == "file" ||
                            isCachedLocalTrackReady(active.id)
                        )
                    val rawBuffered = ctrl.bufferedPosition.coerceAtLeast(pos)
                    val buffered = if (localReady && dur > 0L) dur else rawBuffered.coerceAtMost(dur.coerceAtLeast(rawBuffered))

                    if (ctrl.isPlaying || buffered != _state.value.bufferedPositionMs || localReady != _state.value.isLocalInstantSeekReady) {
                        _state.update {
                            it.copy(
                                positionMs = if (ctrl.isPlaying) pos else it.positionMs,
                                bufferedPositionMs = buffered,
                                durationMs = dur,
                                isLocalInstantSeekReady = localReady
                            )
                        }
                    }
                }
                if (ctrl != null && ctrl.isPlaying && !isCrossfadingActive) {
                    val pos = ctrl.currentPosition.coerceAtLeast(0L)
                    val dur = ctrl.duration.takeIf { it > 0L }
                        ?: ((_state.value.currentTrack?.durationSec ?: 0) * 1000L)

                    val currentState = _state.value
                    val canAutoAdvance = dur > 10_000L &&
                        currentState.repeatMode != RepeatMode.ONE &&
                        currentState.sleepTimerMode != SleepTimerMode.END_OF_TRACK

                    if (canAutoAdvance) {
                        val remaining = dur - pos
                        val reached70Percent = dur > 0L && pos >= (dur * PRELOAD_PROGRESS_RATIO).toLong()
                        val inFinalLeadWindow = remaining in 1L..PRELOAD_LEAD_TIME_MS

                        // Stage 1 Preload (Foreground + Background): once the active song reaches 70%
                        // or <= 20s remaining (and is not rebuffering), resolve next track's stream URL,
                        // preload its first 512 KB (~28s audio) into SimpleCache, and ask AI AutoMix to plan the blend!
                        if (!currentState.isBuffering && (reached70Percent || inFinalLeadWindow)) {
                            maybePrewarmNextTrackInCache(currentState)
                            if (fadeTransitionEnabled && aiCrossfadeEnabled) {
                                maybePlanAiCrossfade(currentState)
                            }
                        }

                        // Stage 2 Foreground Crossfade Deck: spin up secondary ExoPlayer shortly before
                        // crossfade window (reads straight from already-warmed SimpleCache in <30ms!).
                        if (foreground) {
                            val nextIdxForPlan = peekNextQueueIndex(currentState)
                            val nextTrackForPlan = nextIdxForPlan?.let { currentState.queue.getOrNull(it) }
                            val matchingAiPlan = if (aiCrossfadeEnabled && currentState.currentTrack != null && nextTrackForPlan != null) {
                                activeAiCrossfadePlan?.takeIf {
                                    it.fromTrackId == currentState.currentTrack.id && it.toTrackId == nextTrackForPlan.id
                                }
                            } else {
                                null
                            }
                            val crossfadeWindowMs = (matchingAiPlan?.outroLeadMs ?: fadeDurationMs.toLong())
                                .coerceIn(1_200L, 14_000L)
                            val effectiveBlendMs = (matchingAiPlan?.crossfadeDurationMs ?: crossfadeWindowMs)
                                .coerceIn(1_200L, 10_000L)
                            val deckLeadWindowMs = (crossfadeWindowMs + 10_000L).coerceIn(12_000L, PRELOAD_LEAD_TIME_MS)
                            if (fadeTransitionEnabled && remaining in 1L..deckLeadWindowMs) {
                                maybePreloadNextTrack(currentState)
                            }

                            if (fadeTransitionEnabled && !isFadingOutForSwitch && !isDuckedForDj && fadeJob?.isActive != true &&
                                dur > crossfadeWindowMs + 2500L && remaining in 1L..crossfadeWindowMs
                            ) {
                                val readyDeck = preloadedDeck
                                if (readyDeck != null && readyDeck.isReady) {
                                    preloadedDeck = null
                                    preloadingTrackId = null
                                    val aiPlanForDeck = matchingAiPlan?.takeIf { it.toTrackId == readyDeck.track.id }
                                    startSynchronizedCrossfade(
                                        deck = readyDeck,
                                        crossfadeMs = minOf(remaining, effectiveBlendMs).coerceIn(1_200L, 10_000L),
                                        aiPlan = aiPlanForDeck
                                    )
                                } else {
                                    val linear = (remaining.toFloat() / crossfadeWindowMs.toFloat()).coerceIn(0f, 1f)
                                    ctrl.volume = (linear * linear).coerceIn(0.02f, 1.0f)
                                }
                            } else if (ctrl.volume < 0.99f && !pendingFadeIn && !isFadingOutForSwitch && !isDuckedForDj && fadeJob?.isActive != true) {
                                ctrl.volume = 1.0f
                            }
                        } else if (ctrl.volume < 0.99f && !pendingFadeIn && !isFadingOutForSwitch && !isDuckedForDj && fadeJob?.isActive != true) {
                            ctrl.volume = 1.0f
                        }
                    }
                }
                // Buffering-stall watchdog: if ExoPlayer spins in STATE_BUFFERING for > 7.5s with zero
                // forward buffer progress (e.g. half-open TCP socket or silently throttled CDN edge),
                // automatically evict SimpleCache, refresh the stream URL, and resume at currentPosition!
                val activeForWatchdog = _state.value.currentTrack
                if (ctrl != null && !isCrossfadingActive &&
                    activeForWatchdog != null &&
                    (activeForWatchdog.sourceType == TrackSource.PIPED || activeForWatchdog.sourceType == TrackSource.SOUNDCLOUD) &&
                    ctrl.playbackState == Player.STATE_BUFFERING &&
                    ctrl.playWhenReady &&
                    loadTrackJob?.isActive != true &&
                    errorRecoveryJob?.isActive != true
                ) {
                    val nowElapsed = android.os.SystemClock.elapsedRealtime()
                    val curBuf = ctrl.bufferedPosition.coerceAtLeast(0L)
                    if (stallTrackId != activeForWatchdog.id || curBuf != stallLastBufferedMs) {
                        stallTrackId = activeForWatchdog.id
                        stallLastBufferedMs = curBuf
                        stallStartElapsedMs = nowElapsed
                    } else if (stallStartElapsedMs > 0L &&
                        nowElapsed - stallStartElapsedMs >= 7_500L &&
                        stallRecoveryCount < 2
                    ) {
                        stallRecoveryCount++
                        stallStartElapsedMs = nowElapsed
                        val resumePos = ctrl.currentPosition.coerceAtLeast(0L)
                        val cacheKey = if (activeForWatchdog.sourceType == TrackSource.SOUNDCLOUD) {
                            activeForWatchdog.streamUrl
                        } else {
                            activeForWatchdog.id
                        }
                        Log.w(TAG, "Buffering stall >7.5s for ${activeForWatchdog.id} at ${resumePos}ms — refreshing stream (#$stallRecoveryCount)")
                        withContext(Dispatchers.IO) {
                            AuraMediaCache.evictTrackFromSimpleCache(appContext, activeForWatchdog.id, audioQuality)
                            youtubeService.invalidateStreamCache(cacheKey)
                        }
                        loadAndPlayTrack(
                            track = activeForWatchdog,
                            useBackupExtractor = stallRecoveryCount >= 2 && activeForWatchdog.sourceType == TrackSource.PIPED,
                            resumePositionMs = resumePos,
                            preserveRecoveryCounters = true
                        )
                    }
                } else {
                    stallStartElapsedMs = 0L
                    stallLastBufferedMs = -1L
                }

                // v2.9 real listening session timer (counts only while actively playing)
                val activeTrack = _state.value.currentTrack
                val nowWallMs = System.currentTimeMillis()
                if (activeTrack != null) {
                    if (activeAnalyticsTrack?.id != activeTrack.id) {
                        flushListeningSession()
                        activeAnalyticsTrack = activeTrack
                        lastAnalyticsPollMs = nowWallMs
                    } else if (ctrl?.isPlaying == true) {
                        val delta = (nowWallMs - lastAnalyticsPollMs).coerceIn(0L, 2_500L)
                        activeAnalyticsListenedMs += delta
                        lastAnalyticsPollMs = nowWallMs
                    } else {
                        lastAnalyticsPollMs = nowWallMs
                    }
                }
                val tickDelayMs = when {
                    ctrl?.isPlaying == true && foreground -> 150L
                    ctrl?.isPlaying == true -> 1_200L
                    else -> 2_000L
                }
                delay(tickDelayMs)
            }
        }
    }

    private fun peekNextQueueIndex(current: PlayerState): Int? {
        if (current.queue.size <= 1) {
            return if (current.repeatMode == RepeatMode.ALL && current.queue.size == 1) 0 else null
        }
        val skipPredicate = shouldAutoSkipTrack
        if (current.shuffleMode == ShuffleMode.STANDARD) {
            val pinned = plannedShuffleNextIndex
            if (pinned != null && pinned in current.queue.indices && pinned != current.currentIndex) {
                val pinnedTrack = current.queue[pinned]
                if (skipPredicate == null || !skipPredicate(pinnedTrack)) {
                    return pinned
                }
            }
            val eligible = current.queue.indices.filter { idx ->
                idx != current.currentIndex && (skipPredicate == null || !skipPredicate(current.queue[idx]))
            }
            val chosen = if (eligible.isNotEmpty()) {
                eligible.random()
            } else {
                (current.currentIndex + 1) % current.queue.size
            }
            plannedShuffleNextIndex = chosen
            return chosen
        }
        // In SMART shuffle mode, upcoming tracks are already shuffled and woven with ✨ Smart Picks in order.

        // Linear scan skipping disliked/blocked tracks up to one full pass
        val total = current.queue.size
        var candidate = current.currentIndex + 1
        var checked = 0
        while (checked < total) {
            if (candidate >= total) {
                if (current.repeatMode == RepeatMode.ALL) {
                    candidate = 0
                } else {
                    return null
                }
            }
            if (candidate == current.currentIndex && checked > 0) return null
            val candidateTrack = current.queue[candidate]
            if (skipPredicate == null || !skipPredicate(candidateTrack)) {
                return candidate
            }
            candidate++
            checked++
        }
        return if (current.currentIndex + 1 < total) current.currentIndex + 1 else if (current.repeatMode == RepeatMode.ALL) 0 else null
    }

    /**
     * Proactively resolves the next queued track's stream URL and pre-caches its initial 512 KB
     * (~25-32s of audio) straight into Media3 [AuraMediaCache] SimpleCache once the current song
     * reaches 70% progress or <= 20s remaining. Works in both foreground and screen-off background!
     */
    private fun maybePrewarmNextTrackInCache(currentState: PlayerState) {
        if (preferVideoPlayback) return
        val nextIndex = peekNextQueueIndex(currentState) ?: return
        val nextTrack = currentState.queue.getOrNull(nextIndex) ?: return
        if (nextTrack.id == currentState.currentTrack?.id) return
        if (cachePrewarmedNextTrackId == nextTrack.id) return

        cachePrewarmedNextTrackId = nextTrack.id
        nextTrackCachePrewarmJob?.cancel()
        val qualitySnapshot = audioQuality
        nextTrackCachePrewarmJob = scope.launch(Dispatchers.IO) {
            try {
                if (nextTrack.sourceType != TrackSource.PIPED && nextTrack.sourceType != TrackSource.SOUNDCLOUD) {
                    return@launch
                }
                if (OfflineDownloadManager.getOfflineAudioFile(appContext, nextTrack.id) != null) {
                    _state.update { it.copy(preloadedNextTrackTitle = nextTrack.title) }
                    return@launch
                }
                if (AuraMediaCache.hasCachedHeadOrFullTrack(appContext, nextTrack.id, qualitySnapshot)) {
                    // Still ensure URL cache is fresh for seamless continuation beyond head bytes
                    if (nextTrack.sourceType == TrackSource.SOUNDCLOUD) {
                        youtubeService.extractSoundCloudStream(nextTrack.streamUrl, qualitySnapshot)
                    } else if (!nextTrack.streamUrl.startsWith("http")) {
                        youtubeService.extractAudioStream(nextTrack.id, qualitySnapshot)
                    }
                    _state.update { it.copy(preloadedNextTrackTitle = nextTrack.title) }
                    return@launch
                }

                AuraMediaCache.yieldForPrimaryPlaybackIfNeeded()
                val streamUrl = when (nextTrack.sourceType) {
                    TrackSource.SOUNDCLOUD ->
                        youtubeService.extractSoundCloudStream(nextTrack.streamUrl, qualitySnapshot).streamUrl
                    TrackSource.PIPED ->
                        if (nextTrack.streamUrl.startsWith("http")) nextTrack.streamUrl
                        else youtubeService.extractAudioStream(nextTrack.id, qualitySnapshot).streamUrl
                    else -> null
                }
                if (!isActive || streamUrl.isNullOrBlank()) return@launch
                val ok = AuraMediaCache.precacheHeadBytes(
                    context = appContext,
                    trackId = nextTrack.id,
                    quality = qualitySnapshot,
                    url = streamUrl
                )
                if (ok && isActive) {
                    Log.d(TAG, "70% SimpleCache preload READY for next track: ${nextTrack.title}")
                    _state.update { it.copy(preloadedNextTrackTitle = nextTrack.title) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.d(TAG, "Next-track cache prewarm skipped for ${nextTrack.title}: ${e.message}")
                if (cachePrewarmedNextTrackId == nextTrack.id) {
                    cachePrewarmedNextTrackId = null
                }
            }
        }
    }

    @OptIn(UnstableApi::class)
    private fun buildCrossfadeDeckPlayer(): ExoPlayer {
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        // Read-only SimpleCache avoids holding any write lock that could stall primary MediaSession ExoPlayer!
        val dataSourceFactory = AuraMediaCache.buildReadOnlyCacheDataSourceFactory(appContext)
        val loadControl = AuraMediaCache.buildFastLoadControl()

        val renderersFactory = object : DefaultRenderersFactory(appContext) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioProcessors(arrayOf(AuraEqualizerAudioProcessor()))
                    .build()
            }
        }

        // handleAudioFocus = false so both decks overlap simultaneously during synchronized crossfade.
        // Shared SimpleCache ensures preloaded chunks hand off to AuraPlaybackService with 0ms re-buffering.
        return ExoPlayer.Builder(appContext, renderersFactory)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .setLoadControl(loadControl)
            .setAudioAttributes(audioAttributes, false)
            .build()
    }

    private fun maybePreloadNextTrack(currentState: PlayerState) {
        if (preferVideoPlayback || !isUiInForeground) return
        val nextIndex = peekNextQueueIndex(currentState) ?: return
        val nextTrack = currentState.queue.getOrNull(nextIndex) ?: return

        if (preloadedDeck?.track?.id == nextTrack.id || preloadingTrackId == nextTrack.id) {
            return
        }

        releasePreloadedDeck()
        preloadingTrackId = nextTrack.id
        preloadJob?.cancel()
        preloadJob = scope.launch {
            try {
                Log.d(TAG, "Crossfade window approaching — preparing deck from SimpleCache: ${nextTrack.title}")
                val resolved = resolvePlayableMedia(
                    track = nextTrack,
                    forceDemoFallback = false,
                    useBackupExtractor = false,
                    overrideUri = null
                ) ?: return@launch

                if (!isActive || preloadingTrackId != nextTrack.id) return@launch

                withContext(Dispatchers.Main) {
                    if (!isActive || preloadingTrackId != nextTrack.id) return@withContext
                    val deckPlayer = buildCrossfadeDeckPlayer()
                    val deck = PreloadedDeck(
                        track = nextTrack,
                        queueIndex = nextIndex,
                        mediaItem = resolved.mediaItem,
                        fallbackUrls = resolved.fallbackUrls,
                        player = deckPlayer,
                        isReady = false
                    )
                    deckPlayer.volume = 0f
                    deckPlayer.playWhenReady = false
                    deckPlayer.playbackParameters = PlaybackParameters(_state.value.playbackSpeed)
                    deckPlayer.addListener(object : Player.Listener {
                        override fun onPlaybackStateChanged(playbackState: Int) {
                            if (playbackState == Player.STATE_READY) {
                                deck.isReady = true
                                if (preloadedDeck === deck) {
                                    _state.update { it.copy(preloadedNextTrackTitle = nextTrack.title) }
                                }
                                Log.d(TAG, "Preloaded deck READY in RAM: ${nextTrack.title}")
                            }
                        }

                        override fun onPlayerError(error: PlaybackException) {
                            Log.w(TAG, "Preload deck error for ${nextTrack.title}: ${error.message}")
                            if (preloadedDeck === deck) {
                                releasePreloadedDeck()
                            }
                        }
                    })
                    deckPlayer.setMediaItem(resolved.mediaItem)
                    deckPlayer.prepare()
                    preloadedDeck = deck
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Preload failed silently for ${nextTrack.title}: ${e.message}")
                if (preloadingTrackId == nextTrack.id) {
                    preloadingTrackId = null
                }
            }
        }
    }

    /**
     * Asynchronously asks [AiCrossfadeEngine] (Gemini 3.5 Flash Lite with instant acoustic/genre
     * fallback) to compute the ideal outro lead, dead-intro skip offset, BPM tempo-glide ratio, and
     * gain curve for `(currentTrack -> nextTrack)` well before the crossfade window opens.
     */
    private fun maybePlanAiCrossfade(currentState: PlayerState) {
        if (preferVideoPlayback || !aiCrossfadeEnabled) return
        val outgoing = currentState.currentTrack ?: return
        val nextIndex = peekNextQueueIndex(currentState) ?: return
        val incoming = currentState.queue.getOrNull(nextIndex) ?: return
        if (outgoing.id == incoming.id) return

        val pairKey = "${outgoing.id}->${incoming.id}"
        val cached = aiCrossfadeEngine.getCachedPlan(outgoing.id, incoming.id)
        if (cached != null) {
            activeAiCrossfadePlan = cached
            return
        }
        if (aiPlanningPairKey == pairKey && aiCrossfadePlanJob?.isActive == true) return

        aiPlanningPairKey = pairKey
        aiCrossfadePlanJob?.cancel()
        aiCrossfadePlanJob = scope.launch(Dispatchers.IO) {
            try {
                val plan = aiCrossfadeEngine.planTransition(
                    outgoing = outgoing,
                    incoming = incoming,
                    fallbackDurationMs = fadeDurationMs
                )
                if (isActive && _state.value.currentTrack?.id == outgoing.id) {
                    activeAiCrossfadePlan = plan
                    Log.d(
                        TAG,
                        "AI AutoMix ready (${if (plan.isGeminiPlanned) "Gemini" else "Local"}): " +
                            "${outgoing.title} -> ${incoming.title} | ${plan.transitionBadge} " +
                            "(entry=+${plan.incomingEntryOffsetMs}ms, lead=${plan.outroLeadMs}ms, curve=${plan.curveStyle})"
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "AI AutoMix plan error: ${e.message}")
            } finally {
                if (aiPlanningPairKey == pairKey) {
                    aiPlanningPairKey = null
                }
            }
        }
    }

    /**
     * AuraMusic AI-powered dual-deck synchronized crossfade (AutoMix):
     * 1. Plays the pre-buffered incoming deck from AI's [incomingEntryOffsetMs] (skipping dead intro).
     * 2. Applies AI's selected gain curve (Equal-Power, Beat-Drop Cut, Silky S-Curve, or DJ Tempo-Glide).
     * 3. Smoothly glides incoming playback speed back to 1.0x when BPM tempo-matching is active.
     * 4. Flips Now Playing metadata smoothly at the midpoint (45%) and hands off cleanly to MediaSession.
     */
    private fun startSynchronizedCrossfade(
        deck: PreloadedDeck,
        crossfadeMs: Long,
        aiPlan: com.example.ai.AiCrossfadePlan? = null
    ) {
        val ctrl = mediaController ?: run {
            deck.player.release()
            return
        }
        crossfadeJob?.cancel()
        fadeJob?.cancel()
        loadTrackJob?.cancel()
        isCrossfadingActive = true
        plannedShuffleNextIndex = null

        val curveStyle = aiPlan?.curveStyle ?: com.example.ai.CrossfadeCurveStyle.EQUAL_POWER
        val entryOffsetMs = (aiPlan?.incomingEntryOffsetMs ?: 0L).coerceIn(0L, 10_000L)
        val startTempoRatio = (aiPlan?.incomingStartTempoRatio ?: 1.0f).coerceIn(0.96f, 1.04f)
        val useTempoGlide = curveStyle == com.example.ai.CrossfadeCurveStyle.DJ_TEMPO_GLIDE &&
            kotlin.math.abs(startTempoRatio - 1.0f) > 0.004f
        val mixBadge = aiPlan?.transitionBadge

        _state.update {
            it.copy(
                isCrossfading = true,
                preloadedNextTrackTitle = deck.track.title,
                activeAiMixBadge = mixBadge
            )
        }

        crossfadeJob = scope.launch(Dispatchers.Main) {
            val nextPlayer = deck.player
            var uiFlipped = false
            try {
                val safeDurationMs = crossfadeMs.coerceIn(700L, 10_000L)
                val stepMs = 25L
                val steps = (safeDurationMs / stepMs).toInt().coerceIn(20, 400)
                val initialOutVol = ctrl.volume.coerceIn(0.15f, 1.0f)
                val baseSpeed = _state.value.playbackSpeed

                nextPlayer.volume = 0f
                val initialIncomingSpeed = if (useTempoGlide) {
                    com.example.ai.AiCrossfadeEngine.computeGlidedTempoSpeed(baseSpeed, startTempoRatio, 0f)
                } else {
                    baseSpeed
                }
                nextPlayer.playbackParameters = PlaybackParameters(initialIncomingSpeed)
                nextPlayer.seekTo(entryOffsetMs)
                nextPlayer.playWhenReady = true
                nextPlayer.play()

                for (i in 1..steps) {
                    if (!isActive || !isCrossfadingActive) return@launch
                    val t = i.toFloat() / steps.toFloat()
                    val (outGain, inGain) = com.example.ai.AiCrossfadeEngine.computeCurveGains(
                        style = curveStyle,
                        tRaw = t,
                        initialOutVol = initialOutVol
                    )

                    ctrl.volume = outGain
                    nextPlayer.volume = inGain
                    if (useTempoGlide && (i % 4 == 0 || i == steps)) {
                        val glidedSpeed = com.example.ai.AiCrossfadeEngine.computeGlidedTempoSpeed(
                            baseSpeed = baseSpeed,
                            startRatio = startTempoRatio,
                            tRaw = t
                        )
                        nextPlayer.playbackParameters = PlaybackParameters(glidedSpeed)
                    }

                    if (!uiFlipped && t >= 0.45f) {
                        uiFlipped = true
                        val liveDur = nextPlayer.duration.takeIf { it > 0L }
                            ?: (deck.track.durationSec * 1000L)
                        _state.update {
                            it.copy(
                                currentTrack = deck.track,
                                currentIndex = deck.queueIndex,
                                positionMs = nextPlayer.currentPosition.coerceAtLeast(0L),
                                durationMs = liveDur,
                                isPlaying = true,
                                isBuffering = false,
                                lastError = null
                            )
                        }
                        onTrackChanged(deck.track)
                        updateAmbientPalette(deck.track)
                        recordSessionPlayed(deck.track.id)
                        maybeAutoExtendRelatedQueue()
                        prefetchUpcomingQueueStreams()
                    } else if (uiFlipped) {
                        _state.update {
                            it.copy(positionMs = nextPlayer.currentPosition.coerceAtLeast(0L))
                        }
                    }

                    delay(stepMs)
                }

                if (!uiFlipped) {
                    val liveDur = nextPlayer.duration.takeIf { it > 0L }
                        ?: (deck.track.durationSec * 1000L)
                    _state.update {
                        it.copy(
                            currentTrack = deck.track,
                            currentIndex = deck.queueIndex,
                            positionMs = nextPlayer.currentPosition.coerceAtLeast(0L),
                            durationMs = liveDur,
                            isPlaying = true,
                            isBuffering = false,
                            lastError = null
                        )
                    }
                    onTrackChanged(deck.track)
                    updateAmbientPalette(deck.track)
                    recordSessionPlayed(deck.track.id)
                    maybeAutoExtendRelatedQueue()
                    prefetchUpcomingQueueStreams()
                }

                // Track A is now completely faded out; hand Track B cleanly into primary MediaSession player
                ctrl.volume = 0f
                ctrl.pause()
                remainingCandidateUrls.clear()
                remainingCandidateUrls.addAll(deck.fallbackUrls)
                fallbackAttemptedTrackId = null
                backupEngineAttemptedTrackId = null
                pendingFadeIn = false

                val handoffTargetPos = (nextPlayer.currentPosition + 140L).coerceAtLeast(0L)
                ctrl.setMediaItem(deck.mediaItem, handoffTargetPos)
                ctrl.playbackParameters = PlaybackParameters(_state.value.playbackSpeed)
                ctrl.playWhenReady = true
                ctrl.prepare()

                // Wait briefly for primary player to reach STATE_READY while nextPlayer keeps playing seamlessly
                var waitedMs = 0L
                while (isActive && ctrl.playbackState != Player.STATE_READY && waitedMs < 1800L) {
                    _state.update { it.copy(positionMs = nextPlayer.currentPosition.coerceAtLeast(0L)) }
                    delay(25L)
                    waitedMs += 25L
                }

                if (ctrl.playbackState == Player.STATE_READY) {
                    // Align playhead tightly and perform a 120ms inaudible micro-blend
                    val syncedPos = nextPlayer.currentPosition.coerceAtLeast(0L)
                    if (kotlin.math.abs(ctrl.currentPosition - syncedPos) > 120L) {
                        ctrl.seekTo(syncedPos)
                    }
                    ctrl.play()
                    val blendSteps = 6
                    for (b in 1..blendSteps) {
                        val ratio = b.toFloat() / blendSteps.toFloat()
                        ctrl.volume = ratio
                        nextPlayer.volume = (1f - ratio).coerceIn(0f, 1f)
                        delay(20L)
                    }
                    ctrl.volume = 1.0f
                } else {
                    ctrl.volume = 1.0f
                    ctrl.play()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Crossfade handoff error", e)
                ctrl.volume = 1.0f
            } finally {
                try {
                    nextPlayer.stop()
                    nextPlayer.release()
                } catch (_: Exception) {
                }
                isCrossfadingActive = false
                activeAiCrossfadePlan = null
                _state.update {
                    it.copy(
                        isCrossfading = false,
                        preloadedNextTrackTitle = null,
                        activeAiMixBadge = null
                    )
                }
            }
        }
    }

    private fun releasePreloadedDeck() {
        preloadJob?.cancel()
        preloadJob = null
        preloadingTrackId = null
        val deck = preloadedDeck
        preloadedDeck = null
        if (deck != null) {
            scope.launch(Dispatchers.Main) {
                try {
                    deck.player.stop()
                    deck.player.release()
                } catch (_: Exception) {
                }
            }
        }
        _state.update { it.copy(preloadedNextTrackTitle = null) }
    }

    private fun cancelActiveCrossfade() {
        aiCrossfadePlanJob?.cancel()
        aiCrossfadePlanJob = null
        aiPlanningPairKey = null
        activeAiCrossfadePlan = null
        if (isCrossfadingActive || crossfadeJob?.isActive == true) {
            isCrossfadingActive = false
            crossfadeJob?.cancel()
            crossfadeJob = null
            _state.update { it.copy(isCrossfading = false, activeAiMixBadge = null) }
        }
    }

    private suspend fun fadeOutCurrentPlayback(durationMs: Long) {
        val ctrl = mediaController ?: return
        if (!fadeTransitionEnabled || !ctrl.isPlaying) return
        isFadingOutForSwitch = true
        fadeJob?.cancel()
        try {
            val startVol = withContext(Dispatchers.Main) { ctrl.volume.coerceIn(0f, 1f) }
            if (startVol <= 0.03f) return
            val steps = (durationMs / 24L).toInt().coerceIn(6, 28)
            val stepDelay = (durationMs / steps).coerceAtLeast(16L)
            for (i in 1..steps) {
                val progress = i.toFloat() / steps.toFloat()
                val eased = (1f - progress) * (1f - progress)
                withContext(Dispatchers.Main) {
                    ctrl.volume = (startVol * eased).coerceIn(0f, 1f)
                }
                delay(stepDelay)
            }
        } finally {
            isFadingOutForSwitch = false
        }
    }

    private fun startVolumeFadeIn(durationMs: Long) {
        val ctrl = mediaController ?: return
        fadeJob?.cancel()
        fadeJob = scope.launch(Dispatchers.Main) {
            val clampedMs = durationMs.coerceIn(350L, 4000L)
            val steps = (clampedMs / 28L).toInt().coerceIn(10, 80)
            val stepDelay = (clampedMs / steps).coerceAtLeast(16L)
            val startVol = ctrl.volume.coerceIn(0.02f, 0.25f)
            for (i in 1..steps) {
                if (!isActive || !ctrl.isPlaying) break
                val t = i.toFloat() / steps.toFloat()
                val sCurve = t * t * (3f - 2f * t)
                ctrl.volume = (startVol + (1.0f - startVol) * sCurve).coerceIn(0.02f, 1.0f)
                delay(stepDelay)
            }
            if (isActive && ctrl.isPlaying) {
                ctrl.volume = 1.0f
            }
        }
    }

    private fun recordSessionPlayed(trackId: String) {
        sessionPlayedIds.remove(trackId)
        sessionPlayedIds.add(trackId)
        if (sessionPlayedIds.size > 120) {
            val iter = sessionPlayedIds.iterator()
            if (iter.hasNext()) {
                iter.next()
                iter.remove()
            }
        }
    }

    private fun prioritizeSameGenreUpcoming(seed: Track, upcoming: List<Track>): List<Track> {
        if (upcoming.size <= 1) return upcoming
        val seedArtist = seed.artist.trim().lowercase()
        val seedMood = seed.moodTag
        val matching = mutableListOf<Track>()
        val rest = mutableListOf<Track>()
        for (item in upcoming) {
            val itemArtist = item.artist.trim().lowercase()
            val artistMatch = seedArtist.isNotBlank() && itemArtist.isNotBlank() &&
                (itemArtist.contains(seedArtist) || seedArtist.contains(itemArtist))
            val moodMatch = seedMood != com.example.model.MoodCategory.ALL && item.moodTag == seedMood
            if (artistMatch || moodMatch) {
                matching.add(item)
            } else {
                rest.add(item)
            }
        }
        return matching + rest
    }

    fun setVideoPlaybackEnabled(
        enabled: Boolean,
        reloadCurrentIfYouTube: Boolean = true
    ) {
        val previous = preferVideoPlayback
        preferVideoPlayback = enabled
        val active = _state.value.currentTrack
        val canUseVideo = enabled && (active?.isYouTubeVideo == true)
        _state.update {
            it.copy(
                isVideoModeActive = canUseVideo,
                isLoadingVideoStream = canUseVideo && reloadCurrentIfYouTube && previous != enabled
            )
        }
        if (!enabled) {
            AuraVideoSurfaceHost.resetVideoFrame()
        }
        if (reloadCurrentIfYouTube && previous != enabled && active != null && active.isYouTubeVideo) {
            val resumeMs = (mediaController?.currentPosition ?: _state.value.positionMs).coerceAtLeast(0L)
            AuraVideoSurfaceHost.resetVideoFrame()
            loadAndPlayTrack(active, resumePositionMs = resumeMs)
        }
    }

    fun playTrack(
        track: Track,
        newQueue: List<Track>? = null,
        context: QueueContext = QueueContext.DISCOVERY,
        preferVideo: Boolean? = null
    ) {
        if (preferVideo != null) {
            preferVideoPlayback = preferVideo
        }
        val activeVideo = preferVideoPlayback && track.isYouTubeVideo
        AuraVideoSurfaceHost.resetVideoFrame()
        cancelActiveCrossfade()
        releasePreloadedDeck()
        nextTrackCachePrewarmJob?.cancel()
        cachePrewarmedNextTrackId = null
        relatedQueueJob?.cancel()
        smartShuffleJob?.cancel()
        preSmartShuffleUpcomingSnapshot = null
        plannedShuffleNextIndex = null
        recordSessionPlayed(track.id)

        val rawQueue = if (!newQueue.isNullOrEmpty()) {
            val dedup = newQueue.distinctBy { it.id }
            if (dedup.any { it.id == track.id }) dedup else listOf(track) + dedup
        } else {
            val currentQueue = _state.value.queue
            if (currentQueue.any { it.id == track.id }) currentQueue else listOf(track) + currentQueue
        }
        val idx = rawQueue.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
        val queueToUse = if (context == QueueContext.LIBRARY_PLAYLIST && idx + 1 < rawQueue.size) {
            val prefix = rawQueue.subList(0, idx + 1)
            val prioritizedUpcoming = prioritizeSameGenreUpcoming(
                seed = track,
                upcoming = rawQueue.subList(idx + 1, rawQueue.size)
            )
            prefix + prioritizedUpcoming
        } else {
            rawQueue
        }

        // Fast zero-I/O check on Main thread; disk cache verification runs on Dispatchers.IO in resolvePlayableMedia
        val initialLocalReady = track.sourceType == TrackSource.LOCAL ||
            track.sourceType == TrackSource.DEMO

        _state.update {
            val resetSmartShuffle = it.shuffleMode == ShuffleMode.SMART
            it.copy(
                currentTrack = track,
                queue = queueToUse,
                currentIndex = idx,
                queueContext = context,
                relatedTrackIds = emptySet(),
                smartShuffleTrackIds = emptySet(),
                isLoadingRelated = true,
                isLoadingSmartShuffle = false,
                relatedSeedTitle = track.title,
                positionMs = 0L,
                bufferedPositionMs = if (initialLocalReady) track.durationSec * 1000L else 0L,
                durationMs = track.durationSec * 1000L,
                isLocalInstantSeekReady = initialLocalReady,
                shuffleMode = if (resetSmartShuffle) ShuffleMode.STANDARD else it.shuffleMode,
                shuffleEnabled = if (resetSmartShuffle) true else it.shuffleEnabled,
                isBuffering = true,
                isVideoModeActive = activeVideo,
                isLoadingVideoStream = activeVideo,
                lastError = null
            )
        }
        // Highest priority: kick off audio stream resolution & ExoPlayer playback FIRST on Dispatchers.IO
        // before secondary metadata, lyrics, artwork palette, or related-queue requests!
        loadAndPlayTrack(track)
        onTrackChanged(track)
        updateAmbientPalette(track)

        if (_state.value.autoplayEnabled) {
            fetchAndMergeRelatedTracks(
                seed = track,
                insertAfterCurrent = context == QueueContext.LIBRARY_PLAYLIST,
                replaceExistingRelated = true,
                forceRefresh = false
            )
        }
    }

    fun setAutoplayEnabled(enabled: Boolean, toastLabel: String? = null) {
        if (!enabled) {
            relatedQueueJob?.cancel()
            val current = _state.value
            val curIdx = current.currentIndex.coerceAtLeast(0)
            val filteredQueue = current.queue.filterIndexed { idx, track ->
                idx <= curIdx || track.id !in current.relatedTrackIds
            }
            val keptRelatedIds = current.relatedTrackIds.filterTo(mutableSetOf()) { id ->
                filteredQueue.any { it.id == id }
            }
            if (preloadedDeck != null && filteredQueue.none { it.id == preloadedDeck?.track?.id }) {
                releasePreloadedDeck()
            }
            plannedShuffleNextIndex = null
            _state.update {
                it.copy(
                    autoplayEnabled = false,
                    queue = filteredQueue,
                    relatedTrackIds = keptRelatedIds,
                    isLoadingRelated = false
                )
            }
        } else {
            _state.update { it.copy(autoplayEnabled = true) }
            maybeAutoExtendRelatedQueue()
        }
        if (!toastLabel.isNullOrBlank()) {
            onToast(toastLabel)
        }
    }

    fun toggleAutoplay(onLabel: String? = null, offLabel: String? = null): Boolean {
        val next = !_state.value.autoplayEnabled
        setAutoplayEnabled(next, if (next) onLabel else offLabel)
        return next
    }

    fun refreshRelatedQueue() {
        val current = _state.value
        val seed = current.currentTrack ?: return
        val currentIdx = current.currentIndex.coerceIn(0, current.queue.lastIndex.coerceAtLeast(0))
        val prefix = if (current.queue.isNotEmpty()) current.queue.subList(0, currentIdx + 1) else listOf(seed)
        val upcoming = if (currentIdx + 1 < current.queue.size) {
            current.queue.subList(currentIdx + 1, current.queue.size)
        } else {
            emptyList()
        }
        val removedRelatedIds = upcoming
            .filter { it.id in current.relatedTrackIds }
            .map { it.id }
            .toSet()
        val keptUpcoming = upcoming.filterNot { it.id in current.relatedTrackIds }

        if (current.queueContext == QueueContext.LIBRARY_PLAYLIST) {
            releasePreloadedDeck()
            plannedShuffleNextIndex = null
        }

        _state.update {
            it.copy(
                autoplayEnabled = true,
                queue = prefix + keptUpcoming,
                currentIndex = currentIdx,
                relatedTrackIds = it.relatedTrackIds - removedRelatedIds,
                isLoadingRelated = true,
                relatedSeedTitle = seed.title
            )
        }

        fetchAndMergeRelatedTracks(
            seed = seed,
            insertAfterCurrent = current.queueContext == QueueContext.LIBRARY_PLAYLIST,
            replaceExistingRelated = true,
            forceRefresh = true,
            extraExcludeIds = removedRelatedIds,
            showRefreshToast = true
        )
    }

    private fun maybeAutoExtendRelatedQueue() {
        val current = _state.value
        if (!current.autoplayEnabled) return
        val seed = current.currentTrack ?: return
        if (current.repeatMode == RepeatMode.ONE) return
        if (current.isLoadingRelated || relatedQueueJob?.isActive == true) return
        val remainingAhead = current.queue.lastIndex - current.currentIndex
        if (remainingAhead <= 3) {
            fetchAndMergeRelatedTracks(
                seed = seed,
                insertAfterCurrent = false,
                replaceExistingRelated = false,
                forceRefresh = false
            )
        }
    }

    private fun fetchAndMergeRelatedTracks(
        seed: Track,
        insertAfterCurrent: Boolean,
        replaceExistingRelated: Boolean,
        forceRefresh: Boolean,
        extraExcludeIds: Set<String> = emptySet(),
        showRefreshToast: Boolean = false
    ) {
        relatedQueueJob?.cancel()
        _state.update { it.copy(isLoadingRelated = true, relatedSeedTitle = seed.title) }
        relatedQueueJob = scope.launch {
            try {
                // Let the newly tapped track extract and fill its initial audio buffer first with zero contention
                if (!forceRefresh) {
                    delay(1_800L)
                }
                val snapshot = _state.value
                val currentQueueIds = snapshot.queue.map { it.id }.toSet()
                val excludeIds = buildSet {
                    add(seed.id)
                    addAll(currentQueueIds)
                    addAll(sessionPlayedIds)
                    addAll(extraExcludeIds)
                }

                var fetched = youtubeService.fetchRelatedTracks(
                    seedTrack = seed,
                    excludeIds = excludeIds,
                    forceRefresh = forceRefresh,
                    desiredCount = 12
                )
                // If user refreshed a narrow catalog and excluding previous suggestions left nothing, relax exclusion
                if (fetched.isEmpty() && extraExcludeIds.isNotEmpty()) {
                    val relaxedExclude = buildSet {
                        add(seed.id)
                        addAll(currentQueueIds)
                    }
                    fetched = youtubeService.fetchRelatedTracks(
                        seedTrack = seed,
                        excludeIds = relaxedExclude,
                        forceRefresh = true,
                        desiredCount = 12
                    )
                }

                if (!isActive) return@launch

                val latest = _state.value
                if (latest.currentTrack?.id != seed.id) {
                    _state.update { it.copy(isLoadingRelated = false) }
                    return@launch
                }

                val currentIdx = latest.currentIndex.coerceIn(0, latest.queue.lastIndex.coerceAtLeast(0))
                val prefix = if (latest.queue.isNotEmpty()) latest.queue.subList(0, currentIdx + 1) else listOf(seed)
                val rawUpcoming = if (currentIdx + 1 < latest.queue.size) {
                    latest.queue.subList(currentIdx + 1, latest.queue.size)
                } else {
                    emptyList()
                }

                val keptUpcoming = if (replaceExistingRelated) {
                    rawUpcoming.filterNot { it.id in latest.relatedTrackIds }
                } else {
                    rawUpcoming
                }

                val existingIds = (prefix + keptUpcoming).map { it.id }.toSet()
                val freshRelated = fetched.filter { it.id !in existingIds }

                val mergedUpcoming = if (insertAfterCurrent) {
                    freshRelated + keptUpcoming
                } else {
                    keptUpcoming + freshRelated
                }

                val finalQueue = prefix + mergedUpcoming
                val retainedRelatedIds = if (replaceExistingRelated) {
                    emptySet()
                } else {
                    latest.relatedTrackIds.filterTo(mutableSetOf()) { id -> finalQueue.any { it.id == id } }
                }
                val updatedRelatedIds = retainedRelatedIds + freshRelated.map { it.id }

                if (insertAfterCurrent && freshRelated.isNotEmpty()) {
                    releasePreloadedDeck()
                    plannedShuffleNextIndex = null
                }

                _state.update {
                    it.copy(
                        queue = finalQueue,
                        currentIndex = currentIdx,
                        relatedTrackIds = updatedRelatedIds,
                        isLoadingRelated = false,
                        relatedSeedTitle = seed.title
                    )
                }

                if (freshRelated.isNotEmpty()) {
                    prefetchUpcomingQueueStreams()
                    if (showRefreshToast) {
                        onToast("Đã làm mới ${freshRelated.size} bài nhạc có liên quan")
                    }
                } else if (showRefreshToast) {
                    onToast("Chưa tìm thấy thêm bài mới cùng thể loại")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "fetchAndMergeRelatedTracks failed: ${e.message}")
                _state.update { it.copy(isLoadingRelated = false) }
                if (showRefreshToast) {
                    onToast("Không thể làm mới gợi ý lúc này")
                }
            }
        }
    }

    fun addToQueue(track: Track) {
        selectKtvSong(track)
    }

    /**
     * KTV Room "Select Song" action:
     * - If nothing is playing yet, starts singing immediately and returns 0.
     * - Otherwise appends to the user KTV queue (ahead of auto-fill related tracks if present)
     *   and returns its 1-based slot number in Up Next.
     */
    fun selectKtvSong(track: Track): Int {
        val current = _state.value
        if (current.currentTrack == null || current.queue.isEmpty()) {
            playTrack(track, listOf(track), QueueContext.DISCOVERY)
            return 0
        }
        val existingIdx = current.queue.indexOfFirst { it.id == track.id }
        if (existingIdx > current.currentIndex) {
            // Already waiting in queue — make sure it's promoted out of auto-related into user KTV queue
            _state.update { it.copy(relatedTrackIds = it.relatedTrackIds - track.id) }
            return existingIdx - current.currentIndex
        }
        if (existingIdx == current.currentIndex) {
            return 0
        }

        val mutable = current.queue.toMutableList()
        // Insert before auto-fill related tracks so user-selected KTV songs always play before auto-fill
        val firstAutoIdx = ((current.currentIndex + 1)..mutable.lastIndex)
            .firstOrNull { mutable[it].id in current.relatedTrackIds }
        val insertIdx = firstAutoIdx ?: mutable.size
        mutable.add(insertIdx, track)
        releasePreloadedDeck()
        plannedShuffleNextIndex = null
        _state.update {
            it.copy(
                queue = mutable,
                relatedTrackIds = it.relatedTrackIds - track.id
            )
        }
        prefetchUpcomingQueueStreams()
        return (insertIdx - current.currentIndex).coerceAtLeast(1)
    }

    /**
     * KTV Room "Priority" action:
     * Moves or inserts [track] directly into slot #1 (immediately after the currently singing track)
     * and marks it with the KTV Priority badge.
     */
    fun prioritizeKtvSong(track: Track): Boolean {
        val current = _state.value
        if (current.currentTrack == null || current.queue.isEmpty()) {
            playTrack(track, listOf(track), QueueContext.DISCOVERY)
            return true
        }
        if (current.currentTrack.id == track.id) {
            replayCurrentSong()
            return false
        }
        val mutable = current.queue.toMutableList()
        val existingIdx = mutable.indexOfFirst { it.id == track.id }
        var curIdx = current.currentIndex
        if (existingIdx >= 0) {
            mutable.removeAt(existingIdx)
            if (existingIdx < curIdx) curIdx--
        }
        val targetIdx = (curIdx + 1).coerceIn(0, mutable.size)
        mutable.add(targetIdx, track)
        releasePreloadedDeck()
        plannedShuffleNextIndex = null
        _state.update {
            it.copy(
                queue = mutable,
                currentIndex = curIdx,
                relatedTrackIds = it.relatedTrackIds - track.id,
                priorityTrackIds = it.priorityTrackIds + track.id
            )
        }
        prefetchUpcomingQueueStreams()
        return true
    }

    fun prioritizeQueueIndex(index: Int): Track? {
        val current = _state.value
        if (index !in current.queue.indices || index <= current.currentIndex) return null
        val target = current.queue[index]
        prioritizeKtvSong(target)
        return target
    }

    fun replayCurrentSong() {
        val current = _state.value
        if (current.currentTrack == null) return
        seekTo(0L)
        if (!current.isPlaying) {
            mediaController?.play()
        }
    }

    /**
     * Swaps the currently playing track in-place with a dedicated Karaoke Beat version
     * without disturbing the rest of the KTV room queue.
     */
    fun replaceActiveTrackWithBeat(beatTrack: Track, preferVideo: Boolean? = null) {
        if (preferVideo != null) {
            preferVideoPlayback = preferVideo
        }
        val current = _state.value
        val activeIdx = current.currentIndex
        if (current.queue.isEmpty() || activeIdx !in current.queue.indices) {
            playTrack(beatTrack, listOf(beatTrack), QueueContext.DISCOVERY, preferVideo = preferVideo)
            return
        }
        val activeVideo = preferVideoPlayback && beatTrack.isYouTubeVideo
        AuraVideoSurfaceHost.resetVideoFrame()
        cancelActiveCrossfade()
        releasePreloadedDeck()
        plannedShuffleNextIndex = null
        val mutable = current.queue.toMutableList()
        mutable[activeIdx] = beatTrack
        recordSessionPlayed(beatTrack.id)
        _state.update {
            it.copy(
                queue = mutable,
                currentTrack = beatTrack,
                currentIndex = activeIdx,
                positionMs = 0L,
                durationMs = beatTrack.durationSec * 1000L,
                isBuffering = true,
                isVideoModeActive = activeVideo,
                isLoadingVideoStream = activeVideo
            )
        }
        onTrackChanged(beatTrack)
        updateAmbientPalette(beatTrack)
        loadAndPlayTrack(beatTrack)
    }

    fun addToQueueSilent(track: Track) {
        _state.update { current ->
            if (current.queue.any { it.id == track.id }) {
                current
            } else {
                current.copy(queue = current.queue + track)
            }
        }
    }

    fun jumpToQueueIndex(index: Int) {
        val current = _state.value
        if (index !in current.queue.indices) return
        val target = current.queue[index]
        recordSessionPlayed(target.id)

        // Manual skips always play cleanly on the primary MediaSession player (hitting pre-cached
        // SimpleCache head bytes at ~0ms with zero dual-deck handoff seek/stutter!).
        val activeVideo = preferVideoPlayback && target.isYouTubeVideo
        AuraVideoSurfaceHost.resetVideoFrame()
        cancelActiveCrossfade()
        releasePreloadedDeck()
        plannedShuffleNextIndex = null

        _state.update {
            it.copy(
                currentTrack = target,
                currentIndex = index,
                positionMs = 0L,
                durationMs = target.durationSec * 1000L,
                isBuffering = true,
                isVideoModeActive = activeVideo,
                isLoadingVideoStream = activeVideo
            )
        }
        onTrackChanged(target)
        updateAmbientPalette(target)
        loadAndPlayTrack(target)
        maybeAutoExtendRelatedQueue()
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        val current = _state.value
        if (fromIndex !in current.queue.indices || toIndex !in current.queue.indices || fromIndex == toIndex) return
        val mutable = current.queue.toMutableList()
        val item = mutable.removeAt(fromIndex)
        mutable.add(toIndex, item)
        val curIdx = current.currentIndex
        val newCurrentIdx = when {
            curIdx == fromIndex -> toIndex
            fromIndex < curIdx && toIndex >= curIdx -> curIdx - 1
            fromIndex > curIdx && toIndex <= curIdx -> curIdx + 1
            else -> curIdx
        }
        releasePreloadedDeck()
        plannedShuffleNextIndex = null
        _state.update { it.copy(queue = mutable, currentIndex = newCurrentIdx) }
    }

    fun removeFromQueue(index: Int) {
        val current = _state.value
        if (index !in current.queue.indices) return
        val mutable = current.queue.toMutableList()
        val removed = mutable.removeAt(index)
        if (mutable.isEmpty()) {
            stopPlayback()
            _state.update {
                it.copy(
                    queue = emptyList(),
                    currentIndex = -1,
                    currentTrack = null,
                    relatedTrackIds = emptySet(),
                    isLoadingRelated = false,
                    relatedSeedTitle = null
                )
            }
            return
        }
        val wasActive = index == current.currentIndex
        val nextIndex = when {
            wasActive -> index.coerceAtMost(mutable.lastIndex)
            index < current.currentIndex -> current.currentIndex - 1
            else -> current.currentIndex
        }
        releasePreloadedDeck()
        plannedShuffleNextIndex = null
        _state.update {
            it.copy(
                queue = mutable,
                currentIndex = nextIndex,
                relatedTrackIds = if (mutable.none { t -> t.id == removed.id }) it.relatedTrackIds - removed.id else it.relatedTrackIds,
                priorityTrackIds = if (mutable.none { t -> t.id == removed.id }) it.priorityTrackIds - removed.id else it.priorityTrackIds
            )
        }
        if (wasActive) {
            jumpToQueueIndex(nextIndex)
        }
    }

    fun clearUpcomingQueue() {
        val current = _state.value
        val active = current.currentTrack ?: return
        relatedQueueJob?.cancel()
        releasePreloadedDeck()
        plannedShuffleNextIndex = null
        _state.update {
            it.copy(
                queue = listOf(active),
                currentIndex = 0,
                relatedTrackIds = emptySet(),
                priorityTrackIds = emptySet(),
                isLoadingRelated = false
            )
        }
        onToast("Cleared KTV Queue")
    }

    private suspend fun resolvePlayableMedia(
        track: Track,
        forceDemoFallback: Boolean,
        useBackupExtractor: Boolean,
        overrideUri: Uri?
    ): ResolvedTrackMedia? = withContext(Dispatchers.IO) {
        var fallbacks: List<String> = emptyList()
        var cacheableCandidates: List<String> = emptyList()
        var usedDemo = false
        var isVideoStream = false
        var notice: String? = null

        val wantsYouTubeVideo = preferVideoPlayback && track.isYouTubeVideo && !forceDemoFallback && overrideUri == null

        val offlineLocalFile = if (!wantsYouTubeVideo && overrideUri == null && !forceDemoFallback && !useBackupExtractor) {
            OfflineDownloadManager.getOfflineAudioFile(appContext, track.id)
        } else {
            null
        }

        val resolvedUri: Uri? = when {
            overrideUri != null -> {
                isVideoStream = preferVideoPlayback && track.isYouTubeVideo
                overrideUri
            }
            offlineLocalFile != null -> {
                Log.d(TAG, "Offline-first 0ms local playback for ${track.title}")
                Uri.fromFile(offlineLocalFile)
            }
            forceDemoFallback -> {
                usedDemo = true
                val fallbackTrack = DemoCatalog.tracks[kotlin.math.abs(track.id.hashCode()) % DemoCatalog.tracks.size]
                DemoCatalog.ensurePlayableDemoUri(appContext, fallbackTrack)
            }
            wantsYouTubeVideo && useBackupExtractor -> {
                val videoResult = youtubeService.extractBackupVideoStream(track.id, audioQuality)
                if (!videoResult.streamUrl.isNullOrBlank()) {
                    fallbacks = videoResult.fallbackUrls
                    isVideoStream = true
                    Uri.parse(videoResult.streamUrl)
                } else {
                    // Graceful degradation: fall back to audio stream instead of dead silence
                    val audioResult = youtubeService.extractBackupAudioStream(track.id, audioQuality)
                    if (!audioResult.streamUrl.isNullOrBlank()) {
                        fallbacks = audioResult.fallbackUrls
                        notice = "Video YouTube tạm gián đoạn — đang phát nhạc nền"
                        Uri.parse(audioResult.streamUrl)
                    } else {
                        usedDemo = true
                        notice = "Stream unavailable — playing AuraMusic ambient fallback"
                        val fallbackTrack = DemoCatalog.tracks[kotlin.math.abs(track.id.hashCode()) % DemoCatalog.tracks.size]
                        DemoCatalog.ensurePlayableDemoUri(appContext, fallbackTrack)
                    }
                }
            }
            wantsYouTubeVideo -> {
                val primaryVideo = youtubeService.extractVideoStream(track.id, audioQuality)
                if (!primaryVideo.streamUrl.isNullOrBlank()) {
                    fallbacks = primaryVideo.fallbackUrls
                    isVideoStream = true
                    Uri.parse(primaryVideo.streamUrl)
                } else {
                    youtubeService.invalidateStreamCache(track.id)
                    val backupVideo = youtubeService.extractBackupVideoStream(track.id, audioQuality)
                    if (!backupVideo.streamUrl.isNullOrBlank()) {
                        fallbacks = backupVideo.fallbackUrls
                        isVideoStream = true
                        Uri.parse(backupVideo.streamUrl)
                    } else {
                        // Video unavailable — seamlessly play YouTube audio stream
                        val audioFallback = youtubeService.extractAudioStream(track.id, audioQuality)
                        if (!audioFallback.streamUrl.isNullOrBlank()) {
                            fallbacks = audioFallback.fallbackUrls
                            notice = "Video YouTube không khả dụng — đang phát âm thanh"
                            Uri.parse(audioFallback.streamUrl)
                        } else {
                            val backupAudio = youtubeService.extractBackupAudioStream(track.id, audioQuality)
                            if (!backupAudio.streamUrl.isNullOrBlank()) {
                                fallbacks = backupAudio.fallbackUrls
                                notice = "Video YouTube không khả dụng — đang phát âm thanh"
                                Uri.parse(backupAudio.streamUrl)
                            } else {
                                usedDemo = true
                                notice = "Stream unavailable — playing AuraMusic ambient fallback"
                                val fallbackTrack = DemoCatalog.tracks[kotlin.math.abs(track.id.hashCode()) % DemoCatalog.tracks.size]
                                DemoCatalog.ensurePlayableDemoUri(appContext, fallbackTrack)
                            }
                        }
                    }
                }
            }
            useBackupExtractor -> {
                val result = youtubeService.extractBackupAudioStream(track.id, audioQuality)
                val candidates = buildList {
                    result.streamUrl?.let(::add)
                    addAll(result.fallbackUrls)
                }.filter { it.startsWith("http") }

                if (!result.streamUrl.isNullOrBlank()) {
                    fallbacks = result.fallbackUrls
                    cacheableCandidates = candidates
                    Uri.parse(result.streamUrl)
                } else {
                    usedDemo = true
                    notice = "Stream unavailable — playing AuraMusic ambient fallback"
                    val fallbackTrack = DemoCatalog.tracks[kotlin.math.abs(track.id.hashCode()) % DemoCatalog.tracks.size]
                    DemoCatalog.ensurePlayableDemoUri(appContext, fallbackTrack)
                }
            }
            else -> when (track.sourceType) {
                TrackSource.LOCAL -> Uri.parse(track.streamUrl)
                TrackSource.DEMO -> DemoCatalog.ensurePlayableDemoUri(appContext, track)
                TrackSource.SOUNDCLOUD -> {
                    val cachedLocal = AuraMediaCache.getCompletedTrackFile(appContext, track.id, audioQuality)
                    if (cachedLocal != null) {
                        Uri.fromFile(cachedLocal)
                    } else {
                        val result = youtubeService.extractSoundCloudStream(track.streamUrl, audioQuality)
                        val candidates = buildList {
                            result.streamUrl?.let(::add)
                            addAll(result.fallbackUrls)
                        }.filter { it.startsWith("http") }

                        if (!result.streamUrl.isNullOrBlank()) {
                            fallbacks = result.fallbackUrls
                            cacheableCandidates = candidates
                            Uri.parse(result.streamUrl)
                        } else {
                            usedDemo = true
                            notice = "SoundCloud stream unavailable — playing AuraMusic ambient fallback"
                            val fallbackTrack = DemoCatalog.tracks[kotlin.math.abs(track.id.hashCode()) % DemoCatalog.tracks.size]
                            DemoCatalog.ensurePlayableDemoUri(appContext, fallbackTrack)
                        }
                    }
                }
                TrackSource.PIPED -> {
                    val cachedLocal = AuraMediaCache.getCompletedTrackFile(appContext, track.id, audioQuality)
                    if (cachedLocal != null) {
                        Uri.fromFile(cachedLocal)
                    } else if (track.streamUrl.startsWith("http")) {
                        cacheableCandidates = listOf(track.streamUrl)
                        Uri.parse(track.streamUrl)
                    } else {
                        val result = youtubeService.extractAudioStream(track.id, audioQuality)
                        val primaryCandidates = buildList {
                            result.streamUrl?.let(::add)
                            addAll(result.fallbackUrls)
                        }.filter { it.startsWith("http") }

                        if (!result.streamUrl.isNullOrBlank()) {
                            fallbacks = result.fallbackUrls
                            cacheableCandidates = primaryCandidates
                            Uri.parse(result.streamUrl)
                        } else {
                            youtubeService.invalidateStreamCache(track.id)
                            val backupResult = youtubeService.extractBackupAudioStream(track.id, audioQuality)
                            val backupCandidates = buildList {
                                backupResult.streamUrl?.let(::add)
                                addAll(backupResult.fallbackUrls)
                            }.filter { it.startsWith("http") }

                            if (!backupResult.streamUrl.isNullOrBlank()) {
                                fallbacks = backupResult.fallbackUrls
                                cacheableCandidates = backupCandidates
                                Uri.parse(backupResult.streamUrl)
                            } else {
                                usedDemo = true
                                notice = "Stream unavailable — playing AuraMusic ambient fallback"
                                val fallbackTrack = DemoCatalog.tracks[kotlin.math.abs(track.id.hashCode()) % DemoCatalog.tracks.size]
                                DemoCatalog.ensurePlayableDemoUri(appContext, fallbackTrack)
                            }
                        }
                    }
                }
            }
        }

        if (resolvedUri == null) return@withContext null

        val metadataBuilder = MediaMetadata.Builder()
            .setTitle(track.title)
            .setArtist(track.artist)
            .setDisplayTitle(track.title)

        val demoRes = DemoCatalog.drawableResForKey(track.thumbnailUrl)
        if (demoRes != null) {
            val bytes = decodeDrawableToJpeg(demoRes)
            if (bytes != null) {
                metadataBuilder.setArtworkData(bytes, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
            }
        } else if (track.thumbnailUrl.startsWith("/")) {
            val localFile = java.io.File(track.thumbnailUrl)
            if (localFile.exists()) {
                val bytes = runCatching { localFile.readBytes() }.getOrNull()
                if (bytes != null) {
                    metadataBuilder.setArtworkData(bytes, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
                }
            }
        } else {
            val hdArt = com.example.ui.components.ArtworkUrlResolver
                .buildCandidateUrls(track, isHero = true)
                .firstOrNull { it.startsWith("http") }
                ?: track.thumbnailUrl.takeIf { it.startsWith("http") }
            if (!hdArt.isNullOrBlank()) {
                metadataBuilder.setArtworkUri(Uri.parse(hdArt))
            }
        }

        // Video streams & local files bypass audio-only SimpleCache so we never evict cached music tracks
        val isLocalFile = resolvedUri.scheme == "file"
        val cacheKey = if (!isVideoStream && !isLocalFile && !usedDemo &&
            (track.sourceType == TrackSource.PIPED || track.sourceType == TrackSource.SOUNDCLOUD)
        ) {
            AuraMediaCache.audioCacheKey(track.id, audioQuality)
        } else {
            null
        }

        // MediaController strips localConfiguration (and thus customCacheKey) when the item crosses
        // the session IPC boundary; carry the key in RequestMetadata extras so the service restores it.
        val requestMetadata = MediaItem.RequestMetadata.Builder()
            .setMediaUri(resolvedUri)
            .apply {
                if (cacheKey != null) {
                    setExtras(android.os.Bundle().apply { putString(AuraPlaybackService.EXTRA_CACHE_KEY, cacheKey) })
                }
            }
            .build()

        val mediaItem = MediaItem.Builder()
            .setMediaId(track.id)
            .setUri(resolvedUri)
            .apply { if (cacheKey != null) setCustomCacheKey(cacheKey) }
            .setRequestMetadata(requestMetadata)
            .setMediaMetadata(metadataBuilder.build())
            .build()

        ResolvedTrackMedia(
            uri = resolvedUri,
            fallbackUrls = fallbacks,
            mediaItem = mediaItem,
            usedDemoFallback = usedDemo,
            isVideoStream = isVideoStream,
            notice = notice,
            cacheableCandidateUrls = if (isVideoStream) emptyList() else cacheableCandidates
        )
    }

    private fun loadAndPlayTrack(
        track: Track,
        forceDemoFallback: Boolean = false,
        useBackupExtractor: Boolean = false,
        overrideUri: Uri? = null,
        resumePositionMs: Long = 0L,
        preserveRecoveryCounters: Boolean = false
    ) {
        ensureServiceStarted()
        val existingController = mediaController?.takeIf { it.isConnected }
        if (existingController == null) {
            // Start service binding immediately WITHOUT returning — stream URL extraction runs in parallel below!
            connectToService()
        }
        if (!preserveRecoveryCounters) {
            errorRecoveryJob?.cancel()
            if (errorTrackingTrackId != track.id || (resumePositionMs == 0L && overrideUri == null)) {
                errorTrackingTrackId = track.id
                transientRetryCount = 0
                urlRefreshRetryCount = 0
                prematureEofRetryTrackId = null
                stallRecoveryCount = 0
                stallTrackId = track.id
                stallStartElapsedMs = 0L
                stallLastBufferedMs = -1L
            }
        }
        if (!forceDemoFallback && !useBackupExtractor && overrideUri == null && resumePositionMs == 0L) {
            fallbackAttemptedTrackId = null
            backupEngineAttemptedTrackId = null
            freshReextractAttemptedTrackId = null
            videoAudioFallbackTrackId = null
            remainingCandidateUrls.clear()
            cachePrewarmedNextTrackId = null
            nextTrackCachePrewarmJob?.cancel()
        }
        loadTrackJob?.cancel()
        fadeJob?.cancel()
        upcomingPrefetchJob?.cancel()
        backgroundCacheJob?.cancel()
        // Stop stale audio from bleeding through while the newly tapped track resolves
        val isSwitchingTrack = activeMediaTrackId != null && activeMediaTrackId != track.id &&
            overrideUri == null && resumePositionMs == 0L
        if (isSwitchingTrack && existingController?.isPlaying == true) {
            existingController.pause()
        }
        // Give the newly tapped track 100% network priority over background preloads/head-caches
        AuraMediaCache.boostPrimaryPlaybackPriority(
            durationMs = 6_000L,
            activeCacheKey = AuraMediaCache.audioCacheKey(track.id, audioQuality)
        )
        loadTrackJob = scope.launch(Dispatchers.IO) {
            try {
                // Extract audio stream URL on Dispatchers.IO IN PARALLEL with MediaController cold-start bind!
                val resolved = resolvePlayableMedia(
                    track = track,
                    forceDemoFallback = forceDemoFallback,
                    useBackupExtractor = useBackupExtractor,
                    overrideUri = overrideUri
                )

                if (!isActive || _state.value.currentTrack?.id != track.id) {
                    return@launch
                }

                val controller = awaitMediaController()
                if (controller == null) {
                    pendingTrack = track
                    return@launch
                }

                if (resolved == null) {
                    withContext(Dispatchers.Main) { controller.volume = 1.0f }
                    _state.update { it.copy(isBuffering = false, isPlaying = false, isLoadingVideoStream = false) }
                    return@launch
                }

                val isLocalUri = resolved.uri.scheme == "file"
                _state.update {
                    it.copy(
                        isVideoModeActive = resolved.isVideoStream,
                        isLoadingVideoStream = false,
                        isLocalInstantSeekReady = it.isLocalInstantSeekReady || isLocalUri,
                        bufferedPositionMs = if (isLocalUri) it.durationMs.coerceAtLeast(it.bufferedPositionMs) else it.bufferedPositionMs
                    )
                }

                if (resolved.usedDemoFallback) {
                    fallbackAttemptedTrackId = track.id
                    if (!useBackupExtractor) backupEngineAttemptedTrackId = track.id
                    resolved.notice?.let { msg -> withContext(Dispatchers.Main) { onToast(msg) } }
                } else {
                    if (!resolved.notice.isNullOrBlank()) {
                        withContext(Dispatchers.Main) { onToast(resolved.notice) }
                    }
                    if (resolved.fallbackUrls.isNotEmpty()) {
                        remainingCandidateUrls.clear()
                        remainingCandidateUrls.addAll(resolved.fallbackUrls)
                    }
                }

                withContext(Dispatchers.Main) {
                    if (!isActive || _state.value.currentTrack?.id != track.id) {
                        return@withContext
                    }
                    pendingTrack = null
                    // Instant full-volume punch on manual taps & recoveries (zero quiet fade-in lag)
                    controller.volume = 1.0f
                    pendingFadeIn = false
                    activeMediaTrackId = track.id
                    if (resumePositionMs > 0L) {
                        controller.setMediaItem(resolved.mediaItem, resumePositionMs)
                    } else {
                        controller.setMediaItem(resolved.mediaItem)
                    }
                    controller.playbackParameters = PlaybackParameters(_state.value.playbackSpeed)
                    controller.playWhenReady = true
                    controller.prepare()
                }
                // Warm upcoming queue stream URLs quietly after active playback buffer settles.
                // Note: ExoPlayer streams through CacheDataSource + SimpleCache (256 MB) directly, so
                // we never launch a duplicate parallel download of the active track!
                prefetchUpcomingQueueStreams()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to load track ${track.id}", e)
                if (_state.value.currentTrack?.id == track.id) {
                    withContext(Dispatchers.Main) {
                        mediaController?.volume = 1.0f
                        onToast("Could not start playback: ${e.localizedMessage ?: "Unknown error"}")
                    }
                    _state.update { it.copy(isBuffering = false, isPlaying = false, lastError = e.localizedMessage) }
                }
            }
        }
    }

    /**
     * Smoothly ducks active music volume down to 22% while Aura AI DJ is speaking
     * and ramps cleanly back to 100% as soon as the spoken commentary finishes.
     */
    fun setDjVoiceDucking(ducked: Boolean) {
        isDuckedForDj = ducked
        djDuckJob?.cancel()
        val ctrl = mediaController ?: return
        djDuckJob = scope.launch(Dispatchers.Main) {
            val startVol = ctrl.volume.coerceIn(0f, 1f)
            val targetVol = if (ducked) 0.22f else 1.0f
            val steps = 10
            for (i in 1..steps) {
                if (!isActive) break
                val t = i.toFloat() / steps.toFloat()
                ctrl.volume = (startVol + (targetVol - startVol) * t).coerceIn(0.15f, 1.0f)
                delay(24L)
            }
            if (isActive) {
                ctrl.volume = targetVol
            }
        }
    }

    fun pauseIfPlaying() {
        val ctrl = mediaController ?: return
        loadTrackJob?.cancel()
        if (isCrossfadingActive) {
            cancelActiveCrossfade()
        }
        fadeJob?.cancel()
        if (ctrl.isPlaying) {
            ctrl.pause()
            ctrl.volume = 1.0f
            _state.update { it.copy(isPlaying = false) }
        }
    }

    fun resumeIfPaused() {
        ensureServiceStarted()
        val ctrl = mediaController?.takeIf { it.isConnected }
        val activeTrack = _state.value.currentTrack ?: return
        if (ctrl == null) {
            pendingTrack = activeTrack
            connectToService()
            return
        }
        if (!ctrl.isPlaying) {
            if (ctrl.mediaItemCount == 0) {
                loadAndPlayTrack(activeTrack, resumePositionMs = _state.value.positionMs)
            } else {
                fadeJob?.cancel()
                ctrl.volume = 1.0f
                ctrl.play()
            }
        }
    }

    fun togglePlayPause() {
        ensureServiceStarted()
        val ctrl = mediaController?.takeIf { it.isConnected } ?: run {
            _state.value.currentTrack?.let { pendingTrack = it }
            connectToService()
            return
        }
        if (isCrossfadingActive) {
            cancelActiveCrossfade()
            ctrl.pause()
            ctrl.volume = 1.0f
            _state.update { it.copy(isPlaying = false) }
            return
        }
        if (ctrl.isPlaying) {
            if (fadeTransitionEnabled) {
                fadeJob?.cancel()
                fadeJob = scope.launch(Dispatchers.Main) {
                    val startVol = ctrl.volume.coerceIn(0f, 1f)
                    val steps = 6
                    for (i in 1..steps) {
                        val ratio = 1f - (i.toFloat() / steps.toFloat())
                        ctrl.volume = (startVol * ratio).coerceIn(0f, 1f)
                        delay(22L)
                    }
                    ctrl.pause()
                    ctrl.volume = 1.0f
                }
            } else {
                ctrl.pause()
            }
        } else {
            val activeTrack = _state.value.currentTrack
            if (ctrl.mediaItemCount == 0 && activeTrack != null) {
                loadAndPlayTrack(activeTrack)
            } else {
                if (fadeTransitionEnabled) {
                    ctrl.volume = 0.05f
                    pendingFadeIn = false
                    ctrl.play()
                    startVolumeFadeIn(durationMs = 420L)
                } else {
                    ctrl.volume = 1.0f
                    ctrl.play()
                }
            }
        }
    }

    fun seekTo(positionMs: Long) {
        if (isCrossfadingActive) {
            cancelActiveCrossfade()
        }
        val target = positionMs.coerceAtLeast(0L)
        _state.update { it.copy(positionMs = target) }
        val ctrl = mediaController ?: return
        val active = _state.value.currentTrack
        AuraMediaCache.boostPrimaryPlaybackPriority(
            durationMs = 2_500L,
            activeCacheKey = active?.let { AuraMediaCache.audioCacheKey(it.id, audioQuality) }
        )

        // Zero-Lag Local Handoff: if full-track background cache finished while streaming remotely,
        // hot-swap seamlessly onto the local file URI at the exact target timestamp for 0ms seeking.
        val currentUriScheme = ctrl.currentMediaItem?.localConfiguration?.uri?.scheme
        if (active != null && !_state.value.isVideoModeActive && currentUriScheme != "file" &&
            (active.sourceType == TrackSource.PIPED || active.sourceType == TrackSource.SOUNDCLOUD)
        ) {
            val completedFile = AuraMediaCache.getCompletedTrackFile(appContext, active.id, audioQuality)
            if (completedFile != null) {
                val existingMeta = ctrl.currentMediaItem?.mediaMetadata
                    ?: MediaMetadata.Builder().setTitle(active.title).setArtist(active.artist).build()
                val localUri = Uri.fromFile(completedFile)
                val localItem = MediaItem.Builder()
                    .setMediaId(active.id)
                    .setUri(localUri)
                    .setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(localUri).build())
                    .setMediaMetadata(existingMeta)
                    .build()
                val wasPlaying = ctrl.isPlaying || ctrl.playWhenReady
                ctrl.setMediaItem(localItem, target)
                ctrl.playbackParameters = PlaybackParameters(_state.value.playbackSpeed)
                ctrl.playWhenReady = wasPlaying
                ctrl.prepare()
                if (wasPlaying) ctrl.play()
                _state.update {
                    it.copy(
                        isLocalInstantSeekReady = true,
                        bufferedPositionMs = it.durationMs.coerceAtLeast(target)
                    )
                }
                return
            }
        }
        ctrl.seekTo(target)
    }

    fun skipNext() {
        val current = _state.value
        if (current.queue.isEmpty()) return
        val nextIndex = peekNextQueueIndex(current) ?: 0
        jumpToQueueIndex(nextIndex)
    }

    fun skipPrevious() {
        val current = _state.value
        val ctrl = mediaController
        if (ctrl != null && ctrl.currentPosition > 3500L) {
            seekTo(0L)
            return
        }
        if (current.queue.isEmpty()) return
        val prevIndex = if (current.currentIndex > 0) {
            current.currentIndex - 1
        } else {
            current.queue.lastIndex
        }
        jumpToQueueIndex(prevIndex)
    }

    /**
     * Spotify-style 3-state Shuffle cycle:
     * OFF -> STANDARD (random playback) -> SMART ✨ (weaves personalized discovery tracks into Up Next) -> OFF.
     */
    fun toggleShuffle() {
        plannedShuffleNextIndex = null
        releasePreloadedDeck()
        val current = _state.value
        when (current.shuffleMode) {
            ShuffleMode.OFF -> {
                _state.update {
                    it.copy(
                        shuffleMode = ShuffleMode.STANDARD,
                        shuffleEnabled = true,
                        isLoadingSmartShuffle = false
                    )
                }
            }
            ShuffleMode.STANDARD -> {
                enableSmartShuffle()
            }
            ShuffleMode.SMART -> {
                disableSmartShuffleAndRestore()
            }
        }
    }

    private fun enableSmartShuffle() {
        smartShuffleJob?.cancel()
        val snapshot = _state.value
        val seed = snapshot.currentTrack
        val curIdx = snapshot.currentIndex
        if (seed == null || curIdx !in snapshot.queue.indices) {
            _state.update {
                it.copy(
                    shuffleMode = ShuffleMode.SMART,
                    shuffleEnabled = true,
                    isLoadingSmartShuffle = false
                )
            }
            return
        }

        val existingUpcoming = if (curIdx + 1 < snapshot.queue.size) {
            snapshot.queue.subList(curIdx + 1, snapshot.queue.size)
        } else {
            emptyList()
        }
        if (preSmartShuffleUpcomingSnapshot == null) {
            preSmartShuffleUpcomingSnapshot = existingUpcoming.filterNot { it.id in snapshot.smartShuffleTrackIds }
        }

        _state.update {
            it.copy(
                shuffleMode = ShuffleMode.SMART,
                shuffleEnabled = true,
                isLoadingSmartShuffle = true
            )
        }

        smartShuffleJob = scope.launch {
            try {
                val latest = _state.value
                val excludeIds = buildSet {
                    add(seed.id)
                    addAll(latest.queue.map { it.id })
                    addAll(sessionPlayedIds)
                }
                val fetched = youtubeService.fetchRelatedTracks(
                    seedTrack = seed,
                    excludeIds = excludeIds,
                    forceRefresh = true,
                    desiredCount = 8
                )
                if (!isActive) return@launch

                val skipPredicate = shouldAutoSkipTrack
                val currentAfterFetch = _state.value
                if (currentAfterFetch.shuffleMode != ShuffleMode.SMART) return@launch
                val activeIdx = currentAfterFetch.currentIndex.coerceIn(0, currentAfterFetch.queue.lastIndex.coerceAtLeast(0))
                val prefix = currentAfterFetch.queue.take(activeIdx + 1)
                val baseUpcoming = currentAfterFetch.queue.drop(activeIdx + 1)
                    .filterNot { it.id in currentAfterFetch.smartShuffleTrackIds }
                    .shuffled()

                val existingIds = (prefix + baseUpcoming).map { it.id }.toSet()
                val smartPicks = fetched
                    .filter { it.id !in existingIds && (skipPredicate == null || !skipPredicate(it)) }
                    .distinctBy { it.id }
                    .take(5)

                // Interleave 1 ✨ Smart Pick every 2 user songs (or right up front if queue is short)
                val woven = mutableListOf<Track>()
                val pickIter = smartPicks.iterator()
                if (baseUpcoming.isEmpty()) {
                    while (pickIter.hasNext()) woven.add(pickIter.next())
                } else {
                    baseUpcoming.forEachIndexed { idx, track ->
                        woven.add(track)
                        if ((idx == 0 || (idx + 1) % 2 == 0) && pickIter.hasNext()) {
                            woven.add(pickIter.next())
                        }
                    }
                    while (pickIter.hasNext()) woven.add(pickIter.next())
                }

                val finalQueue = prefix + woven
                val newSmartIds = smartPicks.map { it.id }.toSet()
                releasePreloadedDeck()
                _state.update {
                    it.copy(
                        queue = finalQueue,
                        currentIndex = activeIdx,
                        smartShuffleTrackIds = newSmartIds,
                        isLoadingSmartShuffle = false
                    )
                }
                if (smartPicks.isNotEmpty()) {
                    prefetchUpcomingQueueStreams()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Smart Shuffle weaving failed: ${e.message}")
                _state.update { it.copy(isLoadingSmartShuffle = false) }
            }
        }
    }

    private fun disableSmartShuffleAndRestore() {
        smartShuffleJob?.cancel()
        val current = _state.value
        val activeIdx = current.currentIndex
        val restoredQueue = if (activeIdx in current.queue.indices) {
            val prefix = current.queue.take(activeIdx + 1)
            val prefixIds = prefix.map { it.id }.toSet()
            val savedUpcoming = preSmartShuffleUpcomingSnapshot
                ?.filter { it.id !in prefixIds }
                ?: current.queue.drop(activeIdx + 1).filterNot { it.id in current.smartShuffleTrackIds }
            prefix + savedUpcoming
        } else {
            current.queue.filterNot { it.id in current.smartShuffleTrackIds }
        }
        preSmartShuffleUpcomingSnapshot = null
        releasePreloadedDeck()
        _state.update {
            it.copy(
                queue = restoredQueue,
                shuffleMode = ShuffleMode.OFF,
                shuffleEnabled = false,
                smartShuffleTrackIds = emptySet(),
                isLoadingSmartShuffle = false
            )
        }
    }

    /** Promotes a ✨ Smart Shuffle recommendation into a permanent queue item. */
    fun keepSmartShuffleTrack(trackId: String) {
        _state.update { current ->
            val keptTrack = current.queue.firstOrNull { it.id == trackId }
            if (keptTrack != null) {
                preSmartShuffleUpcomingSnapshot = (preSmartShuffleUpcomingSnapshot.orEmpty() + keptTrack)
                    .distinctBy { it.id }
            }
            current.copy(
                smartShuffleTrackIds = current.smartShuffleTrackIds - trackId,
                relatedTrackIds = current.relatedTrackIds - trackId
            )
        }
    }

    /** Swaps out a ✨ Smart Shuffle recommendation slot with a fresh track suggestion. */
    fun swapSmartShuffleTrack(trackId: String) {
        val current = _state.value
        val seed = current.currentTrack ?: return
        val slotIndex = current.queue.indexOfFirst { it.id == trackId }
        if (slotIndex <= current.currentIndex) return

        scope.launch {
            try {
                val excludeIds = buildSet {
                    add(seed.id)
                    add(trackId)
                    addAll(_state.value.queue.map { it.id })
                    addAll(sessionPlayedIds)
                }
                val skipPredicate = shouldAutoSkipTrack
                val replacement = youtubeService.fetchRelatedTracks(
                    seedTrack = seed,
                    excludeIds = excludeIds,
                    forceRefresh = true,
                    desiredCount = 6
                ).firstOrNull { it.id !in excludeIds && (skipPredicate == null || !skipPredicate(it)) }

                _state.update { st ->
                    val mutable = st.queue.toMutableList()
                    val idx = mutable.indexOfFirst { it.id == trackId }
                    if (idx <= st.currentIndex) return@update st
                    if (replacement != null) {
                        mutable[idx] = replacement
                        st.copy(
                            queue = mutable,
                            smartShuffleTrackIds = (st.smartShuffleTrackIds - trackId) + replacement.id
                        )
                    } else {
                        mutable.removeAt(idx)
                        st.copy(
                            queue = mutable,
                            smartShuffleTrackIds = st.smartShuffleTrackIds - trackId
                        )
                    }
                }
                releasePreloadedDeck()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "swapSmartShuffleTrack failed: ${e.message}")
            }
        }
    }

    fun cycleRepeatMode() {
        _state.update { current ->
            val next = when (current.repeatMode) {
                RepeatMode.OFF -> RepeatMode.ALL
                RepeatMode.ALL -> RepeatMode.ONE
                RepeatMode.ONE -> RepeatMode.OFF
            }
            current.copy(repeatMode = next)
        }
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.0f)
        _state.update { it.copy(playbackSpeed = clamped) }
        mediaController?.playbackParameters = PlaybackParameters(clamped)
        preloadedDeck?.player?.playbackParameters = PlaybackParameters(clamped)
    }

    fun setSleepTimer(mode: SleepTimerMode) {
        sleepTimerJob?.cancel()
        if (mode == SleepTimerMode.OFF) {
            _state.update { it.copy(sleepTimerMode = SleepTimerMode.OFF, sleepTimerRemainingMs = null) }
            onToast("Sleep timer turned off")
            return
        }
        if (mode == SleepTimerMode.END_OF_TRACK) {
            releasePreloadedDeck()
            _state.update { it.copy(sleepTimerMode = SleepTimerMode.END_OF_TRACK, sleepTimerRemainingMs = null) }
            onToast("Playback will pause after this track")
            return
        }
        val totalMs = mode.durationMs ?: return
        _state.update { it.copy(sleepTimerMode = mode, sleepTimerRemainingMs = totalMs) }
        onToast("Sleep timer set for ${mode.label}")
        sleepTimerJob = scope.launch {
            var remaining = totalMs
            while (remaining > 0L && isActive) {
                delay(1000L)
                // v2.9 Bug Fix: Pause-aware sleep timer — only count down while audio is playing
                if (_state.value.isPlaying) {
                    remaining = (remaining - 1000L).coerceAtLeast(0L)
                    _state.update { it.copy(sleepTimerRemainingMs = remaining) }
                }
            }
            if (isActive) {
                withContext(Dispatchers.Main) {
                    cancelActiveCrossfade()
                    val ctrl = mediaController
                    if (ctrl != null && ctrl.isPlaying) {
                        val startVol = ctrl.volume.coerceIn(0f, 1f)
                        val steps = 18
                        for (i in 1..steps) {
                            if (!isActive) break
                            val t = 1f - (i.toFloat() / steps.toFloat())
                            ctrl.volume = (startVol * t * t).coerceIn(0f, 1f)
                            delay(100L)
                        }
                        ctrl.pause()
                        ctrl.volume = 1.0f
                    } else {
                        ctrl?.pause()
                    }
                }
                _state.update { it.copy(sleepTimerMode = SleepTimerMode.OFF, sleepTimerRemainingMs = null) }
                onToast("Sleep timer ended — playback paused")
            }
        }
    }

    private fun handleTrackEnded() {
        flushListeningSession()
        val current = _state.value
        if (current.sleepTimerMode == SleepTimerMode.END_OF_TRACK) {
            mediaController?.pause()
            _state.update { it.copy(sleepTimerMode = SleepTimerMode.OFF, sleepTimerRemainingMs = null, isPlaying = false) }
            onToast("Sleep timer ended after track")
            return
        }
        when (current.repeatMode) {
            RepeatMode.ONE -> {
                seekTo(0L)
                mediaController?.play()
            }
            RepeatMode.ALL -> skipNext()
            RepeatMode.OFF -> {
                if (peekNextQueueIndex(current) != null) {
                    skipNext()
                } else {
                    _state.update { it.copy(isPlaying = false) }
                }
            }
        }
    }

    private fun updateAmbientPalette(track: Track) {
        ambientPaletteJob?.cancel()
        track.ambientPalette?.let { preset ->
            _state.update { it.copy(ambientPalette = preset) }
            return
        }
        val expectedTrackId = track.id
        ambientPaletteJob = scope.launch(Dispatchers.IO) {
            try {
                val sampleOpts = BitmapFactory.Options().apply { inSampleSize = 4 }
                val bitmap: Bitmap? = DemoCatalog.drawableResForKey(track.thumbnailUrl)?.let { resId ->
                    BitmapFactory.decodeResource(appContext.resources, resId, sampleOpts)
                } ?: if (track.thumbnailUrl.startsWith("/")) {
                    val file = java.io.File(track.thumbnailUrl)
                    if (file.exists()) BitmapFactory.decodeFile(file.absolutePath, sampleOpts) else null
                } else {
                    // Brief stagger so audio stream URL extraction & initial ExoPlayer chunk get 100% network priority
                    delay(350L)
                    if (!isActive || _state.value.currentTrack?.id != expectedTrackId) return@launch
                    val candidates = com.example.ui.components.ArtworkUrlResolver.buildCandidateUrls(track, isHero = false)
                    val loader = Coil.imageLoader(appContext)
                    var resolvedBitmap: Bitmap? = null
                    for (url in candidates) {
                        val request = ImageRequest.Builder(appContext)
                            .data(url)
                            .allowHardware(false)
                            .size(160)
                            .build()
                        val result = loader.execute(request)
                        val bmp = ((result as? SuccessResult)?.drawable as? BitmapDrawable)?.bitmap
                        if (bmp != null && !com.example.ui.components.ArtworkUrlResolver.isYouTubePlaceholderDimensions(bmp.width, bmp.height)) {
                            resolvedBitmap = bmp
                            break
                        }
                    }
                    resolvedBitmap
                }

                if (!isActive || _state.value.currentTrack?.id != expectedTrackId) return@launch
                if (bitmap != null) {
                    val palette = Palette.from(bitmap).generate()
                    val primaryInt = palette.getVibrantColor(
                        palette.getDominantColor(0xFF7C3AED.toInt())
                    )
                    val secondaryInt = palette.getLightVibrantColor(
                        palette.getMutedColor(0xFF22D3EE.toInt())
                    )
                    val tertiaryInt = palette.getDarkVibrantColor(
                        palette.getDarkMutedColor(0xFFEC4899.toInt())
                    )
                    if (_state.value.currentTrack?.id == expectedTrackId) {
                        _state.update {
                            it.copy(
                                ambientPalette = AmbientPalette(
                                    primary = Color(primaryInt),
                                    secondary = Color(secondaryInt),
                                    tertiary = Color(tertiaryInt)
                                )
                            )
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Palette extraction skipped: ${e.message}")
            }
        }
    }

    private fun prefetchUpcomingQueueStreams() {
        upcomingPrefetchJob?.cancel()
        val current = _state.value
        if (current.queue.size <= 1) return
        val upcoming = mutableListOf<Track>()
        peekNextQueueIndex(current)?.let { idx ->
            current.queue.getOrNull(idx)?.let { upcoming.add(it) }
        }
        val next2 = current.queue.getOrNull(current.currentIndex + 2)
        if (next2 != null && upcoming.none { it.id == next2.id }) {
            upcoming.add(next2)
        }
        if (upcoming.isNotEmpty()) {
            val activeTrackId = current.currentTrack?.id
            upcomingPrefetchJob = scope.launch(Dispatchers.IO) {
                // Wait for active ExoPlayer to establish its forward buffer, then warm ONLY stream URLs (~2 KB JSON)
                // so manual Skip Next hits 0ms URL cache without stealing audio bandwidth (actual 512 KB audio chunks
                // preload into SimpleCache at 70% progress / last 20s via maybePrewarmNextTrackInCache!).
                delay(3_500L)
                if (!isActive || _state.value.currentTrack?.id != activeTrackId) return@launch
                youtubeService.prefetchAudioStreams(
                    tracks = upcoming,
                    quality = audioQuality,
                    appContext = appContext,
                    audioBytePreCacheCount = 0,
                    headPreCacheCount = 0
                )
            }
        }
    }

    private fun decodeDrawableToJpeg(resId: Int): ByteArray? {
        return try {
            val bmp = BitmapFactory.decodeResource(appContext.resources, resId) ?: return null
            val out = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.JPEG, 85, out)
            out.toByteArray()
        } catch (_: Exception) {
            null
        }
    }

    fun stopPlayback() {
        cancelActiveCrossfade()
        releasePreloadedDeck()
        nextTrackCachePrewarmJob?.cancel()
        cachePrewarmedNextTrackId = null
        errorRecoveryJob?.cancel()
        relatedQueueJob?.cancel()
        upcomingPrefetchJob?.cancel()
        backgroundCacheJob?.cancel()
        ambientPaletteJob?.cancel()
        loadTrackJob?.cancel()
        fadeJob?.cancel()
        sleepTimerJob?.cancel()
        pendingFadeIn = false
        isFadingOutForSwitch = false
        activeMediaTrackId = null
        mediaController?.volume = 1.0f
        mediaController?.stop()
        AudioSpectrumBus.reset()
        _state.update {
            it.copy(
                isPlaying = false,
                isBuffering = false,
                isLoadingRelated = false,
                sleepTimerMode = SleepTimerMode.OFF,
                sleepTimerRemainingMs = null
            )
        }
    }

    fun release() {
        cancelActiveCrossfade()
        releasePreloadedDeck()
        nextTrackCachePrewarmJob?.cancel()
        cachePrewarmedNextTrackId = null
        errorRecoveryJob?.cancel()
        relatedQueueJob?.cancel()
        smartShuffleJob?.cancel()
        djDuckJob?.cancel()
        upcomingPrefetchJob?.cancel()
        backgroundCacheJob?.cancel()
        ambientPaletteJob?.cancel()
        localReadyCheckJob?.cancel()
        progressJob?.cancel()
        sleepTimerJob?.cancel()
        loadTrackJob?.cancel()
        fadeJob?.cancel()
        isDuckedForDj = false
        mediaController?.removeListener(playerListener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        mediaController = null
    }
}
