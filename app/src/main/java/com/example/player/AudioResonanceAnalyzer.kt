package com.example.player

import android.os.SystemClock
import androidx.compose.runtime.Immutable
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onStart
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Real-time audio spectrum energy frame computed directly from ExoPlayer's decoded PCM audio
 * stream — requires zero microphone or RECORD_AUDIO permissions.
 */
@Immutable
data class AudioSpectrumFrame(
    val level: Float = 0f,
    val bass: Float = 0f,
    val mid: Float = 0f,
    val high: Float = 0f,
    val bands: List<Float> = DEFAULT_BANDS
) {
    companion object {
        val DEFAULT_BANDS: List<Float> = List(8) { 0f }
        val SILENT = AudioSpectrumFrame()
    }
}

/**
 * In-process reactive bus streaming real-time audio energy from AuraPlaybackService to the UI.
 * Analysis is strictly gated behind [shouldAnalyze] so the ExoPlayer audio thread executes
 * zero PCM analysis when no live visualizer collector is attached or on low-end devices.
 */
object AudioSpectrumBus {
    private val _spectrum = MutableStateFlow(AudioSpectrumFrame.SILENT)
    val spectrum: StateFlow<AudioSpectrumFrame> = _spectrum.asStateFlow()

    private val activeCollectorCount = AtomicInteger(0)

    /** True on low-RAM / older / quad-core devices where real-time PCM analysis is bypassed. */
    @Volatile
    var isLowEndDevice: Boolean = false

    /** True only while an on-screen visualizer has explicitly registered an active collector. */
    val hasActiveCollectors: Boolean
        get() = activeCollectorCount.get() > 0

    /**
     * Legacy visibility flag preserved for backward compatibility. Even when set to true,
     * PCM analysis only runs if [hasActiveCollectors] or a live [spectrum] collector exists
     * on a non-low-end device.
     */
    @Volatile
    var isVisualizerObserved: Boolean = false
        set(value) {
            field = value
            if (!value && activeCollectorCount.get() <= 0) {
                reset()
            }
        }

    /** Single authoritative gate consulted by [ResonanceAudioProcessor] on every PCM buffer. */
    val shouldAnalyze: Boolean
        get() = !isLowEndDevice && (
            activeCollectorCount.get() > 0 ||
                (isVisualizerObserved && _spectrum.subscriptionCount.value > 0)
            )

    fun registerCollector() {
        activeCollectorCount.incrementAndGet()
    }

    fun unregisterCollector() {
        val remaining = activeCollectorCount.updateAndGet { current ->
            if (current > 0) current - 1 else 0
        }
        if (remaining == 0 && !isVisualizerObserved) {
            reset()
        }
    }

    /**
     * Lifecycle-safe collector flow that increments [hasActiveCollectors] only while actively
     * collected on screen and resets to silence when collection ends.
     */
    fun observeSpectrum(): Flow<AudioSpectrumFrame> =
        spectrum
            .onStart { registerCollector() }
            .onCompletion { unregisterCollector() }

    fun update(frame: AudioSpectrumFrame) {
        if (!shouldAnalyze) return
        _spectrum.value = frame
    }

    fun reset() {
        if (_spectrum.value !== AudioSpectrumFrame.SILENT) {
            _spectrum.value = AudioSpectrumFrame.SILENT
        }
    }
}

/**
 * Pass-through ExoPlayer AudioProcessor that analyzes 16-bit PCM audio frames in real time
 * ONLY when [AudioSpectrumBus.shouldAnalyze] is true (live visualizer subscribed on a capable device).
 */
@UnstableApi
class ResonanceAudioProcessor : BaseAudioProcessor() {

    private var lastEmitTimeMs = 0L
    private var lpLow = 0f
    private var lpMid = 0f
    private var smoothLevel = 0f
    private var smoothBass = 0f
    private var smoothMid = 0f
    private var smoothHigh = 0f
    private var hadRecentAnalysis = false

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        return if (inputAudioFormat.encoding == C.ENCODING_PCM_16BIT) {
            inputAudioFormat
        } else {
            AudioProcessor.AudioFormat.NOT_SET
        }
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining <= 0) return

        if (AudioSpectrumBus.shouldAnalyze) {
            val now = SystemClock.elapsedRealtime()
            if (now - lastEmitTimeMs >= 42L) {
                lastEmitTimeMs = now
                hadRecentAnalysis = true
                analyzePcm16(inputBuffer)
            }
        } else if (hadRecentAnalysis) {
            hadRecentAnalysis = false
            resetFilterState()
            AudioSpectrumBus.reset()
        }

        val outputBuffer = replaceOutputBuffer(remaining)
        outputBuffer.put(inputBuffer)
        outputBuffer.flip()
    }

    private fun resetFilterState() {
        lpLow = 0f
        lpMid = 0f
        smoothLevel = 0f
        smoothBass = 0f
        smoothMid = 0f
        smoothHigh = 0f
    }

    private fun analyzePcm16(buffer: ByteBuffer) {
        val startPos = buffer.position()
        val endPos = buffer.limit()
        val totalBytes = endPos - startPos
        val totalSamples = totalBytes / 2
        if (totalSamples <= 0) return

        val stepSamples = (totalSamples / 128).coerceAtLeast(1)
        var sumSq = 0.0
        var bassSum = 0.0
        var midSum = 0.0
        var highSum = 0.0
        var prevSample = 0f
        var count = 0

        var sampleIndex = 0
        while (sampleIndex < totalSamples) {
            val byteOffset = startPos + sampleIndex * 2
            if (byteOffset + 1 >= endPos) break
            val sample = buffer.getShort(byteOffset).toFloat() / 32768f

            // Lightweight multi-band decomposition via cascaded 1-pole filters
            lpLow += 0.14f * (sample - lpLow)
            lpMid += 0.42f * (sample - lpMid)
            val bassPart = lpLow
            val midPart = lpMid - lpLow
            val highPart = sample - prevSample
            prevSample = sample

            sumSq += (sample * sample).toDouble()
            bassSum += abs(bassPart).toDouble()
            midSum += abs(midPart).toDouble()
            highSum += abs(highPart).toDouble()
            count++

            sampleIndex += stepSamples
        }

        if (count == 0) return

        val rms = sqrt(sumSq / count).toFloat()
        val rawLevel = min(1f, rms * 2.9f)
        val rawBass = min(1f, (bassSum / count).toFloat() * 4.2f)
        val rawMid = min(1f, (midSum / count).toFloat() * 4.8f)
        val rawHigh = min(1f, (highSum / count).toFloat() * 3.8f)

        // Smooth attack / gentle release for fluid 60fps wave physics
        smoothLevel = smoothFilter(smoothLevel, rawLevel)
        smoothBass = smoothFilter(smoothBass, rawBass)
        smoothMid = smoothFilter(smoothMid, rawMid)
        smoothHigh = smoothFilter(smoothHigh, rawHigh)

        val bands = listOf(
            smoothBass,
            (smoothBass * 0.78f + smoothMid * 0.22f).coerceIn(0f, 1f),
            (smoothBass * 0.45f + smoothMid * 0.55f).coerceIn(0f, 1f),
            smoothMid,
            (smoothMid * 0.75f + smoothHigh * 0.25f).coerceIn(0f, 1f),
            (smoothMid * 0.40f + smoothHigh * 0.60f).coerceIn(0f, 1f),
            smoothHigh,
            (smoothHigh * 0.65f + smoothLevel * 0.35f).coerceIn(0f, 1f)
        )

        AudioSpectrumBus.update(
            AudioSpectrumFrame(
                level = smoothLevel,
                bass = smoothBass,
                mid = smoothMid,
                high = smoothHigh,
                bands = bands
            )
        )
    }

    private fun smoothFilter(current: Float, target: Float): Float {
        val coeff = if (target > current) 0.48f else 0.22f
        return (current + (target - current) * coeff).coerceIn(0f, 1f)
    }

    override fun onFlush() {
        hadRecentAnalysis = false
        resetFilterState()
        AudioSpectrumBus.reset()
    }

    override fun onReset() {
        onFlush()
    }
}
