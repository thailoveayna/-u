package com.auramusic.desktop

import javafx.application.Platform
import javafx.scene.media.Media
import javafx.scene.media.MediaPlayer
import javafx.util.Duration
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
import java.util.concurrent.atomic.AtomicBoolean

data class DesktopPlaybackState(
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val volume: Float = 0.85f,
    val errorMessage: String? = null
)

class DesktopAudioEngine(
    private val scope: CoroutineScope,
    private val onTrackEnded: () -> Unit
) {
    private val _state = MutableStateFlow(DesktopPlaybackState())
    val state: StateFlow<DesktopPlaybackState> = _state.asStateFlow()

    @Volatile
    private var player: MediaPlayer? = null
    private var pollJob: Job? = null
    @Volatile
    private var playbackRate: Float = 1.0f

    init {
        ensureJavaFxToolkit()
        startPositionPolling()
    }

    private fun disposePlayerOnFx(target: MediaPlayer?) {
        if (target == null) return
        try {
            target.onReady = null
            target.onPlaying = null
            target.onPaused = null
            target.onEndOfMedia = null
            target.onError = null
            target.media?.onError = null
            target.stop()
            target.dispose()
        } catch (_: Exception) {
        }
    }

    fun playMedia(mediaUri: String, fallbackDurationMs: Long = 0L) {
        _state.update {
            it.copy(
                isBuffering = true,
                isPlaying = false,
                positionMs = 0L,
                durationMs = fallbackDurationMs,
                errorMessage = null
            )
        }
        runOnFxThread {
            try {
                disposePlayerOnFx(player)
                player = null
                val media = Media(mediaUri).apply {
                    setOnError {
                        val err = error?.message ?: "Media loading error"
                        _state.update { it.copy(isPlaying = false, isBuffering = false, errorMessage = err) }
                    }
                }
                val nextPlayer = MediaPlayer(media).apply {
                    volume = _state.value.volume.toDouble()
                    rate = playbackRate.toDouble()
                    setOnReady {
                        val total = media.duration?.toMillis()?.toLong()?.takeIf { it > 0 } ?: fallbackDurationMs
                        _state.update { it.copy(isBuffering = false, isPlaying = true, durationMs = total) }
                        play()
                    }
                    setOnPlaying {
                        _state.update { it.copy(isPlaying = true, isBuffering = false) }
                    }
                    setOnPaused {
                        _state.update { it.copy(isPlaying = false) }
                    }
                    setOnEndOfMedia {
                        _state.update { it.copy(isPlaying = false) }
                        scope.launch { onTrackEnded() }
                    }
                    setOnError {
                        val err = error?.message ?: "Audio playback error"
                        _state.update { it.copy(isPlaying = false, isBuffering = false, errorMessage = err) }
                    }
                }
                player = nextPlayer
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        isPlaying = false,
                        isBuffering = false,
                        errorMessage = e.message ?: "Unable to play stream"
                    )
                }
            }
        }
    }

    fun togglePlayPause() {
        runOnFxThread {
            val active = player ?: return@runOnFxThread
            if (active.status == MediaPlayer.Status.PLAYING) {
                active.pause()
            } else {
                active.play()
            }
        }
    }

    fun stop() {
        runOnFxThread {
            disposePlayerOnFx(player)
            player = null
        }
        _state.update { it.copy(isPlaying = false, isBuffering = false, positionMs = 0L) }
    }

    fun seekTo(ms: Long) {
        val target = ms.coerceAtLeast(0L)
        runOnFxThread {
            player?.seek(Duration.millis(target.toDouble()))
        }
        _state.update { it.copy(positionMs = target) }
    }

    fun setVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        _state.update { it.copy(volume = clamped) }
        runOnFxThread {
            player?.volume = clamped.toDouble()
        }
    }

    fun setPlaybackRate(rate: Float) {
        val clamped = rate.coerceIn(0.5f, 2.0f)
        playbackRate = clamped
        runOnFxThread {
            player?.rate = clamped.toDouble()
        }
    }

    fun release() {
        pollJob?.cancel()
        runOnFxThread {
            disposePlayerOnFx(player)
            player = null
        }
    }

    private fun startPositionPolling() {
        pollJob?.cancel()
        pollJob = scope.launch(Dispatchers.Default) {
            while (isActive) {
                if (player != null && _state.value.isPlaying) {
                    runOnFxThread {
                        val active = player ?: return@runOnFxThread
                        try {
                            val pos = active.currentTime?.toMillis()?.toLong() ?: _state.value.positionMs
                            val dur = active.totalDuration?.toMillis()?.toLong()?.takeIf { it > 0 } ?: _state.value.durationMs
                            _state.update { it.copy(positionMs = pos, durationMs = dur) }
                        } catch (_: Exception) {
                        }
                    }
                    delay(120L)
                } else {
                    delay(400L)
                }
            }
        }
    }

    private fun runOnFxThread(block: () -> Unit) {
        if (!fxInitialized.get()) return
        try {
            Platform.runLater(block)
        } catch (_: Exception) {
            // Ignore if JavaFX runtime unavailable
        }
    }

    companion object {
        private val fxInitialized = AtomicBoolean(false)

        private fun ensureJavaFxToolkit() {
            if (fxInitialized.compareAndSet(false, true)) {
                try {
                    Platform.startup {}
                    Platform.setImplicitExit(false)
                } catch (_: IllegalStateException) {
                    // Already started
                } catch (_: Throwable) {
                    fxInitialized.set(false)
                }
            }
        }
    }
}
