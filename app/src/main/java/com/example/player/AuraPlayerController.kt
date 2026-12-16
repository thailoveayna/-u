package com.example.player

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.util.Log
import androidx.compose.ui.graphics.Color
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.palette.graphics.Palette
import coil.ImageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.example.data.DemoCatalog
import com.example.data.YouTubeMusicService
import com.example.model.AmbientPalette
import com.example.model.AudioQuality
import com.example.model.RepeatMode
import com.example.model.SleepTimerMode
import com.example.model.Track
import com.example.model.TrackSource
import com.google.common.util.concurrent.ListenableFuture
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
import java.io.ByteArrayOutputStream

data class PlayerState(
    val currentTrack: Track? = null,
    val queue: List<Track> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val playbackSpeed: Float = 1.0f,
    val sleepTimerMode: SleepTimerMode = SleepTimerMode.OFF,
    val sleepTimerRemainingMs: Long? = null,
    val ambientPalette: AmbientPalette = AmbientPalette(),
    val lastError: String? = null
)

class AuraPlayerController(
    private val appContext: Context,
    private val youtubeService: YouTubeMusicService,
    private val scope: CoroutineScope,
    private val onToast: (String) -> Unit,
    private val onTrackChanged: (Track) -> Unit
) {
    companion object {
        private const val TAG = "AuraPlayerController"
    }

    private val _state = MutableStateFlow(PlayerState())
    val state: StateFlow<PlayerState> = _state.asStateFlow()

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var progressJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var loadTrackJob: Job? = null
    private var fadeJob: Job? = null
    private var pendingFadeIn: Boolean = false
    private var isFadingOutForSwitch: Boolean = false
    private var pendingTrack: Track? = null
    private var fallbackAttemptedTrackId: String? = null
    private var backupEngineAttemptedTrackId: String? = null
    private var remainingCandidateUrls: ArrayDeque<String> = ArrayDeque()

    @Volatile
    var audioQuality: AudioQuality = AudioQuality.HIGH

    @Volatile
    var fadeTransitionEnabled: Boolean = true

    @Volatile
    var fadeDurationMs: Int = 1800

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.update { it.copy(isPlaying = isPlaying) }
            if (isPlaying && pendingFadeIn) {
                pendingFadeIn = false
                if (fadeTransitionEnabled) {
                    startVolumeFadeIn(fadeDurationMs.toLong())
                } else {
                    mediaController?.volume = 1.0f
                }
            }
            if (!isPlaying) {
                AudioSpectrumBus.reset()
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val buffering = playbackState == Player.STATE_BUFFERING
            _state.update { it.copy(isBuffering = buffering) }
            if (playbackState == Player.STATE_READY) {
                val dur = mediaController?.duration?.takeIf { it > 0L }
                if (dur != null) {
                    _state.update { it.copy(durationMs = dur) }
                }
            }
            if (playbackState == Player.STATE_ENDED) {
                AudioSpectrumBus.reset()
                handleTrackEnded()
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            Log.e(TAG, "ExoPlayer error: ${error.message}", error)
            val active = _state.value.currentTrack
            if (active != null && (active.sourceType == TrackSource.PIPED || active.sourceType == TrackSource.SOUNDCLOUD)) {
                val nextUrl = remainingCandidateUrls.removeFirstOrNull()
                if (!nextUrl.isNullOrBlank()) {
                    Log.w(TAG, "Retrying alternate extracted audio format for ${active.id}")
                    loadAndPlayTrack(active, overrideUri = Uri.parse(nextUrl))
                    return
                }
                if (active.sourceType == TrackSource.PIPED && backupEngineAttemptedTrackId != active.id) {
                    backupEngineAttemptedTrackId = active.id
                    Log.w(TAG, "Trying backup extraction engine for ${active.id}")
                    loadAndPlayTrack(active, useBackupExtractor = true)
                    return
                }
                if (fallbackAttemptedTrackId != active.id) {
                    fallbackAttemptedTrackId = active.id
                    onToast("Remote stream blocked — playing AuraMusic ambient fallback")
                    loadAndPlayTrack(active, forceDemoFallback = true)
                    return
                }
            }
            AudioSpectrumBus.reset()
            _state.update { it.copy(isPlaying = false, isBuffering = false, lastError = error.localizedMessage) }
            onToast("Playback interrupted — switching or retrying may help")
        }
    }

    init {
        connectToService()
        startProgressTicker()
    }

    private fun connectToService() {
        val sessionToken = SessionToken(appContext, ComponentName(appContext, AuraPlaybackService::class.java))
        val future = MediaController.Builder(appContext, sessionToken).buildAsync()
        controllerFuture = future
        future.addListener(
            {
                try {
                    val controller = future.get()
                    mediaController = controller
                    controller.addListener(playerListener)
                    controller.playbackParameters = PlaybackParameters(_state.value.playbackSpeed)
                    pendingTrack?.let { track ->
                        pendingTrack = null
                        loadAndPlayTrack(track)
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to connect MediaController", e)
                }
            },
            ContextCompat.getMainExecutor(appContext)
        )
    }

    private fun startProgressTicker() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (isActive) {
                val ctrl = mediaController
                if (ctrl != null && ctrl.isPlaying) {
                    val pos = ctrl.currentPosition.coerceAtLeast(0L)
                    val dur = ctrl.duration.takeIf { it > 0L }
                        ?: ((_state.value.currentTrack?.durationSec ?: 0) * 1000L)
                    _state.update { it.copy(positionMs = pos, durationMs = dur) }

                    // Smooth automatic end-of-track fade-out before switching to next track
                    val fadeMs = fadeDurationMs.toLong()
                    if (fadeTransitionEnabled && !isFadingOutForSwitch && fadeJob?.isActive != true &&
                        dur > fadeMs * 2L && _state.value.repeatMode != RepeatMode.ONE
                    ) {
                        val remaining = dur - pos
                        if (remaining in 1L..fadeMs) {
                            val linear = (remaining.toFloat() / fadeMs.toFloat()).coerceIn(0f, 1f)
                            val curved = linear * linear
                            ctrl.volume = curved.coerceIn(0.02f, 1.0f)
                        } else if (ctrl.volume < 0.99f && !pendingFadeIn) {
                            ctrl.volume = 1.0f
                        }
                    }
                }
                delay(120L)
            }
        }
    }

    private suspend fun fadeOutCurrentPlayback(durationMs: Long) {
        val ctrl = mediaController ?: return
        if (!fadeTransitionEnabled || !ctrl.isPlaying) return
        isFadingOutForSwitch = true
        fadeJob?.cancel()
        try {
            val startVol = withContext(Dispatchers.Main) { ctrl.volume.coerceIn(0f, 1f) }
            if (startVol <= 0.03f) return
            val steps = (durationMs / 24L).toInt().coerceIn(6, 28)
            val stepDelay = (durationMs / steps).coerceAtLeast(16L)
            for (i in 1..steps) {
                val progress = i.toFloat() / steps.toFloat()
                // Smooth quadratic ease-out curve
                val eased = (1f - progress) * (1f - progress)
                withContext(Dispatchers.Main) {
                    ctrl.volume = (startVol * eased).coerceIn(0f, 1f)
                }
                delay(stepDelay)
            }
        } finally {
            isFadingOutForSwitch = false
        }
    }

    private fun startVolumeFadeIn(durationMs: Long) {
        val ctrl = mediaController ?: return
        fadeJob?.cancel()
        fadeJob = scope.launch(Dispatchers.Main) {
            val clampedMs = durationMs.coerceIn(350L, 4000L)
            val steps = (clampedMs / 28L).toInt().coerceIn(10, 80)
            val stepDelay = (clampedMs / steps).coerceAtLeast(16L)
            val startVol = ctrl.volume.coerceIn(0.02f, 0.25f)
            for (i in 1..steps) {
                if (!isActive || !ctrl.isPlaying) break
                val t = i.toFloat() / steps.toFloat()
                // Smooth Hermite S-curve for natural audio rise
                val sCurve = t * t * (3f - 2f * t)
                ctrl.volume = (startVol + (1.0f - startVol) * sCurve).coerceIn(0.02f, 1.0f)
                delay(stepDelay)
            }
            if (isActive && ctrl.isPlaying) {
                ctrl.volume = 1.0f
            }
        }
    }

    fun playTrack(track: Track, newQueue: List<Track>? = null) {
        val queueToUse = if (!newQueue.isNullOrEmpty()) {
            newQueue
        } else {
            val currentQueue = _state.value.queue
            if (currentQueue.any { it.id == track.id }) currentQueue else listOf(track) + currentQueue
        }
        val idx = queueToUse.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
        _state.update {
            it.copy(
                currentTrack = track,
                queue = queueToUse,
                currentIndex = idx,
                positionMs = 0L,
                durationMs = track.durationSec * 1000L,
                isBuffering = true,
                lastError = null
            )
        }
        onTrackChanged(track)
        updateAmbientPalette(track)
        loadAndPlayTrack(track)
    }

    fun addToQueue(track: Track) {
        _state.update { current ->
            if (current.queue.any { it.id == track.id }) {
                onToast("Already in Up Next queue")
                current
            } else {
                onToast("Added \"${track.title}\" to Up Next")
                current.copy(queue = current.queue + track)
            }
        }
    }

    fun jumpToQueueIndex(index: Int) {
        val current = _state.value
        if (index !in current.queue.indices) return
        val target = current.queue[index]
        _state.update {
            it.copy(
                currentTrack = target,
                currentIndex = index,
                positionMs = 0L,
                durationMs = target.durationSec * 1000L,
                isBuffering = true
            )
        }
        onTrackChanged(target)
        updateAmbientPalette(target)
        loadAndPlayTrack(target)
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        val current = _state.value
        if (fromIndex !in current.queue.indices || toIndex !in current.queue.indices || fromIndex == toIndex) return
        val mutable = current.queue.toMutableList()
        val item = mutable.removeAt(fromIndex)
        mutable.add(toIndex, item)
        val newCurrentIdx = current.currentTrack?.let { active ->
            mutable.indexOfFirst { it.id == active.id }
        } ?: current.currentIndex
        _state.update { it.copy(queue = mutable, currentIndex = newCurrentIdx) }
    }

    fun removeFromQueue(index: Int) {
        val current = _state.value
        if (index !in current.queue.indices) return
        val mutable = current.queue.toMutableList()
        val removed = mutable.removeAt(index)
        if (mutable.isEmpty()) {
            stopPlayback()
            _state.update { it.copy(queue = emptyList(), currentIndex = -1, currentTrack = null) }
            return
        }
        val wasActive = removed.id == current.currentTrack?.id
        val nextIndex = when {
            wasActive -> index.coerceAtMost(mutable.lastIndex)
            index < current.currentIndex -> current.currentIndex - 1
            else -> current.currentIndex
        }
        _state.update { it.copy(queue = mutable, currentIndex = nextIndex) }
        if (wasActive) {
            jumpToQueueIndex(nextIndex)
        }
    }

    fun clearUpcomingQueue() {
        val current = _state.value
        val active = current.currentTrack ?: return
        _state.update { it.copy(queue = listOf(active), currentIndex = 0) }
        onToast("Cleared upcoming tracks")
    }

    private fun loadAndPlayTrack(
        track: Track,
        forceDemoFallback: Boolean = false,
        useBackupExtractor: Boolean = false,
        overrideUri: Uri? = null
    ) {
        val controller = mediaController
        if (controller == null) {
            pendingTrack = track
            return
        }
        if (!forceDemoFallback && !useBackupExtractor && overrideUri == null) {
            fallbackAttemptedTrackId = null
            backupEngineAttemptedTrackId = null
            remainingCandidateUrls.clear()
        }
        loadTrackJob?.cancel()
        fadeJob?.cancel()
        loadTrackJob = scope.launch {
            try {
                // Fade out the currently playing track softly before switching to the new track
                val shouldFade = fadeTransitionEnabled && overrideUri == null && !forceDemoFallback
                val fadeOutJob = if (shouldFade) {
                    launch {
                        fadeOutCurrentPlayback(durationMs = (fadeDurationMs / 3L).coerceIn(280L, 560L))
                    }
                } else {
                    null
                }

                val resolvedUri: Uri? = when {
                    overrideUri != null -> overrideUri
                    forceDemoFallback -> {
                        val fallbackTrack = DemoCatalog.tracks[kotlin.math.abs(track.id.hashCode()) % DemoCatalog.tracks.size]
                        DemoCatalog.ensurePlayableDemoUri(appContext, fallbackTrack)
                    }
                    useBackupExtractor -> {
                        val result = youtubeService.extractBackupAudioStream(track.id, audioQuality)
                        if (!result.streamUrl.isNullOrBlank()) {
                            remainingCandidateUrls.addAll(result.fallbackUrls)
                            Uri.parse(result.streamUrl)
                        } else {
                            fallbackAttemptedTrackId = track.id
                            onToast("Stream unavailable — playing AuraMusic ambient fallback")
                            val fallbackTrack = DemoCatalog.tracks[kotlin.math.abs(track.id.hashCode()) % DemoCatalog.tracks.size]
                            DemoCatalog.ensurePlayableDemoUri(appContext, fallbackTrack)
                        }
                    }
                    else -> when (track.sourceType) {
                        TrackSource.LOCAL -> Uri.parse(track.streamUrl)
                        TrackSource.DEMO -> DemoCatalog.ensurePlayableDemoUri(appContext, track)
                        TrackSource.SOUNDCLOUD -> {
                            val result = youtubeService.extractSoundCloudStream(track.streamUrl, audioQuality)
                            if (!result.streamUrl.isNullOrBlank()) {
                                remainingCandidateUrls.clear()
                                remainingCandidateUrls.addAll(result.fallbackUrls)
                                Uri.parse(result.streamUrl)
                            } else {
                                fallbackAttemptedTrackId = track.id
                                onToast("SoundCloud stream unavailable — playing AuraMusic ambient fallback")
                                val fallbackTrack = DemoCatalog.tracks[kotlin.math.abs(track.id.hashCode()) % DemoCatalog.tracks.size]
                                DemoCatalog.ensurePlayableDemoUri(appContext, fallbackTrack)
                            }
                        }
                        TrackSource.PIPED -> {
                            if (track.streamUrl.startsWith("http")) {
                                Uri.parse(track.streamUrl)
                            } else {
                                val result = youtubeService.extractAudioStream(track.id, audioQuality)
                                if (!result.streamUrl.isNullOrBlank()) {
                                    remainingCandidateUrls.clear()
                                    remainingCandidateUrls.addAll(result.fallbackUrls)
                                    Uri.parse(result.streamUrl)
                                } else {
                                    fallbackAttemptedTrackId = track.id
                                    backupEngineAttemptedTrackId = track.id
                                    onToast("Stream unavailable — playing AuraMusic ambient fallback")
                                    val fallbackTrack = DemoCatalog.tracks[kotlin.math.abs(track.id.hashCode()) % DemoCatalog.tracks.size]
                                    DemoCatalog.ensurePlayableDemoUri(appContext, fallbackTrack)
                                }
                            }
                        }
                    }
                }

                // Wait for the smooth fade-out to complete before swapping audio source
                fadeOutJob?.join()

                if (resolvedUri == null) {
                    withContext(Dispatchers.Main) { controller.volume = 1.0f }
                    _state.update { it.copy(isBuffering = false, isPlaying = false) }
                    return@launch
                }

                val metadataBuilder = MediaMetadata.Builder()
                    .setTitle(track.title)
                    .setArtist(track.artist)
                    .setDisplayTitle(track.title)

                // Attach artwork for Android Lock Screen & Notification Shade
                val demoRes = DemoCatalog.drawableResForKey(track.thumbnailUrl)
                if (demoRes != null) {
                    val bytes = withContext(Dispatchers.IO) { decodeDrawableToJpeg(demoRes) }
                    if (bytes != null) {
                        metadataBuilder.setArtworkData(bytes, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
                    }
                } else if (track.thumbnailUrl.startsWith("http")) {
                    metadataBuilder.setArtworkUri(Uri.parse(track.thumbnailUrl))
                }

                val requestMetadata = MediaItem.RequestMetadata.Builder()
                    .setMediaUri(resolvedUri)
                    .build()

                val mediaItem = MediaItem.Builder()
                    .setMediaId(track.id)
                    .setUri(resolvedUri)
                    .setRequestMetadata(requestMetadata)
                    .setMediaMetadata(metadataBuilder.build())
                    .build()

                withContext(Dispatchers.Main) {
                    if (fadeTransitionEnabled) {
                        controller.volume = 0.03f
                        pendingFadeIn = true
                    } else {
                        controller.volume = 1.0f
                        pendingFadeIn = false
                    }
                    controller.setMediaItem(mediaItem)
                    controller.playbackParameters = PlaybackParameters(_state.value.playbackSpeed)
                    controller.playWhenReady = true
                    controller.prepare()
                    controller.play()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to load track ${track.id}", e)
                withContext(Dispatchers.Main) { controller.volume = 1.0f }
                _state.update { it.copy(isBuffering = false, isPlaying = false, lastError = e.localizedMessage) }
                onToast("Could not start playback: ${e.localizedMessage ?: "Unknown error"}")
            }
        }
    }

    fun togglePlayPause() {
        val ctrl = mediaController ?: return
        if (ctrl.isPlaying) {
            if (fadeTransitionEnabled) {
                fadeJob?.cancel()
                fadeJob = scope.launch(Dispatchers.Main) {
                    val startVol = ctrl.volume.coerceIn(0f, 1f)
                    val steps = 6
                    for (i in 1..steps) {
                        val ratio = 1f - (i.toFloat() / steps.toFloat())
                        ctrl.volume = (startVol * ratio).coerceIn(0f, 1f)
                        delay(22L)
                    }
                    ctrl.pause()
                    ctrl.volume = 1.0f
                }
            } else {
                ctrl.pause()
            }
        } else {
            if (ctrl.mediaItemCount == 0 && _state.value.currentTrack != null) {
                loadAndPlayTrack(_state.value.currentTrack!!)
            } else {
                if (fadeTransitionEnabled) {
                    ctrl.volume = 0.05f
                    pendingFadeIn = false
                    ctrl.play()
                    startVolumeFadeIn(durationMs = 420L)
                } else {
                    ctrl.volume = 1.0f
                    ctrl.play()
                }
            }
        }
    }

    fun seekTo(positionMs: Long) {
        val target = positionMs.coerceAtLeast(0L)
        _state.update { it.copy(positionMs = target) }
        mediaController?.seekTo(target)
    }

    fun skipNext() {
        val current = _state.value
        if (current.queue.isEmpty()) return
        val nextIndex = when {
            current.shuffleEnabled && current.queue.size > 1 -> {
                var randomIdx = (current.queue.indices).random()
                if (randomIdx == current.currentIndex) randomIdx = (randomIdx + 1) % current.queue.size
                randomIdx
            }
            current.currentIndex + 1 < current.queue.size -> current.currentIndex + 1
            current.repeatMode == RepeatMode.ALL -> 0
            else -> 0
        }
        jumpToQueueIndex(nextIndex)
    }

    fun skipPrevious() {
        val current = _state.value
        val ctrl = mediaController
        if (ctrl != null && ctrl.currentPosition > 3500L) {
            seekTo(0L)
            return
        }
        if (current.queue.isEmpty()) return
        val prevIndex = if (current.currentIndex > 0) {
            current.currentIndex - 1
        } else {
            current.queue.lastIndex
        }
        jumpToQueueIndex(prevIndex)
    }

    fun toggleShuffle() {
        _state.update { it.copy(shuffleEnabled = !it.shuffleEnabled) }
    }

    fun cycleRepeatMode() {
        _state.update { current ->
            val next = when (current.repeatMode) {
                RepeatMode.OFF -> RepeatMode.ALL
                RepeatMode.ALL -> RepeatMode.ONE
                RepeatMode.ONE -> RepeatMode.OFF
            }
            current.copy(repeatMode = next)
        }
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.0f)
        _state.update { it.copy(playbackSpeed = clamped) }
        mediaController?.playbackParameters = PlaybackParameters(clamped)
    }

    fun setSleepTimer(mode: SleepTimerMode) {
        sleepTimerJob?.cancel()
        if (mode == SleepTimerMode.OFF) {
            _state.update { it.copy(sleepTimerMode = SleepTimerMode.OFF, sleepTimerRemainingMs = null) }
            onToast("Sleep timer turned off")
            return
        }
        if (mode == SleepTimerMode.END_OF_TRACK) {
            _state.update { it.copy(sleepTimerMode = SleepTimerMode.END_OF_TRACK, sleepTimerRemainingMs = null) }
            onToast("Playback will pause after this track")
            return
        }
        val totalMs = mode.durationMs ?: return
        _state.update { it.copy(sleepTimerMode = mode, sleepTimerRemainingMs = totalMs) }
        onToast("Sleep timer set for ${mode.label}")
        sleepTimerJob = scope.launch {
            var remaining = totalMs
            while (remaining > 0L && isActive) {
                delay(1000L)
                remaining = (remaining - 1000L).coerceAtLeast(0L)
                _state.update { it.copy(sleepTimerRemainingMs = remaining) }
            }
            if (isActive) {
                withContext(Dispatchers.Main) {
                    mediaController?.pause()
                }
                _state.update { it.copy(sleepTimerMode = SleepTimerMode.OFF, sleepTimerRemainingMs = null) }
                onToast("Sleep timer ended — playback paused")
            }
        }
    }

    private fun handleTrackEnded() {
        val current = _state.value
        if (current.sleepTimerMode == SleepTimerMode.END_OF_TRACK) {
            mediaController?.pause()
            _state.update { it.copy(sleepTimerMode = SleepTimerMode.OFF, sleepTimerRemainingMs = null, isPlaying = false) }
            onToast("Sleep timer ended after track")
            return
        }
        when (current.repeatMode) {
            RepeatMode.ONE -> {
                seekTo(0L)
                mediaController?.play()
            }
            RepeatMode.ALL -> skipNext()
            RepeatMode.OFF -> {
                if (current.currentIndex + 1 < current.queue.size || current.shuffleEnabled) {
                    skipNext()
                } else {
                    _state.update { it.copy(isPlaying = false) }
                }
            }
        }
    }

    private fun updateAmbientPalette(track: Track) {
        track.ambientPalette?.let { preset ->
            _state.update { it.copy(ambientPalette = preset) }
            return
        }
        scope.launch(Dispatchers.IO) {
            try {
                val bitmap: Bitmap? = DemoCatalog.drawableResForKey(track.thumbnailUrl)?.let { resId ->
                    BitmapFactory.decodeResource(appContext.resources, resId)
                } ?: if (track.thumbnailUrl.startsWith("http")) {
                    val loader = ImageLoader(appContext)
                    val request = ImageRequest.Builder(appContext)
                        .data(track.thumbnailUrl)
                        .allowHardware(false)
                        .size(160)
                        .build()
                    val result = loader.execute(request)
                    ((result as? SuccessResult)?.drawable as? BitmapDrawable)?.bitmap
                } else {
                    null
                }

                if (bitmap != null) {
                    val palette = Palette.from(bitmap).generate()
                    val primaryInt = palette.getVibrantColor(
                        palette.getDominantColor(0xFF7C3AED.toInt())
                    )
                    val secondaryInt = palette.getLightVibrantColor(
                        palette.getMutedColor(0xFF22D3EE.toInt())
                    )
                    val tertiaryInt = palette.getDarkVibrantColor(
                        palette.getDarkMutedColor(0xFFEC4899.toInt())
                    )
                    _state.update {
                        it.copy(
                            ambientPalette = AmbientPalette(
                                primary = Color(primaryInt),
                                secondary = Color(secondaryInt),
                                tertiary = Color(tertiaryInt)
                            )
                        )
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Palette extraction skipped: ${e.message}")
            }
        }
    }

    private fun decodeDrawableToJpeg(resId: Int): ByteArray? {
        return try {
            val bmp = BitmapFactory.decodeResource(appContext.resources, resId) ?: return null
            val out = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.JPEG, 85, out)
            out.toByteArray()
        } catch (_: Exception) {
            null
        }
    }

    fun stopPlayback() {
        loadTrackJob?.cancel()
        fadeJob?.cancel()
        sleepTimerJob?.cancel()
        pendingFadeIn = false
        isFadingOutForSwitch = false
        mediaController?.volume = 1.0f
        mediaController?.stop()
        AudioSpectrumBus.reset()
        _state.update { it.copy(isPlaying = false, isBuffering = false, sleepTimerMode = SleepTimerMode.OFF, sleepTimerRemainingMs = null) }
    }

    fun release() {
        progressJob?.cancel()
        sleepTimerJob?.cancel()
        loadTrackJob?.cancel()
        fadeJob?.cancel()
        mediaController?.removeListener(playerListener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        mediaController = null
    }
}
