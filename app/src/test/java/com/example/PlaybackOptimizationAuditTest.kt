package com.example

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import com.example.data.YouTubeMusicService
import com.example.model.AudioQuality
import com.example.player.AuraMediaCache
import com.example.player.AuraPlayerController
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.net.SocketTimeoutException

@OptIn(UnstableApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PlaybackOptimizationAuditTest {

    @Test
    fun loadControlThresholdsAndSharedOkHttpPoolAreTunedForFastStartAndZeroUnderruns() {
        assertTrue(AuraMediaCache.LOAD_BUFFER_FOR_PLAYBACK_MS in 1_200..1_500)
        assertTrue(AuraMediaCache.LOAD_BUFFER_AFTER_REBUFFER_MS in 2_000..3_000)
        assertTrue(AuraMediaCache.LOAD_MIN_BUFFER_MS in 45_000..60_000)
        assertTrue(AuraMediaCache.LOAD_MAX_BUFFER_MS in 90_000..120_000)
        assertTrue(AuraMediaCache.LOAD_LOW_RAM_MAX_BUFFER_MS in 90_000..120_000)
        assertEquals(30_000, AuraMediaCache.LOAD_BACK_BUFFER_MS)
        assertEquals(512L * 1024L, AuraMediaCache.HEAD_PRECACHE_BYTES)

        val loadControl = AuraMediaCache.buildFastLoadControl()
        assertNotNull(loadControl)
        assertSame(
            "API and streaming OkHttp clients must share a single connection pool",
            AuraMediaCache.sharedOkHttpClient.connectionPool,
            AuraMediaCache.streamingOkHttpClient.connectionPool
        )
    }

    @Test
    fun coldStartPersistedGoogleVideoUrlsInferMatchingInnerTubeUserAgent() {
        val vrUrl = "https://rr2---sn-42u-i5oe.googlevideo.com/videoplayback?expire=1999999999&c=ANDROID_VR&itag=251"
        val iosUrl = "https://rr4---sn-42u-i5oe.googlevideo.com/videoplayback?expire=1999999999&c=IOS&itag=140"
        val testSuiteUrl = "https://rr1---sn-42u-i5oe.googlevideo.com/videoplayback?expire=1999999999&c=ANDROID_TESTSUITE&itag=140"

        assertTrue(AuraMediaCache.resolveUserAgentFor(vrUrl).contains("youtube.vr.oculus"))
        assertTrue(AuraMediaCache.resolveUserAgentFor(iosUrl).contains("com.google.ios.youtube"))
        assertTrue(AuraMediaCache.resolveUserAgentFor(testSuiteUrl).contains("com.google.android.youtube/1.9"))
    }

    @Test
    fun pickRankedAudioStreamsRejectsVideoSurroundAndDubbedTracksWhileSelectingOptimalAudioOnly() {
        val service = YouTubeMusicService()
        val streams = JSONArray().apply {
            // 1. Muxed 720p video stream (must NEVER be selected for audio)
            put(
                JSONObject()
                    .put("itag", 22)
                    .put("url", "https://cdn.example.com/video720p.mp4")
                    .put("mimeType", "video/mp4; codecs=\"avc1.64001F, mp4a.40.2\"")
                    .put("width", 1280)
                    .put("height", 720)
                    .put("bitrate", 1_800_000)
            )
            // 2. Bloated 5.1 surround audio stream (384 kbps, 6 channels — must be rejected)
            put(
                JSONObject()
                    .put("itag", 258)
                    .put("url", "https://cdn.example.com/surround51.m4a")
                    .put("mimeType", "audio/mp4; codecs=\"mp4a.40.2\"")
                    .put("audioChannels", 6)
                    .put("bitrate", 384_000)
            )
            // 3. Foreign AI-dubbed non-default audio track (must be ignored when original default exists)
            put(
                JSONObject()
                    .put("itag", 251)
                    .put("url", "https://cdn.example.com/dubbed_es.webm")
                    .put("mimeType", "audio/webm; codecs=\"opus\"")
                    .put("audioChannels", 2)
                    .put("bitrate", 160_000)
                    .put("audioTrack", JSONObject().put("audioIsDefault", false))
            )
            // 4. Clean original stereo Opus 160 kbps (ideal HIGH choice)
            put(
                JSONObject()
                    .put("itag", 251)
                    .put("url", "https://cdn.example.com/original_opus160.webm")
                    .put("mimeType", "audio/webm; codecs=\"opus\"")
                    .put("audioChannels", 2)
                    .put("bitrate", 158_000)
                    .put("audioTrack", JSONObject().put("audioIsDefault", true))
            )
            // 5. Clean original stereo M4A 128 kbps (ideal MEDIUM choice & #2 HIGH fallback)
            put(
                JSONObject()
                    .put("itag", 140)
                    .put("url", "https://cdn.example.com/original_m4a128.m4a")
                    .put("mimeType", "audio/mp4; codecs=\"mp4a.40.2\"")
                    .put("audioChannels", 2)
                    .put("bitrate", 129_000)
                    .put("audioTrack", JSONObject().put("audioIsDefault", true))
            )
            // 6. Clean stereo Opus 58 kbps (ideal DATA_SAVER choice)
            put(
                JSONObject()
                    .put("itag", 250)
                    .put("url", "https://cdn.example.com/original_opus58.webm")
                    .put("mimeType", "audio/webm; codecs=\"opus\"")
                    .put("audioChannels", 2)
                    .put("bitrate", 58_000)
                    .put("audioTrack", JSONObject().put("audioIsDefault", true))
            )
        }

        val highRanked = service.pickRankedAudioStreams(
            streams = streams,
            baseUrl = "https://www.youtube.com",
            quality = AudioQuality.HIGH,
            urlKey = "url",
            mimeKey = "mimeType",
            formatKey = "audioQuality",
            bitrateKey = "bitrate"
        )
        assertEquals("https://cdn.example.com/original_opus160.webm", highRanked.first())
        assertTrue(highRanked.none { it.contains("video720p") })
        assertTrue(highRanked.none { it.contains("surround51") })
        assertTrue(highRanked.none { it.contains("dubbed_es") })

        val mediumRanked = service.pickRankedAudioStreams(
            streams = streams,
            baseUrl = "https://www.youtube.com",
            quality = AudioQuality.MEDIUM,
            urlKey = "url",
            mimeKey = "mimeType",
            formatKey = "audioQuality",
            bitrateKey = "bitrate"
        )
        assertEquals("https://cdn.example.com/original_m4a128.m4a", mediumRanked.first())

        val saverRanked = service.pickRankedAudioStreams(
            streams = streams,
            baseUrl = "https://www.youtube.com",
            quality = AudioQuality.DATA_SAVER,
            urlKey = "url",
            mimeKey = "mimeType",
            formatKey = "audioQuality",
            bitrateKey = "bitrate"
        )
        assertEquals("https://cdn.example.com/original_opus58.webm", saverRanked.first())
    }

    @Test
    fun streamUrlExpiryEnforcesFifteenMinuteMidSongSafetyMargin() {
        val service = YouTubeMusicService()
        val nowSec = System.currentTimeMillis() / 1000L

        // Only 4 minutes remaining (< 15 min safety margin) -> must treat as expired so it never dies mid-song
        val nearlyExpiredUrl = "https://rr1---sn-abc.googlevideo.com/videoplayback?expire=${nowSec + 240}"
        assertTrue(service.isGoogleVideoUrlExpired(nearlyExpiredUrl))

        // 2 hours remaining -> valid
        val freshUrl = "https://rr1---sn-abc.googlevideo.com/videoplayback?expire=${nowSec + 7200}"
        assertFalse(service.isGoogleVideoUrlExpired(freshUrl))
    }

    @Test
    fun playbackErrorClassifierDetectsExpired403AndTransientNetworkDrops() {
        val spec = DataSpec(Uri.parse("https://rr1---sn-abc.googlevideo.com/videoplayback"))
        val http403 = HttpDataSource.InvalidResponseCodeException(
            403,
            "Forbidden",
            IOException("HTTP 403"),
            emptyMap(),
            spec,
            ByteArray(0)
        )
        val playback403 = PlaybackException(
            "Source error",
            http403,
            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS
        )
        val extractedCode = AuraPlayerController.extractHttpStatusCode(playback403)
        assertEquals(403, extractedCode)
        assertTrue(AuraPlayerController.isExpiredOrForbiddenHttpCode(extractedCode))
        assertFalse(AuraPlayerController.isTransientNetworkFailure(playback403, extractedCode))

        val timeoutEx = PlaybackException(
            "Network timeout",
            SocketTimeoutException("Read timed out"),
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT
        )
        val timeoutHttpCode = AuraPlayerController.extractHttpStatusCode(timeoutEx)
        assertTrue(AuraPlayerController.isTransientNetworkFailure(timeoutEx, timeoutHttpCode))
    }
}
