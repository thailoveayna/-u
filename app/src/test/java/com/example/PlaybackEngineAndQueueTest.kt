package com.example

import android.app.Application
import android.content.ComponentName
import android.media.AudioManager
import android.net.Uri
import android.os.Binder
import androidx.annotation.OptIn
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.source.BehindLiveWindowException
import androidx.test.core.app.ApplicationProvider
import com.example.data.StreamExtractionResult
import com.example.data.YouTubeMusicService
import com.example.model.AudioQuality
import com.example.model.RepeatMode
import com.example.model.Track
import com.example.model.TrackSource
import com.example.player.AuraAudioFocusHandler
import com.example.player.AuraMediaCache
import com.example.player.AuraPlayerController
import com.example.player.AuraPlaybackService
import com.example.player.PlaybackRecoveryKind
import com.example.player.QueueContext
import com.example.player.ShuffleMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

@OptIn(UnstableApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PlaybackEngineAndQueueTest {

    private lateinit var app: Application
    private lateinit var testScope: CoroutineScope
    private lateinit var fakeService: FakeYouTubeMusicService
    private lateinit var controller: AuraPlayerController

    private class FakeYouTubeMusicService : YouTubeMusicService() {
        val invalidatedTrackKeys = CopyOnWriteArrayList<String>()
        val invalidateAllCalls = AtomicInteger(0)
        val freshExtractAttempts = CopyOnWriteArrayList<Triple<String, AudioQuality, Int>>()
        val primaryExtractCalls = CopyOnWriteArrayList<Pair<String, AudioQuality>>()
        var relatedTracksProvider: (Track, Set<String>) -> List<Track> = { _, _ -> emptyList() }

        override fun invalidateStreamCache(trackKey: String) {
            invalidatedTrackKeys.add(trackKey)
            super.invalidateStreamCache(trackKey)
        }

        override fun invalidateAllStreamCaches() {
            invalidateAllCalls.incrementAndGet()
            super.invalidateAllStreamCaches()
        }

        override suspend fun extractAudioStream(
            videoId: String,
            quality: AudioQuality
        ): StreamExtractionResult {
            primaryExtractCalls.add(videoId to quality)
            return StreamExtractionResult(
                streamUrl = "https://cdn.example.com/audio/$videoId/${quality.name}.webm",
                instanceUsed = "FakeInnerTube",
                fallbackUrls = listOf("https://cdn.example.com/fallback/$videoId.m4a")
            )
        }

        override suspend fun extractFreshAudioStream(
            videoId: String,
            quality: AudioQuality,
            attemptIndex: Int
        ): StreamExtractionResult {
            freshExtractAttempts.add(Triple(videoId, quality, attemptIndex))
            return StreamExtractionResult(
                streamUrl = "https://cdn.example.com/fresh/$videoId/attempt_$attemptIndex/${quality.name}.webm",
                instanceUsed = "FakeFresh_$attemptIndex",
                fallbackUrls = listOf("https://cdn.example.com/fresh_fb/$videoId.m4a")
            )
        }

        override suspend fun fetchRelatedTracks(
            seedTrack: Track,
            excludeIds: Set<String>,
            forceRefresh: Boolean,
            desiredCount: Int
        ): List<Track> {
            return relatedTracksProvider(seedTrack, excludeIds).take(desiredCount)
        }
    }

    private fun sampleTrack(id: String, title: String = "Track $id", durationSec: Int = 200): Track =
        Track(
            id = id,
            title = title,
            artist = "Artist $id",
            thumbnailUrl = "",
            durationSec = durationSec,
            sourceType = TrackSource.PIPED
        )

    private fun waitUntil(timeoutMs: Long = 3_000L, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (condition()) return
            Thread.sleep(20L)
        }
        assertTrue("Condition timed out after ${timeoutMs}ms", condition())
    }

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        Shadows.shadowOf(app).setComponentNameAndServiceForBindService(
            ComponentName(app, AuraPlaybackService::class.java),
            Binder()
        )
        testScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        fakeService = FakeYouTubeMusicService()
        controller = AuraPlayerController(
            appContext = app,
            youtubeService = fakeService,
            scope = testScope,
            onToast = {},
            onTrackChanged = {}
        )
        controller.autoplayFetchDelayMs = 0L
        controller.setAutoplayEnabled(false)
    }

    @After
    fun tearDown() {
        controller.release()
        testScope.cancel()
    }

    @Test
    fun spotifyThreeTierQueueEnforcesUserQueueFifoAheadOfContextAndSupportsAllMutations() {
        val ctxTracks = (1..5).map { sampleTrack("c$it") }
        val u1 = sampleTrack("u1")
        val u2 = sampleTrack("u2")
        val u3 = sampleTrack("u3")

        controller.setPlaybackContextName("Midnight Synthwave")
        controller.playTrack(ctxTracks[0], newQueue = ctxTracks, context = QueueContext.LIBRARY_PLAYLIST)

        var st = controller.state.value
        assertEquals("c1", st.currentTrack?.id)
        assertEquals("Midnight Synthwave", st.contextName)
        assertTrue(st.userQueue.isEmpty())
        assertEquals(listOf("c2", "c3", "c4", "c5"), st.contextQueue.map { it.id })
        assertEquals(listOf("c1", "c2", "c3", "c4", "c5"), st.queue.map { it.id })
        assertEquals(0, st.currentIndex)

        // Add FIFO items to Tier 2 ("Next in Queue")
        controller.addToUserQueue(u1)
        controller.addToUserQueue(u2)
        controller.addToUserQueue(u3)

        st = controller.state.value
        assertEquals(listOf("u1", "u2", "u3"), st.userQueue.map { it.id })
        assertEquals(listOf("c2", "c3", "c4", "c5"), st.contextQueue.map { it.id })
        assertEquals(listOf("c1", "u1", "u2", "u3", "c2", "c3", "c4", "c5"), st.queue.map { it.id })

        // Reorder & remove inside userQueue
        controller.moveUserQueueItem(2, 0) // [u3, u1, u2]
        assertEquals(listOf("u3", "u1", "u2"), controller.state.value.userQueue.map { it.id })
        controller.removeFromUserQueue(1) // [u3, u2]
        assertEquals(listOf("u3", "u2"), controller.state.value.userQueue.map { it.id })

        // Reorder & remove inside contextQueue
        controller.moveContextQueueItem(0, 2) // [c3, c4, c2, c5]
        assertEquals(listOf("c3", "c4", "c2", "c5"), controller.state.value.contextQueue.map { it.id })
        controller.removeFromContextQueue(1) // [c3, c2, c5]
        assertEquals(listOf("c3", "c2", "c5"), controller.state.value.contextQueue.map { it.id })

        // skipNext MUST play Tier 2 userQueue FIFO FIRST before touching Tier 3 contextQueue
        controller.skipNext()
        assertEquals("u3", controller.state.value.currentTrack?.id)
        assertEquals(listOf("u2"), controller.state.value.userQueue.map { it.id })
        assertEquals(listOf("c3", "c2", "c5"), controller.state.value.contextQueue.map { it.id })

        controller.skipNext()
        assertEquals("u2", controller.state.value.currentTrack?.id)
        assertTrue(controller.state.value.userQueue.isEmpty())
        assertEquals(listOf("c3", "c2", "c5"), controller.state.value.contextQueue.map { it.id })

        // Now Tier 2 is drained -> skipNext seamlessly enters Tier 3 contextQueue
        controller.skipNext()
        assertEquals("c3", controller.state.value.currentTrack?.id)
        assertEquals(listOf("c2", "c5"), controller.state.value.contextQueue.map { it.id })

        // playFromUserQueue & clearUserQueue
        controller.addToUserQueue(u1)
        controller.addToUserQueue(u2)
        controller.clearUserQueue()
        assertTrue(controller.state.value.userQueue.isEmpty())
        assertEquals(listOf("c2", "c5"), controller.state.value.contextQueue.map { it.id })

        controller.addToUserQueue(u1)
        controller.addToUserQueue(u2)
        controller.playFromUserQueue(1) // jumps directly to u2, preserves contextQueue
        assertEquals("u2", controller.state.value.currentTrack?.id)
        assertTrue(controller.state.value.userQueue.isEmpty())
        assertEquals(listOf("c2", "c5"), controller.state.value.contextQueue.map { it.id })

        // playFromContextQueue preserves userQueue intact
        controller.addToUserQueue(u1)
        controller.playFromContextQueue(1) // jumps to c5
        assertEquals("c5", controller.state.value.currentTrack?.id)
        assertEquals(listOf("u1"), controller.state.value.userQueue.map { it.id })
        assertTrue(controller.state.value.contextQueue.isEmpty())
    }

    @Test
    fun smartShufflePinsCurrentTrackAtZeroKeepsUserQueueIntactHasNoRepeatsAndRestoresOriginalContext() {
        val playlist = (1..8).map { sampleTrack("p$it") }
        val u1 = sampleTrack("u1")
        val u2 = sampleTrack("u2")
        val smartPicks = listOf(sampleTrack("s1"), sampleTrack("s2"), sampleTrack("s3"))
        fakeService.relatedTracksProvider = { _, _ -> smartPicks }

        // Start mid-playlist on p3 (index 2) and enqueue two user tracks
        controller.playTrack(playlist[2], newQueue = playlist, context = QueueContext.LIBRARY_PLAYLIST, contextName = "Daily Mix")
        controller.addToUserQueue(u1)
        controller.addToUserQueue(u2)
        assertEquals(2, controller.state.value.currentIndex)

        // 1. OFF -> STANDARD shuffle: pin p3 at index 0, shuffle other 7 tracks with zero repeats, leave userQueue untouched
        controller.toggleShuffle()
        val stdState = controller.state.value
        assertEquals(ShuffleMode.STANDARD, stdState.shuffleMode)
        assertTrue(stdState.shuffleEnabled)
        assertEquals("p3", stdState.currentTrack?.id)
        assertEquals(0, stdState.currentIndex)
        assertEquals("p3", stdState.queue.first().id)
        assertEquals(listOf("u1", "u2"), stdState.userQueue.map { it.id })
        assertEquals(7, stdState.contextQueue.size)
        assertEquals(7, stdState.contextQueue.map { it.id }.toSet().size)
        assertFalse(stdState.contextQueue.any { it.id == "p3" })

        // 2. STANDARD -> SMART shuffle: weave Smart Picks into contextQueue only, keep p3 pinned at 0 & userQueue FIFO intact
        controller.toggleShuffle()
        waitUntil { !controller.state.value.isLoadingSmartShuffle && controller.state.value.smartShuffleTrackIds.isNotEmpty() }
        val smartState = controller.state.value
        assertEquals(ShuffleMode.SMART, smartState.shuffleMode)
        assertEquals("p3", smartState.currentTrack?.id)
        assertEquals(0, smartState.currentIndex)
        assertEquals(listOf("u1", "u2"), smartState.userQueue.map { it.id })
        assertTrue(smartState.smartShuffleTrackIds.containsAll(listOf("s1", "s2", "s3")))
        assertEquals(smartState.contextQueue.size, smartState.contextQueue.map { it.id }.toSet().size)

        // 3. SMART -> OFF: strip Smart Picks, keep userQueue FIFO intact, restore exact original unshuffled context order!
        controller.toggleShuffle()
        val restored = controller.state.value
        assertEquals(ShuffleMode.OFF, restored.shuffleMode)
        assertFalse(restored.shuffleEnabled)
        assertTrue(restored.smartShuffleTrackIds.isEmpty())
        assertEquals("p3", restored.currentTrack?.id)
        assertEquals(2, restored.currentIndex)
        assertEquals(listOf("u1", "u2"), restored.userQueue.map { it.id })
        assertEquals(listOf("p4", "p5", "p6", "p7", "p8"), restored.contextQueue.map { it.id })
        assertEquals(
            listOf("p1", "p2", "p3", "u1", "u2", "p4", "p5", "p6", "p7", "p8"),
            restored.queue.map { it.id }
        )
    }

    @Test
    fun seamlessAutoplayAppendsRelatedRadioTracksWhenLowAndAdvancesOnTrackEnd() {
        val radioBatch = listOf(sampleTrack("r1"), sampleTrack("r2"), sampleTrack("r3"))
        fakeService.relatedTracksProvider = { _, exclude ->
            radioBatch.filterNot { it.id in exclude }
        }

        val initial = listOf(sampleTrack("a1"), sampleTrack("a2"))
        controller.setAutoplayEnabled(true)
        controller.playTrack(initial[0], newQueue = initial, context = QueueContext.DISCOVERY)

        // Remaining ahead = 1 (<= 3) under RepeatMode.OFF -> Autoplay fetches & appends related tracks
        waitUntil { controller.state.value.relatedTrackIds.containsAll(listOf("r1", "r2", "r3")) }
        val st = controller.state.value
        assertEquals("a1", st.currentTrack?.id)
        assertEquals(listOf("a2", "r1", "r2", "r3"), st.contextQueue.map { it.id })

        // Verify track-end when queue is completely empty triggers immediate Autoplay & advances seamlessly
        val secondBatch = listOf(sampleTrack("r4"), sampleTrack("r5"))
        fakeService.relatedTracksProvider = { _, exclude ->
            secondBatch.filterNot { it.id in exclude }
        }
        controller.clearUpcomingQueue()
        assertTrue(controller.state.value.contextQueue.isEmpty())
        controller.triggerTrackEndedForTest()

        waitUntil { controller.state.value.currentTrack?.id == "r4" }
        assertEquals("r4", controller.state.value.currentTrack?.id)
        assertEquals(listOf("r5"), controller.state.value.contextQueue.map { it.id })
    }

    @Test
    fun silentRecoveryIntercepts403410BehindLiveWindowIoAndNetworkSwitchPreservingPosition() {
        val nowSec = System.currentTimeMillis() / 1000L
        val spec = DataSpec(Uri.parse("https://rr1---sn-test.googlevideo.com/videoplayback"))

        // Verify error classification for 403, 404, 410, 416, expired URL, BehindLiveWindow, and IOException
        listOf(403, 404, 410, 416).forEach { code ->
            val httpEx = HttpDataSource.InvalidResponseCodeException(code, "Err", IOException("HTTP $code"), emptyMap(), spec, ByteArray(0))
            val pe = PlaybackException("HTTP $code", httpEx, PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS)
            assertEquals(PlaybackRecoveryKind.EXPIRED_OR_FORBIDDEN, controller.classifyRecoveryAction(pe))
        }
        val behindLive = PlaybackException("Live window", BehindLiveWindowException(), PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW)
        assertEquals(PlaybackRecoveryKind.EXPIRED_OR_FORBIDDEN, controller.classifyRecoveryAction(behindLive))

        val expiredUrl = "https://rr1---sn-test.googlevideo.com/videoplayback?expire=${nowSec + 60}"
        val genericIo = PlaybackException("IO", IOException("reset"), PlaybackException.ERROR_CODE_IO_UNSPECIFIED)
        assertEquals(PlaybackRecoveryKind.EXPIRED_OR_FORBIDDEN, controller.classifyRecoveryAction(genericIo, expiredUrl))
        assertEquals(PlaybackRecoveryKind.TRANSIENT_NETWORK, controller.classifyRecoveryAction(genericIo, null))

        // Start a remote track and enqueue a user track to verify UI/queue state is NEVER reset on recovery
        val active = sampleTrack("yt123456789")
        val queued = sampleTrack("u_keep")
        controller.playTrack(active, newQueue = listOf(active), context = QueueContext.DISCOVERY)
        controller.addToUserQueue(queued)

        // Simulate HTTP 410 mid-song at 64,500ms -> silent fresh extraction attempt #0 preserving exact position
        val http410 = PlaybackException(
            "Gone",
            HttpDataSource.InvalidResponseCodeException(410, "Gone", IOException("HTTP 410"), emptyMap(), spec, ByteArray(0)),
            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS
        )
        controller.triggerPlaybackErrorForTest(http410, resumePosMs = 64_500L)
        waitUntil { fakeService.freshExtractAttempts.any { it.first == active.id && it.third == 0 } }
        assertTrue(fakeService.invalidatedTrackKeys.contains(active.id))
        assertEquals(64_500L, controller.state.value.positionMs)
        assertEquals(64_500L, controller.progressState.value.positionMs)
        assertEquals(active.id, controller.state.value.currentTrack?.id)
        assertEquals(listOf(queued.id), controller.state.value.userQueue.map { it.id })

        // Simulate second failure (HTTP 403) -> cycles cleanly to attempt #1 while still keeping exact position
        val http403 = PlaybackException(
            "Forbidden",
            HttpDataSource.InvalidResponseCodeException(403, "Forbidden", IOException("HTTP 403"), emptyMap(), spec, ByteArray(0)),
            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS
        )
        controller.triggerPlaybackErrorForTest(http403, resumePosMs = 64_500L)
        waitUntil { fakeService.freshExtractAttempts.any { it.first == active.id && it.third == 1 } }
        assertEquals(64_500L, controller.state.value.positionMs)

        // Simulate Wi-Fi -> 5G network interface switch at 92,000ms -> invalidates ALL IP-bound caches & silently re-extracts
        controller.seekTo(92_000L)
        val beforeAllInvalidations = fakeService.invalidateAllCalls.get()
        val beforeFreshCount = fakeService.freshExtractAttempts.size
        controller.handleNetworkSwitch(newTransportSig = "CELLULAR", isUnmetered = false, reconnectedAfterLoss = false)

        waitUntil {
            fakeService.invalidateAllCalls.get() > beforeAllInvalidations &&
                fakeService.freshExtractAttempts.size > beforeFreshCount
        }
        assertEquals(92_000L, controller.progressState.value.positionMs)
        assertEquals(active.id, controller.state.value.currentTrack?.id)
        assertEquals(listOf(queued.id), controller.state.value.userQueue.map { it.id })
    }

    @Test
    fun adaptiveBitrateStepsDownOnRepeatedRebuffersAndRecoversOnUnmeteredWifi() {
        controller.audioQuality = AudioQuality.HIGH
        assertEquals(AudioQuality.HIGH, controller.effectivePlaybackQuality())

        // 3 rebuffers inside 45s -> step down HIGH -> MEDIUM
        assertFalse(controller.recordRebufferEventForTest(1_000L))
        assertFalse(controller.recordRebufferEventForTest(12_000L))
        assertTrue(controller.recordRebufferEventForTest(25_000L))
        assertEquals(AudioQuality.MEDIUM, controller.effectivePlaybackQuality())

        // 3 more rebuffers -> step down MEDIUM -> DATA_SAVER
        assertFalse(controller.recordRebufferEventForTest(30_000L))
        assertFalse(controller.recordRebufferEventForTest(35_000L))
        assertTrue(controller.recordRebufferEventForTest(40_000L))
        assertEquals(AudioQuality.DATA_SAVER, controller.effectivePlaybackQuality())

        // Switching back onto unmetered Wi-Fi restores configured HIGH quality
        controller.handleNetworkSwitch(newTransportSig = "WIFI", isUnmetered = true)
        assertEquals(AudioQuality.HIGH, controller.effectivePlaybackQuality())
    }

    @Test
    fun isolatedProgressStateUpdatesWithoutMutatingFullPlayerState() {
        val track = sampleTrack("p_iso", durationSec = 240)
        controller.playTrack(track, newQueue = listOf(track), context = QueueContext.DISCOVERY)

        val snapshotBeforeTicks = controller.state.value
        controller.simulateProgressTickForTest(positionMs = 15_250L, durationMs = 240_000L, bufferedPositionMs = 90_000L)
        controller.simulateProgressTickForTest(positionMs = 15_500L, durationMs = 240_000L, bufferedPositionMs = 92_000L)

        // progressState ticks smoothly while PlayerState object stays identical (zero full-screen recomposition!)
        assertEquals(15_500L, controller.progressState.value.positionMs)
        assertEquals(240_000L, controller.progressState.value.durationMs)
        assertEquals(92_000L, controller.progressState.value.bufferedPositionMs)
        assertSame(snapshotBeforeTicks, controller.state.value)
    }

    @Test
    fun audioFocusHandlerDucksPausesAndAutoResumesOnlyAfterTransientLossWhenPlaying() {
        var playing = true
        var volume = 1.0f
        var focusGrantResult = AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        var abandonCount = 0

        val handler = AuraAudioFocusHandler(
            isPlayingOrReady = { playing },
            getVolume = { volume },
            setVolume = { volume = it },
            pausePlayback = { playing = false },
            resumePlayback = { playing = true },
            requestPlatformAudioFocus = { focusGrantResult },
            abandonPlatformAudioFocus = { abandonCount++ }
        )

        assertTrue(handler.requestFocusForPlayback())
        assertTrue(handler.hasAudioFocus)

        // 1. Transient ducking lowers volume without pausing, then restores cleanly on gain
        handler.onAudioFocusChange(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK)
        assertTrue(playing)
        assertTrue(handler.isDucked)
        assertEquals(AuraAudioFocusHandler.DUCK_VOLUME, volume, 0.001f)

        handler.onAudioFocusChange(AudioManager.AUDIOFOCUS_GAIN)
        assertFalse(handler.isDucked)
        assertEquals(1.0f, volume, 0.001f)

        // 2. Transient focus loss while playing -> pauses & auto-resumes on gain
        handler.onAudioFocusChange(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)
        assertFalse(playing)
        assertTrue(handler.resumeOnFocusGain)

        handler.onAudioFocusChange(AudioManager.AUDIOFOCUS_GAIN)
        assertTrue(playing)
        assertFalse(handler.resumeOnFocusGain)

        // 3. Transient focus loss while ALREADY paused -> must NOT auto-resume on gain
        playing = false
        handler.onAudioFocusChange(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)
        assertFalse(handler.resumeOnFocusGain)
        handler.onAudioFocusChange(AudioManager.AUDIOFOCUS_GAIN)
        assertFalse(playing)

        // 4. Permanent focus loss while playing -> pauses, abandons focus, NEVER auto-resumes
        playing = true
        handler.onAudioFocusChange(AudioManager.AUDIOFOCUS_LOSS)
        assertFalse(playing)
        assertFalse(handler.hasAudioFocus)
        assertFalse(handler.resumeOnFocusGain)
        assertTrue(abandonCount >= 1)
        handler.onAudioFocusChange(AudioManager.AUDIOFOCUS_GAIN)
        assertFalse(playing)

        // 5. ACTION_AUDIO_BECOMING_NOISY pauses and clears pending resume
        playing = true
        assertTrue(handler.requestFocusForPlayback())
        handler.onAudioBecomingNoisy()
        assertFalse(playing)
        assertFalse(handler.resumeOnFocusGain)
    }

    @Test
    fun lowRamAwareLoadControlBuildsCleanlyAndPersistentCacheKeyIsDeterministic() {
        val lcWithContext = AuraMediaCache.buildFastLoadControl(app)
        assertNotNull(lcWithContext)
        assertEquals(
            AuraMediaCache.audioCacheKey("abc-123", AudioQuality.HIGH),
            AuraMediaCache.audioCacheKey("abc-123", AudioQuality.HIGH)
        )
        assertTrue(
            AuraMediaCache.audioCacheKey("abc-123", AudioQuality.HIGH) !=
                AuraMediaCache.audioCacheKey("abc-123", AudioQuality.DATA_SAVER)
        )
    }
}
