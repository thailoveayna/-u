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

    private var player: MediaPlayer? = null
    private var pollJob: Job? = null

    init {
        ensureJavaFxToolkit()
        startPositionPolling()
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
                player?.stop()
                player?.dispose()
                val media = Media(mediaUri)
                val nextPlayer = MediaPlayer(media).apply {
                    volume = _state.value.volume.toDouble()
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

    fun seekTo(ms: Long) {
        runOnFxThread {
            player?.seek(Duration.millis(ms.coerceAtLeast(0L).toDouble()))
        }
        _state.update { it.copy(positionMs = ms.coerceAtLeast(0L)) }
    }

    fun setVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        _state.update { it.copy(volume = clamped) }
        runOnFxThread {
            player?.volume = clamped.toDouble()
        }
    }

    fun release() {
        pollJob?.cancel()
        runOnFxThread {
            player?.stop()
            player?.dispose()
            player = null
        }
    }

    private fun startPositionPolling() {
        pollJob?.cancel()
        pollJob = scope.launch(Dispatchers.Default) {
            while (isActive) {
                val active = player
                if (active != null && _state.value.isPlaying) {
                    val pos = try { active.currentTime?.toMillis()?.toLong() ?: _state.value.positionMs } catch (_: Exception) { _state.value.positionMs }
                    val dur = try { active.totalDuration?.toMillis()?.toLong()?.takeIf { it > 0 } ?: _state.value.durationMs } catch (_: Exception) { _state.value.durationMs }
                    _state.update { it.copy(positionMs = pos, durationMs = dur) }
                }
                delay(50L)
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
