package com.example.player

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Built-in studio equalizer presets (5 bands: 60Hz, 230Hz, 910Hz, 3.6kHz, 14kHz in dB).
 */
enum class EqualizerPreset(
    val label: String,
    val bandsDb: List<Float>,
    val bassBoost: Float = 0f,
    val virtualizer: Float = 0f,
    val preampDb: Float = 0f
) {
    FLAT("Flat", listOf(0f, 0f, 0f, 0f, 0f), bassBoost = 0f, virtualizer = 0f, preampDb = 0f),
    BASS_BOOST("Bass Boost", listOf(6.5f, 4.0f, 0.5f, 1.0f, 2.0f), bassBoost = 0.65f, virtualizer = 0.15f, preampDb = 0.5f),
    POP("Pop", listOf(-1.0f, 2.5f, 4.0f, 2.5f, -0.5f), bassBoost = 0.25f, virtualizer = 0.20f, preampDb = 0f),
    ROCK("Rock", listOf(4.5f, 2.5f, -1.5f, 3.0f, 5.0f), bassBoost = 0.35f, virtualizer = 0.25f, preampDb = 0f),
    VOCAL("Vocal", listOf(-2.0f, 0.5f, 4.5f, 3.5f, 1.0f), bassBoost = 0f, virtualizer = 0.20f, preampDb = 0.5f),
    EDM("EDM", listOf(6.0f, 3.5f, -1.0f, 3.0f, 5.5f), bassBoost = 0.70f, virtualizer = 0.45f, preampDb = 0f),
    JAZZ("Jazz", listOf(3.0f, 1.5f, -1.0f, 2.0f, 3.5f), bassBoost = 0.20f, virtualizer = 0.35f, preampDb = 0f),
    ACOUSTIC("Acoustic", listOf(2.5f, 1.0f, 1.5f, 3.0f, 2.5f), bassBoost = 0.10f, virtualizer = 0.30f, preampDb = 0f),
    CLASSICAL("Classical", listOf(3.5f, 1.0f, -1.5f, 2.5f, 4.5f), bassBoost = 0.10f, virtualizer = 0.40f, preampDb = 0f),
    LATE_NIGHT("Late Night", listOf(3.0f, 1.5f, 0f, -1.5f, -2.5f), bassBoost = 0.30f, virtualizer = 0.15f, preampDb = 1.0f),
    CUSTOM("Custom", listOf(0f, 0f, 0f, 0f, 0f))
}

data class EqualizerSettings(
    val enabled: Boolean = false,
    val preset: EqualizerPreset = EqualizerPreset.FLAT,
    val bandGainsDb: List<Float> = listOf(0f, 0f, 0f, 0f, 0f),
    val bassBoost: Float = 0f,          // 0f..1f
    val virtualizer: Float = 0f,        // 0f..1f (mid-side stereo widening)
    val preampDb: Float = 0f,           // -6f..+6f dB
    val monoAudio: Boolean = false,
    val stereoBalance: Float = 0f,      // -1f (Left) .. 0f (Center) .. +1f (Right)
    val headphoneCrossfeed: Boolean = false,
    val nightMode: Boolean = false,     // Dynamic Range Compression for late-night listening
    val chorusDepth: Float = 0f,        // 0f..1f
    val flangerDepth: Float = 0f,       // 0f..1f
    val distortionDrive: Float = 0f,    // 0f..1f
    val soundCheck: Boolean = false     // Automatic loudness normalization (-14 dBFS RMS target)
) {
    companion object {
        val BAND_FREQUENCIES_HZ = floatArrayOf(60f, 230f, 910f, 3600f, 14000f)
        val BAND_LABELS = listOf("60Hz", "230Hz", "910Hz", "3.6k", "14k")
        const val MIN_GAIN_DB = -12f
        const val MAX_GAIN_DB = 12f
    }
}

/**
 * Lifecycle gate ensuring DSP effects only engage after ExoPlayer reaches STATE_READY,
 * avoiding audio glitches during buffering/re-preparation while keeping unit tests active by default.
 */
object AuraDspLifecycleGate {
    @Volatile
    var isPlaybackReady: Boolean = true
        private set

    fun setReady(ready: Boolean) {
        isPlaybackReady = ready
    }
}

/**
 * In-process live EQ state bus consumed by BOTH AuraPlaybackService and crossfade decks
 * with zero latency and zero AudioEffect hardware compatibility failures.
 */
object AuraEqualizerBus {
    private val _settings = MutableStateFlow(EqualizerSettings())
    val settings: StateFlow<EqualizerSettings> = _settings.asStateFlow()

    @Volatile
    var current: EqualizerSettings = EqualizerSettings()
        private set

    fun update(newSettings: EqualizerSettings) {
        val normalized = newSettings.copy(
            bandGainsDb = List(5) { idx ->
                (newSettings.bandGainsDb.getOrNull(idx) ?: 0f)
                    .coerceIn(EqualizerSettings.MIN_GAIN_DB, EqualizerSettings.MAX_GAIN_DB)
            },
            bassBoost = newSettings.bassBoost.coerceIn(0f, 1f),
            virtualizer = newSettings.virtualizer.coerceIn(0f, 1f),
            preampDb = newSettings.preampDb.coerceIn(-6f, 6f),
            stereoBalance = newSettings.stereoBalance.coerceIn(-1f, 1f),
            chorusDepth = newSettings.chorusDepth.coerceIn(0f, 1f),
            flangerDepth = newSettings.flangerDepth.coerceIn(0f, 1f),
            distortionDrive = newSettings.distortionDrive.coerceIn(0f, 1f)
        )
        current = normalized
        _settings.value = normalized
    }
}

/**
 * Real-time Karaoke Vocal Separation modes:
 * - GUIDE_VOCAL: Keeps gentle lead vocal guide (~45% cut) for learning/sing-along
 * - STANDARD_CUT: Phase-coherent LR4 center vocal removal (~-38 dB) keeping lush stereo backing
 * - ULTRA_CUT: Deep LR4 center removal (~-44 dB) + coherence-gated formant reverb ducking
 */
enum class VocalRemoverMode(val defaultStrength: Float) {
    GUIDE_VOCAL(0.48f),
    STANDARD_CUT(0.90f),
    ULTRA_CUT(1.0f)
}

/**
 * Real-time Karaoke Vocal Remover settings (LR4 3-Band Adaptive Mid-Side DSP with Bass Retention).
 */
data class VocalRemoverSettings(
    val enabled: Boolean = false,
    val strength: Float = 0.90f, // 0.0f = guide vocal intact, 1.0f = maximum center-vocal cut
    val mode: VocalRemoverMode = VocalRemoverMode.STANDARD_CUT
)

/**
 * Zero-latency in-process bus for real-time Karaoke Vocal Removal shared across playback decks.
 */
object KaraokeVocalRemoverBus {
    private val _settings = MutableStateFlow(VocalRemoverSettings())
    val settings: StateFlow<VocalRemoverSettings> = _settings.asStateFlow()

    @Volatile
    var current: VocalRemoverSettings = VocalRemoverSettings()
        private set

    fun update(newSettings: VocalRemoverSettings) {
        val normalized = newSettings.copy(
            strength = newSettings.strength.coerceIn(0f, 1f)
        )
        current = normalized
        _settings.value = normalized
    }

    fun toggle(): VocalRemoverSettings {
        val next = current.copy(enabled = !current.enabled)
        update(next)
        return next
    }

    fun setEnabled(enabled: Boolean): VocalRemoverSettings {
        val next = current.copy(enabled = enabled)
        update(next)
        return next
    }

    fun setMode(mode: VocalRemoverMode): VocalRemoverSettings {
        val next = current.copy(
            enabled = true,
            mode = mode,
            strength = mode.defaultStrength
        )
        update(next)
        return next
    }

    fun setStrength(strength: Float): VocalRemoverSettings {
        val clamped = strength.coerceIn(0f, 1f)
        val inferredMode = when {
            clamped <= 0.62f -> VocalRemoverMode.GUIDE_VOCAL
            clamped >= 0.96f -> VocalRemoverMode.ULTRA_CUT
            else -> VocalRemoverMode.STANDARD_CUT
        }
        val next = current.copy(
            enabled = true,
            strength = clamped,
            mode = inferredMode
        )
        update(next)
        return next
    }
}

/**
 * Real-time 64-bit Biquad IIR Studio Equalizer + Sub-Bass Shelf + Mid-Side Stereo Virtualizer
 * + Phase-Coherent 4th-Order Linkwitz-Riley (LR4, 24 dB/oct) 3-Band Adaptive Karaoke Vocal Separator:
 *   1. Band 1 (<135 Hz): Mono-anchored bass/kick preservation (+warm punch)
 *   2. Band 2 (135 Hz – 7.8 kHz): Adaptive L/R channel balance alignment + real-time stereo
 *      phase-coherence center vocal cancellation (up to -44 dB) + formant reverb ducker in ULTRA_CUT
 *   3. Band 3 (>7.8 kHz): Center sibilance taming while preserving crisp stereo cymbal/air shimmer
 * Works identically on every Android device, Bluetooth speaker, and playback deck with zero latency.
 */
@UnstableApi
class AuraEqualizerAudioProcessor : BaseAudioProcessor() {

    private class BiquadFilter {
        var b0 = 1.0
        var b1 = 0.0
        var b2 = 0.0
        var a1 = 0.0
        var a2 = 0.0

        private var z1L = 0.0
        private var z2L = 0.0
        private var z1R = 0.0
        private var z2R = 0.0
        private var z1 = DoubleArray(8)
        private var z2 = DoubleArray(8)

        fun ensureChannels(channels: Int) {
            if (z1.size < channels) {
                z1 = DoubleArray(channels)
                z2 = DoubleArray(channels)
            }
        }

        fun resetState() {
            z1L = 0.0
            z2L = 0.0
            z1R = 0.0
            z2R = 0.0
            z1.fill(0.0)
            z2.fill(0.0)
        }

        fun setPeaking(sampleRate: Double, freqHz: Double, q: Double, gainDb: Double) {
            if (kotlin.math.abs(gainDb) < 0.05) {
                setPassthrough()
                return
            }
            val safeFreq = freqHz.coerceIn(20.0, sampleRate * 0.45)
            val a = 10.0.pow(gainDb / 40.0)
            val w0 = 2.0 * PI * safeFreq / sampleRate
            val cosW0 = cos(w0)
            val alpha = sin(w0) / (2.0 * q)

            val rawB0 = 1.0 + alpha * a
            val rawB1 = -2.0 * cosW0
            val rawB2 = 1.0 - alpha * a
            val rawA0 = 1.0 + alpha / a
            val rawA1 = -2.0 * cosW0
            val rawA2 = 1.0 - alpha / a

            b0 = rawB0 / rawA0
            b1 = rawB1 / rawA0
            b2 = rawB2 / rawA0
            a1 = rawA1 / rawA0
            a2 = rawA2 / rawA0
        }

        fun setLowShelf(sampleRate: Double, freqHz: Double, slope: Double, gainDb: Double) {
            if (kotlin.math.abs(gainDb) < 0.05) {
                setPassthrough()
                return
            }
            val safeFreq = freqHz.coerceIn(20.0, sampleRate * 0.45)
            val a = 10.0.pow(gainDb / 40.0)
            val w0 = 2.0 * PI * safeFreq / sampleRate
            val cosW0 = cos(w0)
            val sinW0 = sin(w0)
            val alpha = sinW0 / 2.0 * sqrt((a + 1.0 / a) * (1.0 / slope - 1.0) + 2.0)
            val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha

            val rawB0 = a * ((a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha)
            val rawB1 = 2.0 * a * ((a - 1.0) - (a + 1.0) * cosW0)
            val rawB2 = a * ((a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha)
            val rawA0 = (a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha
            val rawA1 = -2.0 * ((a - 1.0) + (a + 1.0) * cosW0)
            val rawA2 = (a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha

            b0 = rawB0 / rawA0
            b1 = rawB1 / rawA0
            b2 = rawB2 / rawA0
            a1 = rawA1 / rawA0
            a2 = rawA2 / rawA0
        }

        fun setHighShelf(sampleRate: Double, freqHz: Double, slope: Double, gainDb: Double) {
            if (kotlin.math.abs(gainDb) < 0.05) {
                setPassthrough()
                return
            }
            val safeFreq = freqHz.coerceIn(20.0, sampleRate * 0.45)
            val a = 10.0.pow(gainDb / 40.0)
            val w0 = 2.0 * PI * safeFreq / sampleRate
            val cosW0 = cos(w0)
            val sinW0 = sin(w0)
            val alpha = sinW0 / 2.0 * sqrt((a + 1.0 / a) * (1.0 / slope - 1.0) + 2.0)
            val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha

            val rawB0 = a * ((a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha)
            val rawB1 = -2.0 * a * ((a - 1.0) + (a + 1.0) * cosW0)
            val rawB2 = a * ((a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha)
            val rawA0 = (a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha
            val rawA1 = 2.0 * ((a - 1.0) - (a + 1.0) * cosW0)
            val rawA2 = (a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha

            b0 = rawB0 / rawA0
            b1 = rawB1 / rawA0
            b2 = rawB2 / rawA0
            a1 = rawA1 / rawA0
            a2 = rawA2 / rawA0
        }

        fun setLowPass(sampleRate: Double, freqHz: Double, q: Double = 0.70710678) {
            val safeFreq = freqHz.coerceIn(30.0, sampleRate * 0.45)
            val w0 = 2.0 * PI * safeFreq / sampleRate
            val cosW0 = cos(w0)
            val alpha = sin(w0) / (2.0 * q)

            val rawB0 = (1.0 - cosW0) * 0.5
            val rawB1 = 1.0 - cosW0
            val rawB2 = (1.0 - cosW0) * 0.5
            val rawA0 = 1.0 + alpha
            val rawA1 = -2.0 * cosW0
            val rawA2 = 1.0 - alpha

            b0 = rawB0 / rawA0
            b1 = rawB1 / rawA0
            b2 = rawB2 / rawA0
            a1 = rawA1 / rawA0
            a2 = rawA2 / rawA0
        }

        fun setHighPass(sampleRate: Double, freqHz: Double, q: Double = 0.70710678) {
            val safeFreq = freqHz.coerceIn(30.0, sampleRate * 0.45)
            val w0 = 2.0 * PI * safeFreq / sampleRate
            val cosW0 = cos(w0)
            val alpha = sin(w0) / (2.0 * q)

            val rawB0 = (1.0 + cosW0) * 0.5
            val rawB1 = -(1.0 + cosW0)
            val rawB2 = (1.0 + cosW0) * 0.5
            val rawA0 = 1.0 + alpha
            val rawA1 = -2.0 * cosW0
            val rawA2 = 1.0 - alpha

            b0 = rawB0 / rawA0
            b1 = rawB1 / rawA0
            b2 = rawB2 / rawA0
            a1 = rawA1 / rawA0
            a2 = rawA2 / rawA0
        }

        private fun setPassthrough() {
            b0 = 1.0; b1 = 0.0; b2 = 0.0; a1 = 0.0; a2 = 0.0
        }

        fun processL(input: Double): Double {
            val out = b0 * input + z1L
            z1L = b1 * input - a1 * out + z2L
            z2L = b2 * input - a2 * out
            return out
        }

        fun processR(input: Double): Double {
            val out = b0 * input + z1R
            z1R = b1 * input - a1 * out + z2R
            z2R = b2 * input - a2 * out
            return out
        }

        fun process(input: Double, channel: Int): Double {
            val out = b0 * input + z1[channel]
            z1[channel] = b1 * input - a1 * out + z2[channel]
            z2[channel] = b2 * input - a2 * out
            return out
        }
    }

    // 5 main EQ bands + 1 dedicated sub-bass boost shelf
    private val bandFilters = Array(5) { BiquadFilter() }
    private val subBassFilter = BiquadFilter()

    // Phase-Coherent 4th-Order Linkwitz-Riley (LR4) 3-Band Stereo Crossovers (L=0, R=1)
    // Low/Mid split at 135 Hz (2 cascaded Butterworth stages each -> 24 dB/oct, zero phase dip)
    private val lr4LowPass135Stage1 = BiquadFilter()
    private val lr4LowPass135Stage2 = BiquadFilter()
    private val lr4HighPass135Stage1 = BiquadFilter()
    private val lr4HighPass135Stage2 = BiquadFilter()

    // Mid/Air split at 7.8 kHz (2 cascaded Butterworth stages each -> 24 dB/oct)
    private val lr4LowPass7800Stage1 = BiquadFilter()
    private val lr4LowPass7800Stage2 = BiquadFilter()
    private val lr4HighPass7800Stage1 = BiquadFilter()
    private val lr4HighPass7800Stage2 = BiquadFilter()

    // Vocal-Formant Reverb Ducker filters on residual Side signal (for ULTRA_CUT mode)
    private val sideFormantDuckerLow = BiquadFilter()  // ~950 Hz vocal body reverb
    private val sideFormantDuckerHigh = BiquadFilter() // ~2750 Hz vocal presence reverb

    // Real-time adaptive tracking state for vocal separator
    private var smoothedVocalStrength = 0.0
    private var envEnergyL = 1e-6
    private var envEnergyR = 1e-6
    private var cachedInvSqrtRatio = 1.0
    private var cachedSqrtRatio = 1.0
    private var smoothDot = 0.0
    private var smoothBandEnergy = 1e-6

    // v2.9 Studio DSP buffers (pre-allocated circular delay lines — zero GC in audio thread)
    private val delayMask = 4095 // 4096 samples (~85ms at 48kHz)
    private val chorusBufL = DoubleArray(delayMask + 1)
    private val chorusBufR = DoubleArray(delayMask + 1)
    private val flangerBufL = DoubleArray(delayMask + 1)
    private val flangerBufR = DoubleArray(delayMask + 1)
    private var delayWritePos = 0
    private var chorusPhase = 0.0
    private var flangerPhase = 0.0
    private val crossfeedLowPass = BiquadFilter()
    private var nightModeEnvelope = 0.05
    private var soundCheckRmsSq = 0.04
    private var soundCheckGain = 1.0

    private val aiLosslessUpscaler = AiLosslessUpscalerDsp()
    private val upscalerOut = DoubleArray(2)

    private var appliedSettings: EqualizerSettings? = null
    private var sampleRateHz = 44100.0
    private var channelCount = 2
    private var preampLinear = 1.0

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        return if (inputAudioFormat.encoding == C.ENCODING_PCM_16BIT && inputAudioFormat.channelCount > 0) {
            sampleRateHz = inputAudioFormat.sampleRate.toDouble().coerceAtLeast(8000.0)
            channelCount = inputAudioFormat.channelCount
            bandFilters.forEach { it.ensureChannels(channelCount) }
            subBassFilter.ensureChannels(channelCount)

            val stereoChannels = channelCount.coerceAtLeast(2)
            lr4LowPass135Stage1.ensureChannels(stereoChannels)
            lr4LowPass135Stage2.ensureChannels(stereoChannels)
            lr4HighPass135Stage1.ensureChannels(stereoChannels)
            lr4HighPass135Stage2.ensureChannels(stereoChannels)
            lr4LowPass7800Stage1.ensureChannels(stereoChannels)
            lr4LowPass7800Stage2.ensureChannels(stereoChannels)
            lr4HighPass7800Stage1.ensureChannels(stereoChannels)
            lr4HighPass7800Stage2.ensureChannels(stereoChannels)
            sideFormantDuckerLow.ensureChannels(1)
            sideFormantDuckerHigh.ensureChannels(1)
            crossfeedLowPass.ensureChannels(stereoChannels)

            // Configure exact 4th-order Linkwitz-Riley (2x Butterworth Q=0.70710678) crossovers
            lr4LowPass135Stage1.setLowPass(sampleRateHz, freqHz = 135.0, q = 0.70710678)
            lr4LowPass135Stage2.setLowPass(sampleRateHz, freqHz = 135.0, q = 0.70710678)
            lr4HighPass135Stage1.setHighPass(sampleRateHz, freqHz = 135.0, q = 0.70710678)
            lr4HighPass135Stage2.setHighPass(sampleRateHz, freqHz = 135.0, q = 0.70710678)

            lr4LowPass7800Stage1.setLowPass(sampleRateHz, freqHz = 7800.0, q = 0.70710678)
            lr4LowPass7800Stage2.setLowPass(sampleRateHz, freqHz = 7800.0, q = 0.70710678)
            lr4HighPass7800Stage1.setHighPass(sampleRateHz, freqHz = 7800.0, q = 0.70710678)
            lr4HighPass7800Stage2.setHighPass(sampleRateHz, freqHz = 7800.0, q = 0.70710678)

            // Formant notches for stereo vocal reverb suppression in ULTRA_CUT
            sideFormantDuckerLow.setPeaking(sampleRateHz, freqHz = 950.0, q = 1.15, gainDb = -6.0)
            sideFormantDuckerHigh.setPeaking(sampleRateHz, freqHz = 2750.0, q = 1.25, gainDb = -7.0)

            // Natural Bauer-style headphone crossfeed low-pass (<700 Hz)
            crossfeedLowPass.setLowPass(sampleRateHz, freqHz = 700.0, q = 0.70710678)

            // Configure real-time 64-bit AI Lossless Audio Upscaler DSP
            aiLosslessUpscaler.configure(sampleRateHz)

            appliedSettings = null
            inputAudioFormat
        } else {
            AudioProcessor.AudioFormat.NOT_SET
        }
    }

    private fun refreshCoefficientsIfNeeded(settings: EqualizerSettings) {
        if (appliedSettings == settings) return
        appliedSettings = settings

        val gains = settings.bandGainsDb
        val freqs = EqualizerSettings.BAND_FREQUENCIES_HZ

        // Band 0: 60Hz Low Shelf
        bandFilters[0].setLowShelf(sampleRateHz, freqs[0].toDouble(), slope = 0.85, gainDb = gains[0].toDouble())
        // Bands 1..3: Peaking EQ
        bandFilters[1].setPeaking(sampleRateHz, freqs[1].toDouble(), q = 1.15, gainDb = gains[1].toDouble())
        bandFilters[2].setPeaking(sampleRateHz, freqs[2].toDouble(), q = 1.15, gainDb = gains[2].toDouble())
        bandFilters[3].setPeaking(sampleRateHz, freqs[3].toDouble(), q = 1.15, gainDb = gains[3].toDouble())
        // Band 4: 14kHz High Shelf
        bandFilters[4].setHighShelf(sampleRateHz, freqs[4].toDouble(), slope = 0.85, gainDb = gains[4].toDouble())

        // Dedicated Sub-Bass Boost shelf at 85Hz (up to +9 dB warm punch)
        subBassFilter.setLowShelf(sampleRateHz, 85.0, slope = 0.75, gainDb = (settings.bassBoost * 9.0).toDouble())

        // Preamp gain + slight automatic headroom compensation when heavy boosts are active
        val peakBoostDb = (gains.maxOrNull() ?: 0f).coerceAtLeast(0f) + settings.bassBoost * 6f
        val autoHeadroomDb = if (peakBoostDb > 4f) -(peakBoostDb - 4f) * 0.25f else 0f
        preampLinear = 10.0.pow((settings.preampDb + autoHeadroomDb).toDouble() / 20.0)
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining <= 0) return

        val dspReady = AuraDspLifecycleGate.isPlaybackReady
        val eqSettings = if (dspReady) AuraEqualizerBus.current else EqualizerSettings()
        val vocalSettings = if (dspReady) KaraokeVocalRemoverBus.current else VocalRemoverSettings()
        val losslessSettings = if (dspReady) AiLosslessUpscalerBus.current else AiLosslessUpscalerSettings(enabled = false)
        val targetVocalStrength = if (vocalSettings.enabled) vocalSettings.strength.toDouble().coerceIn(0.0, 1.0) else 0.0
        val vocalMode = vocalSettings.mode
        val vocalRemoverActive = targetVocalStrength > 0.005 || smoothedVocalStrength > 0.005
        val losslessActive = losslessSettings.enabled || aiLosslessUpscaler.smoothedMix > 0.0005

        val outputBuffer = replaceOutputBuffer(remaining)

        if (!eqSettings.enabled && !vocalRemoverActive && !losslessActive) {
            outputBuffer.put(inputBuffer)
            outputBuffer.flip()
            return
        }

        if (eqSettings.enabled) {
            refreshCoefficientsIfNeeded(eqSettings)
        }

        val channels = channelCount.coerceAtLeast(1)
        val stereoWidth = if (eqSettings.enabled) 1.0 + (eqSettings.virtualizer.toDouble() * 0.75) else 1.0
        val hasAdvancedFx = eqSettings.soundCheck || (eqSettings.enabled && (
            eqSettings.monoAudio ||
                kotlin.math.abs(eqSettings.stereoBalance) > 0.01f ||
                eqSettings.headphoneCrossfeed ||
                eqSettings.nightMode ||
                eqSettings.chorusDepth > 0.01f ||
                eqSettings.flangerDepth > 0.01f ||
                eqSettings.distortionDrive > 0.01f
            ))
        val useStereoPipeline = channels == 2 && (
            vocalRemoverActive ||
                losslessActive ||
                (eqSettings.enabled && eqSettings.virtualizer > 0.01f) ||
                hasAdvancedFx
            )
        val frameSizeBytes = channels * 2
        val totalFrames = remaining / frameSizeBytes
        val basePos = inputBuffer.position()
        val smoothCoeff = 0.0035 // ~6ms click-free fade on toggle

        if (useStereoPipeline) {
            val isUltraCut = vocalMode == VocalRemoverMode.ULTRA_CUT
            val isGuideVocal = vocalMode == VocalRemoverMode.GUIDE_VOCAL
            val eqEnabled = eqSettings.enabled
            val hasBassBoost = eqEnabled && eqSettings.bassBoost > 0.01f
            val hasVirtualizer = eqEnabled && eqSettings.virtualizer > 0.01f
            val chorusDepth = if (eqEnabled) eqSettings.chorusDepth.toDouble() else 0.0
            val flangerDepth = if (eqEnabled) eqSettings.flangerDepth.toDouble() else 0.0
            val distortionDrive = if (eqEnabled) eqSettings.distortionDrive.toDouble() else 0.0
            val crossfeedOn = eqEnabled && eqSettings.headphoneCrossfeed
            val nightModeOn = eqEnabled && eqSettings.nightMode
            val soundCheckOn = eqSettings.soundCheck
            val monoOn = eqEnabled && eqSettings.monoAudio
            val balance = if (eqEnabled) eqSettings.stereoBalance.toDouble() else 0.0
            val leftBalGain = if (balance > 0.0) (1.0 - balance).coerceIn(0.0, 1.0) else 1.0
            val rightBalGain = if (balance < 0.0) (1.0 + balance).coerceIn(0.0, 1.0) else 1.0
            val chorusLfoStep = 2.0 * PI * 0.85 / sampleRateHz
            val flangerLfoStep = 2.0 * PI * 0.35 / sampleRateHz
            val chorusBaseSamples = sampleRateHz * 0.018
            val chorusModSamples = sampleRateHz * 0.0045
            val flangerBaseSamples = sampleRateHz * 0.0024
            val flangerModSamples = sampleRateHz * 0.0017
            val distGain = 1.0 + distortionDrive * 5.2
            val distNorm = if (distortionDrive > 0.01) 1.0 / tanh(distGain) else 1.0
            var invSqrtRatio = cachedInvSqrtRatio
            var sqrtRatio = cachedSqrtRatio

            for (frame in 0 until totalFrames) {
                val offset = basePos + (frame shl 2)
                var left = inputBuffer.getShort(offset).toDouble() * (1.0 / 32768.0)
                var right = inputBuffer.getShort(offset + 2).toDouble() * (1.0 / 32768.0)

                // 1) Phase-Coherent LR4 3-Band Adaptive Karaoke Vocal Separator
                if (vocalRemoverActive) {
                    smoothedVocalStrength += (targetVocalStrength - smoothedVocalStrength) * smoothCoeff
                    val s = smoothedVocalStrength
                    if (s > 0.001) {
                        // Band 1 (<135 Hz): 4th-order LR4 Low-Pass (punchy kick & bass anchor)
                        val lowL = lr4LowPass135Stage2.processL(lr4LowPass135Stage1.processL(left))
                        val lowR = lr4LowPass135Stage2.processR(lr4LowPass135Stage1.processR(right))

                        // Above 135 Hz: 4th-order LR4 High-Pass
                        val hiMidL = lr4HighPass135Stage2.processL(lr4HighPass135Stage1.processL(left))
                        val hiMidR = lr4HighPass135Stage2.processR(lr4HighPass135Stage1.processR(right))

                        // Band 2 (135 Hz – 7.8 kHz): Lead vocal core + backing instruments
                        val vocL = lr4LowPass7800Stage2.processL(lr4LowPass7800Stage1.processL(hiMidL))
                        val vocR = lr4LowPass7800Stage2.processR(lr4LowPass7800Stage1.processR(hiMidR))

                        // Band 3 (>7.8 kHz): Cymbal shimmer & vocal sibilance
                        val airL = lr4HighPass7800Stage2.processL(lr4HighPass7800Stage1.processL(hiMidL))
                        val airR = lr4HighPass7800Stage2.processR(lr4HighPass7800Stage1.processR(hiMidR))

                        // Adaptive L/R gain alignment updated at 32-frame block rate (~0.67ms) — 32x fewer sqrt() calls!
                        envEnergyL += (vocL * vocL - envEnergyL) * 0.00045
                        envEnergyR += (vocR * vocR - envEnergyR) * 0.00045
                        if ((frame and 31) == 0) {
                            val ratio = sqrt((envEnergyL + 1e-8) / (envEnergyR + 1e-8)).coerceIn(0.76, 1.32)
                            sqrtRatio = sqrt(ratio)
                            invSqrtRatio = 1.0 / sqrtRatio
                        }
                        val balL = vocL * invSqrtRatio
                        val balR = vocR * sqrtRatio

                        // Real-time stereo phase-coherence detector (high when center lead vocal dominates)
                        val instDot = balL * balR
                        val instEnergy = 0.5 * (balL * balL + balR * balR) + 1e-8
                        val dotCoeff = if (instDot > smoothDot) 0.022 else 0.0028
                        smoothDot += (instDot - smoothDot) * dotCoeff
                        smoothBandEnergy += (instEnergy - smoothBandEnergy) * 0.006
                        val coherence = (smoothDot / (smoothBandEnergy + 1e-8)).coerceIn(0.0, 1.0)

                        // Center/Side split on aligned vocal band
                        val vMid = 0.5 * (balL + balR)
                        var vSide = 0.5 * (balL - balR)

                        // Adaptive deep center attenuation (up to -44 dB in ULTRA_CUT)
                        val effectiveCenterCut = when {
                            isUltraCut -> (0.935 + 0.059 * coherence) * s
                            isGuideVocal -> (0.54 + 0.14 * coherence) * s
                            else -> (0.88 + 0.108 * coherence) * s
                        }.coerceIn(0.0, 0.994)

                        val outVMid = vMid * (1.0 - effectiveCenterCut)

                        // Formant Reverb Ducker on residual Side channel when lead vocal is singing
                        if (isUltraCut || (coherence > 0.35 && s > 0.72)) {
                            val duckedSide = sideFormantDuckerHigh.processL(
                                sideFormantDuckerLow.processL(vSide)
                            )
                            val reverbDuckBlend = if (isUltraCut) {
                                (coherence * s * 0.88).coerceIn(0.0, 0.88)
                            } else {
                                ((coherence - 0.35) * s * 0.42).coerceIn(0.0, 0.35)
                            }
                            vSide = vSide * (1.0 - reverbDuckBlend) + duckedSide * reverbDuckBlend
                        }

                        // Dynamic makeup gain so backing instruments stay lush & full
                        val sideMakeup = 1.0 + (if (isUltraCut) 0.58 else 0.48) * s
                        val outVSide = vSide * sideMakeup
                        val outVocL = outVMid + outVSide
                        val outVocR = outVMid - outVSide

                        // Band 3 (>7.8 kHz): tame center vocal sibilance ("s", "ch") while keeping stereo air
                        val airMid = 0.5 * (airL + airR)
                        val airSide = 0.5 * (airL - airR)
                        val airCut = (if (isUltraCut) 0.68 else 0.48) * s
                        val outAirMid = airMid * (1.0 - airCut)
                        val outAirSide = airSide * (1.0 + 0.28 * s)
                        val outAirL = outAirMid + outAirSide
                        val outAirR = outAirMid - outAirSide

                        // Band 1 (<135 Hz): warm bass/kick anchor (mostly mono-centered so never cancelled)
                        val bassBoostFactor = 1.0 + 0.22 * s
                        val outLowL = lowL * bassBoostFactor
                        val outLowR = lowR * bassBoostFactor

                        // Reconstruct 3 phase-coherent bands
                        left = outLowL + outVocL + outAirL
                        right = outLowR + outVocR + outAirR
                    }
                } else {
                    smoothedVocalStrength = 0.0
                }

                // 2) Optional 5-Band Studio Equalizer, Virtualizer & v2.9 Studio Effects
                if (eqEnabled) {
                    left *= preampLinear
                    right *= preampLinear

                    left = bandFilters[0].processL(left)
                    right = bandFilters[0].processR(right)
                    left = bandFilters[1].processL(left)
                    right = bandFilters[1].processR(right)
                    left = bandFilters[2].processL(left)
                    right = bandFilters[2].processR(right)
                    left = bandFilters[3].processL(left)
                    right = bandFilters[3].processR(right)
                    left = bandFilters[4].processL(left)
                    right = bandFilters[4].processR(right)

                    if (hasBassBoost) {
                        left = subBassFilter.processL(left)
                        right = subBassFilter.processR(right)
                    }

                    if (hasVirtualizer) {
                        val mid = 0.5 * (left + right)
                        val side = 0.5 * (left - right) * stereoWidth
                        left = mid + side
                        right = mid - side
                    }

                    // 2a) Stereo Chorus (modulated ~18ms delay, L/R quadrature LFO)
                    if (chorusDepth > 0.01) {
                        chorusBufL[delayWritePos] = left
                        chorusBufR[delayWritePos] = right
                        val dL = (chorusBaseSamples + sin(chorusPhase) * chorusModSamples).toInt()
                        val dR = (chorusBaseSamples + cos(chorusPhase) * chorusModSamples).toInt()
                        val wetL = chorusBufL[(delayWritePos - dL) and delayMask]
                        val wetR = chorusBufR[(delayWritePos - dR) and delayMask]
                        val mix = chorusDepth * 0.45
                        left = left * (1.0 - mix * 0.35) + wetL * mix
                        right = right * (1.0 - mix * 0.35) + wetR * mix
                        chorusPhase += chorusLfoStep
                        if (chorusPhase >= 2.0 * PI) chorusPhase -= 2.0 * PI
                    }

                    // 2b) Stereo Flanger (short modulated sweep ~1-4ms with subtle feedback)
                    if (flangerDepth > 0.01) {
                        val dF = (flangerBaseSamples + sin(flangerPhase) * flangerModSamples).toInt().coerceAtLeast(1)
                        val delayedL = flangerBufL[(delayWritePos - dF) and delayMask]
                        val delayedR = flangerBufR[(delayWritePos - dF) and delayMask]
                        flangerBufL[delayWritePos] = (left + delayedL * 0.32).coerceIn(-1.5, 1.5)
                        flangerBufR[delayWritePos] = (right + delayedR * 0.32).coerceIn(-1.5, 1.5)
                        val mix = flangerDepth * 0.48
                        left = left * (1.0 - mix * 0.35) + delayedL * mix
                        right = right * (1.0 - mix * 0.35) + delayedR * mix
                        flangerPhase += flangerLfoStep
                        if (flangerPhase >= 2.0 * PI) flangerPhase -= 2.0 * PI
                    }

                    if (chorusDepth > 0.01 || flangerDepth > 0.01) {
                        delayWritePos = (delayWritePos + 1) and delayMask
                    }

                    // 2c) Warm Tube Distortion (soft tanh saturation)
                    if (distortionDrive > 0.01) {
                        val satL = tanh(left * distGain) * distNorm
                        val satR = tanh(right * distGain) * distNorm
                        left = left * (1.0 - distortionDrive) + satL * distortionDrive
                        right = right * (1.0 - distortionDrive) + satR * distortionDrive
                    }

                    // 2d) Headphone Crossfeed (natural Bauer-style low-frequency cross-bleed)
                    if (crossfeedOn) {
                        val lowCrossL = crossfeedLowPass.processL(left)
                        val lowCrossR = crossfeedLowPass.processR(right)
                        left = left * 0.86 + lowCrossR * 0.22
                        right = right * 0.86 + lowCrossL * 0.22
                    }

                    // 2e) Night Mode (smooth dynamic range compression for late-night clarity)
                    if (nightModeOn) {
                        val peak = maxOf(kotlin.math.abs(left), kotlin.math.abs(right))
                        val coeff = if (peak > nightModeEnvelope) 0.018 else 0.0006
                        nightModeEnvelope += (peak - nightModeEnvelope) * coeff
                        val env = nightModeEnvelope.coerceAtLeast(0.02)
                        val threshold = 0.26
                        val gain = if (env > threshold) {
                            val compressed = threshold + (env - threshold) * 0.25
                            (compressed / env) * 1.32
                        } else {
                            1.32
                        }
                        left *= gain
                        right *= gain
                    }

                    // 2e.2) Sound Check (automatic RMS loudness normalization, target ~-14 dBFS)
                    if (soundCheckOn) {
                        val energy = 0.5 * (left * left + right * right)
                        val rmsCoeff = if (energy > soundCheckRmsSq) 0.0012 else 0.00018
                        soundCheckRmsSq += (energy - soundCheckRmsSq) * rmsCoeff
                        val rms = kotlin.math.sqrt(soundCheckRmsSq.coerceAtLeast(1e-5))
                        // Only adapt gain on audible content (avoid boosting silence/noise floor)
                        val targetGain = if (rms > 0.015) {
                            (0.20 / rms).coerceIn(0.45, 1.85)
                        } else {
                            1.0
                        }
                        soundCheckGain += (targetGain - soundCheckGain) * 0.0008
                        left *= soundCheckGain
                        right *= soundCheckGain
                    }

                    // 2f) Mono Audio downmix
                    if (monoOn) {
                        val mono = 0.5 * (left + right)
                        left = mono
                        right = mono
                    }

                    // 2g) L/R Stereo Balance
                    if (balance != 0.0) {
                        left *= leftBalGain
                        right *= rightBalGain
                    }
                }

                // 3) Real-Time 64-bit AI Lossless Audio Upscaler (Harmonic Restoration + Transient + TPDF Dither)
                if (losslessActive) {
                    aiLosslessUpscaler.processStereoFrame(left, right, losslessSettings, upscalerOut)
                    left = upscalerOut[0]
                    right = upscalerOut[1]
                }

                outputBuffer.putShort(softLimitToShort(left))
                outputBuffer.putShort(softLimitToShort(right))
            }
            cachedInvSqrtRatio = invSqrtRatio
            cachedSqrtRatio = sqrtRatio
        } else {
            val totalSamples = remaining / 2
            var ch = 0
            for (i in 0 until totalSamples) {
                var sample = inputBuffer.getShort(basePos + i * 2).toDouble() * (1.0 / 32768.0)
                if (eqSettings.enabled) {
                    sample *= preampLinear
                    for (b in 0 until 5) {
                        sample = bandFilters[b].process(sample, ch)
                    }
                    if (eqSettings.bassBoost > 0.01f) {
                        sample = subBassFilter.process(sample, ch)
                    }
                }
                outputBuffer.putShort(softLimitToShort(sample))
                ch = (ch + 1) % channels
            }
        }

        inputBuffer.position(basePos + remaining)
        outputBuffer.flip()
    }

    private fun softLimitToShort(sample: Double): Short {
        val absS = if (sample >= 0.0) sample else -sample
        val limited = if (absS > 0.90) {
            val excess = absS - 0.90
            val compressed = 0.90 + (0.095 * excess) / (0.095 + excess)
            if (sample >= 0.0) compressed else -compressed
        } else {
            sample
        }
        return (limited * 32767.0).toInt().coerceIn(-32768, 32767).toShort()
    }

    override fun onFlush() {
        bandFilters.forEach { it.resetState() }
        subBassFilter.resetState()
        lr4LowPass135Stage1.resetState()
        lr4LowPass135Stage2.resetState()
        lr4HighPass135Stage1.resetState()
        lr4HighPass135Stage2.resetState()
        lr4LowPass7800Stage1.resetState()
        lr4LowPass7800Stage2.resetState()
        lr4HighPass7800Stage1.resetState()
        lr4HighPass7800Stage2.resetState()
        sideFormantDuckerLow.resetState()
        sideFormantDuckerHigh.resetState()
        crossfeedLowPass.resetState()
        aiLosslessUpscaler.reset()
        chorusBufL.fill(0.0)
        chorusBufR.fill(0.0)
        flangerBufL.fill(0.0)
        flangerBufR.fill(0.0)
        delayWritePos = 0
        chorusPhase = 0.0
        flangerPhase = 0.0
        nightModeEnvelope = 0.05
        soundCheckRmsSq = 0.04
        soundCheckGain = 1.0
        envEnergyL = 1e-6
        envEnergyR = 1e-6
        cachedInvSqrtRatio = 1.0
        cachedSqrtRatio = 1.0
        smoothDot = 0.0
        smoothBandEnergy = 1e-6
    }

    override fun onReset() {
        onFlush()
        appliedSettings = null
        smoothedVocalStrength = 0.0
    }
}
