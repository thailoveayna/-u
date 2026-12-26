package com.example.player

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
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

class AuraPlaybackService : MediaSessionService() {

    companion object {
        const val MEDIA_NOTIFICATION_CHANNEL_ID = "aura_media_playback_channel"
        /** RequestMetadata extra carrying the SimpleCache key across the controller→session IPC hop. */
        const val EXTRA_CACHE_KEY = "aura_cache_key"
        /** Custom MediaSession command action for toggling Favorite/Heart from lockscreen & notification. */
        const val ACTION_TOGGLE_LIKE = "aura.media.ACTION_TOGGLE_LIKE"

        @Volatile
        private var activeInstance: AuraPlaybackService? = null

        fun syncLikeButton(isLiked: Boolean) {
            Handler(Looper.getMainLooper()).post {
                activeInstance?.applyLikeCustomLayout(isLiked)
            }
        }
    }

    private var mediaSession: MediaSession? = null
    private var rawExoPlayer: ExoPlayer? = null
    @Volatile
    private var isDspPlaybackReady: Boolean = false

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
                val requestUri = item.requestMetadata.mediaUri
                if (item.localConfiguration == null && requestUri != null) {
                    val cacheKey = item.requestMetadata.extras?.getString(EXTRA_CACHE_KEY)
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
        val loadControl = AuraMediaCache.buildFastLoadControl()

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

        // WAKE_MODE_NETWORK holds a partial CPU WakeLock + Wi-Fi Lock strictly while playing/buffering
        // and auto-releases when paused/idle — prevents Android Doze from cutting off background audio.
        val exoPlayer = ExoPlayer.Builder(this, renderersFactory)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .setLoadControl(loadControl)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
        exoPlayer.setSeekParameters(SeekParameters.CLOSEST_SYNC)
        exoPlayer.pauseAtEndOfMediaItems = false
        exoPlayer.volume = 1.0f
        exoPlayer.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (!isPlaying) {
                    AudioSpectrumBus.reset()
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                isDspPlaybackReady = playbackState == Player.STATE_READY
                if (playbackState == Player.STATE_IDLE || playbackState == Player.STATE_ENDED) {
                    AudioSpectrumBus.reset()
                }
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
        if (activeInstance === this) activeInstance = null
        isDspPlaybackReady = false
        AudioSpectrumBus.reset()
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

    override fun getAvailableCommands(): Player.Commands {
        val queueSize = AuraPlaybackHost.activeControllerOrNull()?.state?.value?.queue?.size ?: 0
        val base = super.getAvailableCommands()
        if (queueSize < 1) return base
        return base.buildUpon()
            .apply {
                if (queueSize > 1) {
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
        val queueSize = AuraPlaybackHost.activeControllerOrNull()?.state?.value?.queue?.size ?: 0
        if (queueSize > 1 && (
                command == Player.COMMAND_SEEK_TO_NEXT ||
                    command == Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM
                )
        ) {
            return true
        }
        if (queueSize >= 1 && (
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
        if (host != null && host.state.value.queue.isNotEmpty()) {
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
        if (host != null && host.state.value.queue.isNotEmpty()) {
            host.skipPrevious()
        } else {
            super.seekToPrevious()
        }
    }

    override fun seekToPreviousMediaItem() {
        seekToPrevious()
    }
}
