package com.example

import com.example.player.AiLosslessMode
import com.example.player.AiLosslessUpscalerBus
import com.example.player.AiLosslessUpscalerDsp
import com.example.player.AiLosslessUpscalerSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

class AiLosslessUpscalerTest {

    @Test
    fun disabledUpscalerPassesAudioThroughUnchanged() {
        val dsp = AiLosslessUpscalerDsp()
        dsp.configure(48_000.0)
        val out = DoubleArray(2)
        val off = AiLosslessUpscalerSettings(enabled = false, mode = AiLosslessMode.STUDIO_LOSSLESS)

        for (i in 0 until 256) {
            val l = sin(2.0 * PI * 1000.0 * i / 48_000.0) * 0.4
            val r = cos(2.0 * PI * 1000.0 * i / 48_000.0) * 0.4
            dsp.processStereoFrame(l, r, off, out)
            assertEquals(l, out[0], 1e-9)
            assertEquals(r, out[1], 1e-9)
        }
    }

    @Test
    fun enabledUpscalerSynthesizesHighFrequencyHarmonicsFromBandLimitedSignal() {
        val sampleRate = 48_000.0
        val dsp = AiLosslessUpscalerDsp()
        dsp.configure(sampleRate)
        val settings = AiLosslessUpscalerSettings(enabled = true, mode = AiLosslessMode.STUDIO_LOSSLESS)
        val out = DoubleArray(2)

        // Feed 4096 frames of pure 5.2 kHz stereo tone (simulating lossy track with 0 energy at 10.4+ kHz)
        var maxAbs = 0.0
        val processedL = DoubleArray(4096)
        for (i in 0 until 4096) {
            val t = i / sampleRate
            val l = sin(2.0 * PI * 5200.0 * t) * 0.35
            val r = sin(2.0 * PI * 5200.0 * t + 0.3) * 0.35
            dsp.processStereoFrame(l, r, settings, out)
            assertFalse("Left sample must be finite", out[0].isNaN() || out[0].isInfinite())
            assertFalse("Right sample must be finite", out[1].isNaN() || out[1].isInfinite())
            processedL[i] = out[0]
            maxAbs = maxOf(maxAbs, abs(out[0]), abs(out[1]))
        }

        // Measure synthesized 2nd harmonic energy at 10.4 kHz (using DFT projection on steady-state tail)
        var real = 0.0
        var imag = 0.0
        val start = 2048
        val count = 2048
        for (i in start until start + count) {
            val angle = 2.0 * PI * 10_400.0 * i / sampleRate
            real += processedL[i] * cos(angle)
            imag -= processedL[i] * sin(angle)
        }
        val harmonicMag = kotlin.math.sqrt(real * real + imag * imag) / count

        assertTrue(
            "Expected synthesized 10.4 kHz harmonic overtone energy > 1e-4, got $harmonicMag",
            harmonicMag > 1e-4
        )
        assertTrue("Output peak should stay safely below clipping, got $maxAbs", maxAbs < 1.2)
    }

    @Test
    fun hiResMasterSynthesizesStrongerHarmonicsThanStudioLossless() {
        val sampleRate = 48_000.0

        fun measure10400Hz(mode: AiLosslessMode): Double {
            val dsp = AiLosslessUpscalerDsp()
            dsp.configure(sampleRate)
            val settings = AiLosslessUpscalerSettings(enabled = true, mode = mode)
            val out = DoubleArray(2)
            var real = 0.0
            var imag = 0.0
            for (i in 0 until 4096) {
                val l = sin(2.0 * PI * 5200.0 * i / sampleRate) * 0.35
                dsp.processStereoFrame(l, l, settings, out)
                if (i >= 2048) {
                    val angle = 2.0 * PI * 10_400.0 * i / sampleRate
                    real += out[0] * cos(angle)
                    imag -= out[0] * sin(angle)
                }
            }
            return kotlin.math.sqrt(real * real + imag * imag) / 2048.0
        }

        val studioMag = measure10400Hz(AiLosslessMode.STUDIO_LOSSLESS)
        val hiResMag = measure10400Hz(AiLosslessMode.HI_RES_MASTER)
        assertTrue(
            "HI_RES_MASTER ($hiResMag) should synthesize stronger upper harmonics than STUDIO_LOSSLESS ($studioMag)",
            hiResMag > studioMag
        )
    }

    @Test
    fun busUpdatesModeAndEnabledStateImmediately() {
        AiLosslessUpscalerBus.setEnabled(false)
        assertFalse(AiLosslessUpscalerBus.current.enabled)

        AiLosslessUpscalerBus.setMode(AiLosslessMode.HI_RES_MASTER)
        assertTrue(AiLosslessUpscalerBus.current.enabled)
        assertEquals(AiLosslessMode.HI_RES_MASTER, AiLosslessUpscalerBus.current.mode)
        assertEquals("24-bit · 192 kHz", AiLosslessUpscalerBus.current.mode.badgeSpec)

        // Restore default
        AiLosslessUpscalerBus.update(AiLosslessUpscalerSettings(enabled = true, mode = AiLosslessMode.STUDIO_LOSSLESS))
    }
}
