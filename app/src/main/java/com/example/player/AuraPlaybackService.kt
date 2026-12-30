package com.example.player

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.example.MainActivity
import com.example.R
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture

/**
 * Deterministic AudioFocus state machine used by [AuraPlaybackService]:
 * - Ducks volume cleanly on [AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK] without pausing.
 * - Pauses on [AudioManager.AUDIOFOCUS_LOSS_TRANSIENT] and auto-resumes on [AudioManager.AUDIOFOCUS_GAIN]
 *   ONLY if playback was actually active when focus was lost.
 * - Pauses permanently on [AudioManager.AUDIOFOCUS_LOSS] and NEVER auto-resumes.
 * - Clears pending auto-resume on explicit user pause/stop or [AudioManager.ACTION_AUDIO_BECOMING_NOISY].
 */
internal class AuraAudioFocusHandler(
    private val isPlayingOrReady: () -> Boolean,
    private val getVolume: () -> Float,
    private val setVolume: (Float) -> Unit,
    private val pausePlayback: () -> Unit,
    private val resumePlayback: () -> Unit,
    private val requestPlatformAudioFocus: () -> Int,
    private val abandonPlatformAudioFocus: () -> Unit
) {
    companion object {
        const val DUCK_VOLUME = 0.25f
        private const val MIN_RESTORE_VOLUME = 0.35f
    }

    var hasAudioFocus: Boolean = false
        private set

    var resumeOnFocusGain: Boolean = false
        private set

    var isDucked: Boolean = false
        private set

    private var preDuckVolume: Float = 1.0f

    fun requestFocusForPlayback(): Boolean {
        val result = requestPlatformAudioFocus()
        return when (result) {
            AudioManager.AUDIOFOCUS_REQUEST_GRANTED -> {
                hasAudioFocus = true
                resumeOnFocusGain = false
                if (isDucked) {
                    isDucked = false
                    setVolume(preDuckVolume)
                }
                true
            }
            AudioManager.AUDIOFOCUS_REQUEST_DELAYED -> {
                hasAudioFocus = false
                resumeOnFocusGain = true
                false
            }
            else -> {
                hasAudioFocus = false
                resumeOnFocusGain = false
                false
            }
        }
    }

    fun onAudioFocusChange(focusChange: Int) {
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                if (!isDucked) {
                    preDuckVolume = getVolume().coerceIn(MIN_RESTORE_VOLUME, 1.0f)
                    isDucked = true
                }
                setVolume(DUCK_VOLUME)
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                val wasActive = isPlayingOrReady()
                if (wasActive) {
                    resumeOnFocusGain = true
                }
                pausePlayback()
            }
            AudioManager.AUDIOFOCUS_LOSS -> {
                resumeOnFocusGain = false
                hasAudioFocus = false
                if (isDucked) {
                    isDucked = false
                    setVolume(preDuckVolume)
                }
                pausePlayback()
                abandonPlatformAudioFocus()
            }
            AudioManager.AUDIOFOCUS_GAIN,
            AudioManager.AUDIOFOCUS_GAIN_TRANSIENT,
            AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK -> {
                hasAudioFocus = true
                if (isDucked) {
                    isDucked = false
                    setVolume(preDuckVolume)
                }
                if (resumeOnFocusGain) {
                    resumeOnFocusGain = false
                    resumePlayback()
                }
            }
        }
    }

    fun onUserPausedOrStopped(abandonFocus: Boolean = true) {
        resumeOnFocusGain = false
        if (isDucked) {
            isDucked = false
            setVolume(preDuckVolume)
        }
        if (abandonFocus && hasAudioFocus) {
            hasAudioFocus = false
            abandonPlatformAudioFocus()
        }
    }

    fun onAudioBecomingNoisy() {
        resumeOnFocusGain = false
        if (isDucked) {
            isDucked = false
            setVolume(preDuckVolume)
        }
        pausePlayback()
        if (hasAudioFocus) {
            hasAudioFocus = false
            abandonPlatformAudioFocus()
        }
    }

    fun release() {
        resumeOnFocusGain = false
        isDucked = false
        if (hasAudioFocus) {
            hasAudioFocus = false
            abandonPlatformAudioFocus()
        }
    }
}

class AuraPlaybackService : MediaSessionService() {

    companion object {
        private const val TAG = "AuraPlaybackService"
        const val MEDIA_NOTIFICATION_CHANNEL_ID = "aura_media_playback_channel"
        /** RequestMetadata extra carrying the SimpleCache key across the controller→session IPC hop. */
        const val EXTRA_CACHE_KEY = "aura_cache_key"
        /** Custom MediaSession command action for toggling Favorite/Heart from lockscreen & notification. */
        const val ACTION_TOGGLE_LIKE = "aura.media.ACTION_TOGGLE_LIKE"
        private const val DEFERRED_FOCUS_ABANDON_MS = 1_500L

        @Volatile
        private var activeInstance: AuraPlaybackService? = null

        fun syncLikeButton(isLiked: Boolean) {
            Handler(Looper.getMainLooper()).post {
                activeInstance?.applyLikeCustomLayout(isLiked)
            }
        }
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private var mediaSession: MediaSession? = null
    private var rawExoPlayer: ExoPlayer? = null
    @Volatile
    private var isDspPlaybackReady: Boolean = false

    private var partialWakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null
    private var audioManager: AudioManager? = null
    private var platformFocusRequest: AudioFocusRequest? = null
    private var audioFocusHandler: AuraAudioFocusHandler? = null
    private var isInternalFocusTransition: Boolean = false

    private val deferredFocusAbandonRunnable = Runnable {
        val player = rawExoPlayer
        val stillInactive = player == null || (!player.isPlaying && !player.playWhenReady)
        if (stillInactive) {
            audioFocusHandler?.onUserPausedOrStopped(abandonFocus = true)
        }
    }

    private val platformFocusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        mainHandler.post {
            audioFocusHandler?.onAudioFocusChange(focusChange)
        }
    }

    private fun buildLikeCommandButton(isLiked: Boolean): CommandButton {
        return CommandButton.Builder()
            .setSessionCommand(SessionCommand(ACTION_TOGGLE_LIKE, Bundle.EMPTY))
            .setIconResId(if (isLiked) R.drawable.ic_notif_heart_filled else R.drawable.ic_notif_heart_outline)
            .setDisplayName(getString(if (isLiked) R.string.notif_unlike_song else R.string.notif_like_song))
            .build()
    }

    private fun applyLikeCustomLayout(isLiked: Boolean) {
        mediaSession?.setCustomLayout(listOf(buildLikeCommandButton(isLiked)))
    }

    private fun initPowerLocks() {
        runCatching {
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
            partialWakeLock = pm?.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "AuraMusic:PlaybackWakeLock"
            )?.apply { setReferenceCounted(false) }
        }
        runCatching {
            val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                WifiManager.WIFI_MODE_FULL_LOW_LATENCY
            } else {
                @Suppress("DEPRECATION")
                WifiManager.WIFI_MODE_FULL_HIGH_PERF
            }
            wifiLock = wm?.createWifiLock(mode, "AuraMusic:PlaybackWifiLock")?.apply {
                setReferenceCounted(false)
            }
        }
    }

    private fun updatePowerLocks(player: Player?) {
        val shouldHold = player != null && (
            player.isPlaying ||
                (player.playWhenReady && player.playbackState == Player.STATE_BUFFERING)
            )
        if (shouldHold) {
            runCatching {
                val wl = partialWakeLock
                if (wl != null && !wl.isHeld) {
                    wl.acquire()
                }
            }
            runCatching {
                val wifi = wifiLock
                if (wifi != null && !wifi.isHeld) {
                    wifi.acquire()
                }
            }
        } else {
            releasePowerLocks()
        }
    }

    private fun releasePowerLocks() {
        runCatching {
            val wl = partialWakeLock
            if (wl != null && wl.isHeld) {
                wl.release()
            }
        }
        runCatching {
            val wifi = wifiLock
            if (wifi != null && wifi.isHeld) {
                wifi.release()
            }
        }
    }

    private fun initAudioFocus(exoPlayer: ExoPlayer) {
        audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val platformAttrs = android.media.AudioAttributes.Builder()
                .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()
            platformFocusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(platformAttrs)
                .setAcceptsDelayedFocusGain(true)
                .setWillPauseWhenDucked(false)
                .setOnAudioFocusChangeListener(platformFocusChangeListener, mainHandler)
                .build()
        }

        audioFocusHandler = AuraAudioFocusHandler(
            isPlayingOrReady = { exoPlayer.isPlaying || exoPlayer.playWhenReady },
            getVolume = { exoPlayer.volume },
            setVolume = { vol -> exoPlayer.volume = vol.coerceIn(0f, 1f) },
            pausePlayback = {
                isInternalFocusTransition = true
                try {
                    exoPlayer.playWhenReady = false
                } finally {
                    isInternalFocusTransition = false
                }
            },
            resumePlayback = {
                isInternalFocusTransition = true
                try {
                    exoPlayer.playWhenReady = true
                } finally {
                    isInternalFocusTransition = false
                }
            },
            requestPlatformAudioFocus = { requestPlatformFocus() },
            abandonPlatformAudioFocus = { abandonPlatformFocus() }
        )
    }

    private fun requestPlatformFocus(): Int {
        val am = audioManager ?: return AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val req = platformFocusRequest ?: return AudioManager.AUDIOFOCUS_REQUEST_GRANTED
                am.requestAudioFocus(req)
            } else {
                @Suppress("DEPRECATION")
                am.requestAudioFocus(
                    platformFocusChangeListener,
                    AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN
                )
            }
        }.getOrDefault(AudioManager.AUDIOFOCUS_REQUEST_GRANTED)
    }

    private fun abandonPlatformFocus() {
        val am = audioManager ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                platformFocusRequest?.let { am.abandonAudioFocusRequest(it) }
            } else {
                @Suppress("DEPRECATION")
                am.abandonAudioFocus(platformFocusChangeListener)
            }
        }
    }

    private val sessionCallback = object : MediaSession.Callback {
        override fun onConnect(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo
        ): MediaSession.ConnectionResult {
            val base = super.onConnect(mediaSession, controller)
            val sessionCommands = base.availableSessionCommands.buildUpon()
                .add(SessionCommand(ACTION_TOGGLE_LIKE, Bundle.EMPTY))
                .build()
            return MediaSession.ConnectionResult.AcceptedResultBuilder(mediaSession)
                .setAvailableSessionCommands(sessionCommands)
                .setAvailablePlayerCommands(base.availablePlayerCommands)
                .build()
        }

        override fun onCustomCommand(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle
        ): ListenableFuture<SessionResult> {
            if (customCommand.customAction == ACTION_TOGGLE_LIKE) {
                AuraPlaybackHost.invokeToggleLikeFromSession()
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }
            return super.onCustomCommand(mediaSession, controller, customCommand, args)
        }

        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>
        ): ListenableFuture<MutableList<MediaItem>> {
            val resolvedItems = mediaItems.map { item ->
                val requestUri = item.requestMetadata.mediaUri ?: item.localConfiguration?.uri
                val cacheKey = item.localConfiguration?.customCacheKey
                    ?: item.requestMetadata.extras?.getString(EXTRA_CACHE_KEY)
                val needsRebuild = requestUri != null && (
                    item.localConfiguration == null ||
                        (!cacheKey.isNullOrBlank() && item.localConfiguration?.customCacheKey.isNullOrBlank())
                    )
                if (needsRebuild) {
                    item.buildUpon()
                        .setUri(requestUri)
                        .apply { if (!cacheKey.isNullOrBlank()) setCustomCacheKey(cacheKey) }
                        .build()
                } else {
                    item
                }
            }.toMutableList()
            return Futures.immediateFuture(resolvedItems)
        }
    }

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        ensurePlaybackNotificationChannel()
        initPowerLocks()

        val notificationProvider = DefaultMediaNotificationProvider.Builder(this)
            .setChannelId(MEDIA_NOTIFICATION_CHANNEL_ID)
            .build()
        notificationProvider.setSmallIcon(R.drawable.ic_music_notification)
        setMediaNotificationProvider(notificationProvider)

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val dataSourceFactory = AuraMediaCache.buildCacheDataSourceFactory(this)
        val loadControl = AuraMediaCache.buildFastLoadControl(this)

        val renderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioProcessors(
                        arrayOf(
                            AuraEqualizerAudioProcessor(isPlaybackReady = { isDspPlaybackReady }),
                            ResonanceAudioProcessor()
                        )
                    )
                    .build()
            }
        }

        // WAKE_MODE_NETWORK + explicit guarded PARTIAL_WAKE_LOCK & WifiLock keep network audio
        // uninterrupted during Doze/screen-off, and strictly release on pause/stop/destroy.
        // handleAudioFocus = false delegates focus to our hardened AuraAudioFocusHandler while
        // setHandleAudioBecomingNoisy(true) intercepts headphone/Bluetooth disconnects natively.
        val exoPlayer = ExoPlayer.Builder(this, renderersFactory)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .setLoadControl(loadControl)
            .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ false)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
        exoPlayer.setSeekParameters(SeekParameters.CLOSEST_SYNC)
        exoPlayer.pauseAtEndOfMediaItems = false
        exoPlayer.volume = 1.0f
        initAudioFocus(exoPlayer)

        exoPlayer.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                updatePowerLocks(exoPlayer)
                if (!isPlaying) {
                    AudioSpectrumBus.reset()
                }
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                updatePowerLocks(exoPlayer)
                if (isInternalFocusTransition) return
                val focusHandler = audioFocusHandler ?: return
                if (playWhenReady) {
                    mainHandler.removeCallbacks(deferredFocusAbandonRunnable)
                    if (!focusHandler.hasAudioFocus) {
                        val granted = focusHandler.requestFocusForPlayback()
                        if (!granted) {
                            Log.d(TAG, "AudioFocus denied/delayed — keeping player paused until granted")
                            isInternalFocusTransition = true
                            try {
                                exoPlayer.playWhenReady = false
                            } finally {
                                isInternalFocusTransition = false
                            }
                            updatePowerLocks(exoPlayer)
                        }
                    }
                } else {
                    when (reason) {
                        Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY -> {
                            mainHandler.removeCallbacks(deferredFocusAbandonRunnable)
                            focusHandler.onAudioBecomingNoisy()
                        }
                        Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST,
                        Player.PLAY_WHEN_READY_CHANGE_REASON_REMOTE -> {
                            focusHandler.onUserPausedOrStopped(abandonFocus = false)
                            mainHandler.removeCallbacks(deferredFocusAbandonRunnable)
                            mainHandler.postDelayed(deferredFocusAbandonRunnable, DEFERRED_FOCUS_ABANDON_MS)
                        }
                    }
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                isDspPlaybackReady = playbackState == Player.STATE_READY
                updatePowerLocks(exoPlayer)
                if (playbackState == Player.STATE_IDLE || playbackState == Player.STATE_ENDED) {
                    AudioSpectrumBus.reset()
                    if (playbackState == Player.STATE_IDLE) {
                        mainHandler.removeCallbacks(deferredFocusAbandonRunnable)
                        audioFocusHandler?.onUserPausedOrStopped(abandonFocus = true)
                    }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                updatePowerLocks(exoPlayer)
            }
        })
        rawExoPlayer = exoPlayer
        AuraVideoSurfaceHost.attachPlayer(exoPlayer)

        val sessionPlayer = AuraQueueForwardingPlayer(exoPlayer)

        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val sessionActivityPendingIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        mediaSession = MediaSession.Builder(this, sessionPlayer)
            .setCallback(sessionCallback)
            .setSessionActivity(sessionActivityPendingIntent)
            .build()
        activeInstance = this
        applyLikeCustomLayout(AuraPlaybackHost.isCurrentTrackLiked())
    }

    private fun ensurePlaybackNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java) ?: return
            if (manager.getNotificationChannel(MEDIA_NOTIFICATION_CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    MEDIA_NOTIFICATION_CHANNEL_ID,
                    getString(R.string.playback_notification_channel_name),
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = getString(R.string.playback_notification_channel_desc)
                    setShowBadge(false)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = rawExoPlayer ?: mediaSession?.player
        val hostState = AuraPlaybackHost.activeControllerOrNull()?.state?.value
        val isHostActive = hostState != null &&
            hostState.currentTrack != null &&
            (hostState.isPlaying || hostState.isBuffering)
        val isPlayerActive = player != null &&
            player.mediaItemCount > 0 &&
            (player.isPlaying || player.playWhenReady || player.playbackState == Player.STATE_BUFFERING)
        if (!isPlayerActive && !isHostActive) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        mainHandler.removeCallbacks(deferredFocusAbandonRunnable)
        if (activeInstance === this) activeInstance = null
        isDspPlaybackReady = false
        AudioSpectrumBus.reset()
        audioFocusHandler?.release()
        audioFocusHandler = null
        releasePowerLocks()
        partialWakeLock = null
        wifiLock = null
        rawExoPlayer?.let { AuraVideoSurfaceHost.detachPlayer(it) }
        mediaSession?.run {
            release()
        }
        rawExoPlayer?.release()
        rawExoPlayer = null
        mediaSession = null
        super.onDestroy()
    }
}

/**
 * Forwards Lock Screen, Media Notification, and Bluetooth headset Next/Previous commands straight
 * to [AuraPlaybackHost]'s queue controller so track skipping keeps working seamlessly even when
 * the Activity UI is closed or the screen is off.
 */
@OptIn(UnstableApi::class)
private class AuraQueueForwardingPlayer(
    player: Player
) : ForwardingPlayer(player) {

    private fun hasActiveTrack(): Boolean {
        val st = AuraPlaybackHost.activeControllerOrNull()?.state?.value ?: return false
        return st.currentTrack != null || st.queue.isNotEmpty()
    }

    private fun hasNextTrack(): Boolean {
        val st = AuraPlaybackHost.activeControllerOrNull()?.state?.value ?: return false
        return st.userQueue.isNotEmpty() || st.contextQueue.isNotEmpty() || st.queue.size > 1
    }

    override fun getAvailableCommands(): Player.Commands {
        val base = super.getAvailableCommands()
        if (!hasActiveTrack()) return base
        return base.buildUpon()
            .apply {
                if (hasNextTrack()) {
                    add(Player.COMMAND_SEEK_TO_NEXT)
                    add(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                }
            }
            // Previous restarts / steps back, so it is meaningful even for a single-track queue.
            .add(Player.COMMAND_SEEK_TO_PREVIOUS)
            .add(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
            .build()
    }

    override fun isCommandAvailable(command: Int): Boolean {
        if (hasNextTrack() && (
                command == Player.COMMAND_SEEK_TO_NEXT ||
                    command == Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM
                )
        ) {
            return true
        }
        if (hasActiveTrack() && (
                command == Player.COMMAND_SEEK_TO_PREVIOUS ||
                    command == Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM
                )
        ) {
            return true
        }
        return super.isCommandAvailable(command)
    }

    override fun seekToNext() {
        val host = AuraPlaybackHost.activeControllerOrNull()
        if (host != null && hasActiveTrack()) {
            host.skipNext()
        } else {
            super.seekToNext()
        }
    }

    override fun seekToNextMediaItem() {
        seekToNext()
    }

    override fun seekToPrevious() {
        val host = AuraPlaybackHost.activeControllerOrNull()
        if (host != null && hasActiveTrack()) {
            host.skipPrevious()
        } else {
            super.seekToPrevious()
        }
    }

    override fun seekToPreviousMediaItem() {
        seekToPrevious()
    }
}
