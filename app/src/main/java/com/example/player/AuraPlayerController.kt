package com.example.player

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.compose.runtime.Immutable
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

enum class QueueContext {
    /** Playing from Home or Search: play the current list first, then auto-append same-genre related tracks. */
    DISCOVERY,
    /** Playing from Liked Songs, a personal Playlist, or Local audio: play context tracks in order, then auto-append related radio. */
    LIBRARY_PLAYLIST
}

enum class ShuffleMode {
    OFF,
    STANDARD,
    SMART
}

/**
 * Lightweight, isolated playback progress model updated on its own [StateFlow] so seekbar &
 * mini-player hairline ticks never recompose full-screen Now Playing UI or transport controls.
 */
@Immutable
data class PlaybackProgress(
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val bufferedPositionMs: Long = 0L
)

internal enum class PlaybackRecoveryKind {
    EXPIRED_OR_FORBIDDEN,
    TRANSIENT_NETWORK,
    STREAM_FORMAT_ERROR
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
    val lastError: String? = null,
    /** Spotify Tier 2 ("Next in Queue"): user-queued FIFO list that ALWAYS plays immediately after [currentTrack]. */
    val userQueue: List<Track> = emptyList(),
    /** Spotify Tier 3 ("Next from [contextName]"): active playlist/album/artist/search/radio tracks. */
    val contextQueue: List<Track> = emptyList(),
    /** Display label for the active Tier 3 playback context (e.g., playlist or album title). */
    val contextName: String = ""
)

private data class ResolvedTrackMedia(
    val uri: Uri,
    val fallbackUrls: List<String>,
    val mediaItem: MediaItem,
    val usedDemoFallback: Boolean = false,
    val isVideoStream: Boolean = false,
    val notice: String? = null,
    val cacheableCandidateUrls: List<String> = emptyList(),
    val cacheKey: String? = null
)

private data class StagedNextMedia(
    val track: Track,
    val resolved: ResolvedTrackMedia,
    val fromUserQueue: Boolean
)

private data class PreloadedDeck(
    val track: Track,
    val queueIndex: Int,
    val fromUserQueue: Boolean,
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
        private const val REBUFFER_WINDOW_MS = 45_000L
        private const val REBUFFER_STEP_DOWN_THRESHOLD = 3
        private const val MAX_PLAYED_HISTORY = 120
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

    private val _progressState = MutableStateFlow(PlaybackProgress())
    val progressState: StateFlow<PlaybackProgress> = _progressState.asStateFlow()

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controllerReadyDeferred: CompletableDeferred<MediaController?>? = null
    private var mediaController: MediaController? = null
    private var progressJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var loadTrackJob: Job? = null
    private var errorRecoveryJob: Job? = null
    private var networkRecoveryJob: Job? = null
    private var autoplayEndJob: Job? = null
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
    @Volatile private var hasReachedReadyForActiveTrack: Boolean = false
    @Volatile private var lastObservedPlayingPosMs: Long = 0L
    @Volatile private var cachedLocalReadyKey: String? = null
    @Volatile private var cachedLocalReadyValue: Boolean = false
    @Volatile private var lastLocalReadyCheckMs: Long = 0L

    // Spotify 3-Tier Queue internals
    private val sessionPlayedIds = LinkedHashSet<String>()
    private var playedHistory: List<Track> = emptyList()
    private var unshuffledContextOrder: List<Track>? = null
    private val removedContextIdsDuringShuffle = HashSet<String>()
    private val shuffledSessionPlayedContextIds = LinkedHashSet<String>()

    private var pendingFadeIn: Boolean = false
    private var isFadingOutForSwitch: Boolean = false
    @Volatile private var isDuckedForDj: Boolean = false
    @Volatile private var isCrossfadingActive: Boolean = false
    @Volatile private var preloadedDeck: PreloadedDeck? = null
    @Volatile private var preloadingTrackId: String? = null
    @Volatile private var stagedNextMedia: StagedNextMedia? = null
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

    // Adaptive bitrate resilience on unstable networks / repeated stalls
    private val recentRebufferTimestampsMs = ArrayDeque<Long>()
    @Volatile private var adaptiveStepDownLevel: Int = 0
    private var consecutiveStableTracks: Int = 0

    // Network interface switch detection (Wi-Fi <-> 4G/5G)
    private var connectivityManager: ConnectivityManager? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    @Volatile private var networkCallbackRegistered: Boolean = false
    @Volatile private var lastNetworkTransportSig: String? = null
    @Volatile private var wasNetworkLost: Boolean = false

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

    internal fun effectivePlaybackQuality(): AudioQuality {
        var q = audioQuality
        repeat(adaptiveStepDownLevel.coerceIn(0, 2)) {
            q = YouTubeMusicService.stepDownQuality(q)
        }
        return q
    }

    internal fun isNetworkCallbackRegistered(): Boolean = networkCallbackRegistered

    private fun updateProgress(positionMs: Long, durationMs: Long, bufferedPositionMs: Long) {
        val clampedPos = positionMs.coerceAtLeast(0L)
        val clampedDur = durationMs.coerceAtLeast(0L)
        val clampedBuf = bufferedPositionMs.coerceAtLeast(clampedPos)
        val cur = _progressState.value
        if (cur.positionMs != clampedPos || cur.durationMs != clampedDur || cur.bufferedPositionMs != clampedBuf) {
            _progressState.value = PlaybackProgress(
                positionMs = clampedPos,
                durationMs = clampedDur,
                bufferedPositionMs = clampedBuf
            )
        }
    }

    internal fun simulateProgressTickForTest(
        positionMs: Long,
        durationMs: Long,
        bufferedPositionMs: Long
    ) {
        updateProgress(positionMs, durationMs, bufferedPositionMs)
    }

    private fun trimHistory(history: List<Track>): List<Track> {
        return if (history.size > MAX_PLAYED_HISTORY) {
            history.takeLast(MAX_PLAYED_HISTORY)
        } else {
            history
        }
    }

    private fun PlayerState.withSyncedTiers(
        currentTrack: Track? = this.currentTrack,
        userQueue: List<Track> = this.userQueue,
        contextQueue: List<Track> = this.contextQueue,
        history: List<Track> = playedHistory,
        contextName: String = this.contextName
    ): PlayerState {
        if (currentTrack == null) {
            return copy(
                currentTrack = null,
                userQueue = emptyList(),
                contextQueue = emptyList(),
                contextName = contextName,
                queue = emptyList(),
                currentIndex = -1
            )
        }
        val safeHistory = trimHistory(history)
        val projected = ArrayList<Track>(safeHistory.size + 1 + userQueue.size + contextQueue.size).apply {
            addAll(safeHistory)
            add(currentTrack)
            addAll(userQueue)
            addAll(contextQueue)
        }
        return copy(
            currentTrack = currentTrack,
            userQueue = userQueue,
            contextQueue = contextQueue,
            contextName = contextName,
            queue = projected,
            currentIndex = safeHistory.size
        )
    }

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
                val buf = ctrl.bufferedPosition.coerceAtLeast(pos)
                updateProgress(pos, dur, buf)
                _state.update {
                    it.copy(
                        positionMs = pos,
                        bufferedPositionMs = buf,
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

    private fun resolveBestKnownPositionMs(): Long {
        val ctrlPos = mediaController?.currentPosition?.coerceAtLeast(0L) ?: 0L
        val progressPos = _progressState.value.positionMs.coerceAtLeast(0L)
        val statePos = _state.value.positionMs.coerceAtLeast(0L)
        return when {
            ctrlPos > 0L -> ctrlPos
            progressPos > 0L -> progressPos
            else -> statePos
        }
    }

    internal fun classifyRecoveryAction(
        error: PlaybackException,
        currentUri: String? = null
    ): PlaybackRecoveryKind {
        val httpCode = extractHttpStatusCode(error)
        val isUrlExpired = !currentUri.isNullOrBlank() && youtubeService.isGoogleVideoUrlExpired(currentUri)
        return when {
            isExpiredOrForbiddenHttpCode(httpCode) || isBehindLiveWindowError(error) || isUrlExpired ->
                PlaybackRecoveryKind.EXPIRED_OR_FORBIDDEN
            isTransientNetworkFailure(error, httpCode) ->
                PlaybackRecoveryKind.TRANSIENT_NETWORK
            else -> PlaybackRecoveryKind.STREAM_FORMAT_ERROR
        }
    }

    internal fun recordRebufferEventForTest(nowElapsedMs: Long): Boolean {
        return handleRebufferEvent(nowElapsedMs, triggerReloadIfSteppedDown = false)
    }

    private fun handleRebufferEvent(
        nowElapsedMs: Long,
        triggerReloadIfSteppedDown: Boolean
    ): Boolean {
        while (recentRebufferTimestampsMs.isNotEmpty() &&
            nowElapsedMs - recentRebufferTimestampsMs.first() > REBUFFER_WINDOW_MS
        ) {
            recentRebufferTimestampsMs.removeFirst()
        }
        recentRebufferTimestampsMs.addLast(nowElapsedMs)
        if (recentRebufferTimestampsMs.size >= REBUFFER_STEP_DOWN_THRESHOLD &&
            effectivePlaybackQuality() != AudioQuality.DATA_SAVER
        ) {
            recentRebufferTimestampsMs.clear()
            adaptiveStepDownLevel = (adaptiveStepDownLevel + 1).coerceAtMost(2)
            consecutiveStableTracks = 0
            val nextQuality = effectivePlaybackQuality()
            Log.w(TAG, "Unstable network detected (>=3 rebuffers/45s) — stepping down audio quality to $nextQuality")
            if (triggerReloadIfSteppedDown) {
                val active = _state.value.currentTrack
                if (active != null &&
                    !preferVideoPlayback &&
                    (active.sourceType == TrackSource.PIPED || active.sourceType == TrackSource.SOUNDCLOUD) &&
                    loadTrackJob?.isActive != true &&
                    errorRecoveryJob?.isActive != true
                ) {
                    val resumePos = resolveBestKnownPositionMs()
                    loadAndPlayTrack(
                        track = active,
                        resumePositionMs = resumePos,
                        preserveRecoveryCounters = true,
                        recoveryAttemptIndex = 0
                    )
                }
            }
            return true
        }
        return false
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isCrossfadingActive) return
            val ctrl = mediaController
            val pos = ctrl?.currentPosition?.coerceAtLeast(0L) ?: _progressState.value.positionMs
            val dur = ctrl?.duration?.takeIf { it > 0L }
                ?: _progressState.value.durationMs.takeIf { it > 0L }
                ?: ((_state.value.currentTrack?.durationSec ?: 0) * 1000L)
            val buf = ctrl?.bufferedPosition?.coerceAtLeast(pos) ?: _progressState.value.bufferedPositionMs
            updateProgress(pos, dur, buf)
            _state.update {
                it.copy(
                    isPlaying = isPlaying,
                    positionMs = pos,
                    durationMs = dur,
                    bufferedPositionMs = buf
                )
            }
            if (isPlaying && pendingFadeIn) {
                pendingFadeIn = false
                if (fadeTransitionEnabled) {
                    startVolumeFadeIn(fadeDurationMs.toLong().coerceAtMost(2400L))
                } else {
                    mediaController?.volume = 1.0f
                }
            }
            if (isPlaying) {
                scheduleImmediateNextTrackPreload(_state.value)
            } else {
                AudioSpectrumBus.reset()
            }
        }

        override fun onTracksChanged(tracks: Tracks) {
            if (isCrossfadingActive) return
            updateAudioFormatTelemetry(tracks)
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (isCrossfadingActive) return
            if (reason != Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) return
            val newMediaId = mediaItem?.mediaId ?: return
            val outgoing = _state.value.currentTrack
            if (outgoing != null && outgoing.id == newMediaId) return

            // Premature-EOF guard for gapless playlists: if outgoing remote track cut off > 8s early,
            // evict corrupt cache and reload outgoing track at exact lastObservedPlayingPosMs instead of skipping!
            if (outgoing != null &&
                (outgoing.sourceType == TrackSource.PIPED || outgoing.sourceType == TrackSource.SOUNDCLOUD)
            ) {
                val knownDurMs = maxOf(
                    _progressState.value.durationMs,
                    _state.value.durationMs,
                    outgoing.durationSec * 1000L
                )
                val lastPos = lastObservedPlayingPosMs.coerceAtLeast(0L)
                if (knownDurMs > 30_000L &&
                    lastPos in 5_000L until (knownDurMs - 8_000L) &&
                    prematureEofRetryTrackId != outgoing.id
                ) {
                    prematureEofRetryTrackId = outgoing.id
                    Log.w(TAG, "Gapless premature EOF at ${lastPos}ms / ${knownDurMs}ms for ${outgoing.id} — recovering")
                    val trackCacheKey = if (outgoing.sourceType == TrackSource.SOUNDCLOUD) outgoing.streamUrl else outgoing.id
                    val qSnapshot = effectivePlaybackQuality()
                    scope.launch(Dispatchers.IO) {
                        AuraMediaCache.evictTrackFromSimpleCache(appContext, outgoing.id, qSnapshot)
                        youtubeService.invalidateStreamCache(trackCacheKey)
                        withContext(Dispatchers.Main) {
                            if (_state.value.currentTrack?.id == outgoing.id) {
                                loadAndPlayTrack(
                                    track = outgoing,
                                    resumePositionMs = lastPos,
                                    preserveRecoveryCounters = true,
                                    recoveryAttemptIndex = 0
                                )
                            }
                        }
                    }
                    return
                }
            }

            val staged = stagedNextMedia
            if (staged != null && staged.track.id == newMediaId) {
                handleGaplessTransitionToStaged(staged)
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (isCrossfadingActive) return
            val buffering = playbackState == Player.STATE_BUFFERING
            if (buffering) {
                AuraMediaCache.boostPrimaryPlaybackPriority(3_000L)
                if (hasReachedReadyForActiveTrack) {
                    handleRebufferEvent(
                        nowElapsedMs = android.os.SystemClock.elapsedRealtime(),
                        triggerReloadIfSteppedDown = true
                    )
                }
            }
            _state.update { it.copy(isBuffering = buffering) }
            if (playbackState == Player.STATE_READY) {
                hasReachedReadyForActiveTrack = true
                // Stream ready -> release startup priority window early so next-track pre-buffering starts immediately
                val active = _state.value.currentTrack
                AuraMediaCache.releasePrimaryPlaybackPriorityIfMatches(
                    active?.let { AuraMediaCache.audioCacheKey(it.id, effectivePlaybackQuality()) }
                )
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
                    val pos = ctrl.currentPosition.coerceAtLeast(0L)
                    val buf = ctrl.bufferedPosition.coerceAtLeast(pos)
                    updateProgress(pos, dur, buf)
                    if (_state.value.durationMs != dur) {
                        _state.update { it.copy(durationMs = dur) }
                    }
                }
                ctrl?.currentTracks?.let { updateAudioFormatTelemetry(it) }
                // Proactively pre-resolve & pre-buffer the next track as soon as active track is ready!
                scheduleImmediateNextTrackPreload(_state.value)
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
                val posMs = maxOf(
                    ctrl?.currentPosition?.coerceAtLeast(0L) ?: 0L,
                    lastObservedPlayingPosMs,
                    _progressState.value.positionMs
                )
                val knownDurMs = maxOf(
                    ctrl?.duration?.takeIf { it > 0L } ?: 0L,
                    _progressState.value.durationMs,
                    _state.value.durationMs,
                    (active?.durationSec ?: 0) * 1000L
                )
                val isRemote = active != null &&
                    (active.sourceType == TrackSource.PIPED || active.sourceType == TrackSource.SOUNDCLOUD)
                val isPrematureEof = active != null &&
                    isRemote &&
                    knownDurMs > 30_000L &&
                    posMs in 5_000L until (knownDurMs - 8_000L) &&
                    prematureEofRetryTrackId != active.id
                if (isPrematureEof) {
                    prematureEofRetryTrackId = active.id
                    Log.w(TAG, "Premature EOF at ${posMs}ms / ${knownDurMs}ms for ${active.id} — evicting cache and resuming")
                    val trackCacheKey = if (active.sourceType == TrackSource.SOUNDCLOUD) active.streamUrl else active.id
                    val qSnapshot = effectivePlaybackQuality()
                    scope.launch(Dispatchers.IO) {
                        AuraMediaCache.evictTrackFromSimpleCache(appContext, active.id, qSnapshot)
                        youtubeService.invalidateStreamCache(trackCacheKey)
                        withContext(Dispatchers.Main) {
                            if (_state.value.currentTrack?.id == active.id) {
                                loadAndPlayTrack(
                                    track = active,
                                    resumePositionMs = posMs,
                                    preserveRecoveryCounters = true,
                                    recoveryAttemptIndex = 0
                                )
                            }
                        }
                    }
                    return
                }
                if (adaptiveStepDownLevel > 0) {
                    consecutiveStableTracks++
                    if (consecutiveStableTracks >= 2) {
                        adaptiveStepDownLevel = (adaptiveStepDownLevel - 1).coerceAtLeast(0)
                        consecutiveStableTracks = 0
                    }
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
            val resumePosMs = resolveBestKnownPositionMs()
            val currentUri = mediaController?.currentMediaItem?.localConfiguration?.uri
            val currentUriStr = currentUri?.toString()
            val currentUriScheme = currentUri?.scheme
            if (active != null && (active.sourceType == TrackSource.PIPED || active.sourceType == TrackSource.SOUNDCLOUD)) {
                handleRemotePlaybackError(
                    active = active,
                    error = error,
                    httpCode = httpCode,
                    resumePosMs = resumePosMs,
                    currentUriScheme = currentUriScheme,
                    currentUriString = currentUriStr
                )
                return
            }
            failPlaybackCleanly(error, resumePosMs)
        }
    }

    internal fun triggerPlaybackErrorForTest(
        error: PlaybackException,
        resumePosMs: Long,
        currentUri: String? = null
    ) {
        val active = _state.value.currentTrack ?: return
        val httpCode = extractHttpStatusCode(error)
        val scheme = currentUri?.let { runCatching { Uri.parse(it).scheme }.getOrNull() }
        handleRemotePlaybackError(
            active = active,
            error = error,
            httpCode = httpCode,
            resumePosMs = resumePosMs,
            currentUriScheme = scheme,
            currentUriString = currentUri
        )
    }

    private fun handleRemotePlaybackError(
        active: Track,
        error: PlaybackException,
        httpCode: Int?,
        resumePosMs: Long,
        currentUriScheme: String?,
        currentUriString: String? = null
    ) {
        if (errorTrackingTrackId != active.id) {
            errorTrackingTrackId = active.id
            transientRetryCount = 0
            urlRefreshRetryCount = 0
        }
        errorRecoveryJob?.cancel()
        val effectiveQuality = effectivePlaybackQuality()
        // Keep seekhead anchored at resumePosMs and preserve UI/queue state cleanly during silent auto-recovery
        val anchorPos = if (resumePosMs > 0L) resumePosMs else _progressState.value.positionMs
        updateProgress(anchorPos, _progressState.value.durationMs.coerceAtLeast(_state.value.durationMs), _progressState.value.bufferedPositionMs)
        _state.update {
            it.copy(
                isBuffering = true,
                positionMs = if (anchorPos > 0L) anchorPos else it.positionMs,
                lastError = null
            )
        }
        AuraMediaCache.boostPrimaryPlaybackPriority(
            durationMs = 5_000L,
            activeCacheKey = AuraMediaCache.audioCacheKey(active.id, effectiveQuality)
        )

        val activeVideoMode = preferVideoPlayback && active.isYouTubeVideo
        val trackCacheKey = if (active.sourceType == TrackSource.SOUNDCLOUD) active.streamUrl else active.id
        val recoveryKind = classifyRecoveryAction(error, currentUriString)

        errorRecoveryJob = scope.launch {
            // 0. If error happened on a corrupted local file, purge it; otherwise check if a completed local cache exists
            val readyLocal = withContext(Dispatchers.IO) {
                if (currentUriScheme == "file") {
                    AuraMediaCache.deleteCompletedTrackFile(appContext, active.id, effectiveQuality)
                    null
                } else if (!activeVideoMode) {
                    AuraMediaCache.getCompletedTrackFile(appContext, active.id, effectiveQuality)
                } else {
                    null
                }
            }
            if (!isActive || _state.value.currentTrack?.id != active.id) return@launch
            if (readyLocal != null) {
                Log.d(TAG, "Mid-song recovery handoff to completed local cache at ${anchorPos}ms for ${active.id}")
                loadAndPlayTrack(
                    track = active,
                    overrideUri = Uri.fromFile(readyLocal),
                    resumePositionMs = anchorPos,
                    preserveRecoveryCounters = true
                )
                return@launch
            }

            // 1. HTTP 403 / 404 / 410 / 416, Expired URL, or BehindLiveWindowException:
            //    Discard stale cached URLs, cycle through fallback extractors/clients with capped backoff,
            //    and resume silently at exact currentPosition without stopping playback or resetting UI!
            if (recoveryKind == PlaybackRecoveryKind.EXPIRED_OR_FORBIDDEN) {
                withContext(Dispatchers.IO) {
                    AuraMediaCache.evictTrackFromSimpleCache(appContext, active.id, effectiveQuality)
                }
                youtubeService.invalidateStreamCache(trackCacheKey)
                remainingCandidateUrls.clear()
                if (urlRefreshRetryCount < EXPIRED_URL_BACKOFF_MS.size) {
                    val attemptIdx = urlRefreshRetryCount++
                    val backoffMs = EXPIRED_URL_BACKOFF_MS[attemptIdx]
                    if (attemptIdx >= 2 && effectivePlaybackQuality() != AudioQuality.DATA_SAVER) {
                        adaptiveStepDownLevel = (adaptiveStepDownLevel + 1).coerceAtMost(2)
                    }
                    Log.w(
                        TAG,
                        "Expired/forbidden stream (http=$httpCode) for ${active.id} — silent refresh #${attemptIdx + 1} " +
                            "after ${backoffMs}ms at ${anchorPos}ms (quality=${effectivePlaybackQuality()})"
                    )
                    delay(backoffMs)
                    if (!isActive || _state.value.currentTrack?.id != active.id) return@launch
                    loadAndPlayTrack(
                        track = active,
                        useBackupExtractor = attemptIdx == 1 && active.sourceType == TrackSource.PIPED,
                        resumePositionMs = anchorPos,
                        preserveRecoveryCounters = true,
                        recoveryAttemptIndex = attemptIdx
                    )
                    return@launch
                }
            }

            // 2. Transient network drop / timeout / IOException / DNS blip:
            //    Exponential backoff retry keeping SimpleCache intact on first retry, then stepping down
            //    bitrate & cycling fresh stream extraction at exact anchorPos!
            if (recoveryKind == PlaybackRecoveryKind.TRANSIENT_NETWORK &&
                transientRetryCount < TRANSIENT_NET_BACKOFF_MS.size
            ) {
                val attemptIdx = transientRetryCount++
                val backoffMs = TRANSIENT_NET_BACKOFF_MS[attemptIdx]
                Log.w(
                    TAG,
                    "Transient network drop for ${active.id} — silent retry #${attemptIdx + 1} " +
                        "after ${backoffMs}ms at ${anchorPos}ms"
                )
                delay(backoffMs)
                if (!isActive || _state.value.currentTrack?.id != active.id) return@launch
                val ctrl = mediaController?.takeIf { it.isConnected }
                if (attemptIdx == 0 && ctrl != null && ctrl.mediaItemCount > 0) {
                    withContext(Dispatchers.Main) {
                        if (!isActive || _state.value.currentTrack?.id != active.id) return@withContext
                        if (anchorPos > 0L) ctrl.seekTo(anchorPos)
                        ctrl.playWhenReady = true
                        ctrl.prepare()
                    }
                    return@launch
                } else {
                    if (attemptIdx >= 1 && effectivePlaybackQuality() != AudioQuality.DATA_SAVER) {
                        adaptiveStepDownLevel = (adaptiveStepDownLevel + 1).coerceAtMost(2)
                    }
                    withContext(Dispatchers.IO) {
                        AuraMediaCache.evictTrackFromSimpleCache(appContext, active.id, effectiveQuality)
                    }
                    youtubeService.invalidateStreamCache(trackCacheKey)
                    loadAndPlayTrack(
                        track = active,
                        resumePositionMs = anchorPos,
                        preserveRecoveryCounters = true,
                        recoveryAttemptIndex = attemptIdx
                    )
                    return@launch
                }
            }

            // 3. Codec / container / other stream failure: evict possibly corrupt SimpleCache, try alternate format, backup engine, then fresh re-extract
            withContext(Dispatchers.IO) {
                AuraMediaCache.evictTrackFromSimpleCache(appContext, active.id, effectiveQuality)
            }
            youtubeService.invalidateStreamCache(trackCacheKey)
            val nextUrl = remainingCandidateUrls.removeFirstOrNull()
            if (!nextUrl.isNullOrBlank()) {
                Log.w(TAG, "Retrying alternate extracted format at ${anchorPos}ms for ${active.id}")
                loadAndPlayTrack(
                    track = active,
                    overrideUri = Uri.parse(nextUrl),
                    resumePositionMs = anchorPos,
                    preserveRecoveryCounters = true
                )
                return@launch
            }
            if (active.sourceType == TrackSource.PIPED && backupEngineAttemptedTrackId != active.id) {
                backupEngineAttemptedTrackId = active.id
                Log.w(TAG, "Trying backup extraction engine at ${anchorPos}ms for ${active.id}")
                delay(300L)
                if (!isActive || _state.value.currentTrack?.id != active.id) return@launch
                loadAndPlayTrack(
                    track = active,
                    useBackupExtractor = true,
                    resumePositionMs = anchorPos,
                    preserveRecoveryCounters = true,
                    recoveryAttemptIndex = 1
                )
                return@launch
            }
            if (freshReextractAttemptedTrackId != active.id) {
                freshReextractAttemptedTrackId = active.id
                Log.w(TAG, "Performing fresh stream re-extraction recovery at ${anchorPos}ms for ${active.id}")
                delay(500L)
                if (!isActive || _state.value.currentTrack?.id != active.id) return@launch
                loadAndPlayTrack(
                    track = active,
                    resumePositionMs = anchorPos,
                    preserveRecoveryCounters = true,
                    recoveryAttemptIndex = 2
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
                    resumePositionMs = anchorPos,
                    preserveRecoveryCounters = true
                )
                return@launch
            }

            // 5. Never hijack a mid-song track (> 5s listened) with an unrelated DemoCatalog ambient song!
            //    Only use DemoCatalog fallback if initial track startup (<= 5s) could not reach any remote source.
            if (anchorPos <= 5_000L && fallbackAttemptedTrackId != active.id) {
                fallbackAttemptedTrackId = active.id
                onToast("Remote stream blocked — playing AuraMusic ambient fallback")
                loadAndPlayTrack(
                    track = active,
                    forceDemoFallback = true,
                    preserveRecoveryCounters = true
                )
                return@launch
            }

            failPlaybackCleanly(error, anchorPos)
        }
    }

    private fun failPlaybackCleanly(error: PlaybackException, resumePosMs: Long) {
        AudioSpectrumBus.reset()
        val anchor = if (resumePosMs > 0L) resumePosMs else _progressState.value.positionMs
        updateProgress(anchor, _progressState.value.durationMs, _progressState.value.bufferedPositionMs)
        _state.update {
            it.copy(
                isPlaying = false,
                isBuffering = false,
                isLoadingVideoStream = false,
                positionMs = if (anchor > 0L) anchor else it.positionMs,
                lastError = error.localizedMessage
            )
        }
        onToast("Mạng gián đoạn — bấm Phát để tiếp tục tại đúng vị trí đang nghe")
    }

    private fun transportSignatureFrom(caps: NetworkCapabilities?): String {
        if (caps == null) return "NONE"
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "WIFI"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "CELLULAR"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "ETHERNET"
            else -> "OTHER"
        }
    }

    private fun registerNetworkCallback() {
        runCatching {
            val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return
            connectivityManager = cm
            val activeCaps = cm.activeNetwork?.let { cm.getNetworkCapabilities(it) }
            lastNetworkTransportSig = transportSignatureFrom(activeCaps)

            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                    val hasInternet = networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    if (!hasInternet) return
                    val newSig = transportSignatureFrom(networkCapabilities)
                    val isUnmetered = networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
                    val prevSig = lastNetworkTransportSig
                    val recoveredFromLoss = wasNetworkLost
                    lastNetworkTransportSig = newSig
                    wasNetworkLost = false
                    if ((prevSig != null && prevSig != "NONE" && prevSig != newSig) || recoveredFromLoss) {
                        handleNetworkSwitch(
                            newTransportSig = newSig,
                            isUnmetered = isUnmetered,
                            reconnectedAfterLoss = recoveredFromLoss
                        )
                    }
                }

                override fun onAvailable(network: Network) {
                    val caps = runCatching { cm.getNetworkCapabilities(network) }.getOrNull()
                    val newSig = transportSignatureFrom(caps)
                    val isUnmetered = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) == true
                    val prevSig = lastNetworkTransportSig
                    val recoveredFromLoss = wasNetworkLost
                    if (newSig != "NONE") {
                        lastNetworkTransportSig = newSig
                    }
                    wasNetworkLost = false
                    if ((prevSig != null && prevSig != "NONE" && newSig != "NONE" && prevSig != newSig) || recoveredFromLoss) {
                        handleNetworkSwitch(
                            newTransportSig = newSig,
                            isUnmetered = isUnmetered,
                            reconnectedAfterLoss = recoveredFromLoss
                        )
                    }
                }

                override fun onLost(network: Network) {
                    val stillConnected = runCatching {
                        val active = cm.activeNetwork ?: return@runCatching false
                        val caps = cm.getNetworkCapabilities(active) ?: return@runCatching false
                        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    }.getOrDefault(false)
                    if (!stillConnected) {
                        wasNetworkLost = true
                    }
                }
            }
            cm.registerDefaultNetworkCallback(callback)
            networkCallback = callback
            networkCallbackRegistered = true
        }.onFailure {
            Log.d(TAG, "Skipping default network callback registration: ${it.message}")
        }
    }

    private fun unregisterNetworkCallback() {
        val cb = networkCallback ?: return
        networkCallback = null
        networkCallbackRegistered = false
        runCatching {
            connectivityManager?.unregisterNetworkCallback(cb)
        }
        connectivityManager = null
    }

    /**
     * Handles Wi-Fi <-> 4G/5G transport switches or post-outage reconnection:
     * 1. Immediately invalidates all IP-bound stream URLs in [YouTubeMusicService] and drops stale preloads.
     * 2. Restores full audio quality on fast unmetered Wi-Fi.
     * 3. Silently re-extracts a fresh stream URL on the new network and resumes from exact [positionMs]
     *    without stopping playback or resetting UI state.
     */
    internal fun handleNetworkSwitch(
        newTransportSig: String,
        isUnmetered: Boolean = false,
        reconnectedAfterLoss: Boolean = false
    ) {
        Log.i(TAG, "Network interface switch -> $newTransportSig (unmetered=$isUnmetered, afterLoss=$reconnectedAfterLoss)")
        youtubeService.invalidateAllStreamCaches()
        remainingCandidateUrls.clear()
        if (isUnmetered) {
            adaptiveStepDownLevel = 0
            recentRebufferTimestampsMs.clear()
        }
        invalidateStagedNextTrack(clearMedia3Tail = true)

        val snapshot = _state.value
        val active = snapshot.currentTrack ?: return
        val isRemote = active.sourceType == TrackSource.PIPED || active.sourceType == TrackSource.SOUNDCLOUD
        if (!isRemote) return

        // Reset retry budgets cleanly for the newly connected interface
        transientRetryCount = 0
        urlRefreshRetryCount = 0
        stallRecoveryCount = 0

        networkRecoveryJob?.cancel()
        networkRecoveryJob = scope.launch {
            // Brief coalesce window to avoid thrashing on rapid Wi-Fi <-> Cellular handoffs
            delay(350L)
            if (!isActive || _state.value.currentTrack?.id != active.id) return@launch

            val ctrl = mediaController?.takeIf { it.isConnected }
            val currentUriScheme = ctrl?.currentMediaItem?.localConfiguration?.uri?.scheme
            if (currentUriScheme == "file") {
                scheduleImmediateNextTrackPreload(_state.value)
                return@launch
            }

            val st = _state.value
            val resumePos = resolveBestKnownPositionMs()
            val forwardBufferedMs = ((ctrl?.bufferedPosition ?: _progressState.value.bufferedPositionMs) - resumePos)
                .coerceAtLeast(0L)
            val needsImmediateReload = reconnectedAfterLoss ||
                st.isBuffering ||
                st.lastError != null ||
                ctrl == null ||
                ctrl.playerError != null ||
                ctrl.playbackState == Player.STATE_IDLE ||
                ctrl.playbackState == Player.STATE_BUFFERING ||
                forwardBufferedMs < 15_000L

            val shouldRecoverActive = st.isPlaying || st.isBuffering || st.lastError != null ||
                ctrl?.playWhenReady == true || reconnectedAfterLoss

            if (shouldRecoverActive && needsImmediateReload) {
                Log.w(TAG, "Silent network-switch recovery for ${active.id} at ${resumePos}ms on $newTransportSig")
                loadAndPlayTrack(
                    track = active,
                    resumePositionMs = resumePos,
                    preserveRecoveryCounters = true,
                    recoveryAttemptIndex = 0
                )
            } else {
                // Plenty of audio already buffered locally in SimpleCache: warm fresh URL for next track immediately
                scheduleImmediateNextTrackPreload(_state.value)
            }
        }
    }

    init {
        registerNetworkCallback()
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
                when (effectivePlaybackQuality()) {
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
        val qualitySnapshot = effectivePlaybackQuality()
        val key = "${trackId}_${qualitySnapshot.name}"
        val now = android.os.SystemClock.elapsedRealtime()
        if (cachedLocalReadyKey != key) {
            cachedLocalReadyKey = key
            cachedLocalReadyValue = false
            lastLocalReadyCheckMs = 0L
        }
        if (now - lastLocalReadyCheckMs >= 2_500L && localReadyCheckJob?.isActive != true) {
            lastLocalReadyCheckMs = now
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

                    if (ctrl.isPlaying) {
                        lastObservedPlayingPosMs = pos
                    }

                    // Push ticking progress ONLY to the dedicated lightweight progressState StateFlow
                    // so full-screen UI / album art / transport controls NEVER recompose on every tick!
                    updateProgress(
                        positionMs = if (ctrl.isPlaying) pos else _progressState.value.positionMs.coerceAtLeast(pos),
                        durationMs = dur,
                        bufferedPositionMs = buffered
                    )

                    // Update full PlayerState sparsely ONLY when discrete flags/duration change
                    val curState = _state.value
                    val localFlagChanged = localReady != curState.isLocalInstantSeekReady
                    val durationResolved = dur > 0L && dur != curState.durationMs
                    if (localFlagChanged || durationResolved) {
                        _state.update {
                            it.copy(
                                durationMs = if (dur > 0L) dur else it.durationMs,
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

                        // Ensure next track is pre-resolved & staged (already triggered immediately on play start;
                        // this safety re-check catches newly appended Autoplay tracks or retries after transient errors).
                        if (!currentState.isBuffering && stagedNextMedia == null && nextTrackCachePrewarmJob?.isActive != true) {
                            scheduleImmediateNextTrackPreload(currentState)
                        }

                        if (!currentState.isBuffering && (reached70Percent || inFinalLeadWindow)) {
                            if (fadeTransitionEnabled && aiCrossfadeEnabled) {
                                maybePlanAiCrossfade(currentState)
                            }
                        }

                        // Stage 2 Foreground Crossfade Deck: spin up secondary ExoPlayer shortly before
                        // crossfade window (reuses stagedNextMedia & read-only SimpleCache with ZERO double-fetch!).
                        if (foreground) {
                            val nextUpcoming = peekNextUpcoming(currentState)
                            val nextTrackForPlan = nextUpcoming?.first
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
                // step down audio quality, evict SimpleCache, cycle fresh extractor, and resume at currentPosition!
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
                        stallRecoveryCount < 3
                    ) {
                        stallRecoveryCount++
                        stallStartElapsedMs = nowElapsed
                        val resumePos = resolveBestKnownPositionMs()
                        val prevQuality = effectivePlaybackQuality()
                        if (prevQuality != AudioQuality.DATA_SAVER) {
                            adaptiveStepDownLevel = (adaptiveStepDownLevel + 1).coerceAtMost(2)
                        }
                        val cacheKey = if (activeForWatchdog.sourceType == TrackSource.SOUNDCLOUD) {
                            activeForWatchdog.streamUrl
                        } else {
                            activeForWatchdog.id
                        }
                        Log.w(
                            TAG,
                            "Buffering stall >7.5s for ${activeForWatchdog.id} at ${resumePos}ms — " +
                                "stepping down to ${effectivePlaybackQuality()} & refreshing stream (#$stallRecoveryCount)"
                        )
                        withContext(Dispatchers.IO) {
                            AuraMediaCache.evictTrackFromSimpleCache(appContext, activeForWatchdog.id, prevQuality)
                            youtubeService.invalidateStreamCache(cacheKey)
                        }
                        loadAndPlayTrack(
                            track = activeForWatchdog,
                            useBackupExtractor = stallRecoveryCount >= 2 && activeForWatchdog.sourceType == TrackSource.PIPED,
                            resumePositionMs = resumePos,
                            preserveRecoveryCounters = true,
                            recoveryAttemptIndex = stallRecoveryCount - 1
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
                    ctrl?.isPlaying == true && foreground -> 250L
                    ctrl?.isPlaying == true -> 1_200L
                    else -> 2_000L
                }
                delay(tickDelayMs)
            }
        }
    }

    /**
     * Resolves the immediate next track according to Spotify's strict 3-tier hierarchy:
     * 1. Tier 2 (`userQueue` FIFO) ALWAYS plays before Tier 3 (`contextQueue`).
     * 2. Tier 3 (`contextQueue`) plays in exact order (already shuffled cleanly without repeats when shuffle is ON).
     * Returns `(nextTrack, isFromUserQueue)` or `null` when nothing is queued ahead.
     */
    private fun peekNextUpcoming(current: PlayerState): Pair<Track, Boolean>? {
        val skipPredicate = shouldAutoSkipTrack
        val userMatch = current.userQueue.firstOrNull { skipPredicate == null || !skipPredicate(it) }
            ?: current.userQueue.firstOrNull()
        if (userMatch != null) return userMatch to true

        val contextMatch = current.contextQueue.firstOrNull { skipPredicate == null || !skipPredicate(it) }
            ?: current.contextQueue.firstOrNull()
        if (contextMatch != null) return contextMatch to false

        if (current.repeatMode == RepeatMode.ALL) {
            val wrapCandidate = playedHistory.firstOrNull { skipPredicate == null || !skipPredicate(it) }
                ?: playedHistory.firstOrNull()
                ?: current.currentTrack
            if (wrapCandidate != null) return wrapCandidate to false
        }
        return null
    }

    private fun peekNextQueueIndex(current: PlayerState): Int? {
        val (nextTrack, fromUserQueue) = peekNextUpcoming(current) ?: return null
        val curIdx = current.currentIndex
        if (fromUserQueue) {
            val rel = current.userQueue.indexOfFirst { it.id == nextTrack.id }
            return if (rel >= 0 && curIdx >= 0) curIdx + 1 + rel else null
        }
        val relCtx = current.contextQueue.indexOfFirst { it.id == nextTrack.id }
        if (relCtx >= 0 && curIdx >= 0) {
            return curIdx + 1 + current.userQueue.size + relCtx
        }
        val histIdx = playedHistory.indexOfFirst { it.id == nextTrack.id }
        return if (histIdx >= 0) histIdx else if (current.repeatMode == RepeatMode.ALL && current.queue.isNotEmpty()) 0 else null
    }

    private fun invalidateStagedNextTrack(clearMedia3Tail: Boolean = true) {
        nextTrackCachePrewarmJob?.cancel()
        nextTrackCachePrewarmJob = null
        stagedNextMedia = null
        cachePrewarmedNextTrackId = null
        releasePreloadedDeck()
        if (clearMedia3Tail) {
            val ctrl = mediaController?.takeIf { it.isConnected }
            if (ctrl != null && !isCrossfadingActive) {
                scope.launch(Dispatchers.Main) {
                    runCatching {
                        val c = mediaController?.takeIf { it.isConnected } ?: return@runCatching
                        if (!isCrossfadingActive && c.mediaItemCount > c.currentMediaItemIndex + 1) {
                            c.removeMediaItems(c.currentMediaItemIndex + 1, c.mediaItemCount)
                        }
                    }
                }
            }
        }
    }

    private fun onUpcomingQueueHeadChanged() {
        invalidateStagedNextTrack(clearMedia3Tail = true)
        val latest = _state.value
        if (latest.currentTrack != null) {
            scheduleImmediateNextTrackPreload(latest)
        }
    }

    /**
     * Immediately resolves the next upcoming track's audio-only stream URL, pre-buffers its initial
     * 512 KB (~25–32s audio) into persistent [AuraMediaCache] `SimpleCache` on [Dispatchers.IO],
     * and stages it as index 1 in Media3's playlist for true gapless transitions!
     * Triggered as soon as the current track starts playing (NOT delayed until the final 30s).
     */
    private fun scheduleImmediateNextTrackPreload(currentState: PlayerState) {
        if (preferVideoPlayback) return
        if (currentState.repeatMode == RepeatMode.ONE) return
        if (currentState.sleepTimerMode == SleepTimerMode.END_OF_TRACK) return
        val activeTrack = currentState.currentTrack ?: return
        val (nextTrack, fromUserQueue) = peekNextUpcoming(currentState) ?: return
        if (nextTrack.id == activeTrack.id) return

        val existingStaged = stagedNextMedia
        if (existingStaged != null && existingStaged.track.id == nextTrack.id && existingStaged.fromUserQueue == fromUserQueue) {
            attachStagedNextItemToMedia3(activeTrack.id, existingStaged)
            return
        }
        if (cachePrewarmedNextTrackId == nextTrack.id && nextTrackCachePrewarmJob?.isActive == true) {
            return
        }

        cachePrewarmedNextTrackId = nextTrack.id
        nextTrackCachePrewarmJob?.cancel()
        val activeIdSnapshot = activeTrack.id
        val qualitySnapshot = effectivePlaybackQuality()
        nextTrackCachePrewarmJob = scope.launch(Dispatchers.IO) {
            try {
                // Step 1: Resolve audio-only stream URL immediately (lightweight metadata/API call)
                val resolved = resolvePlayableMedia(
                    track = nextTrack,
                    forceDemoFallback = false,
                    useBackupExtractor = false,
                    overrideUri = null,
                    forceAudioOnly = true,
                    qualityOverride = qualitySnapshot
                ) ?: return@launch

                if (!isActive || _state.value.currentTrack?.id != activeIdSnapshot) return@launch
                val currentNext = peekNextUpcoming(_state.value)
                if (currentNext == null || currentNext.first.id != nextTrack.id) return@launch

                // Step 2: Pre-buffer initial 512 KB (~25-32s) straight into persistent SimpleCache
                // so both Media3 gapless playback and optional crossfade start at ~0ms with zero double-fetch!
                val isRemoteHttp = resolved.uri.scheme?.startsWith("http", ignoreCase = true) == true
                if (isRemoteHttp && !resolved.usedDemoFallback &&
                    (nextTrack.sourceType == TrackSource.PIPED || nextTrack.sourceType == TrackSource.SOUNDCLOUD)
                ) {
                    if (!AuraMediaCache.hasCachedHeadOrFullTrack(appContext, nextTrack.id, qualitySnapshot)) {
                        AuraMediaCache.precacheHeadBytes(
                            context = appContext,
                            trackId = nextTrack.id,
                            quality = qualitySnapshot,
                            url = resolved.uri.toString()
                        )
                    }
                }

                if (!isActive || _state.value.currentTrack?.id != activeIdSnapshot) return@launch
                val verifiedNext = peekNextUpcoming(_state.value)
                if (verifiedNext == null || verifiedNext.first.id != nextTrack.id) return@launch

                val staged = StagedNextMedia(
                    track = nextTrack,
                    resolved = resolved,
                    fromUserQueue = verifiedNext.second
                )
                stagedNextMedia = staged
                _state.update { it.copy(preloadedNextTrackTitle = nextTrack.title) }

                // Step 3: Stage into Media3 playlist index 1 for native gapless next-item preloading
                attachStagedNextItemToMedia3(activeIdSnapshot, staged)
                Log.d(TAG, "Immediate background preload + Media3 gapless staging READY: ${nextTrack.title}")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.d(TAG, "Immediate next-track preload skipped for ${nextTrack.title}: ${e.message}")
                if (cachePrewarmedNextTrackId == nextTrack.id) {
                    cachePrewarmedNextTrackId = null
                }
            }
        }
    }

    private fun attachStagedNextItemToMedia3(expectedActiveTrackId: String, staged: StagedNextMedia) {
        scope.launch(Dispatchers.Main) {
            if (isCrossfadingActive) return@launch
            val st = _state.value
            if (st.currentTrack?.id != expectedActiveTrackId) return@launch
            if (st.repeatMode == RepeatMode.ONE || st.sleepTimerMode == SleepTimerMode.END_OF_TRACK) return@launch
            val ctrl = mediaController?.takeIf { it.isConnected } ?: return@launch
            if (ctrl.mediaItemCount == 0) return@launch
            val currentMediaIdx = ctrl.currentMediaItemIndex
            val nextIdx = currentMediaIdx + 1
            if (nextIdx < ctrl.mediaItemCount && ctrl.getMediaItemAt(nextIdx).mediaId == staged.track.id) {
                return@launch
            }
            runCatching {
                if (ctrl.mediaItemCount > nextIdx) {
                    ctrl.removeMediaItems(nextIdx, ctrl.mediaItemCount)
                }
                ctrl.addMediaItem(staged.resolved.mediaItem)
            }
        }
    }

    private fun handleGaplessTransitionToStaged(staged: StagedNextMedia) {
        flushListeningSession()
        val ctrl = mediaController
        stagedNextMedia = null
        cachePrewarmedNextTrackId = null
        releasePreloadedDeck()

        val liveDur = ctrl?.duration?.takeIf { it > 0L } ?: (staged.track.durationSec * 1000L)
        commitQueueAdvanceTo(
            target = staged.track,
            fromUserQueue = staged.fromUserQueue,
            initialPositionMs = 0L,
            durationMs = liveDur,
            isPlayingNow = ctrl?.isPlaying ?: true,
            isBufferingNow = ctrl?.playbackState == Player.STATE_BUFFERING
        )

        activeMediaTrackId = staged.track.id
        hasReachedReadyForActiveTrack = ctrl?.playbackState == Player.STATE_READY
        lastObservedPlayingPosMs = 0L
        errorTrackingTrackId = staged.track.id
        transientRetryCount = 0
        urlRefreshRetryCount = 0
        prematureEofRetryTrackId = null
        stallRecoveryCount = 0
        fallbackAttemptedTrackId = null
        backupEngineAttemptedTrackId = null
        freshReextractAttemptedTrackId = null
        remainingCandidateUrls.clear()
        remainingCandidateUrls.addAll(staged.resolved.fallbackUrls)

        // Prune finished previous item(s) before currentMediaItemIndex without interrupting live gapless audio
        if (ctrl != null && ctrl.isConnected && ctrl.currentMediaItemIndex > 0) {
            runCatching {
                ctrl.removeMediaItems(0, ctrl.currentMediaItemIndex)
            }
        }

        if (adaptiveStepDownLevel > 0) {
            consecutiveStableTracks++
            if (consecutiveStableTracks >= 2) {
                adaptiveStepDownLevel = (adaptiveStepDownLevel - 1).coerceAtLeast(0)
                consecutiveStableTracks = 0
            }
        }

        onTrackChanged(staged.track)
        updateAmbientPalette(staged.track)
        recordSessionPlayed(staged.track.id)
        maybeAutoExtendRelatedQueue()
        scheduleImmediateNextTrackPreload(_state.value)
    }

    /**
     * Commits 3-tier queue advancement to [target] (used by Media3 gapless transition,
     * dual-deck crossfade flip, and RepeatMode.ALL wraparound) while preserving history & tiers.
     */
    private fun commitQueueAdvanceTo(
        target: Track,
        fromUserQueue: Boolean,
        initialPositionMs: Long,
        durationMs: Long,
        isPlayingNow: Boolean,
        isBufferingNow: Boolean
    ) {
        val current = _state.value
        val oldCurrent = current.currentTrack
        var newHistory = playedHistory
        var newUserQueue = current.userQueue
        var newContextQueue = current.contextQueue

        if (fromUserQueue) {
            val uIdx = current.userQueue.indexOfFirst { it.id == target.id }
            if (oldCurrent != null) {
                newHistory = trimHistory(newHistory + oldCurrent)
            }
            newUserQueue = if (uIdx >= 0) current.userQueue.drop(uIdx + 1) else current.userQueue
        } else {
            val cIdx = current.contextQueue.indexOfFirst { it.id == target.id }
            if (cIdx >= 0) {
                val skipped = current.contextQueue.subList(0, cIdx)
                val historyAdditions = buildList {
                    if (oldCurrent != null) add(oldCurrent)
                    addAll(skipped)
                }
                newHistory = trimHistory(newHistory + historyAdditions)
                newContextQueue = current.contextQueue.drop(cIdx + 1)
            } else if (current.repeatMode == RepeatMode.ALL) {
                // Wrapped around RepeatMode.ALL
                val fullCycle = buildList {
                    addAll(playedHistory)
                    if (oldCurrent != null) add(oldCurrent)
                }.distinctBy { it.id }
                val wrapPool = fullCycle.filterNot { it.id == target.id }
                newHistory = emptyList()
                newContextQueue = if (current.shuffleMode != ShuffleMode.OFF) wrapPool.shuffled() else wrapPool
            } else if (oldCurrent != null) {
                newHistory = trimHistory(newHistory + oldCurrent)
            }
            if (current.shuffleMode != ShuffleMode.OFF) {
                shuffledSessionPlayedContextIds.add(target.id)
            }
        }

        playedHistory = newHistory
        updateProgress(initialPositionMs, durationMs, initialPositionMs)
        _state.update { st ->
            st.withSyncedTiers(
                currentTrack = target,
                userQueue = newUserQueue,
                contextQueue = newContextQueue,
                history = newHistory
            ).copy(
                positionMs = initialPositionMs,
                durationMs = durationMs,
                bufferedPositionMs = initialPositionMs,
                isPlaying = isPlayingNow,
                isBuffering = isBufferingNow,
                preloadedNextTrackTitle = null,
                lastError = null
            )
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
        val loadControl = AuraMediaCache.buildFastLoadControl(appContext)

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
        val (nextTrack, fromUserQueue) = peekNextUpcoming(currentState) ?: return
        val nextIndex = peekNextQueueIndex(currentState) ?: -1

        if (preloadedDeck?.track?.id == nextTrack.id || preloadingTrackId == nextTrack.id) {
            return
        }

        releasePreloadedDeck()
        preloadingTrackId = nextTrack.id
        preloadJob?.cancel()
        preloadJob = scope.launch {
            try {
                // Reuse already-staged MediaItem from immediate background preloader (ZERO double-fetch!)
                val resolved = stagedNextMedia?.takeIf { it.track.id == nextTrack.id }?.resolved
                    ?: resolvePlayableMedia(
                        track = nextTrack,
                        forceDemoFallback = false,
                        useBackupExtractor = false,
                        overrideUri = null,
                        forceAudioOnly = true
                    )
                    ?: return@launch

                if (!isActive || preloadingTrackId != nextTrack.id) return@launch

                withContext(Dispatchers.Main) {
                    if (!isActive || preloadingTrackId != nextTrack.id) return@withContext
                    val deckPlayer = buildCrossfadeDeckPlayer()
                    val deck = PreloadedDeck(
                        track = nextTrack,
                        queueIndex = nextIndex,
                        fromUserQueue = fromUserQueue,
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
                                Log.d(TAG, "Preloaded crossfade deck READY from SimpleCache: ${nextTrack.title}")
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
        val incoming = peekNextUpcoming(currentState)?.first ?: return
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
        stagedNextMedia = null
        cachePrewarmedNextTrackId = null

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
                        val livePos = nextPlayer.currentPosition.coerceAtLeast(0L)
                        commitQueueAdvanceTo(
                            target = deck.track,
                            fromUserQueue = deck.fromUserQueue,
                            initialPositionMs = livePos,
                            durationMs = liveDur,
                            isPlayingNow = true,
                            isBufferingNow = false
                        )
                        onTrackChanged(deck.track)
                        updateAmbientPalette(deck.track)
                        recordSessionPlayed(deck.track.id)
                        maybeAutoExtendRelatedQueue()
                    } else if (uiFlipped) {
                        val liveDur = nextPlayer.duration.takeIf { it > 0L }
                            ?: (deck.track.durationSec * 1000L)
                        val livePos = nextPlayer.currentPosition.coerceAtLeast(0L)
                        updateProgress(livePos, liveDur, nextPlayer.bufferedPosition.coerceAtLeast(livePos))
                    }

                    delay(stepMs)
                }

                if (!uiFlipped) {
                    val liveDur = nextPlayer.duration.takeIf { it > 0L }
                        ?: (deck.track.durationSec * 1000L)
                    val livePos = nextPlayer.currentPosition.coerceAtLeast(0L)
                    commitQueueAdvanceTo(
                        target = deck.track,
                        fromUserQueue = deck.fromUserQueue,
                        initialPositionMs = livePos,
                        durationMs = liveDur,
                        isPlayingNow = true,
                        isBufferingNow = false
                    )
                    onTrackChanged(deck.track)
                    updateAmbientPalette(deck.track)
                    recordSessionPlayed(deck.track.id)
                    maybeAutoExtendRelatedQueue()
                }

                // Track A is now completely faded out; hand Track B cleanly into primary MediaSession player
                ctrl.volume = 0f
                ctrl.pause()
                activeMediaTrackId = deck.track.id
                hasReachedReadyForActiveTrack = false
                lastObservedPlayingPosMs = nextPlayer.currentPosition.coerceAtLeast(0L)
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
                val liveDur = nextPlayer.duration.takeIf { it > 0L } ?: (deck.track.durationSec * 1000L)
                while (isActive && ctrl.playbackState != Player.STATE_READY && waitedMs < 1800L) {
                    val p = nextPlayer.currentPosition.coerceAtLeast(0L)
                    updateProgress(p, liveDur, nextPlayer.bufferedPosition.coerceAtLeast(p))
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
                    hasReachedReadyForActiveTrack = true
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
                scheduleImmediateNextTrackPreload(_state.value)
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
        if (stagedNextMedia == null) {
            _state.update { it.copy(preloadedNextTrackTitle = null) }
        }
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

    internal var autoplayFetchDelayMs: Long = 1_800L
    private var pendingContextName: String? = null

    fun setPlaybackContextName(name: String) {
        val trimmed = name.trim()
        pendingContextName = trimmed
        _state.update { it.copy(contextName = trimmed) }
    }

    fun playTrack(
        track: Track,
        newQueue: List<Track>? = null,
        context: QueueContext = QueueContext.DISCOVERY,
        preferVideo: Boolean? = null,
        contextName: String? = null
    ) {
        if (preferVideo != null) {
            preferVideoPlayback = preferVideo
        }
        val activeVideo = preferVideoPlayback && track.isYouTubeVideo
        AuraVideoSurfaceHost.resetVideoFrame()
        cancelActiveCrossfade()
        invalidateStagedNextTrack(clearMedia3Tail = true)
        relatedQueueJob?.cancel()
        autoplayEndJob?.cancel()
        smartShuffleJob?.cancel()
        unshuffledContextOrder = null
        removedContextIdsDuringShuffle.clear()
        shuffledSessionPlayedContextIds.clear()
        recordSessionPlayed(track.id)

        val prev = _state.value
        val resetSmartShuffle = prev.shuffleMode == ShuffleMode.SMART
        val targetShuffleMode = if (resetSmartShuffle) ShuffleMode.STANDARD else prev.shuffleMode
        val targetShuffleEnabled = targetShuffleMode != ShuffleMode.OFF

        var newHistory: List<Track>
        var newContextQueue: List<Track>
        var newUserQueue: List<Track> = prev.userQueue

        if (!newQueue.isNullOrEmpty()) {
            val dedup = newQueue.distinctBy { it.id }
            val ordered = if (dedup.any { it.id == track.id }) dedup else listOf(track) + dedup
            val idx = ordered.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
            // If the tapped track happens to be the very head of userQueue, consume it so it doesn't replay immediately
            if (newUserQueue.firstOrNull()?.id == track.id) {
                newUserQueue = newUserQueue.drop(1)
            }
            if (targetShuffleEnabled) {
                unshuffledContextOrder = ordered
                shuffledSessionPlayedContextIds.add(track.id)
                newHistory = emptyList()
                newContextQueue = ordered.filterNot { it.id == track.id }.shuffled()
            } else {
                newHistory = ordered.subList(0, idx)
                newContextQueue = if (idx + 1 < ordered.size) ordered.subList(idx + 1, ordered.size) else emptyList()
            }
        } else {
            val inUserIdx = prev.userQueue.indexOfFirst { it.id == track.id }
            val inCtxIdx = prev.contextQueue.indexOfFirst { it.id == track.id }
            val inHistIdx = playedHistory.indexOfFirst { it.id == track.id }
            when {
                prev.currentTrack?.id == track.id -> {
                    newHistory = playedHistory
                    newContextQueue = prev.contextQueue
                }
                inUserIdx >= 0 -> {
                    newHistory = trimHistory(playedHistory + listOfNotNull(prev.currentTrack))
                    newUserQueue = prev.userQueue.drop(inUserIdx + 1)
                    newContextQueue = prev.contextQueue
                }
                inCtxIdx >= 0 -> {
                    val skipped = prev.contextQueue.subList(0, inCtxIdx)
                    newHistory = trimHistory(playedHistory + listOfNotNull(prev.currentTrack) + skipped)
                    newContextQueue = prev.contextQueue.drop(inCtxIdx + 1)
                }
                inHistIdx >= 0 -> {
                    val afterHist = playedHistory.subList(inHistIdx + 1, playedHistory.size)
                    newHistory = playedHistory.subList(0, inHistIdx)
                    newContextQueue = afterHist + listOfNotNull(prev.currentTrack) + prev.contextQueue
                }
                else -> {
                    newHistory = trimHistory(playedHistory + listOfNotNull(prev.currentTrack))
                    newContextQueue = prev.contextQueue
                }
            }
            if (targetShuffleEnabled) {
                shuffledSessionPlayedContextIds.add(track.id)
            }
        }

        val resolvedContextName = when {
            contextName != null -> contextName.trim()
            pendingContextName != null -> pendingContextName!!
            newQueue == null -> prev.contextName
            else -> ""
        }
        pendingContextName = null

        playedHistory = trimHistory(newHistory)
        val initialLocalReady = track.sourceType == TrackSource.LOCAL ||
            track.sourceType == TrackSource.DEMO
        val initialDurMs = track.durationSec * 1000L
        val initialBufferedMs = if (initialLocalReady) initialDurMs else 0L

        updateProgress(0L, initialDurMs, initialBufferedMs)
        _state.update { st ->
            st.withSyncedTiers(
                currentTrack = track,
                userQueue = newUserQueue,
                contextQueue = newContextQueue,
                history = playedHistory,
                contextName = resolvedContextName
            ).copy(
                queueContext = context,
                relatedTrackIds = if (!newQueue.isNullOrEmpty()) emptySet() else st.relatedTrackIds,
                smartShuffleTrackIds = emptySet(),
                isLoadingRelated = false,
                isLoadingSmartShuffle = false,
                relatedSeedTitle = track.title,
                positionMs = 0L,
                bufferedPositionMs = initialBufferedMs,
                durationMs = initialDurMs,
                isLocalInstantSeekReady = initialLocalReady,
                shuffleMode = targetShuffleMode,
                shuffleEnabled = targetShuffleEnabled,
                isBuffering = true,
                isVideoModeActive = activeVideo,
                isLoadingVideoStream = activeVideo,
                lastError = null
            )
        }
        // Highest priority: kick off audio stream resolution & ExoPlayer playback FIRST on Dispatchers.IO
        loadAndPlayTrack(track)
        onTrackChanged(track)
        updateAmbientPalette(track)
        maybeAutoExtendRelatedQueue()
    }

    fun addToUserQueue(track: Track) {
        val current = _state.value
        if (current.currentTrack == null) {
            playTrack(track, listOf(track), QueueContext.DISCOVERY)
            return
        }
        if (current.userQueue.any { it.id == track.id }) return
        val updatedUserQueue = current.userQueue + track
        _state.update { st ->
            st.withSyncedTiers(userQueue = updatedUserQueue)
                .copy(relatedTrackIds = st.relatedTrackIds - track.id)
        }
        if (updatedUserQueue.size == 1) {
            onUpcomingQueueHeadChanged()
        } else {
            prefetchUpcomingQueueStreams()
        }
    }

    fun removeFromUserQueue(index: Int) {
        val current = _state.value
        if (index !in current.userQueue.indices) return
        val mutable = current.userQueue.toMutableList()
        val removed = mutable.removeAt(index)
        _state.update { st ->
            st.withSyncedTiers(userQueue = mutable).copy(
                priorityTrackIds = if (mutable.none { it.id == removed.id }) {
                    st.priorityTrackIds - removed.id
                } else {
                    st.priorityTrackIds
                }
            )
        }
        if (index == 0) {
            onUpcomingQueueHeadChanged()
        }
    }

    fun moveUserQueueItem(fromIndex: Int, toIndex: Int) {
        val current = _state.value
        if (fromIndex !in current.userQueue.indices ||
            toIndex !in current.userQueue.indices ||
            fromIndex == toIndex
        ) return
        val mutable = current.userQueue.toMutableList()
        val item = mutable.removeAt(fromIndex)
        mutable.add(toIndex, item)
        _state.update { st -> st.withSyncedTiers(userQueue = mutable) }
        if (fromIndex == 0 || toIndex == 0) {
            onUpcomingQueueHeadChanged()
        }
    }

    fun clearUserQueue() {
        val current = _state.value
        if (current.userQueue.isEmpty()) return
        val clearedIds = current.userQueue.map { it.id }.toSet()
        _state.update { st ->
            st.withSyncedTiers(userQueue = emptyList())
                .copy(priorityTrackIds = st.priorityTrackIds - clearedIds)
        }
        onUpcomingQueueHeadChanged()
    }

    fun removeFromContextQueue(index: Int) {
        val current = _state.value
        if (index !in current.contextQueue.indices) return
        val mutable = current.contextQueue.toMutableList()
        val removed = mutable.removeAt(index)
        if (current.shuffleMode != ShuffleMode.OFF) {
            removedContextIdsDuringShuffle.add(removed.id)
        }
        unshuffledContextOrder = unshuffledContextOrder?.filterNot { it.id == removed.id }
        _state.update { st ->
            st.withSyncedTiers(contextQueue = mutable).copy(
                relatedTrackIds = if (mutable.none { it.id == removed.id }) {
                    st.relatedTrackIds - removed.id
                } else {
                    st.relatedTrackIds
                },
                smartShuffleTrackIds = if (mutable.none { it.id == removed.id }) {
                    st.smartShuffleTrackIds - removed.id
                } else {
                    st.smartShuffleTrackIds
                }
            )
        }
        if (current.userQueue.isEmpty() && index == 0) {
            onUpcomingQueueHeadChanged()
        }
        maybeAutoExtendRelatedQueue()
    }

    fun moveContextQueueItem(fromIndex: Int, toIndex: Int) {
        val current = _state.value
        if (fromIndex !in current.contextQueue.indices ||
            toIndex !in current.contextQueue.indices ||
            fromIndex == toIndex
        ) return
        val mutable = current.contextQueue.toMutableList()
        val item = mutable.removeAt(fromIndex)
        mutable.add(toIndex, item)
        _state.update { st -> st.withSyncedTiers(contextQueue = mutable) }
        if (current.userQueue.isEmpty() && (fromIndex == 0 || toIndex == 0)) {
            onUpcomingQueueHeadChanged()
        }
    }

    fun playFromUserQueue(index: Int) {
        val current = _state.value
        if (index !in current.userQueue.indices) return
        val target = current.userQueue[index]
        val remainingUserQueue = current.userQueue.drop(index + 1)
        val newHistory = trimHistory(playedHistory + listOfNotNull(current.currentTrack))
        transitionToActiveTrack(
            target = target,
            newHistory = newHistory,
            newUserQueue = remainingUserQueue,
            newContextQueue = current.contextQueue
        )
    }

    fun playFromContextQueue(index: Int) {
        val current = _state.value
        if (index !in current.contextQueue.indices) return
        val target = current.contextQueue[index]
        val skipped = current.contextQueue.subList(0, index)
        val remainingContext = current.contextQueue.drop(index + 1)
        val newHistory = trimHistory(playedHistory + listOfNotNull(current.currentTrack) + skipped)
        if (current.shuffleMode != ShuffleMode.OFF) {
            shuffledSessionPlayedContextIds.add(target.id)
        }
        transitionToActiveTrack(
            target = target,
            newHistory = newHistory,
            newUserQueue = current.userQueue,
            newContextQueue = remainingContext
        )
    }

    private fun transitionToActiveTrack(
        target: Track,
        newHistory: List<Track>,
        newUserQueue: List<Track>,
        newContextQueue: List<Track>
    ) {
        recordSessionPlayed(target.id)
        val activeVideo = preferVideoPlayback && target.isYouTubeVideo
        AuraVideoSurfaceHost.resetVideoFrame()
        cancelActiveCrossfade()
        invalidateStagedNextTrack(clearMedia3Tail = true)
        autoplayEndJob?.cancel()

        playedHistory = trimHistory(newHistory)
        val durMs = target.durationSec * 1000L
        val localReady = target.sourceType == TrackSource.LOCAL || target.sourceType == TrackSource.DEMO
        val bufMs = if (localReady) durMs else 0L
        updateProgress(0L, durMs, bufMs)
        _state.update { st ->
            st.withSyncedTiers(
                currentTrack = target,
                userQueue = newUserQueue,
                contextQueue = newContextQueue,
                history = playedHistory
            ).copy(
                positionMs = 0L,
                bufferedPositionMs = bufMs,
                durationMs = durMs,
                isLocalInstantSeekReady = localReady,
                isBuffering = true,
                isVideoModeActive = activeVideo,
                isLoadingVideoStream = activeVideo,
                lastError = null
            )
        }
        onTrackChanged(target)
        updateAmbientPalette(target)
        loadAndPlayTrack(target)
        maybeAutoExtendRelatedQueue()
    }

    fun setAutoplayEnabled(enabled: Boolean, toastLabel: String? = null) {
        if (!enabled) {
            relatedQueueJob?.cancel()
            autoplayEndJob?.cancel()
            val current = _state.value
            val filteredContext = current.contextQueue.filterNot { it.id in current.relatedTrackIds }
            val keptRelatedIds = current.relatedTrackIds.filterTo(mutableSetOf()) { id ->
                playedHistory.any { it.id == id } || current.currentTrack?.id == id
            }
            val nextChanged = current.userQueue.isEmpty() &&
                current.contextQueue.firstOrNull()?.id != filteredContext.firstOrNull()?.id
            _state.update { st ->
                st.withSyncedTiers(contextQueue = filteredContext).copy(
                    autoplayEnabled = false,
                    relatedTrackIds = keptRelatedIds,
                    isLoadingRelated = false
                )
            }
            if (nextChanged) {
                onUpcomingQueueHeadChanged()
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
        val removedRelatedIds = current.contextQueue
            .filter { it.id in current.relatedTrackIds }
            .map { it.id }
            .toSet()
        val keptContext = current.contextQueue.filterNot { it.id in current.relatedTrackIds }

        _state.update { st ->
            st.withSyncedTiers(contextQueue = keptContext).copy(
                autoplayEnabled = true,
                relatedTrackIds = st.relatedTrackIds - removedRelatedIds,
                isLoadingRelated = true,
                relatedSeedTitle = seed.title
            )
        }

        fetchAndMergeRelatedTracks(
            seed = seed,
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
        if (current.repeatMode != RepeatMode.OFF) return
        if (current.isLoadingRelated || relatedQueueJob?.isActive == true) return
        val remainingAhead = current.userQueue.size + current.contextQueue.size
        if (remainingAhead <= 3) {
            fetchAndMergeRelatedTracks(
                seed = seed,
                replaceExistingRelated = false,
                forceRefresh = false
            )
        }
    }

    private fun fetchAndMergeRelatedTracks(
        seed: Track,
        replaceExistingRelated: Boolean,
        forceRefresh: Boolean,
        extraExcludeIds: Set<String> = emptySet(),
        showRefreshToast: Boolean = false,
        playFirstAppendedWhenEnded: Boolean = false
    ) {
        relatedQueueJob?.cancel()
        _state.update { it.copy(isLoadingRelated = true, relatedSeedTitle = seed.title) }
        relatedQueueJob = scope.launch {
            try {
                // Let newly tapped track establish initial buffer before background radio fetch
                if (!forceRefresh && !playFirstAppendedWhenEnded && autoplayFetchDelayMs > 0L) {
                    delay(autoplayFetchDelayMs)
                }
                val snapshot = _state.value
                val currentAllIds = buildSet {
                    snapshot.currentTrack?.id?.let(::add)
                    playedHistory.forEach { add(it.id) }
                    snapshot.userQueue.forEach { add(it.id) }
                    snapshot.contextQueue.forEach { add(it.id) }
                }
                val excludeIds = buildSet {
                    add(seed.id)
                    addAll(currentAllIds)
                    addAll(sessionPlayedIds)
                    addAll(extraExcludeIds)
                }

                var fetched = youtubeService.fetchRelatedTracks(
                    seedTrack = seed,
                    excludeIds = excludeIds,
                    forceRefresh = forceRefresh,
                    desiredCount = 12
                )
                if (fetched.isEmpty() && extraExcludeIds.isNotEmpty()) {
                    val relaxedExclude = buildSet {
                        add(seed.id)
                        addAll(currentAllIds)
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

                val skipPredicate = shouldAutoSkipTrack
                val keptContext = if (replaceExistingRelated) {
                    latest.contextQueue.filterNot { it.id in latest.relatedTrackIds }
                } else {
                    latest.contextQueue
                }
                val existingIds = buildSet {
                    add(seed.id)
                    playedHistory.forEach { add(it.id) }
                    latest.userQueue.forEach { add(it.id) }
                    keptContext.forEach { add(it.id) }
                }
                val freshRelated = fetched
                    .filter { it.id !in existingIds && (skipPredicate == null || !skipPredicate(it)) }
                    .distinctBy { it.id }

                val mergedContext = keptContext + freshRelated
                val retainedRelatedIds = if (replaceExistingRelated) {
                    emptySet()
                } else {
                    latest.relatedTrackIds.filterTo(mutableSetOf()) { id ->
                        mergedContext.any { it.id == id }
                    }
                }
                val updatedRelatedIds = retainedRelatedIds + freshRelated.map { it.id }
                val wasNextEmpty = latest.userQueue.isEmpty() && latest.contextQueue.isEmpty()

                _state.update { st ->
                    st.withSyncedTiers(contextQueue = mergedContext).copy(
                        relatedTrackIds = updatedRelatedIds,
                        isLoadingRelated = false,
                        relatedSeedTitle = seed.title
                    )
                }

                if (freshRelated.isNotEmpty()) {
                    if (playFirstAppendedWhenEnded) {
                        playFromContextQueue(0)
                    } else if (wasNextEmpty) {
                        onUpcomingQueueHeadChanged()
                    } else {
                        prefetchUpcomingQueueStreams()
                    }
                    if (showRefreshToast) {
                        onToast("Đã làm mới ${freshRelated.size} bài nhạc có liên quan")
                    }
                } else {
                    if (playFirstAppendedWhenEnded) {
                        _state.update { it.copy(isPlaying = false) }
                    }
                    if (showRefreshToast) {
                        onToast("Chưa tìm thấy thêm bài mới cùng thể loại")
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "fetchAndMergeRelatedTracks failed: ${e.message}")
                _state.update {
                    it.copy(
                        isLoadingRelated = false,
                        isPlaying = if (playFirstAppendedWhenEnded) false else it.isPlaying
                    )
                }
                if (showRefreshToast) {
                    onToast("Không thể làm mới gợi ý lúc này")
                }
            }
        }
    }

    fun addToQueue(track: Track) {
        addToUserQueue(track)
    }

    /**
     * KTV Room "Select Song" action:
     * - If nothing is playing yet, starts singing immediately and returns 0.
     * - Otherwise appends to Spotify Tier 2 `userQueue` (FIFO, ahead of all context/radio tracks)
     *   and returns its 1-based slot number.
     */
    fun selectKtvSong(track: Track): Int {
        val current = _state.value
        if (current.currentTrack == null) {
            playTrack(track, listOf(track), QueueContext.DISCOVERY)
            return 0
        }
        if (current.currentTrack.id == track.id) {
            return 0
        }
        val existingUserIdx = current.userQueue.indexOfFirst { it.id == track.id }
        if (existingUserIdx >= 0) {
            return existingUserIdx + 1
        }
        addToUserQueue(track)
        return _state.value.userQueue.size.coerceAtLeast(1)
    }

    /**
     * KTV Room "Priority" action:
     * Moves or inserts [track] directly into slot #1 of `userQueue` (immediately after [currentTrack])
     * and marks it with the KTV Priority badge.
     */
    fun prioritizeKtvSong(track: Track): Boolean {
        val current = _state.value
        if (current.currentTrack == null) {
            playTrack(track, listOf(track), QueueContext.DISCOVERY)
            return true
        }
        if (current.currentTrack.id == track.id) {
            replayCurrentSong()
            return false
        }
        val mutableUser = current.userQueue.filterNot { it.id == track.id }.toMutableList()
        mutableUser.add(0, track)
        _state.update { st ->
            st.withSyncedTiers(userQueue = mutableUser).copy(
                relatedTrackIds = st.relatedTrackIds - track.id,
                priorityTrackIds = st.priorityTrackIds + track.id
            )
        }
        onUpcomingQueueHeadChanged()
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
            resumeIfPaused()
        }
    }

    /**
     * Swaps the currently playing track in-place with a dedicated Karaoke Beat version
     * without disturbing `userQueue` or `contextQueue`.
     */
    fun replaceActiveTrackWithBeat(beatTrack: Track, preferVideo: Boolean? = null) {
        if (preferVideo != null) {
            preferVideoPlayback = preferVideo
        }
        val current = _state.value
        if (current.currentTrack == null) {
            playTrack(beatTrack, listOf(beatTrack), QueueContext.DISCOVERY, preferVideo = preferVideo)
            return
        }
        val activeVideo = preferVideoPlayback && beatTrack.isYouTubeVideo
        AuraVideoSurfaceHost.resetVideoFrame()
        cancelActiveCrossfade()
        invalidateStagedNextTrack(clearMedia3Tail = true)
        recordSessionPlayed(beatTrack.id)
        val durMs = beatTrack.durationSec * 1000L
        updateProgress(0L, durMs, 0L)
        _state.update { st ->
            st.withSyncedTiers(currentTrack = beatTrack).copy(
                positionMs = 0L,
                durationMs = durMs,
                bufferedPositionMs = 0L,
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
            if (current.currentTrack == null) {
                current
            } else if (current.currentTrack.id == track.id ||
                current.userQueue.any { it.id == track.id } ||
                current.contextQueue.any { it.id == track.id }
            ) {
                current
            } else {
                current.withSyncedTiers(contextQueue = current.contextQueue + track)
            }
        }
    }

    fun jumpToQueueIndex(index: Int) {
        val current = _state.value
        if (index !in current.queue.indices) return
        val curIdx = current.currentIndex
        val userStart = curIdx + 1
        val userEnd = userStart + current.userQueue.size
        when {
            index == curIdx -> {
                replayCurrentSong()
            }
            index in userStart until userEnd -> {
                playFromUserQueue(index - userStart)
            }
            index >= userEnd -> {
                playFromContextQueue(index - userEnd)
            }
            else -> {
                // Jump back into playedHistory
                val target = playedHistory.getOrNull(index) ?: return
                val afterHist = playedHistory.subList(index + 1, playedHistory.size)
                val newHistory = playedHistory.subList(0, index)
                val newContext = afterHist + listOfNotNull(current.currentTrack) + current.contextQueue
                transitionToActiveTrack(
                    target = target,
                    newHistory = newHistory,
                    newUserQueue = current.userQueue,
                    newContextQueue = newContext
                )
            }
        }
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        val current = _state.value
        if (fromIndex !in current.queue.indices || toIndex !in current.queue.indices || fromIndex == toIndex) return
        val curIdx = current.currentIndex
        if (fromIndex <= curIdx || toIndex <= curIdx) return

        val userStart = curIdx + 1
        val userEnd = userStart + current.userQueue.size
        val fromInUser = fromIndex in userStart until userEnd
        val toInUser = toIndex in userStart until userEnd

        when {
            fromInUser && toInUser -> {
                moveUserQueueItem(fromIndex - userStart, toIndex - userStart)
            }
            !fromInUser && !toInUser -> {
                moveContextQueueItem(fromIndex - userEnd, toIndex - userEnd)
            }
            fromInUser && !toInUser -> {
                val uMutable = current.userQueue.toMutableList()
                val cMutable = current.contextQueue.toMutableList()
                val item = uMutable.removeAt(fromIndex - userStart)
                val targetCtxIdx = (toIndex - userEnd).coerceIn(0, cMutable.size)
                cMutable.add(targetCtxIdx, item)
                _state.update { st -> st.withSyncedTiers(userQueue = uMutable, contextQueue = cMutable) }
                onUpcomingQueueHeadChanged()
            }
            else -> {
                val uMutable = current.userQueue.toMutableList()
                val cMutable = current.contextQueue.toMutableList()
                val item = cMutable.removeAt(fromIndex - userEnd)
                val targetUserIdx = (toIndex - userStart).coerceIn(0, uMutable.size)
                uMutable.add(targetUserIdx, item)
                _state.update { st -> st.withSyncedTiers(userQueue = uMutable, contextQueue = cMutable) }
                onUpcomingQueueHeadChanged()
            }
        }
    }

    fun removeFromQueue(index: Int) {
        val current = _state.value
        if (index !in current.queue.indices) return
        val curIdx = current.currentIndex
        val userStart = curIdx + 1
        val userEnd = userStart + current.userQueue.size

        when {
            index in userStart until userEnd -> {
                removeFromUserQueue(index - userStart)
            }
            index >= userEnd -> {
                removeFromContextQueue(index - userEnd)
            }
            index < curIdx -> {
                val mutableHist = playedHistory.toMutableList()
                if (index in mutableHist.indices) {
                    mutableHist.removeAt(index)
                    playedHistory = mutableHist
                    _state.update { st -> st.withSyncedTiers(history = playedHistory) }
                }
            }
            else -> {
                // Removing currently active track: advance to next upcoming, or step back, or stop cleanly
                when {
                    current.userQueue.isNotEmpty() -> {
                        val next = current.userQueue.first()
                        transitionToActiveTrack(
                            target = next,
                            newHistory = playedHistory,
                            newUserQueue = current.userQueue.drop(1),
                            newContextQueue = current.contextQueue
                        )
                    }
                    current.contextQueue.isNotEmpty() -> {
                        val next = current.contextQueue.first()
                        transitionToActiveTrack(
                            target = next,
                            newHistory = playedHistory,
                            newUserQueue = emptyList(),
                            newContextQueue = current.contextQueue.drop(1)
                        )
                    }
                    playedHistory.isNotEmpty() -> {
                        val prev = playedHistory.last()
                        transitionToActiveTrack(
                            target = prev,
                            newHistory = playedHistory.dropLast(1),
                            newUserQueue = emptyList(),
                            newContextQueue = emptyList()
                        )
                    }
                    else -> {
                        stopPlayback()
                        playedHistory = emptyList()
                        unshuffledContextOrder = null
                        _state.update { st ->
                            st.withSyncedTiers(
                                currentTrack = null,
                                userQueue = emptyList(),
                                contextQueue = emptyList(),
                                history = emptyList()
                            ).copy(
                                relatedTrackIds = emptySet(),
                                priorityTrackIds = emptySet(),
                                smartShuffleTrackIds = emptySet(),
                                isLoadingRelated = false,
                                relatedSeedTitle = null
                            )
                        }
                    }
                }
            }
        }
    }

    fun clearUpcomingQueue() {
        val current = _state.value
        val active = current.currentTrack ?: return
        relatedQueueJob?.cancel()
        autoplayEndJob?.cancel()
        invalidateStagedNextTrack(clearMedia3Tail = true)
        unshuffledContextOrder = null
        removedContextIdsDuringShuffle.clear()
        _state.update { st ->
            st.withSyncedTiers(
                currentTrack = active,
                userQueue = emptyList(),
                contextQueue = emptyList(),
                history = playedHistory
            ).copy(
                relatedTrackIds = emptySet(),
                priorityTrackIds = emptySet(),
                smartShuffleTrackIds = emptySet(),
                isLoadingRelated = false
            )
        }
        onToast("Cleared KTV Queue")
    }

    private suspend fun resolvePlayableMedia(
        track: Track,
        forceDemoFallback: Boolean,
        useBackupExtractor: Boolean,
        overrideUri: Uri?,
        forceAudioOnly: Boolean = false,
        qualityOverride: AudioQuality? = null,
        recoveryAttemptIndex: Int? = null
    ): ResolvedTrackMedia? = withContext(Dispatchers.IO) {
        var fallbacks: List<String> = emptyList()
        var cacheableCandidates: List<String> = emptyList()
        var usedDemo = false
        var isVideoStream = false
        var notice: String? = null

        val targetQuality = qualityOverride ?: effectivePlaybackQuality()
        val wantsYouTubeVideo = !forceAudioOnly &&
            preferVideoPlayback &&
            track.isYouTubeVideo &&
            !forceDemoFallback &&
            overrideUri == null

        val offlineLocalFile = if (!wantsYouTubeVideo && overrideUri == null && !forceDemoFallback &&
            !useBackupExtractor && recoveryAttemptIndex == null
        ) {
            OfflineDownloadManager.getOfflineAudioFile(appContext, track.id)
        } else {
            null
        }

        val resolvedUri: Uri? = when {
            overrideUri != null -> {
                isVideoStream = !forceAudioOnly && preferVideoPlayback && track.isYouTubeVideo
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
                val videoResult = youtubeService.extractBackupVideoStream(track.id, targetQuality)
                if (!videoResult.streamUrl.isNullOrBlank()) {
                    fallbacks = videoResult.fallbackUrls
                    isVideoStream = true
                    Uri.parse(videoResult.streamUrl)
                } else {
                    val audioResult = youtubeService.extractBackupAudioStream(track.id, targetQuality)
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
                val primaryVideo = youtubeService.extractVideoStream(track.id, targetQuality)
                if (!primaryVideo.streamUrl.isNullOrBlank()) {
                    fallbacks = primaryVideo.fallbackUrls
                    isVideoStream = true
                    Uri.parse(primaryVideo.streamUrl)
                } else {
                    youtubeService.invalidateStreamCache(track.id)
                    val backupVideo = youtubeService.extractBackupVideoStream(track.id, targetQuality)
                    if (!backupVideo.streamUrl.isNullOrBlank()) {
                        fallbacks = backupVideo.fallbackUrls
                        isVideoStream = true
                        Uri.parse(backupVideo.streamUrl)
                    } else {
                        val audioFallback = youtubeService.extractAudioStream(track.id, targetQuality)
                        if (!audioFallback.streamUrl.isNullOrBlank()) {
                            fallbacks = audioFallback.fallbackUrls
                            notice = "Video YouTube không khả dụng — đang phát âm thanh"
                            Uri.parse(audioFallback.streamUrl)
                        } else {
                            val backupAudio = youtubeService.extractBackupAudioStream(track.id, targetQuality)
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
            recoveryAttemptIndex != null && track.sourceType == TrackSource.PIPED -> {
                val result = youtubeService.extractFreshAudioStream(
                    videoId = track.id,
                    quality = targetQuality,
                    attemptIndex = recoveryAttemptIndex
                )
                val candidates = buildList {
                    result.streamUrl?.let(::add)
                    addAll(result.fallbackUrls)
                }.filter { it.startsWith("http") }

                if (!result.streamUrl.isNullOrBlank()) {
                    fallbacks = result.fallbackUrls
                    cacheableCandidates = candidates
                    Uri.parse(result.streamUrl)
                } else {
                    null
                }
            }
            useBackupExtractor -> {
                val result = youtubeService.extractBackupAudioStream(track.id, targetQuality)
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
                    val cachedLocal = if (recoveryAttemptIndex == null) {
                        AuraMediaCache.getCompletedTrackFile(appContext, track.id, targetQuality)
                    } else null
                    if (cachedLocal != null) {
                        Uri.fromFile(cachedLocal)
                    } else {
                        val result = youtubeService.extractSoundCloudStream(track.streamUrl, targetQuality)
                        val candidates = buildList {
                            result.streamUrl?.let(::add)
                            addAll(result.fallbackUrls)
                        }.filter { it.startsWith("http") }

                        if (!result.streamUrl.isNullOrBlank()) {
                            fallbacks = result.fallbackUrls
                            cacheableCandidates = candidates
                            Uri.parse(result.streamUrl)
                        } else if (recoveryAttemptIndex != null) {
                            null
                        } else {
                            usedDemo = true
                            notice = "SoundCloud stream unavailable — playing AuraMusic ambient fallback"
                            val fallbackTrack = DemoCatalog.tracks[kotlin.math.abs(track.id.hashCode()) % DemoCatalog.tracks.size]
                            DemoCatalog.ensurePlayableDemoUri(appContext, fallbackTrack)
                        }
                    }
                }
                TrackSource.PIPED -> {
                    val cachedLocal = AuraMediaCache.getCompletedTrackFile(appContext, track.id, targetQuality)
                    if (cachedLocal != null) {
                        Uri.fromFile(cachedLocal)
                    } else if (track.streamUrl.startsWith("http")) {
                        cacheableCandidates = listOf(track.streamUrl)
                        Uri.parse(track.streamUrl)
                    } else {
                        val result = youtubeService.extractAudioStream(track.id, targetQuality)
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
                            val backupResult = youtubeService.extractBackupAudioStream(track.id, targetQuality)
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
            AuraMediaCache.audioCacheKey(track.id, targetQuality)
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
            cacheableCandidateUrls = if (isVideoStream) emptyList() else cacheableCandidates,
            cacheKey = cacheKey
        )
    }

    private fun loadAndPlayTrack(
        track: Track,
        forceDemoFallback: Boolean = false,
        useBackupExtractor: Boolean = false,
        overrideUri: Uri? = null,
        resumePositionMs: Long = 0L,
        preserveRecoveryCounters: Boolean = false,
        recoveryAttemptIndex: Int? = null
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
            stagedNextMedia = null
            cachePrewarmedNextTrackId = null
            nextTrackCachePrewarmJob?.cancel()
        }
        hasReachedReadyForActiveTrack = false
        lastObservedPlayingPosMs = resumePositionMs.coerceAtLeast(0L)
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
        val activeQuality = effectivePlaybackQuality()
        // Give the newly tapped track strict network priority during first-packet startup (released early on STATE_READY)
        AuraMediaCache.boostPrimaryPlaybackPriority(
            durationMs = 4_000L,
            activeCacheKey = AuraMediaCache.audioCacheKey(track.id, activeQuality)
        )
        loadTrackJob = scope.launch(Dispatchers.IO) {
            try {
                // Extract audio stream URL on Dispatchers.IO IN PARALLEL with MediaController cold-start bind!
                val resolved = resolvePlayableMedia(
                    track = track,
                    forceDemoFallback = forceDemoFallback,
                    useBackupExtractor = useBackupExtractor,
                    overrideUri = overrideUri,
                    qualityOverride = activeQuality,
                    recoveryAttemptIndex = recoveryAttemptIndex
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
                val curDur = _state.value.durationMs.coerceAtLeast(track.durationSec * 1000L)
                if (isLocalUri) {
                    updateProgress(resumePositionMs, curDur, curDur)
                }
                _state.update {
                    it.copy(
                        isVideoModeActive = resolved.isVideoStream,
                        isLoadingVideoStream = false,
                        isLocalInstantSeekReady = it.isLocalInstantSeekReady || isLocalUri,
                        bufferedPositionMs = if (isLocalUri) curDur.coerceAtLeast(it.bufferedPositionMs) else it.bufferedPositionMs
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
                // Proactively pre-resolve & pre-buffer next track right after active playback starts
                // (also triggered immediately on STATE_READY) + warm 2nd track URLs quietly.
                scheduleImmediateNextTrackPreload(_state.value)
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
            val pos = ctrl.currentPosition.coerceAtLeast(0L)
            ctrl.pause()
            ctrl.volume = 1.0f
            _state.update { it.copy(isPlaying = false, positionMs = pos) }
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
            val needsReload = ctrl.mediaItemCount == 0 ||
                ctrl.playbackState == Player.STATE_IDLE ||
                ctrl.playerError != null
            if (needsReload) {
                loadAndPlayTrack(activeTrack, resumePositionMs = resolveBestKnownPositionMs())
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
            val needsReload = activeTrack != null && (
                ctrl.mediaItemCount == 0 ||
                    ctrl.playbackState == Player.STATE_IDLE ||
                    ctrl.playerError != null
                )
            if (needsReload) {
                loadAndPlayTrack(activeTrack, resumePositionMs = resolveBestKnownPositionMs())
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
        lastObservedPlayingPosMs = target
        val dur = _progressState.value.durationMs.coerceAtLeast(_state.value.durationMs)
        updateProgress(target, dur, _progressState.value.bufferedPositionMs.coerceAtLeast(target))
        _state.update { it.copy(positionMs = target) }
        val ctrl = mediaController ?: return
        val active = _state.value.currentTrack
        val effectiveQuality = effectivePlaybackQuality()
        AuraMediaCache.boostPrimaryPlaybackPriority(
            durationMs = 2_500L,
            activeCacheKey = active?.let { AuraMediaCache.audioCacheKey(it.id, effectiveQuality) }
        )

        // Zero-Lag Local Handoff: if full-track background cache finished while streaming remotely,
        // hot-swap seamlessly onto the local file URI at the exact target timestamp for 0ms seeking.
        val currentUriScheme = ctrl.currentMediaItem?.localConfiguration?.uri?.scheme
        if (active != null && !_state.value.isVideoModeActive && currentUriScheme != "file" &&
            (active.sourceType == TrackSource.PIPED || active.sourceType == TrackSource.SOUNDCLOUD)
        ) {
            val completedFile = AuraMediaCache.getCompletedTrackFile(appContext, active.id, effectiveQuality)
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
                val resolvedDur = dur.coerceAtLeast(target)
                updateProgress(target, resolvedDur, resolvedDur)
                _state.update {
                    it.copy(
                        isLocalInstantSeekReady = true,
                        bufferedPositionMs = resolvedDur
                    )
                }
                scheduleImmediateNextTrackPreload(_state.value)
                return
            }
        }
        ctrl.seekTo(target)
    }

    fun skipNext() {
        val current = _state.value
        val active = current.currentTrack ?: return
        val skipPredicate = shouldAutoSkipTrack

        // 1. Tier 2 ("Next in Queue") ALWAYS plays first (FIFO)!
        if (current.userQueue.isNotEmpty()) {
            val idx = current.userQueue.indexOfFirst { skipPredicate == null || !skipPredicate(it) }
                .takeIf { it >= 0 } ?: 0
            playFromUserQueue(idx)
            return
        }

        // 2. Tier 3 ("Next from [Context]") plays second!
        if (current.contextQueue.isNotEmpty()) {
            val idx = current.contextQueue.indexOfFirst { skipPredicate == null || !skipPredicate(it) }
                .takeIf { it >= 0 } ?: 0
            playFromContextQueue(idx)
            return
        }

        // 3. Repeat ALL wraps full context cycle cleanly (re-shuffling without repeats if shuffled)
        if (current.repeatMode == RepeatMode.ALL) {
            val fullCycle = (playedHistory + active).distinctBy { it.id }
            if (fullCycle.size <= 1) {
                replayCurrentSong()
                return
            }
            val ordered = if (current.shuffleMode != ShuffleMode.OFF) {
                val others = fullCycle.filterNot { it.id == active.id }.shuffled()
                others + active
            } else {
                fullCycle
            }
            val nextTrack = ordered.first()
            transitionToActiveTrack(
                target = nextTrack,
                newHistory = emptyList(),
                newUserQueue = emptyList(),
                newContextQueue = ordered.drop(1)
            )
            return
        }

        // 4. Autoplay Radio: fetch & append related tracks immediately so playback never stops dead
        if (current.autoplayEnabled && current.repeatMode == RepeatMode.OFF) {
            fetchAndMergeRelatedTracks(
                seed = active,
                replaceExistingRelated = false,
                forceRefresh = false,
                playFirstAppendedWhenEnded = true
            )
            return
        }

        // 5. Fallback wrap when manual Next is pressed at the end with Autoplay OFF
        if (playedHistory.isNotEmpty()) {
            val first = playedHistory.first()
            val rest = playedHistory.drop(1) + active
            transitionToActiveTrack(
                target = first,
                newHistory = emptyList(),
                newUserQueue = emptyList(),
                newContextQueue = rest
            )
        }
    }

    fun skipPrevious() {
        val current = _state.value
        val active = current.currentTrack ?: return
        val curPos = resolveBestKnownPositionMs()
        if (curPos > 3500L) {
            seekTo(0L)
            return
        }
        if (playedHistory.isNotEmpty()) {
            val prevTrack = playedHistory.last()
            val remainingHistory = playedHistory.dropLast(1)
            val restoredContext = listOf(active) + current.contextQueue
            transitionToActiveTrack(
                target = prevTrack,
                newHistory = remainingHistory,
                newUserQueue = current.userQueue,
                newContextQueue = restoredContext
            )
            return
        }
        if (current.repeatMode == RepeatMode.ALL && current.contextQueue.isNotEmpty()) {
            val lastTrack = current.contextQueue.last()
            val newHistory = listOf(active) + current.contextQueue.dropLast(1)
            transitionToActiveTrack(
                target = lastTrack,
                newHistory = newHistory,
                newUserQueue = current.userQueue,
                newContextQueue = emptyList()
            )
            return
        }
        seekTo(0L)
    }

    /**
     * Spotify-style 3-state Shuffle cycle:
     * OFF -> STANDARD (pin active at index 0, shuffle context without repeats, keep userQueue FIFO)
     * -> SMART ✨ (same + weave personalized discovery tracks into contextQueue) -> OFF (exact restore!).
     */
    fun toggleShuffle() {
        when (_state.value.shuffleMode) {
            ShuffleMode.OFF -> setShuffleMode(ShuffleMode.STANDARD)
            ShuffleMode.STANDARD -> setShuffleMode(ShuffleMode.SMART)
            ShuffleMode.SMART -> setShuffleMode(ShuffleMode.OFF)
        }
    }

    fun setShuffleMode(mode: ShuffleMode) {
        when (mode) {
            ShuffleMode.OFF -> disableShuffleAndRestore()
            ShuffleMode.STANDARD -> enableStandardShuffle()
            ShuffleMode.SMART -> enableSmartShuffle()
        }
    }

    private fun ensureContextShuffledPinnedAtZero() {
        val current = _state.value
        val active = current.currentTrack ?: return
        if (unshuffledContextOrder == null) {
            // Capture exact pre-shuffle unshuffled context order before mutating history/contextQueue
            unshuffledContextOrder = (playedHistory + listOf(active) + current.contextQueue
                .filterNot { it.id in current.smartShuffleTrackIds })
                .distinctBy { it.id }
            removedContextIdsDuringShuffle.clear()
            shuffledSessionPlayedContextIds.clear()
            shuffledSessionPlayedContextIds.add(active.id)
        }

        // Pin active track at index 0 (playedHistory = emptyList()) and shuffle all other context tracks
        // without repeats while leaving userQueue FIFO 100% untouched!
        val pool = (playedHistory + current.contextQueue)
            .filterNot { it.id == active.id || it.id in current.smartShuffleTrackIds }
            .distinctBy { it.id }
            .shuffled()

        playedHistory = emptyList()
        _state.update { st ->
            st.withSyncedTiers(
                currentTrack = active,
                userQueue = st.userQueue,
                contextQueue = pool,
                history = emptyList()
            )
        }
    }

    private fun enableStandardShuffle() {
        smartShuffleJob?.cancel()
        val current = _state.value
        if (current.currentTrack == null) {
            _state.update {
                it.copy(
                    shuffleMode = ShuffleMode.STANDARD,
                    shuffleEnabled = true,
                    isLoadingSmartShuffle = false
                )
            }
            return
        }
        ensureContextShuffledPinnedAtZero()
        _state.update {
            it.copy(
                shuffleMode = ShuffleMode.STANDARD,
                shuffleEnabled = true,
                smartShuffleTrackIds = emptySet(),
                isLoadingSmartShuffle = false
            )
        }
        onUpcomingQueueHeadChanged()
    }

    private fun enableSmartShuffle() {
        smartShuffleJob?.cancel()
        val snapshot = _state.value
        val seed = snapshot.currentTrack
        if (seed == null) {
            _state.update {
                it.copy(
                    shuffleMode = ShuffleMode.SMART,
                    shuffleEnabled = true,
                    isLoadingSmartShuffle = false
                )
            }
            return
        }

        if (snapshot.shuffleMode == ShuffleMode.OFF || unshuffledContextOrder == null) {
            ensureContextShuffledPinnedAtZero()
        } else {
            // Keep active track pinned at index 0 & userQueue FIFO untouched when promoting STANDARD -> SMART
            val active = _state.value.currentTrack
            if (active != null && playedHistory.isNotEmpty()) {
                val unplayedFromHistory = playedHistory.filterNot {
                    it.id == active.id || it.id in shuffledSessionPlayedContextIds
                }
                val combinedUpcoming = (_state.value.contextQueue
                    .filterNot { it.id in _state.value.smartShuffleTrackIds } + unplayedFromHistory)
                    .distinctBy { it.id }
                    .shuffled()
                playedHistory = emptyList()
                _state.update { st ->
                    st.withSyncedTiers(
                        currentTrack = active,
                        userQueue = st.userQueue,
                        contextQueue = combinedUpcoming,
                        history = emptyList()
                    )
                }
            }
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
                    latest.userQueue.forEach { add(it.id) }
                    latest.contextQueue.forEach { add(it.id) }
                    addAll(shuffledSessionPlayedContextIds)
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
                if (currentAfterFetch.shuffleMode != ShuffleMode.SMART || currentAfterFetch.currentTrack?.id != seed.id) {
                    return@launch
                }

                // Only weave into contextQueue; userQueue FIFO & index-0 pinned currentTrack stay untouched!
                val baseContext = currentAfterFetch.contextQueue
                    .filterNot { it.id in currentAfterFetch.smartShuffleTrackIds }
                    .distinctBy { it.id }
                val existingIds = buildSet {
                    add(seed.id)
                    currentAfterFetch.userQueue.forEach { add(it.id) }
                    baseContext.forEach { add(it.id) }
                }
                val smartPicks = fetched
                    .filter { it.id !in existingIds && (skipPredicate == null || !skipPredicate(it)) }
                    .distinctBy { it.id }
                    .take(5)

                // Interleave 1 ✨ Smart Pick every 2 context songs
                val wovenContext = mutableListOf<Track>()
                val pickIter = smartPicks.iterator()
                if (baseContext.isEmpty()) {
                    while (pickIter.hasNext()) wovenContext.add(pickIter.next())
                } else {
                    baseContext.forEachIndexed { idx, track ->
                        wovenContext.add(track)
                        if ((idx == 0 || (idx + 1) % 2 == 0) && pickIter.hasNext()) {
                            wovenContext.add(pickIter.next())
                        }
                    }
                    while (pickIter.hasNext()) wovenContext.add(pickIter.next())
                }

                val newSmartIds = smartPicks.map { it.id }.toSet()
                _state.update { st ->
                    st.withSyncedTiers(
                        currentTrack = seed,
                        userQueue = st.userQueue,
                        contextQueue = wovenContext,
                        history = playedHistory
                    ).copy(
                        smartShuffleTrackIds = newSmartIds,
                        isLoadingSmartShuffle = false
                    )
                }
                onUpcomingQueueHeadChanged()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Smart Shuffle weaving failed: ${e.message}")
                _state.update { it.copy(isLoadingSmartShuffle = false) }
            }
        }
    }

    private fun disableShuffleAndRestore() {
        smartShuffleJob?.cancel()
        val current = _state.value
        val active = current.currentTrack
        val savedOrder = unshuffledContextOrder
            ?.filterNot { it.id in removedContextIdsDuringShuffle }

        var restoredHistory = playedHistory
        var restoredContext = current.contextQueue.filterNot { it.id in current.smartShuffleTrackIds }

        if (active != null && !savedOrder.isNullOrEmpty()) {
            val savedIds = savedOrder.map { it.id }.toSet()
            // Preserve any Autoplay radio tracks appended to contextQueue after shuffle started
            val extraRadioTracks = current.contextQueue.filter {
                it.id in current.relatedTrackIds &&
                    it.id !in current.smartShuffleTrackIds &&
                    it.id !in savedIds
            }
            val activePosInOriginal = savedOrder.indexOfFirst { it.id == active.id }
            if (activePosInOriginal >= 0) {
                restoredHistory = trimHistory(savedOrder.subList(0, activePosInOriginal))
                restoredContext = savedOrder.subList(activePosInOriginal + 1, savedOrder.size) + extraRadioTracks
            } else {
                // Active track came from userQueue or a Smart Pick: keep history clean and restore unshuffled context
                restoredHistory = emptyList()
                restoredContext = savedOrder.filterNot { it.id == active.id } + extraRadioTracks
            }
        }

        unshuffledContextOrder = null
        removedContextIdsDuringShuffle.clear()
        shuffledSessionPlayedContextIds.clear()
        playedHistory = restoredHistory

        _state.update { st ->
            st.withSyncedTiers(
                currentTrack = active,
                userQueue = st.userQueue,
                contextQueue = restoredContext,
                history = restoredHistory
            ).copy(
                shuffleMode = ShuffleMode.OFF,
                shuffleEnabled = false,
                smartShuffleTrackIds = emptySet(),
                isLoadingSmartShuffle = false
            )
        }
        onUpcomingQueueHeadChanged()
    }

    /** Promotes a ✨ Smart Shuffle recommendation into a permanent context item. */
    fun keepSmartShuffleTrack(trackId: String) {
        _state.update { current ->
            val keptTrack = current.contextQueue.firstOrNull { it.id == trackId }
            if (keptTrack != null && unshuffledContextOrder != null) {
                unshuffledContextOrder = (unshuffledContextOrder.orEmpty() + keptTrack).distinctBy { it.id }
            }
            current.copy(
                smartShuffleTrackIds = current.smartShuffleTrackIds - trackId,
                relatedTrackIds = current.relatedTrackIds - trackId
            )
        }
    }

    /** Swaps out a ✨ Smart Shuffle recommendation slot in `contextQueue` with a fresh track suggestion. */
    fun swapSmartShuffleTrack(trackId: String) {
        val current = _state.value
        val seed = current.currentTrack ?: return
        if (current.contextQueue.none { it.id == trackId }) return

        scope.launch {
            try {
                val excludeIds = buildSet {
                    add(seed.id)
                    add(trackId)
                    _state.value.userQueue.forEach { add(it.id) }
                    _state.value.contextQueue.forEach { add(it.id) }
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
                    val mutable = st.contextQueue.toMutableList()
                    val idx = mutable.indexOfFirst { it.id == trackId }
                    if (idx < 0) return@update st
                    if (replacement != null) {
                        mutable[idx] = replacement
                        st.withSyncedTiers(contextQueue = mutable).copy(
                            smartShuffleTrackIds = (st.smartShuffleTrackIds - trackId) + replacement.id
                        )
                    } else {
                        mutable.removeAt(idx)
                        st.withSyncedTiers(contextQueue = mutable).copy(
                            smartShuffleTrackIds = st.smartShuffleTrackIds - trackId
                        )
                    }
                }
                onUpcomingQueueHeadChanged()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "swapSmartShuffleTrack failed: ${e.message}")
            }
        }
    }

    fun cycleRepeatMode() {
        var nextMode = RepeatMode.OFF
        _state.update { current ->
            nextMode = when (current.repeatMode) {
                RepeatMode.OFF -> RepeatMode.ALL
                RepeatMode.ALL -> RepeatMode.ONE
                RepeatMode.ONE -> RepeatMode.OFF
            }
            current.copy(repeatMode = nextMode)
        }
        if (nextMode == RepeatMode.ONE) {
            invalidateStagedNextTrack(clearMedia3Tail = true)
        } else {
            onUpcomingQueueHeadChanged()
            if (nextMode == RepeatMode.OFF) {
                maybeAutoExtendRelatedQueue()
            }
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
            scheduleImmediateNextTrackPreload(_state.value)
            return
        }
        if (mode == SleepTimerMode.END_OF_TRACK) {
            invalidateStagedNextTrack(clearMedia3Tail = true)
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

    internal fun triggerTrackEndedForTest() {
        handleTrackEnded()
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
                val active = current.currentTrack
                if (peekNextUpcoming(current) != null) {
                    skipNext()
                } else if (current.autoplayEnabled && active != null) {
                    // Seamless Autoplay Radio: never stop dead at end of queue — fetch & play related track!
                    fetchAndMergeRelatedTracks(
                        seed = active,
                        replaceExistingRelated = false,
                        forceRefresh = false,
                        playFirstAppendedWhenEnded = true
                    )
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
        val upcomingOrdered = (current.userQueue + current.contextQueue).distinctBy { it.id }
        if (upcomingOrdered.isEmpty()) return
        // Next track #1 is already pre-resolved & chunk-buffered immediately via scheduleImmediateNextTrackPreload;
        // quietly warm stream URLs for track #2 and #3 so rapid skips are instant too!
        val secondaryTargets = upcomingOrdered.drop(1).take(2)
        if (secondaryTargets.isNotEmpty()) {
            val activeTrackId = current.currentTrack?.id
            val qualitySnapshot = effectivePlaybackQuality()
            upcomingPrefetchJob = scope.launch(Dispatchers.IO) {
                delay(2_500L)
                if (!isActive || _state.value.currentTrack?.id != activeTrackId) return@launch
                youtubeService.prefetchAudioStreams(
                    tracks = secondaryTargets,
                    quality = qualitySnapshot,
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
        invalidateStagedNextTrack(clearMedia3Tail = false)
        errorRecoveryJob?.cancel()
        networkRecoveryJob?.cancel()
        autoplayEndJob?.cancel()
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
        hasReachedReadyForActiveTrack = false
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
        unregisterNetworkCallback()
        cancelActiveCrossfade()
        invalidateStagedNextTrack(clearMedia3Tail = false)
        errorRecoveryJob?.cancel()
        networkRecoveryJob?.cancel()
        autoplayEndJob?.cancel()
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
