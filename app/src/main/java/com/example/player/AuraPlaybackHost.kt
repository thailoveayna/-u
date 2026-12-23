package com.example.player

import android.content.Context
import com.example.data.YouTubeMusicService
import com.example.model.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * Process-scoped host for [AuraPlayerController] so background music playback, queue advancement,
 * stream error recovery, and sleep timers survive Activity destruction or Recents swiping.
 *
 * UI layers ([com.example.viewmodel.AuraMusicViewModel]) bind and unbind lightweight callbacks
 * without tearing down or stopping the live foreground playback engine.
 */
object AuraPlaybackHost {

    private val lock = Any()
    private val hostScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    @Volatile
    private var controller: AuraPlayerController? = null

    @Volatile
    private var activeCallbackToken: Any? = null

    @Volatile
    private var onToastCallback: ((String) -> Unit)? = null

    @Volatile
    private var onTrackChangedCallback: ((Track) -> Unit)? = null

    @Volatile
    private var onToggleLikeCurrentCallback: (() -> Unit)? = null

    @Volatile
    private var currentTrackLiked: Boolean = false

    @Volatile
    private var sharedYouTubeService: YouTubeMusicService? = null

    fun sharedYouTubeService(): YouTubeMusicService {
        sharedYouTubeService?.let { return it }
        return synchronized(lock) {
            sharedYouTubeService ?: YouTubeMusicService().also { sharedYouTubeService = it }
        }
    }

    fun getOrCreate(
        appContext: Context,
        youtubeService: YouTubeMusicService
    ): AuraPlayerController {
        controller?.let { return it }
        return synchronized(lock) {
            if (sharedYouTubeService == null) {
                sharedYouTubeService = youtubeService
            }
            controller ?: AuraPlayerController(
                appContext = appContext.applicationContext,
                youtubeService = youtubeService,
                scope = hostScope,
                onToast = { msg -> onToastCallback?.invoke(msg) },
                onTrackChanged = { track -> onTrackChangedCallback?.invoke(track) }
            ).also {
                controller = it
            }
        }
    }

    fun activeControllerOrNull(): AuraPlayerController? = controller

    fun bindUiCallbacks(
        token: Any,
        onToast: (String) -> Unit,
        onTrackChanged: (Track) -> Unit,
        shouldAutoSkipTrack: ((Track) -> Boolean)?,
        onListeningSessionRecorded: ((Track, Long) -> Unit)?,
        onToggleLikeCurrent: (() -> Unit)? = null
    ) {
        synchronized(lock) {
            activeCallbackToken = token
            onToastCallback = onToast
            onTrackChangedCallback = onTrackChanged
            onToggleLikeCurrentCallback = onToggleLikeCurrent
            controller?.shouldAutoSkipTrack = shouldAutoSkipTrack
            controller?.onListeningSessionRecorded = onListeningSessionRecorded
        }
    }

    fun invokeToggleLikeFromSession() {
        onToggleLikeCurrentCallback?.invoke()
    }

    fun isCurrentTrackLiked(): Boolean = currentTrackLiked

    fun updateCurrentTrackLiked(isLiked: Boolean) {
        currentTrackLiked = isLiked
        AuraPlaybackService.syncLikeButton(isLiked)
    }

    /**
     * Detaches ViewModel UI callbacks when the UI is destroyed by Android in the background,
     * leaving [AuraPlayerController] and [AuraPlaybackService] running uninterrupted.
     */
    fun unbindUiCallbacks(token: Any) {
        synchronized(lock) {
            if (activeCallbackToken === token) {
                activeCallbackToken = null
                onToastCallback = null
                onTrackChangedCallback = null
                onToggleLikeCurrentCallback = null
                controller?.shouldAutoSkipTrack = null
                controller?.onListeningSessionRecorded = null
            }
        }
        controller?.setUiInForeground(false)
    }

    fun stopForSignOut(token: Any) {
        synchronized(lock) {
            if (activeCallbackToken === token) {
                activeCallbackToken = null
                onToastCallback = null
                onTrackChangedCallback = null
                onToggleLikeCurrentCallback = null
                controller?.shouldAutoSkipTrack = null
                controller?.onListeningSessionRecorded = null
            }
        }
        controller?.stopPlayback()
    }
}
