package com.example.ui.components

import android.view.TextureView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.OndemandVideo
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.model.Track
import com.example.model.formatDurationMs
import com.example.player.AuraVideoSurfaceHost
import kotlinx.coroutines.delay

/**
 * Obsidian Aurora Cinema Video Stage for Karaoke Mode.
 * Renders real YouTube video streams directly via [AuraVideoSurfaceHost] into a Compose-friendly
 * [TextureView], preserving rounded corners, glass overlays, and real-time audio DSP (Vocal Cut / EQ).
 */
@Composable
fun KaraokeVideoStageView(
    track: Track,
    isPlaying: Boolean,
    isBuffering: Boolean,
    isLoadingVideoStream: Boolean,
    positionMs: Long,
    durationMs: Long,
    isFullscreen: Boolean,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleFullscreen: () -> Unit,
    onExitVideoMode: () -> Unit,
    modifier: Modifier = Modifier
) {
    val renderState by AuraVideoSurfaceHost.state.collectAsStateWithLifecycle()
    var showHud by remember(track.id) { mutableStateOf(true) }
    var hudInteractionTick by remember { mutableStateOf(0) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }

    if (isFullscreen) {
        BackHandler { onToggleFullscreen() }
    }

    // Auto-hide HUD 4 seconds after last interaction while video is playing
    LaunchedEffect(showHud, isPlaying, isScrubbing, hudInteractionTick) {
        if (showHud && isPlaying && !isScrubbing && renderState.hasVideoFrame) {
            delay(4_000L)
            showHud = false
        }
    }

    val safeDuration = durationMs.coerceAtLeast(1L)
    val currentFraction = if (isScrubbing) {
        scrubFraction
    } else {
        (positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
    }

    val qualityBadge = remember(renderState.videoHeight) {
        when {
            renderState.videoHeight >= 1000 -> "1080p"
            renderState.videoHeight >= 680 -> "720p"
            renderState.videoHeight >= 450 -> "480p"
            renderState.videoHeight > 0 -> "360p"
            else -> null
        }
    }

    val containerModifier = if (isFullscreen) {
        modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(22.dp))
    } else {
        modifier
            .fillMaxWidth()
            .aspectRatio(renderState.aspectRatio.coerceIn(1.33f, 2.0f))
            .clip(RoundedCornerShape(20.dp))
    }

    Box(
        modifier = containerModifier
            .background(Color(0xFF070912))
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(
                    colors = listOf(
                        KtvStageCyan.copy(alpha = 0.55f),
                        KtvNeonMagenta.copy(alpha = 0.45f),
                        Color.White.copy(alpha = 0.16f)
                    )
                ),
                shape = RoundedCornerShape(if (isFullscreen) 22.dp else 20.dp)
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                showHud = !showHud
                hudInteractionTick++
            }
            .testTag("karaoke_video_stage_container"),
        contentAlignment = Alignment.Center
    ) {
        // Real ExoPlayer TextureView surface bound via AuraVideoSurfaceHost
        var boundTextureView by remember { mutableStateOf<TextureView?>(null) }
        val videoAspect = renderState.aspectRatio.coerceIn(0.6f, 2.3f)

        Box(
            modifier = if (isFullscreen) {
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(videoAspect)
            } else {
                Modifier.fillMaxSize()
            },
            contentAlignment = Alignment.Center
        ) {
            AndroidView(
                factory = { ctx ->
                    TextureView(ctx).apply {
                        isOpaque = false
                        boundTextureView = this
                        AuraVideoSurfaceHost.attachTextureView(this)
                    }
                },
                update = { view ->
                    if (boundTextureView !== view) {
                        boundTextureView = view
                        AuraVideoSurfaceHost.attachTextureView(view)
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("karaoke_video_texture_view")
            )
        }

        DisposableEffect(Unit) {
            onDispose {
                boundTextureView?.let { AuraVideoSurfaceHost.detachTextureView(it) }
                boundTextureView = null
            }
        }

        // Poster fallback & loading shimmer until first decoded YouTube video frame arrives
        AnimatedVisibility(
            visible = !renderState.hasVideoFrame || isLoadingVideoStream,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF0A0D18)),
                contentAlignment = Alignment.Center
            ) {
                FullBleedDissolvedArtwork(
                    track = track,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color(0xA6070912),
                                    Color(0x880B0F1F),
                                    Color(0xCC070912)
                                )
                            )
                        )
                )
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color(0xB8090C18))
                        .border(0.9.dp, KtvStageCyan.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
                        .padding(horizontal = 18.dp, vertical = 12.dp)
                ) {
                    CircularProgressIndicator(
                        color = KtvStageCyan,
                        strokeWidth = 2.6.dp,
                        modifier = Modifier.size(26.dp)
                    )
                    Text(
                        text = stringResource(R.string.karaoke_video_loading),
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Subtle mid-playback re-buffering spinner when video frame is already visible
        if (renderState.hasVideoFrame && isBuffering && !isLoadingVideoStream) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(Color(0x99070912)),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(
                    color = KtvStageCyan,
                    strokeWidth = 2.6.dp,
                    modifier = Modifier.size(28.dp)
                )
            }
        }

        // Translucent Cinema HUD Overlay
        AnimatedVisibility(
            visible = showHud || !isPlaying,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xBB070912),
                                Color(0x33070912),
                                Color(0xCC070912)
                            )
                        )
                    )
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                // Top Bar: YT VIDEO Badge + Resolution + Fullscreen + Close
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(KtvNeonMagenta.copy(alpha = 0.24f))
                            .border(0.8.dp, KtvNeonMagenta.copy(alpha = 0.72f), RoundedCornerShape(50))
                            .padding(horizontal = 9.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.OndemandVideo,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = stringResource(R.string.karaoke_yt_video_badge),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                letterSpacing = 0.4.sp
                            ),
                            color = Color.White,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1
                        )
                    }

                    if (qualityBadge != null) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(KtvStageCyan.copy(alpha = 0.18f))
                                .border(0.75.dp, KtvStageCyan.copy(alpha = 0.55f), RoundedCornerShape(50))
                                .padding(horizontal = 7.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = qualityBadge,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = KtvStageCyan,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    IconButton(
                        onClick = {
                            hudInteractionTick++
                            onToggleFullscreen()
                        },
                        modifier = Modifier.testTag("karaoke_video_fullscreen_toggle")
                    ) {
                        Icon(
                            imageVector = if (isFullscreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                            contentDescription = stringResource(
                                if (isFullscreen) R.string.karaoke_video_split_view
                                else R.string.karaoke_video_fullscreen
                            ),
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    IconButton(
                        onClick = onExitVideoMode,
                        modifier = Modifier.testTag("karaoke_video_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.karaoke_video_exit),
                            tint = Color.White.copy(alpha = 0.92f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                // Center Transport Controls (-10s • Play/Pause • +10s)
                Row(
                    modifier = Modifier.align(Alignment.Center),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    IconButton(
                        onClick = {
                            hudInteractionTick++
                            onSeekTo((positionMs - 10_000L).coerceAtLeast(0L))
                        },
                        modifier = Modifier.testTag("karaoke_video_rewind_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Replay10,
                            contentDescription = stringResource(R.string.karaoke_video_rewind_10s),
                            tint = Color.White,
                            modifier = Modifier.size(28.dp)
                        )
                    }

                    IconButton(
                        onClick = {
                            hudInteractionTick++
                            onTogglePlayPause()
                        },
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.18f))
                            .border(1.dp, Color.White.copy(alpha = 0.42f), CircleShape)
                            .testTag("karaoke_video_play_pause_button")
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = stringResource(
                                if (isPlaying) R.string.cd_pause else R.string.cd_play
                            ),
                            tint = Color.White,
                            modifier = Modifier.size(32.dp)
                        )
                    }

                    IconButton(
                        onClick = {
                            hudInteractionTick++
                            onSeekTo((positionMs + 10_000L).coerceAtMost(safeDuration))
                        },
                        modifier = Modifier.testTag("karaoke_video_forward_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Forward10,
                            contentDescription = stringResource(R.string.karaoke_video_forward_10s),
                            tint = Color.White,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }

                // Bottom Video Timeline & Title
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                ) {
                    if (isFullscreen) {
                        Text(
                            text = track.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = formatDurationMs(
                                if (isScrubbing) (scrubFraction * safeDuration).toLong() else positionMs
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.90f),
                            fontWeight = FontWeight.SemiBold
                        )
                        Slider(
                            value = currentFraction,
                            onValueChange = { fraction ->
                                isScrubbing = true
                                scrubFraction = fraction
                                hudInteractionTick++
                            },
                            onValueChangeFinished = {
                                isScrubbing = false
                                onSeekTo((scrubFraction * safeDuration).toLong())
                            },
                            colors = SliderDefaults.colors(
                                thumbColor = KtvStageCyan,
                                activeTrackColor = KtvStageCyan,
                                inactiveTrackColor = Color.White.copy(alpha = 0.28f)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(26.dp)
                                .testTag("karaoke_video_seek_slider")
                        )
                        Text(
                            text = formatDurationMs(durationMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.78f),
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}
