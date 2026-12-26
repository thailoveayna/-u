package com.example.ui.components

import android.content.Context
import android.database.ContentObserver
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import coil.size.Size
import com.example.R
import com.example.data.DemoCatalog
import com.example.data.OfflineDownloadManager
import com.example.model.LyricsState
import com.example.model.Track
import java.io.File
import kotlin.math.roundToInt

/**
 * Full-bleed edge-to-edge album artwork that dissolves seamlessly at its bottom edge into the
 * AuraMusic Obsidian Aurora ambient gradient backdrop.
 */
@Composable
fun FullBleedDissolvedArtwork(
    track: Track,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val demoDrawable = remember(track.thumbnailUrl) {
        DemoCatalog.drawableResForKey(track.thumbnailUrl)
    }
    val candidateUrls = remember(track.id, track.thumbnailUrl, track.sourceType) {
        if (demoDrawable != null) {
            emptyList()
        } else {
            val offlineArt = OfflineDownloadManager.getOfflineArtworkFile(context, track.id)?.absolutePath
            val remote = ArtworkUrlResolver.buildCandidateUrls(track, isHero = true)
            if (!offlineArt.isNullOrBlank()) {
                (listOf(offlineArt) + remote).distinct()
            } else {
                remote
            }
        }
    }
    var candidateIndex by remember(track.id, track.thumbnailUrl) { mutableIntStateOf(0) }
    val activeUrl = candidateUrls.getOrNull(candidateIndex)

    val fadeMaskBrush = remember {
        Brush.verticalGradient(
            0.0f to Color.Black,
            0.56f to Color.Black,
            0.76f to Color.Black.copy(alpha = 0.62f),
            0.91f to Color.Black.copy(alpha = 0.16f),
            1.0f to Color.Transparent
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
            .drawWithContent {
                drawContent()
                drawRect(
                    brush = fadeMaskBrush,
                    blendMode = BlendMode.DstIn
                )
            },
        contentAlignment = Alignment.Center
    ) {
        when {
            demoDrawable != null -> {
                Image(
                    painter = painterResource(id = demoDrawable),
                    contentDescription = "${track.title} full artwork",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            !activeUrl.isNullOrBlank() -> {
                val imageRequest = remember(activeUrl) {
                    val dataModel: Any = if (activeUrl.startsWith("/")) File(activeUrl) else activeUrl
                    val needsTrim = ArtworkUrlResolver.needsLetterboxTrimCheck(activeUrl)
                    ImageRequest.Builder(context)
                        .data(dataModel)
                        .crossfade(280)
                        .precision(Precision.EXACT)
                        .size(1080, 1080)
                        .apply {
                            if (needsTrim) {
                                allowHardware(false)
                                transformations(YouTubeLetterboxTrimTransformation)
                            } else {
                                allowHardware(true)
                            }
                        }
                        .build()
                }
                AsyncImage(
                    model = imageRequest,
                    contentDescription = "${track.title} full artwork",
                    contentScale = ContentScale.Crop,
                    filterQuality = FilterQuality.High,
                    onSuccess = { success ->
                        val d = success.result.drawable
                        if (ArtworkUrlResolver.isYouTubePlaceholderDimensions(d.intrinsicWidth, d.intrinsicHeight) &&
                            candidateIndex + 1 < candidateUrls.size
                        ) {
                            candidateIndex++
                        }
                    },
                    onError = {
                        if (candidateIndex + 1 < candidateUrls.size) {
                            candidateIndex++
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
            else -> {
                Icon(
                    imageVector = Icons.Default.MusicNote,
                    contentDescription = "${track.title} artwork placeholder",
                    tint = Color.White.copy(alpha = 0.65f),
                    modifier = Modifier.size(72.dp)
                )
            }
        }
    }
}

/**
 * Airy single-line live synced lyric preview positioned right above the seek bar, matching the
 * reference video. Tap anywhere on the line to open full-screen center-locked LRCLIB lyrics.
 */
@Composable
fun InlineMinimalLyricLine(
    lyricsState: LyricsState,
    positionMs: Long,
    onExpandLyrics: () -> Unit,
    modifier: Modifier = Modifier,
    isPlaying: Boolean = true,
    isBuffering: Boolean = false,
    playbackSpeed: Float = 1.0f,
    accent: Color = Color.White
) {
    val smoothPositionState = rememberSmoothLyricPositionMs(
        positionMs = positionMs,
        isPlaying = isPlaying,
        isBuffering = isBuffering,
        playbackSpeed = playbackSpeed
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 32.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onExpandLyrics)
            .padding(horizontal = 2.dp, vertical = 4.dp)
            .testTag("inline_live_lyrics_card"),
        contentAlignment = Alignment.CenterStart
    ) {
        when (lyricsState) {
            is LyricsState.Synced -> {
                val lines = lyricsState.lines
                if (lines.isNotEmpty()) {
                    val activeIndex by remember(lines) {
                        derivedStateOf {
                            lines.indexOfLast { it.timeMs <= smoothPositionState.value + 70L }.coerceAtLeast(0)
                        }
                    }
                    AnimatedContent(
                        targetState = activeIndex,
                        transitionSpec = {
                            (slideInVertically(
                                animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)
                            ) { it / 2 } + fadeIn(tween(200))) togetherWith
                                (slideOutVertically(tween(150)) { -it / 2 } + fadeOut(tween(130)))
                        },
                        label = "inline_minimal_lyric_switch"
                    ) { idx ->
                        val activeLine = lines.getOrNull(idx)
                        if (activeLine != null && activeLine.text.isNotBlank()) {
                            ProgressiveSingleLineLyricText(
                                line = activeLine,
                                smoothPositionState = smoothPositionState,
                                accent = accent
                            )
                        }
                    }
                } else {
                    Text(
                        text = stringResource(R.string.lyrics_tap_placeholder),
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                        color = Color.White.copy(alpha = 0.45f),
                        maxLines = 1
                    )
                }
            }

            is LyricsState.Plain -> {
                val preview = remember(lyricsState.text) {
                    lyricsState.text.lineSequence().firstOrNull { it.isNotBlank() }?.trim().orEmpty()
                }
                Text(
                    text = preview.ifBlank { stringResource(R.string.lyrics_tap_placeholder) },
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    color = Color.White.copy(alpha = if (preview.isNotBlank()) 0.86f else 0.45f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            LyricsState.Loading -> {
                Text(
                    text = stringResource(R.string.lyrics_loading),
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.5.sp),
                    color = Color.White.copy(alpha = 0.62f),
                    maxLines = 1
                )
            }

            else -> {
                Text(
                    text = stringResource(R.string.lyrics_tap_placeholder),
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                    color = Color.White.copy(alpha = 0.45f),
                    maxLines = 1
                )
            }
        }
    }
}

/**
 * Centered audio quality telemetry badge between timestamps (e.g. `🎧 194 kbps · 48 kHz`).
 */
@Composable
fun AudioSpecTelemetryBadge(
    bitrateKbps: Int?,
    sampleRateHz: Int?,
    isOffline: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val losslessState by com.example.player.AiLosslessUpscalerBus.settings.collectAsState()
    val specText = remember(bitrateKbps, sampleRateHz, isOffline, losslessState) {
        if (losslessState.enabled) {
            val prefix = if (isOffline) "Offline · AI Lossless" else "AI Lossless"
            "$prefix · ${losslessState.mode.badgeSpec}"
        } else {
            val kbpsPart = bitrateKbps?.let { "$it kbps" }
            val khzPart = sampleRateHz?.let { hz ->
                if (hz % 1000 == 0) "${hz / 1000} kHz" else String.format("%.1f kHz", hz / 1000f)
            }
            val core = listOfNotNull(kbpsPart, khzPart).joinToString(" · ")
            when {
                isOffline && core.isNotBlank() -> "Offline · $core"
                core.isNotBlank() -> core
                isOffline -> "Offline HD"
                else -> "HQ Audio"
            }
        }
    }
    val badgeTint = if (losslessState.enabled) Color(0xFFF5D08A) else Color.White.copy(alpha = 0.76f)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(
                if (losslessState.enabled) Color(0xFFF5D08A).copy(alpha = 0.14f) else Color.Transparent
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 2.dp)
            .testTag("audio_spec_telemetry_badge")
    ) {
        Icon(
            imageVector = if (losslessState.enabled) Icons.Default.AutoAwesome else Icons.Default.Headphones,
            contentDescription = null,
            tint = badgeTint,
            modifier = Modifier.size(13.dp)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = specText,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.5.sp,
                fontWeight = if (losslessState.enabled) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = badgeTint,
            maxLines = 1
        )
    }
}

/**
 * Real hardware-synced Android Media Volume slider (`AudioManager.STREAM_MUSIC`) with mute toggle
 * and live observation of physical volume keys. Zero runtime permissions required.
 */
@Composable
fun MediaVolumeControlRow(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val audioManager = remember(context) {
        context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }
    val maxVolume = remember(audioManager) {
        audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
    }

    fun readCurrentFraction(): Float {
        val current = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        return (current.toFloat() / maxVolume.toFloat()).coerceIn(0f, 1f)
    }

    var volumeFraction by remember { mutableFloatStateOf(readCurrentFraction()) }
    var isDragging by remember { mutableStateOf(false) }
    var preMuteFraction by remember { mutableFloatStateOf(0.5f) }
    var trackWidthPx by remember { mutableFloatStateOf(1f) }

    // Keep slider bidirectionally synced with physical hardware volume buttons
    DisposableEffect(context, audioManager) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                if (!isDragging) {
                    volumeFraction = readCurrentFraction()
                }
            }
        }
        try {
            context.contentResolver.registerContentObserver(
                Settings.System.CONTENT_URI,
                true,
                observer
            )
        } catch (_: Exception) {
            // Safe fallback if system observer is unavailable
        }
        onDispose {
            try {
                context.contentResolver.unregisterContentObserver(observer)
            } catch (_: Exception) {
            }
        }
    }

    val animatedFraction by animateFloatAsState(
        targetValue = volumeFraction,
        animationSpec = if (isDragging) tween(16) else spring(stiffness = Spring.StiffnessMedium),
        label = "media_volume_fraction"
    )

    fun applyVolumeFraction(fraction: Float) {
        val clamped = fraction.coerceIn(0f, 1f)
        volumeFraction = clamped
        val targetIndex = (clamped * maxVolume).roundToInt().coerceIn(0, maxVolume)
        try {
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetIndex, 0)
        } catch (_: Exception) {
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .testTag("now_playing_volume_row"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                if (volumeFraction > 0.02f) {
                    preMuteFraction = volumeFraction
                    applyVolumeFraction(0f)
                } else {
                    applyVolumeFraction(preMuteFraction.coerceAtLeast(0.25f))
                }
            },
            modifier = Modifier
                .size(48.dp)
                .testTag("volume_mute_toggle_button")
        ) {
            Icon(
                imageVector = if (volumeFraction <= 0.01f) {
                    Icons.AutoMirrored.Filled.VolumeOff
                } else {
                    Icons.AutoMirrored.Filled.VolumeDown
                },
                contentDescription = if (volumeFraction <= 0.01f) "Unmute volume" else "Mute volume",
                tint = Color.White.copy(alpha = 0.78f),
                modifier = Modifier.size(20.dp)
            )
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .height(36.dp)
                .onSizeChanged { trackWidthPx = it.width.toFloat().coerceAtLeast(1f) }
                .pointerInput(maxVolume) {
                    detectTapGestures { offset ->
                        applyVolumeFraction(offset.x / trackWidthPx)
                    }
                }
                .pointerInput(maxVolume) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            isDragging = true
                            applyVolumeFraction(offset.x / trackWidthPx)
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            applyVolumeFraction(change.position.x / trackWidthPx)
                        },
                        onDragEnd = { isDragging = false },
                        onDragCancel = { isDragging = false }
                    )
                }
                .testTag("now_playing_volume_slider"),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cy = size.height / 2f
                val pad = 6.dp.toPx()
                val usable = (size.width - pad * 2f).coerceAtLeast(1f)
                val startX = pad
                val endX = size.width - pad
                val thumbX = startX + usable * animatedFraction

                // Inactive track
                drawLine(
                    color = Color.White.copy(alpha = 0.24f),
                    start = Offset(startX, cy),
                    end = Offset(endX, cy),
                    strokeWidth = 3.5.dp.toPx(),
                    cap = StrokeCap.Round
                )

                // Active crisp white fill
                if (thumbX > startX + 1f) {
                    drawLine(
                        color = Color.White.copy(alpha = 0.92f),
                        start = Offset(startX, cy),
                        end = Offset(thumbX, cy),
                        strokeWidth = 3.5.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }

                // Clean white circular thumb
                drawCircle(
                    color = Color.White,
                    radius = if (isDragging) 6.5.dp.toPx() else 5.dp.toPx(),
                    center = Offset(thumbX, cy)
                )
            }
        }

        IconButton(
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                applyVolumeFraction((volumeFraction + 0.1f).coerceAtMost(1f))
            },
            modifier = Modifier
                .size(48.dp)
                .testTag("volume_up_button")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                contentDescription = "Increase volume",
                tint = Color.White.copy(alpha = 0.78f),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
