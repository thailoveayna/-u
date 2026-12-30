package com.example

import android.media.AudioManager
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import com.example.data.YouTubeMusicService
import com.example.model.AudioQuality
import com.example.player.AuraAudioFocusHandler
import com.example.player.AuraMediaCache
import com.example.player.AuraPlayerController
import com.example.player.PlaybackProgress
import com.example.player.PlayerState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.EOFException
import java.io.IOException
import java.net.SocketTimeoutException

/**
 * Pure JVM unit tests (no Robolectric SDK download needed) verifying AudioFocus hardening,
 * LoadControl tuning, adaptive quality step-down, error classifiers, and 3-tier PlayerState defaults.
 */
@OptIn(UnstableApi::class)
class AudioFocusAndRecoveryUnitTest {

    @Test
    fun loadControlTuningConstantsMeetResilientLowRamRequirements() {
        assertTrue(AuraMediaCache.LOAD_MIN_BUFFER_MS in 45_000..60_000)
        assertTrue(AuraMediaCache.LOAD_MAX_BUFFER_MS in 90_000..120_000)
        assertTrue(AuraMediaCache.LOAD_LOW_RAM_MAX_BUFFER_MS in 90_000..120_000)
        assertTrue(AuraMediaCache.LOAD_BUFFER_FOR_PLAYBACK_MS in 1_200..1_500)
        assertEquals(2_500, AuraMediaCache.LOAD_BUFFER_AFTER_REBUFFER_MS)
        assertEquals(30_000, AuraMediaCache.LOAD_BACK_BUFFER_MS)
        assertTrue(AuraMediaCache.TARGET_BUFFER_BYTES_LOW_RAM < AuraMediaCache.TARGET_BUFFER_BYTES_STANDARD)
    }

    @Test
    fun adaptiveStepDownQualityDegradesSmoothlyWithoutCrashing() {
        assertEquals(AudioQuality.MEDIUM, YouTubeMusicService.stepDownQuality(AudioQuality.HIGH))
        assertEquals(AudioQuality.DATA_SAVER, YouTubeMusicService.stepDownQuality(AudioQuality.MEDIUM))
        assertEquals(AudioQuality.DATA_SAVER, YouTubeMusicService.stepDownQuality(AudioQuality.DATA_SAVER))
    }

    @Test
    fun errorClassifiersDetectExpiredCodesAndExtractHttpStatusFromNestedCauses() {
        listOf(403, 404, 410, 416).forEach { code ->
            assertTrue("Expected $code to be classified as expired/forbidden", AuraPlayerController.isExpiredOrForbiddenHttpCode(code))
            val nested = RuntimeException("wrapper", IOException("CDN returned HTTP $code for segment"))
            assertEquals(code, AuraPlayerController.extractHttpStatusCode(nested))
        }
        assertFalse(AuraPlayerController.isExpiredOrForbiddenHttpCode(200))
        assertFalse(AuraPlayerController.isExpiredOrForbiddenHttpCode(503))
        assertEquals(503, AuraPlayerController.extractHttpStatusCode(IOException("HTTP 503 Service Unavailable")))
        assertEquals(null, AuraPlayerController.extractHttpStatusCode(SocketTimeoutException("read timed out")))
        assertEquals(null, AuraPlayerController.extractHttpStatusCode(EOFException("premature EOF")))
    }

    @Test
    fun playerStateAndPlaybackProgressExposeBackwardCompatibleThreeTierDefaults() {
        val state = PlayerState()
        assertTrue(state.userQueue.isEmpty())
        assertTrue(state.contextQueue.isEmpty())
        assertEquals("", state.contextName)
        assertTrue(state.queue.isEmpty())
        assertEquals(-1, state.currentIndex)

        val progress = PlaybackProgress(positionMs = 12_345L, durationMs = 200_000L, bufferedPositionMs = 95_000L)
        assertEquals(12_345L, progress.positionMs)
        assertEquals(200_000L, progress.durationMs)
        assertEquals(95_000L, progress.bufferedPositionMs)
    }

    @Test
    fun audioFocusHandlerEnforcesDuckTransientAutoResumePermanentLossAndNoisyDisconnect() {
        var playing = true
        var volume = 1.0f
        var requestResult = AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        var abandonCalls = 0

        val handler = AuraAudioFocusHandler(
            isPlayingOrReady = { playing },
            getVolume = { volume },
            setVolume = { volume = it },
            pausePlayback = { playing = false },
            resumePlayback = { playing = true },
            requestPlatformAudioFocus = { requestResult },
            abandonPlatformAudioFocus = { abandonCalls++ }
        )

        // Acquire focus cleanly
        assertTrue(handler.requestFocusForPlayback())
        assertTrue(handler.hasAudioFocus)

        // Duck on notifications / navigation prompt without pausing
        handler.onAudioFocusChange(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK)
        assertTrue(playing)
        assertTrue(handler.isDucked)
        assertEquals(AuraAudioFocusHandler.DUCK_VOLUME, volume, 0.001f)

        // Restore volume cleanly on gain
        handler.onAudioFocusChange(AudioManager.AUDIOFOCUS_GAIN)
        assertFalse(handler.isDucked)
        assertEquals(1.0f, volume, 0.001f)

        // Transient loss while playing -> pauses and resumes on gain
        handler.onAudioFocusChange(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)
        assertFalse(playing)
        assertTrue(handler.resumeOnFocusGain)
        handler.onAudioFocusChange(AudioManager.AUDIOFOCUS_GAIN)
        assertTrue(playing)
        assertFalse(handler.resumeOnFocusGain)

        // Transient loss while already paused -> NEVER auto-resumes
        playing = false
        handler.onAudioFocusChange(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)
        assertFalse(handler.resumeOnFocusGain)
        handler.onAudioFocusChange(AudioManager.AUDIOFOCUS_GAIN)
        assertFalse(playing)

        // User pauses during transient loss -> cancels pending auto-resume
        playing = true
        handler.onAudioFocusChange(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)
        assertTrue(handler.resumeOnFocusGain)
        handler.onUserPausedOrStopped(abandonFocus = true)
        assertFalse(handler.resumeOnFocusGain)
        handler.onAudioFocusChange(AudioManager.AUDIOFOCUS_GAIN)
        assertFalse(playing)

        // Permanent loss -> pauses, abandons, NEVER auto-resumes
        playing = true
        assertTrue(handler.requestFocusForPlayback())
        val abandonsBefore = abandonCalls
        handler.onAudioFocusChange(AudioManager.AUDIOFOCUS_LOSS)
        assertFalse(playing)
        assertFalse(handler.hasAudioFocus)
        assertFalse(handler.resumeOnFocusGain)
        assertTrue(abandonCalls > abandonsBefore)
        handler.onAudioFocusChange(AudioManager.AUDIOFOCUS_GAIN)
        assertFalse(playing)

        // Delayed focus request waits until AUDIOFOCUS_GAIN
        requestResult = AudioManager.AUDIOFOCUS_REQUEST_DELAYED
        playing = false
        assertFalse(handler.requestFocusForPlayback())
        assertTrue(handler.resumeOnFocusGain)
        handler.onAudioFocusChange(AudioManager.AUDIOFOCUS_GAIN)
        assertTrue(playing)
        assertFalse(handler.resumeOnFocusGain)

        // ACTION_AUDIO_BECOMING_NOISY pauses and clears pending resume
        handler.onAudioBecomingNoisy()
        assertFalse(playing)
        assertFalse(handler.resumeOnFocusGain)
    }
}
