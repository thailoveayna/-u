package com.example.player

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.example.data.DemoCatalog
import com.example.data.OfflineDownloadManager
import com.example.data.YouTubeMusicService
import com.example.model.AudioQuality
import com.example.model.Track
import com.example.model.TrackSource
import kotlinx.coroutines.CancellationException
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
import kotlinx.coroutines.withContext

data class DiscoveryPreviewState(
    val activeTrackId: String? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val isMuted: Boolean = false,
    val isPausedByUser: Boolean = false,
    val chorusStartMs: Long = 0L,
    val snippetDurationMs: Long = 30_000L,
    val positionInSnippetMs: Long = 0L,
    val progress: Float = 0f
)

/**
 * Isolated lightweight ExoPlayer deck dedicated to Tinder-style Music Discovery chorus previews.
 *
 * - Shares [AuraMediaCache] so prefetched tracks start almost instantaneously without disturbing
 *   the user's main Up Next queue.
 * - Automatically seeks right to the track's energetic chorus hook (~30% of duration, clamped to
 *   a smart 28s-60s range) and smoothly loops a 30-second highlight snippet.
 * - Cleanly stops whenever the user leaves the Discover tab, expands Now Playing, or backgrounds
 *   the app.
 */
class DiscoveryChorusPreviewPlayer(
    private val appContext: Context,
    private val youtubeService: YouTubeMusicService,
    private val scope: CoroutineScope
) {
    companion object {
        private const val TAG = "DiscoveryChorusPreview"
        private const val SNIPPET_DURATION_MS = 30_000L
    }

    private val _state = MutableStateFlow(DiscoveryPreviewState())
    val state: StateFlow<DiscoveryPreviewState> = _state.asStateFlow()

    private var previewPlayer: ExoPlayer? = null
    private var loadJob: Job? = null
    private var tickerJob: Job? = null
    private var activeTrack: Track? = null
    private var fallbackUrls: ArrayDeque<String> = ArrayDeque()
    private var activeChorusStartMs: Long = 0L
    private var activeSnippetLengthMs: Long = SNIPPET_DURATION_MS

    @OptIn(UnstableApi::class)
    private fun ensurePlayerOnMain(): ExoPlayer {
        previewPlayer?.let { return it }

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val dataSourceFactory = AuraMediaCache.buildCacheDataSourceFactory(appContext)
        val loadControl = AuraMediaCache.buildFastLoadControl()

        val renderersFactory = object : DefaultRenderersFactory(appContext) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioProcessors(arrayOf(AuraEqualizerAudioProcessor()))
                    .build()
            }
        }

        return ExoPlayer.Builder(appContext, renderersFactory)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .setLoadControl(loadControl)
            .setAudioAttributes(audioAttributes, false)
            .build()
            .also { player ->
                player.addListener(object : Player.Listener {
                    override fun onIsPlayingChanged(isPlaying: Boolean) {
                        _state.update { it.copy(isPlaying = isPlaying) }
                    }

                    override fun onPlaybackStateChanged(playbackState: Int) {
                        val buffering = playbackState == Player.STATE_BUFFERING
                        _state.update { it.copy(isBuffering = buffering) }
                        if (playbackState == Player.STATE_READY) {
                            val liveDuration = player.duration.takeIf { it > 0L } ?: 0L
                            if (liveDuration > 0L && activeChorusStartMs == 0L) {
                                val refinedStart = computeChorusStartMs(liveDuration)
                                if (refinedStart > 8_000L) {
                                    activeChorusStartMs = refinedStart
                                    activeSnippetLengthMs = minOf(
                                        SNIPPET_DURATION_MS,
                                        (liveDuration - refinedStart).coerceAtLeast(10_000L)
                                    )
                                    _state.update {
                                        it.copy(
                                            chorusStartMs = activeChorusStartMs,
                                            snippetDurationMs = activeSnippetLengthMs
                                        )
                                    }
                                    player.seekTo(activeChorusStartMs)
                                }
                            }
                        } else if (playbackState == Player.STATE_ENDED) {
                            // Loop seamlessly back to the chorus hook
                            player.seekTo(activeChorusStartMs)
                            player.play()
                        }
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        Log.w(TAG, "Preview error for ${activeTrack?.id}: ${error.message}")
                        val nextCandidate = fallbackUrls.removeFirstOrNull()
                        val track = activeTrack
                        if (track != null && !nextCandidate.isNullOrBlank()) {
                            scope.launch(Dispatchers.Main) {
                                startUriOnMain(track, Uri.parse(nextCandidate), AudioQuality.HIGH)
                            }
                        } else {
                            _state.update { it.copy(isPlaying = false, isBuffering = false) }
                        }
                    }
                })
                previewPlayer = player
            }
    }

    fun previewTrack(track: Track, quality: AudioQuality) {
        if (_state.value.activeTrackId == track.id && (_state.value.isPlaying || _state.value.isBuffering)) {
            return
        }
        loadJob?.cancel()
        activeTrack = track
        fallbackUrls.clear()

        val estimatedDurationMs = track.durationSec.toLong().coerceAtLeast(0L) * 1000L
        activeChorusStartMs = computeChorusStartMs(estimatedDurationMs)
        activeSnippetLengthMs = if (estimatedDurationMs > 0L) {
            minOf(SNIPPET_DURATION_MS, (estimatedDurationMs - activeChorusStartMs).coerceAtLeast(10_000L))
        } else {
            SNIPPET_DURATION_MS
        }

        _state.update {
            it.copy(
                activeTrackId = track.id,
                isBuffering = true,
                isPlaying = false,
                isPausedByUser = false,
                chorusStartMs = activeChorusStartMs,
                snippetDurationMs = activeSnippetLengthMs,
                positionInSnippetMs = 0L,
                progress = 0f
            )
        }

        loadJob = scope.launch {
            try {
                // Immediately silence previous preview while resolving next card's stream
                withContext(Dispatchers.Main) {
                    previewPlayer?.pause()
                }

                val uri = resolvePreviewUri(track, quality)
                if (!isActive || activeTrack?.id != track.id) return@launch

                if (uri == null) {
                    _state.update { it.copy(isBuffering = false, isPlaying = false) }
                    return@launch
                }

                withContext(Dispatchers.Main) {
                    if (!isActive || activeTrack?.id != track.id) return@withContext
                    startUriOnMain(track, uri, quality)
                    startTicker()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Failed to preview ${track.id}: ${e.message}")
                _state.update { it.copy(isBuffering = false, isPlaying = false) }
            }
        }
    }

    private suspend fun resolvePreviewUri(track: Track, quality: AudioQuality): Uri? = withContext(Dispatchers.IO) {
        OfflineDownloadManager.getOfflineAudioFile(appContext, track.id)?.let {
            return@withContext Uri.fromFile(it)
        }
        AuraMediaCache.getCompletedTrackFile(appContext, track.id, quality)?.let {
            return@withContext Uri.fromFile(it)
        }
        when (track.sourceType) {
            TrackSource.LOCAL -> Uri.parse(track.streamUrl)
            TrackSource.DEMO -> DemoCatalog.ensurePlayableDemoUri(appContext, track)
            TrackSource.SOUNDCLOUD -> {
                val res = youtubeService.extractSoundCloudStream(track.streamUrl, quality)
                if (activeTrack?.id == track.id) fallbackUrls.addAll(res.fallbackUrls)
                res.streamUrl?.let(Uri::parse)
            }
            TrackSource.PIPED -> {
                if (track.streamUrl.startsWith("http")) {
                    Uri.parse(track.streamUrl)
                } else {
                    val res = youtubeService.extractAudioStream(track.id, quality)
                    if (activeTrack?.id == track.id) fallbackUrls.addAll(res.fallbackUrls)
                    res.streamUrl?.let(Uri::parse)
                }
            }
        }
    }

    private fun startUriOnMain(track: Track, uri: Uri, quality: AudioQuality) {
        val player = ensurePlayerOnMain()
        val isLocal = uri.scheme == "file"
        val cacheKey = if (!isLocal && (track.sourceType == TrackSource.PIPED || track.sourceType == TrackSource.SOUNDCLOUD)) {
            AuraMediaCache.audioCacheKey(track.id, quality)
        } else {
            null
        }
        val mediaItem = MediaItem.Builder()
            .setMediaId("preview_${track.id}")
            .setUri(uri)
            .apply { if (cacheKey != null) setCustomCacheKey(cacheKey) }
            .build()

        player.volume = if (_state.value.isMuted) 0f else 0.94f
        player.setMediaItem(mediaItem, activeChorusStartMs)
        player.playWhenReady = true
        player.prepare()
        player.play()
    }

    private fun startTicker() {
        tickerJob?.cancel()
        tickerJob = scope.launch(Dispatchers.Main) {
            while (isActive) {
                val player = previewPlayer
                if (player != null && player.isPlaying) {
                    val pos = player.currentPosition.coerceAtLeast(0L)
                    val endMs = activeChorusStartMs + activeSnippetLengthMs
                    if (pos >= endMs && activeSnippetLengthMs > 4_000L) {
                        player.seekTo(activeChorusStartMs)
                    }
                    val offset = (pos - activeChorusStartMs).coerceIn(0L, activeSnippetLengthMs)
                    val fraction = if (activeSnippetLengthMs > 0L) {
                        (offset.toFloat() / activeSnippetLengthMs.toFloat()).coerceIn(0f, 1f)
                    } else 0f
                    _state.update {
                        it.copy(
                            positionInSnippetMs = offset,
                            progress = fraction
                        )
                    }
                }
                delay(if (player?.isPlaying == true) 65L else 500L)
            }
        }
    }

    fun toggleMute(): Boolean {
        val nextMuted = !_state.value.isMuted
        _state.update { it.copy(isMuted = nextMuted) }
        scope.launch(Dispatchers.Main) {
            previewPlayer?.volume = if (nextMuted) 0f else 0.94f
        }
        return nextMuted
    }

    fun togglePausePreview() {
        scope.launch(Dispatchers.Main) {
            val player = previewPlayer ?: return@launch
            if (player.isPlaying) {
                player.pause()
                _state.update { it.copy(isPausedByUser = true, isPlaying = false) }
            } else {
                player.play()
                _state.update { it.copy(isPausedByUser = false) }
            }
        }
    }

    fun stopPreview() {
        loadJob?.cancel()
        loadJob = null
        tickerJob?.cancel()
        tickerJob = null
        activeTrack = null
        fallbackUrls.clear()
        runOnMainNow {
            previewPlayer?.let { p ->
                p.pause()
                p.stop()
                p.clearMediaItems()
            }
        }
        _state.update {
            it.copy(
                activeTrackId = null,
                isPlaying = false,
                isBuffering = false,
                isPausedByUser = false,
                positionInSnippetMs = 0L,
                progress = 0f
            )
        }
    }

    fun release() {
        stopPreview()
        runOnMainNow {
            previewPlayer?.release()
            previewPlayer = null
        }
    }

    /**
     * Executes [block] immediately when already on the main thread, otherwise posts it to the main
     * looper. Unlike `scope.launch`, this still runs after `viewModelScope` was cancelled, which is
     * exactly the situation inside `ViewModel.onCleared()`.
     */
    private fun runOnMainNow(block: () -> Unit) {
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
            runCatching(block)
        } else {
            android.os.Handler(android.os.Looper.getMainLooper()).post { runCatching(block) }
        }
    }

    private fun computeChorusStartMs(durationMs: Long): Long {
        if (durationMs <= 42_000L) return 0L
        if (durationMs <= 115_000L) {
            return (durationMs * 0.26).toLong().coerceIn(16_000L, 30_000L)
        }
        // Standard pop/V-Pop/indie chorus lands reliably around 28%-32% into the track (34s-60s)
        return (durationMs * 0.30).toLong().coerceIn(34_000L, 60_000L)
    }
}
