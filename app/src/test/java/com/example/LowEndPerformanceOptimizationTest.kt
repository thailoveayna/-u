package com.example

import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import androidx.annotation.OptIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppPreferences
import com.example.data.DemoCatalog
import com.example.data.VisualEffectsPrefs
import com.example.player.AudioSpectrumBus
import com.example.player.AudioSpectrumFrame
import com.example.player.ResonanceAudioProcessor
import com.example.ui.components.ArtworkPaletteCache
import com.example.ui.components.ArtworkUrlResolver
import com.example.ui.components.ChristmasSnowfallOverlay
import com.example.ui.components.GlassSurface
import com.example.ui.components.LocalLiquidGlassEnabled
import com.example.ui.components.TrackArtwork
import com.example.ui.components.liquidBackdropGlass
import com.example.ui.components.liquidBackdropSource
import com.example.ui.components.rememberLiquidBackdropState
import com.example.ui.theme.AuraChampagne
import com.example.ui.theme.AuraMusicTheme
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.nio.ByteBuffer
import java.nio.ByteOrder

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LowEndPerformanceOptimizationTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun lowEndDeviceDetectionEvaluatesAllFourHardwareSignals() {
        // High-end Android 13+ flagship: not low-RAM, >256MB memoryClass, API >= 33, >4 cores
        assertFalse(
            AppPreferences.evaluateLowEndDevice(
                isLowRamDevice = false,
                memoryClassMb = 512,
                sdkInt = Build.VERSION_CODES.TIRAMISU,
                cpuCores = 8
            )
        )
        // Signal 1: ActivityManager.isLowRamDevice == true
        assertTrue(
            AppPreferences.evaluateLowEndDevice(
                isLowRamDevice = true,
                memoryClassMb = 512,
                sdkInt = Build.VERSION_CODES.UPSIDE_DOWN_CAKE,
                cpuCores = 8
            )
        )
        // Signal 2: memoryClass <= 256
        assertTrue(
            AppPreferences.evaluateLowEndDevice(
                isLowRamDevice = false,
                memoryClassMb = 256,
                sdkInt = Build.VERSION_CODES.UPSIDE_DOWN_CAKE,
                cpuCores = 8
            )
        )
        // Signal 3: SDK < TIRAMISU (API 33)
        assertTrue(
            AppPreferences.evaluateLowEndDevice(
                isLowRamDevice = false,
                memoryClassMb = 512,
                sdkInt = Build.VERSION_CODES.S_V2,
                cpuCores = 8
            )
        )
        // Signal 4: CPU cores <= 4
        assertTrue(
            AppPreferences.evaluateLowEndDevice(
                isLowRamDevice = false,
                memoryClassMb = 512,
                sdkInt = Build.VERSION_CODES.UPSIDE_DOWN_CAKE,
                cpuCores = 4
            )
        )
    }

    @Test
    fun visualEffectsDefaultSnowfallOffAndPreserveExplicitLiquidGlassUserChoice() {
        val defaultPrefs = VisualEffectsPrefs()
        assertFalse("Snowfall particles must default to false", defaultPrefs.snowfallEnabled)
        assertFalse("Liquid glass static default must be false", defaultPrefs.liquidGlassEnabled)

        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("aura_app_prefs", Context.MODE_PRIVATE).edit().clear().commit()

        val fresh = AppPreferences(context)
        assertFalse("Fresh install must default snowfallEnabled to false", fresh.visualEffects.value.snowfallEnabled)
        assertEquals(
            "Fresh install liquidGlassEnabled must default to !isLowEndDevice",
            !fresh.isLowEndDevice,
            fresh.visualEffects.value.liquidGlassEnabled
        )

        // User explicitly turns Liquid Glass ON -> persisted across cold restart
        fresh.setLiquidGlassEnabled(true)
        assertTrue(AppPreferences(context).visualEffects.value.liquidGlassEnabled)

        // User explicitly turns Liquid Glass OFF -> persisted across cold restart
        fresh.setLiquidGlassEnabled(false)
        assertFalse(AppPreferences(context).visualEffects.value.liquidGlassEnabled)
    }

    @OptIn(UnstableApi::class)
    @Test
    fun audioSpectrumProcessorSkipsAnalysisWithoutCollectorsOrOnLowEndDevices() {
        AudioSpectrumBus.reset()
        AudioSpectrumBus.isVisualizerObserved = false
        AudioSpectrumBus.isLowEndDevice = false
        while (AudioSpectrumBus.hasActiveCollectors) {
            AudioSpectrumBus.unregisterCollector()
        }

        val processor = ResonanceAudioProcessor()
        processor.configure(AudioProcessor.AudioFormat(44_100, 2, C.ENCODING_PCM_16BIT))
        processor.flush()

        fun buildLoudPcmBuffer(): ByteBuffer {
            val buf = ByteBuffer.allocateDirect(4096).order(ByteOrder.LITTLE_ENDIAN)
            for (i in 0 until 2048) {
                buf.putShort(if (i % 2 == 0) 20_000 else -20_000)
            }
            buf.flip()
            return buf
        }

        val originalLowEnd = AudioSpectrumBus.isLowEndDevice
        try {
            // 1. Zero active collectors -> processor must skip analysis completely
            org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(100))
            assertFalse(AudioSpectrumBus.shouldAnalyze)
            processor.queueInput(buildLoudPcmBuffer())
            assertEquals(0f, AudioSpectrumBus.spectrum.value.level, 0.0001f)

            // 2. Low-end device with active collector -> still bypassed
            AudioSpectrumBus.isLowEndDevice = true
            AudioSpectrumBus.registerCollector()
            assertTrue(AudioSpectrumBus.hasActiveCollectors)
            assertFalse(AudioSpectrumBus.shouldAnalyze)
            org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(100))
            processor.queueInput(buildLoudPcmBuffer())
            assertEquals(0f, AudioSpectrumBus.spectrum.value.level, 0.0001f)

            // 3. Capable device with active collector -> analyzes PCM
            AudioSpectrumBus.isLowEndDevice = false
            assertTrue(AudioSpectrumBus.shouldAnalyze)
            org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(100))
            processor.queueInput(buildLoudPcmBuffer())
            assertTrue("Active collector on capable device should receive audio level", AudioSpectrumBus.spectrum.value.level > 0f)

            // 4. Unregistering last collector resets spectrum back to SILENT
            AudioSpectrumBus.unregisterCollector()
            assertFalse(AudioSpectrumBus.hasActiveCollectors)
            assertFalse(AudioSpectrumBus.shouldAnalyze)
            assertSame(AudioSpectrumFrame.SILENT, AudioSpectrumBus.spectrum.value)
        } finally {
            while (AudioSpectrumBus.hasActiveCollectors) {
                AudioSpectrumBus.unregisterCollector()
            }
            AudioSpectrumBus.isVisualizerObserved = false
            AudioSpectrumBus.isLowEndDevice = originalLowEnd
            AudioSpectrumBus.reset()
        }
    }

    @Test
    fun artworkResolverSkipsTrimFor16x9ListThumbnailsAndPaletteCacheDeduplicatesWork() = runTest {
        assertFalse(
            "16:9 hq720 list thumbnail should keep hardware bitmaps enabled",
            ArtworkUrlResolver.needsLetterboxTrimCheck("https://i.ytimg.com/vi/dQw4w9WgXcQ/hq720.jpg", isHero = false)
        )
        assertFalse(
            "16:9 maxresdefault list thumbnail should keep hardware bitmaps enabled",
            ArtworkUrlResolver.needsLetterboxTrimCheck("https://i.ytimg.com/vi/dQw4w9WgXcQ/maxresdefault.jpg", isHero = false)
        )
        assertTrue(
            "4:3 hqdefault thumbnail should still trim letterbox bars",
            ArtworkUrlResolver.needsLetterboxTrimCheck("https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg", isHero = false)
        )
        assertTrue(
            "Hero YouTube artwork should still check letterbox bars",
            ArtworkUrlResolver.needsLetterboxTrimCheck("https://i.ytimg.com/vi/dQw4w9WgXcQ/hq720.jpg", isHero = true)
        )

        ArtworkPaletteCache.clear()
        val bmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(android.graphics.Color.rgb(30, 215, 96))
        val first = ArtworkPaletteCache.extractFromBitmap("track_cache_key", bmp)
        val cached = ArtworkPaletteCache.getCached("track_cache_key")
        assertNotNull(cached)
        assertSame(first, cached)
        bmp.recycle()
    }

    @Test
    fun liquidGlassOffPathAndNoOpSnowfallAndTrackArtworkRenderCleanly() {
        val sampleTrack = DemoCatalog.tracks.first()
        composeRule.setContent {
            AuraMusicTheme(accentColor = AuraChampagne) {
                CompositionLocalProvider(LocalLiquidGlassEnabled provides false) {
                    val backdropState = rememberLiquidBackdropState()
                    Box(modifier = Modifier.liquidBackdropSource(backdropState)) {
                        GlassSurface(modifier = Modifier.testTag("flat_glass_surface")) {
                            Box(
                                modifier = Modifier
                                    .size(100.dp)
                                    .liquidBackdropGlass()
                                    .testTag("flat_backdrop_glass")
                            ) {
                                Text("Flat Mode")
                            }
                        }
                        TrackArtwork(
                            track = sampleTrack,
                            size = 56.dp,
                            enableCrossfade = false,
                            modifier = Modifier.testTag("list_track_artwork")
                        )
                        ChristmasSnowfallOverlay(
                            visible = true,
                            modifier = Modifier.testTag("noop_snowfall")
                        )
                    }
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("flat_glass_surface").assertIsDisplayed()
        composeRule.onNodeWithTag("flat_backdrop_glass").assertIsDisplayed()
        composeRule.onNodeWithTag("list_track_artwork").assertIsDisplayed()
        composeRule.onNodeWithTag("noop_snowfall").assertDoesNotExist()
    }
}
