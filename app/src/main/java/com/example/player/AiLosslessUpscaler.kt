package com.example.player

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Hi-Res DSP Audio Enhancer profiles (64-bit float internal processing targeting 24-bit/96–192kHz
 * mastering clarity). Actual hardware output depth/sample rate depends on source stream,
 * Android AudioTrack mixer/resampler, and connected DAC/Bluetooth codec.
 */
enum class AiLosslessMode(
    val badgeSpec: String,
    val harmonicDrive: Double,
    val transientBoost: Double,
    val airShelfDb: Double,
    val subClarityDb: Double,
    val presenceDb: Double,
    val stageAirWidth: Double
) {
    STUDIO_LOSSLESS(
        badgeSpec = "24-bit/96kHz",
        harmonicDrive = 0.44,
        transientBoost = 0.30,
        airShelfDb = 2.4,
        subClarityDb = 1.1,
        presenceDb = 0.5,
        stageAirWidth = 1.12
    ),
    HI_RES_MASTER(
        badgeSpec = "24-bit/192kHz",
        harmonicDrive = 0.64,
        transientBoost = 0.44,
        airShelfDb = 3.5,
        subClarityDb = 1.8,
        presenceDb = 0.8,
        stageAirWidth = 1.20
    ),
    VOCAL_CRYSTAL(
        badgeSpec = "Vocal · 24/96",
        harmonicDrive = 0.36,
        transientBoost = 0.24,
        airShelfDb = 2.0,
        subClarityDb = 0.7,
        presenceDb = 1.7,
        stageAirWidth = 1.09
    );

    companion object {
        fun fromName(raw: String?): AiLosslessMode {
            return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: STUDIO_LOSSLESS
        }
    }
}

data class AiLosslessUpscalerSettings(
    val enabled: Boolean = true,
    val mode: AiLosslessMode = AiLosslessMode.STUDIO_LOSSLESS
)

/**
 * Zero-latency in-process state bus shared across AuraPlaybackService, crossfade decks,
 * and preview players so toggling AI Lossless Upscale applies instantaneously without rebuffering.
 */
object AiLosslessUpscalerBus {
    private val _settings = MutableStateFlow(AiLosslessUpscalerSettings())
    val settings: StateFlow<AiLosslessUpscalerSettings> = _settings.asStateFlow()

    @Volatile
    var current: AiLosslessUpscalerSettings = AiLosslessUpscalerSettings()
        private set

    fun update(newSettings: AiLosslessUpscalerSettings) {
        current = newSettings
        _settings.value = newSettings
    }

    fun setEnabled(enabled: Boolean): AiLosslessUpscalerSettings {
        val next = current.copy(enabled = enabled)
        update(next)
        return next
    }

    fun setMode(mode: AiLosslessMode): AiLosslessUpscalerSettings {
        val next = current.copy(enabled = true, mode = mode)
        update(next)
        return next
    }
}

/**
 * Real-time 64-bit floating-point AI Lossless Audio Upscaler DSP:
 *  1. Adaptive Spectral Roll-off Detector: continuously compares >10 kHz air energy against
 *     upper-mid energy to detect lossy AAC/Opus/MP3 brickwall compression and scale restoration
 *     dynamically (stronger on 128 kbps lossy streams, gentle on native lossless/bright masters).
 *  2. Psychoacoustic Harmonic Bandwidth Extension (10–20+ kHz): extracts surviving 4.5–9 kHz
 *     upper-mid harmonics, generates natural 2nd/3rd-order studio overtones, and high-pass filters
 *     above 10.2 kHz so only clean ultra-high air & cymbal shimmer are reconstructed.
 *  3. Micro-Transient Attack Restorer: dual fast/slow envelope follower restores percussive
 *     and vocal-attack crispness smeared by lossy MDCT quantization.
 *  4. Mid-Side High-Frequency Soundstage Clarifier + Studio Sub-Bass Tightening.
 *  5. Studio TPDF (Triangular PDF) Dither before 16-bit PCM quantization.
 *
 * Zero heap allocations per audio frame. Thread-confined to a single AudioProcessor instance.
 */
class AiLosslessUpscalerDsp {

    private class StereoBiquad {
        var b0 = 1.0
        var b1 = 0.0
        var b2 = 0.0
        var a1 = 0.0
        var a2 = 0.0

        private var z1L = 0.0
        private var z2L = 0.0
        private var z1R = 0.0
        private var z2R = 0.0

        fun reset() {
            z1L = 0.0; z2L = 0.0; z1R = 0.0; z2R = 0.0
        }

        fun setPassthrough() {
            b0 = 1.0; b1 = 0.0; b2 = 0.0; a1 = 0.0; a2 = 0.0
        }

        fun setBandPass(sampleRate: Double, freqHz: Double, q: Double) {
            val safeFreq = freqHz.coerceIn(40.0, sampleRate * 0.45)
            val w0 = 2.0 * PI * safeFreq / sampleRate
            val cosW0 = cos(w0)
            val alpha = sin(w0) / (2.0 * q)
            val rawA0 = 1.0 + alpha
            b0 = alpha / rawA0
            b1 = 0.0
            b2 = -alpha / rawA0
            a1 = (-2.0 * cosW0) / rawA0
            a2 = (1.0 - alpha) / rawA0
        }

        fun setHighPass(sampleRate: Double, freqHz: Double, q: Double = 0.70710678) {
            val safeFreq = freqHz.coerceIn(40.0, sampleRate * 0.46)
            val w0 = 2.0 * PI * safeFreq / sampleRate
            val cosW0 = cos(w0)
            val alpha = sin(w0) / (2.0 * q)
            val rawA0 = 1.0 + alpha
            b0 = ((1.0 + cosW0) * 0.5) / rawA0
            b1 = (-(1.0 + cosW0)) / rawA0
            b2 = ((1.0 + cosW0) * 0.5) / rawA0
            a1 = (-2.0 * cosW0) / rawA0
            a2 = (1.0 - alpha) / rawA0
        }

        fun setHighShelf(sampleRate: Double, freqHz: Double, slope: Double, gainDb: Double) {
            if (abs(gainDb) < 0.05) {
                setPassthrough()
                return
            }
            val safeFreq = freqHz.coerceIn(200.0, sampleRate * 0.46)
            val a = 10.0.pow(gainDb / 40.0)
            val w0 = 2.0 * PI * safeFreq / sampleRate
            val cosW0 = cos(w0)
            val sinW0 = sin(w0)
            val alpha = sinW0 * 0.5 * sqrt((a + 1.0 / a) * (1.0 / slope - 1.0) + 2.0)
            val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
            val rawA0 = (a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha
            b0 = (a * ((a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha)) / rawA0
            b1 = (-2.0 * a * ((a - 1.0) + (a + 1.0) * cosW0)) / rawA0
            b2 = (a * ((a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha)) / rawA0
            a1 = (2.0 * ((a - 1.0) - (a + 1.0) * cosW0)) / rawA0
            a2 = ((a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha) / rawA0
        }

        fun setLowShelf(sampleRate: Double, freqHz: Double, slope: Double, gainDb: Double) {
            if (abs(gainDb) < 0.05) {
                setPassthrough()
                return
            }
            val safeFreq = freqHz.coerceIn(20.0, sampleRate * 0.45)
            val a = 10.0.pow(gainDb / 40.0)
            val w0 = 2.0 * PI * safeFreq / sampleRate
            val cosW0 = cos(w0)
            val sinW0 = sin(w0)
            val alpha = sinW0 * 0.5 * sqrt((a + 1.0 / a) * (1.0 / slope - 1.0) + 2.0)
            val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
            val rawA0 = (a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha
            b0 = (a * ((a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha)) / rawA0
            b1 = (2.0 * a * ((a - 1.0) - (a + 1.0) * cosW0)) / rawA0
            b2 = (a * ((a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha)) / rawA0
            a1 = (-2.0 * ((a - 1.0) + (a + 1.0) * cosW0)) / rawA0
            a2 = ((a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha) / rawA0
        }

        fun setPeaking(sampleRate: Double, freqHz: Double, q: Double, gainDb: Double) {
            if (abs(gainDb) < 0.05) {
                setPassthrough()
                return
            }
            val safeFreq = freqHz.coerceIn(40.0, sampleRate * 0.45)
            val a = 10.0.pow(gainDb / 40.0)
            val w0 = 2.0 * PI * safeFreq / sampleRate
            val cosW0 = cos(w0)
            val alpha = sin(w0) / (2.0 * q)
            val rawA0 = 1.0 + alpha / a
            b0 = (1.0 + alpha * a) / rawA0
            b1 = (-2.0 * cosW0) / rawA0
            b2 = (1.0 - alpha * a) / rawA0
            a1 = (-2.0 * cosW0) / rawA0
            a2 = (1.0 - alpha / a) / rawA0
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
    }

    private val upperMidBandpass = StereoBiquad()
    private val airHighPass = StereoBiquad()
    private val synthAirHighPass = StereoBiquad()
    private val studioAirShelf = StereoBiquad()
    private val presencePeak = StereoBiquad()
    private val subTightShelf = StereoBiquad()
    private val sideAirHighPass = StereoBiquad()

    private var sampleRateHz = 44100.0
    private var configuredMode: AiLosslessMode? = null

    // Click-free engagement ramp
    var smoothedMix: Double = 0.0
        private set

    // Adaptive spectral roll-off detector state (AI lossy compression estimator)
    private var midEnergyEnv = 1e-5
    private var airEnergyEnv = 1e-6
    private var adaptiveRestoreScale = 1.0
    private var frameCounter = 0

    // Micro-transient envelope followers
    private var fastEnv = 0.02
    private var slowEnv = 0.02

    // Fast deterministic xorshift64 PRNG for studio TPDF dither
    private var prngState = 0x9E3779B97F4A7C15UL.toLong()

    fun configure(sampleRate: Double) {
        sampleRateHz = sampleRate.coerceAtLeast(8000.0)
        // Upper-mid harmonic seed band (5.2 kHz center, captures surviving harmonics before lossy roll-off)
        upperMidBandpass.setBandPass(sampleRateHz, freqHz = 5200.0, q = 0.85)
        // High-frequency energy probe (>10 kHz) for adaptive lossy roll-off detection
        airHighPass.setHighPass(sampleRateHz, freqHz = 10_000.0)
        // Ultra-clean air isolation filter for newly synthesized overtones (>10.4 kHz)
        synthAirHighPass.setHighPass(sampleRateHz, freqHz = 10_400.0)
        // Side-channel air clarifier (>2.8 kHz) keeps bass mono-anchored while opening upper stereo image
        sideAirHighPass.setHighPass(sampleRateHz, freqHz = 2800.0)
        configuredMode = null
    }

    private fun refreshModeFiltersIfNeeded(mode: AiLosslessMode) {
        if (configuredMode == mode) return
        configuredMode = mode
        studioAirShelf.setHighShelf(sampleRateHz, freqHz = 12_500.0, slope = 0.82, gainDb = mode.airShelfDb)
        presencePeak.setPeaking(sampleRateHz, freqHz = 3200.0, q = 1.15, gainDb = mode.presenceDb)
        subTightShelf.setLowShelf(sampleRateHz, freqHz = 68.0, slope = 0.78, gainDb = mode.subClarityDb)
    }

    /**
     * Processes one stereo sample pair in 64-bit precision and writes `[outLeft, outRight]`
     * into [outPair] (zero heap allocation).
     */
    fun processStereoFrame(
        inLeft: Double,
        inRight: Double,
        settings: AiLosslessUpscalerSettings,
        outPair: DoubleArray
    ) {
        val targetMix = if (settings.enabled) 1.0 else 0.0
        smoothedMix += (targetMix - smoothedMix) * 0.0035
        val mix = smoothedMix
        if (mix <= 0.0005 || (abs(inLeft) < 1e-7 && abs(inRight) < 1e-7 && fastEnv < 1e-5)) {
            outPair[0] = inLeft
            outPair[1] = inRight
            return
        }

        val mode = settings.mode
        refreshModeFiltersIfNeeded(mode)

        // 1) Extract upper-mid seed & real-time high-frequency probe
        val seedL = upperMidBandpass.processL(inLeft)
        val seedR = upperMidBandpass.processR(inRight)
        val airProbeL = airHighPass.processL(inLeft)
        val airProbeR = airHighPass.processR(inRight)

        // Adaptive AI lossy roll-off estimator updated every 32 frames (~0.7ms)
        val instMidE = 0.5 * (seedL * seedL + seedR * seedR)
        val instAirE = 0.5 * (airProbeL * airProbeL + airProbeR * airProbeR)
        midEnergyEnv += (instMidE - midEnergyEnv) * 0.0018
        airEnergyEnv += (instAirE - airEnergyEnv) * 0.0018
        if ((frameCounter++ and 31) == 0) {
            val ratio = (airEnergyEnv + 1e-8) / (midEnergyEnv + 1e-7)
            // Low ratio (<0.12) indicates lossy high-frequency roll-off -> stronger restoration (up to 1.32x)
            // High ratio (>0.45) indicates already-bright/native lossless master -> gentle touch (down to 0.42x)
            val targetScale = (1.35 - ratio * 2.1).coerceIn(0.42, 1.32)
            adaptiveRestoreScale += (targetScale - adaptiveRestoreScale) * 0.15
        }

        // 2) Psychoacoustic Harmonic Bandwidth Extension (generates natural 2nd + 3rd order overtones;
        //    synthAirHighPass strips all DC & low-end so only clean >10.4 kHz studio air remains)
        val drive = 1.65 + mode.harmonicDrive * 1.4
        val rawHarmL = (seedL * seedL) * 0.55 + seedL * abs(seedL) * 0.45 + (tanh(seedL * drive) - seedL) * 0.35
        val rawHarmR = (seedR * seedR) * 0.55 + seedR * abs(seedR) * 0.45 + (tanh(seedR * drive) - seedR) * 0.35
        val cleanAirL = synthAirHighPass.processL(rawHarmL)
        val cleanAirR = synthAirHighPass.processR(rawHarmR)
        val harmGain = mode.harmonicDrive * 0.34 * adaptiveRestoreScale

        var wetL = inLeft + cleanAirL * harmGain
        var wetR = inRight + cleanAirR * harmGain

        // 3) Micro-Transient Attack Restorer (recovers drum/pluck/vocal crispness smeared by lossy MDCT)
        val peak = maxOf(abs(inLeft), abs(inRight))
        fastEnv += (peak - fastEnv) * (if (peak > fastEnv) 0.045 else 0.008)
        slowEnv += (peak - slowEnv) * 0.0014
        val transientDelta = (fastEnv - slowEnv).coerceAtLeast(0.0)
        val transientGain = (1.0 + transientDelta * mode.transientBoost * 1.45).coerceAtMost(1.24)
        wetL *= transientGain
        wetR *= transientGain

        // 4) Studio Air Shelf + Vocal Presence + Sub-Bass Tightening
        wetL = studioAirShelf.processL(wetL)
        wetR = studioAirShelf.processR(wetR)
        wetL = presencePeak.processL(wetL)
        wetR = presencePeak.processR(wetR)
        wetL = subTightShelf.processL(wetL)
        wetR = subTightShelf.processR(wetR)

        // 5) High-Frequency Mid-Side Soundstage Clarifier (bass stays mono-centered, air opens up)
        val mid = 0.5 * (wetL + wetR)
        val side = 0.5 * (wetL - wetR)
        val sideAir = sideAirHighPass.processL(side)
        val enhancedSide = side + sideAir * (mode.stageAirWidth - 1.0)
        wetL = mid + enhancedSide
        wetR = mid - enhancedSide

        // 6) Studio TPDF Dither (±0.5 LSB at 16-bit output scale = 1/65536) for silky low-level detail
        val ditherL = nextTpdfDither() * (0.5 / 32768.0)
        val ditherR = nextTpdfDither() * (0.5 / 32768.0)

        outPair[0] = inLeft * (1.0 - mix) + (wetL + ditherL) * mix
        outPair[1] = inRight * (1.0 - mix) + (wetR + ditherR) * mix
    }

    private fun nextTpdfDither(): Double {
        val r1 = nextUniformMinusOneToOne()
        val r2 = nextUniformMinusOneToOne()
        return 0.5 * (r1 + r2)
    }

    private fun nextUniformMinusOneToOne(): Double {
        var x = prngState
        x = x xor (x shl 13)
        x = x xor (x ushr 7)
        x = x xor (x shl 17)
        prngState = x
        // Map top 24 bits to [-1.0, 1.0]
        val bits = (x ushr 40).toInt() and 0xFFFFFF
        return (bits.toDouble() / 8388608.0) - 1.0
    }

    fun reset() {
        upperMidBandpass.reset()
        airHighPass.reset()
        synthAirHighPass.reset()
        studioAirShelf.reset()
        presencePeak.reset()
        subTightShelf.reset()
        sideAirHighPass.reset()
        midEnergyEnv = 1e-5
        airEnergyEnv = 1e-6
        adaptiveRestoreScale = 1.0
        fastEnv = 0.02
        slowEnv = 0.02
        frameCounter = 0
    }
}
