package com.example.player

import android.os.Handler
import android.os.Looper
import android.view.TextureView
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.lang.ref.WeakReference

data class VideoRenderState(
    val hasVideoFrame: Boolean = false,
    val videoWidth: Int = 0,
    val videoHeight: Int = 0,
    val aspectRatio: Float = 16f / 9f
)

/**
 * In-process bridge that binds Compose's [TextureView] directly to the live [ExoPlayer] instance
 * owned by [AuraPlaybackService].
 *
 * Media3's Binder-backed [androidx.media3.session.MediaController] does not reliably transport
 * Surface/TextureView attachments across session interfaces. Because AuraPlaybackService runs in
 * the same app process, binding directly here guarantees instant, tear-free YouTube video rendering
 * inside Compose overlays while preserving AudioProcessors (Vocal Cut, Studio EQ, Speed).
 */
object AuraVideoSurfaceHost {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val _state = MutableStateFlow(VideoRenderState())
    val state: StateFlow<VideoRenderState> = _state.asStateFlow()

    @Volatile
    private var playerRef: WeakReference<ExoPlayer>? = null

    @Volatile
    private var textureViewRef: WeakReference<TextureView>? = null

    private val videoListener = object : Player.Listener {
        override fun onVideoSizeChanged(videoSize: VideoSize) {
            if (videoSize.width > 0 && videoSize.height > 0) {
                val ratio = ((videoSize.width * videoSize.pixelWidthHeightRatio) / videoSize.height.toFloat())
                    .coerceIn(0.56f, 2.4f)
                _state.update {
                    it.copy(
                        videoWidth = videoSize.width,
                        videoHeight = videoSize.height,
                        aspectRatio = ratio
                    )
                }
            }
        }

        override fun onRenderedFirstFrame() {
            _state.update { it.copy(hasVideoFrame = true) }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_IDLE) {
                _state.update { it.copy(hasVideoFrame = false) }
            }
        }
    }

    fun attachPlayer(player: ExoPlayer) {
        runOnMain {
            val previous = playerRef?.get()
            if (previous != null && previous !== player) {
                runCatching { previous.removeListener(videoListener) }
                runCatching { previous.clearVideoSurface() }
            }
            playerRef = WeakReference(player)
            player.addListener(videoListener)
            val existingView = textureViewRef?.get()
            if (existingView != null) {
                runCatching { player.setVideoTextureView(existingView) }
            }
            val currentSize = player.videoSize
            if (currentSize.width > 0 && currentSize.height > 0) {
                val ratio = ((currentSize.width * currentSize.pixelWidthHeightRatio) / currentSize.height.toFloat())
                    .coerceIn(0.56f, 2.4f)
                _state.update {
                    it.copy(
                        videoWidth = currentSize.width,
                        videoHeight = currentSize.height,
                        aspectRatio = ratio
                    )
                }
            }
        }
    }

    fun detachPlayer(player: ExoPlayer) {
        runOnMain {
            val current = playerRef?.get()
            if (current === player) {
                runCatching { player.removeListener(videoListener) }
                runCatching { player.clearVideoSurface() }
                playerRef = null
            }
            _state.value = VideoRenderState()
        }
    }

    fun attachTextureView(view: TextureView) {
        runOnMain {
            textureViewRef = WeakReference(view)
            val player = playerRef?.get()
            if (player != null) {
                runCatching { player.setVideoTextureView(view) }
                val size = player.videoSize
                if (size.width > 0 && size.height > 0) {
                    val ratio = ((size.width * size.pixelWidthHeightRatio) / size.height.toFloat())
                        .coerceIn(0.56f, 2.4f)
                    _state.update {
                        it.copy(
                            hasVideoFrame = true,
                            videoWidth = size.width,
                            videoHeight = size.height,
                            aspectRatio = ratio
                        )
                    }
                }
            }
        }
    }

    fun detachTextureView(view: TextureView) {
        runOnMain {
            val currentView = textureViewRef?.get()
            if (currentView === view) {
                val player = playerRef?.get()
                if (player != null) {
                    runCatching { player.clearVideoTextureView(view) }
                }
                textureViewRef = null
            }
        }
    }

    fun resetVideoFrame() {
        _state.update { it.copy(hasVideoFrame = false) }
    }

    /** Test-friendly helper to inspect or simulate video size changes in unit tests. */
    internal fun updateVideoMetricsForTest(width: Int, height: Int, rendered: Boolean) {
        val ratio = if (width > 0 && height > 0) {
            (width.toFloat() / height.toFloat()).coerceIn(0.56f, 2.4f)
        } else {
            16f / 9f
        }
        _state.value = VideoRenderState(
            hasVideoFrame = rendered,
            videoWidth = width,
            videoHeight = height,
            aspectRatio = ratio
        )
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }
}
