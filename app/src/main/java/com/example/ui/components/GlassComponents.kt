package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VerticalAlignTop
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import coil.size.Size
import com.example.R
import com.example.data.DemoCatalog
import java.io.File
import com.example.model.AmbientPalette
import com.example.model.DownloadStatus
import com.example.model.Track
import com.example.model.TrackSource
import com.example.model.formatDuration
import com.example.model.isKaraokeBeat
import com.example.model.isYouTubeVideo
import com.example.ui.theme.AuraChampagne
import com.example.ui.theme.AuraCyan
import com.example.ui.theme.AuraRose
import com.example.ui.theme.AuraViolet
import com.example.ui.theme.GlassBorderBright
import com.example.ui.theme.GlassBorderSubtle
import com.example.ui.theme.GlassFillDark
import com.example.ui.theme.GlassFillLight
import com.example.ui.theme.GlassSpecularTop
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.ObsidianBase

/**
 * Animated deep obsidian canvas illuminated from behind by 3 softly drifting radial ambient blobs
 * that dynamically cross-fade to match the currently playing track's album palette.
 */
@Composable
fun AmbientGlowBackground(
    palette: AmbientPalette,
    modifier: Modifier = Modifier,
    intensity: Float = 1.0f
) {
    val primaryColor by animateColorAsState(
        targetValue = palette.primary,
        animationSpec = tween(durationMillis = 900, easing = FastOutSlowInEasing),
        label = "ambient_primary"
    )
    val secondaryColor by animateColorAsState(
        targetValue = palette.secondary,
        animationSpec = tween(durationMillis = 900, easing = FastOutSlowInEasing),
        label = "ambient_secondary"
    )
    val tertiaryColor by animateColorAsState(
        targetValue = palette.tertiary,
        animationSpec = tween(durationMillis = 900, easing = FastOutSlowInEasing),
        label = "ambient_tertiary"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "ambient_blobs_motion")
    val drift1 by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(11000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "blob_drift_1"
    )
    val drift2 by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(14500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "blob_drift_2"
    )

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBase)
    ) {
        val w = size.width
        val h = size.height
        if (w <= 1f || h <= 1f) return@Canvas

        // Subtle top-left track-tinted ambient halo (deep dark contrast preserved)
        val center1 = Offset(
            x = w * (0.20f + 0.14f * drift1),
            y = h * (0.10f + 0.06f * drift2)
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    primaryColor.copy(alpha = (0.19f * intensity).coerceAtMost(0.36f)),
                    primaryColor.copy(alpha = (0.07f * intensity).coerceAtMost(0.15f)),
                    Color.Transparent
                ),
                center = center1,
                radius = w * 0.85f
            ),
            radius = w * 0.85f,
            center = center1
        )

        // Subtle mid-right secondary ambient whisper
        val center2 = Offset(
            x = w * (0.86f - 0.14f * drift2),
            y = h * (0.36f + 0.10f * drift1)
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    secondaryColor.copy(alpha = (0.13f * intensity).coerceAtMost(0.28f)),
                    secondaryColor.copy(alpha = (0.04f * intensity).coerceAtMost(0.10f)),
                    Color.Transparent
                ),
                center = center2,
                radius = w * 0.78f
            ),
            radius = w * 0.78f,
            center = center2
        )

        // Subtle lower-left tertiary aura
        val center3 = Offset(
            x = w * (0.24f + 0.18f * drift2),
            y = h * (0.86f - 0.08f * drift1)
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    tertiaryColor.copy(alpha = (0.11f * intensity).coerceAtMost(0.24f)),
                    tertiaryColor.copy(alpha = (0.03f * intensity).coerceAtMost(0.08f)),
                    Color.Transparent
                ),
                center = center3,
                radius = w * 0.78f
            ),
            radius = w * 0.78f,
            center = center3
        )
    }
}

/**
 * Clean high-contrast dark surface for content cards, tiles, and list rows.
 * Never self-distorts foreground text or album artwork; floating chrome uses [liquidBackdropGlass].
 */
@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(20.dp),
    containerColor: Color = GlassFillLight,
    borderColor: Color = GlassBorderSubtle,
    highlightTop: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    content: @Composable () -> Unit
) {
    val transparency = LocalGlassTransparency.current.coerceIn(0f, 1f)
    // transparency 0f -> opaque/frosted (1.42x alpha), 0.55f -> balanced (~0.92x), 1f -> crystal clear (0.45x)
    val alphaScale = (1.42f - transparency * 0.97f).coerceIn(0.45f, 1.45f)
    val effectiveContainer = containerColor.copy(
        alpha = (containerColor.alpha * alphaScale).coerceIn(0.06f, 0.95f)
    )
    val brush = if (highlightTop) {
        Brush.verticalGradient(
            colors = listOf(
                effectiveContainer.copy(alpha = (effectiveContainer.alpha + 0.06f).coerceAtMost(0.95f)),
                effectiveContainer,
                effectiveContainer.copy(alpha = (effectiveContainer.alpha * 0.88f).coerceAtLeast(0.05f))
            )
        )
    } else {
        Brush.verticalGradient(listOf(effectiveContainer, effectiveContainer))
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(brush)
            .border(BorderStroke(0.85.dp, borderColor), shape)
            .padding(contentPadding)
    ) {
        content()
    }
}

/**
 * Compact source badge distinguishing parallel YouTube, SoundCloud, Aura Demo, and Local tracks.
 */
@Composable
fun TrackSourceBadge(
    sourceType: TrackSource,
    modifier: Modifier = Modifier,
    compact: Boolean = true
) {
    val (label, tint) = when (sourceType) {
        TrackSource.SOUNDCLOUD -> (if (compact) "SC" else "SoundCloud") to Color(0xFFFF6B2B)
        TrackSource.PIPED -> (if (compact) "YT" else "YouTube Audio") to AuraCyan
        TrackSource.DEMO -> (if (compact) "Aura" else "Aura Demo") to AuraViolet
        TrackSource.LOCAL -> (if (compact) "Local" else "Local File") to Color(0xFF10B981)
    }
    Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = tint,
        fontWeight = FontWeight.SemiBold,
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(tint.copy(alpha = 0.16f))
            .border(0.75.dp, tint.copy(alpha = 0.42f), RoundedCornerShape(50))
            .padding(horizontal = if (compact) 6.dp else 9.dp, vertical = if (compact) 1.dp else 2.dp)
    )
}

@Composable
fun TrackArtwork(
    track: Track,
    size: Dp,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 14.dp,
    isHero: Boolean = false
) {
    val context = LocalContext.current
    val shape = RoundedCornerShape(cornerRadius)
    val demoDrawable = remember(track.thumbnailUrl) {
        DemoCatalog.drawableResForKey(track.thumbnailUrl)
    }
    val candidateUrls = remember(track.id, track.thumbnailUrl, track.sourceType, isHero) {
        if (demoDrawable != null) {
            emptyList()
        } else {
            val offlineArt = com.example.data.OfflineDownloadManager.getOfflineArtworkFile(context, track.id)?.absolutePath
            val remote = ArtworkUrlResolver.buildCandidateUrls(track, isHero)
            if (!offlineArt.isNullOrBlank()) {
                (listOf(offlineArt) + remote).distinct()
            } else {
                remote
            }
        }
    }
    var candidateIndex by remember(track.id, track.thumbnailUrl, isHero) {
        mutableIntStateOf(0)
    }
    val activeUrl = candidateUrls.getOrNull(candidateIndex)

    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(
                        (track.ambientPalette?.primary ?: AuraViolet).copy(alpha = 0.55f),
                        (track.ambientPalette?.secondary ?: AuraCyan).copy(alpha = 0.35f)
                    )
                )
            )
            .border(1.dp, GlassBorderSubtle, shape),
        contentAlignment = Alignment.Center
    ) {
        when {
            demoDrawable != null -> {
                Image(
                    painter = painterResource(id = demoDrawable),
                    contentDescription = "${track.title} album art",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            !activeUrl.isNullOrBlank() -> {
                val targetPx = with(androidx.compose.ui.platform.LocalDensity.current) { size.roundToPx() }
                    .coerceIn(128, 544)
                val imageRequest = remember(activeUrl, isHero, targetPx) {
                    val dataModel: Any = when {
                        activeUrl.startsWith("/") -> File(activeUrl)
                        else -> activeUrl
                    }
                    val useCompactOnMobile = !activeUrl.startsWith("/") &&
                        com.example.data.NetworkQualityHelper.shouldUseCompactArtwork(context)
                    val needsTrim = ArtworkUrlResolver.needsLetterboxTrimCheck(activeUrl)
                    ImageRequest.Builder(context)
                        .data(dataModel)
                        .crossfade(if (isHero) 240 else 160)
                        .precision(Precision.EXACT)
                        .apply {
                            when {
                                useCompactOnMobile -> size(targetPx.coerceAtMost(256), targetPx.coerceAtMost(256))
                                isHero -> size(1080, 1080)
                                else -> size(targetPx, targetPx)
                            }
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
                    contentDescription = "${track.title} album art",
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
                    imageVector = if (track.sourceType == TrackSource.LOCAL) Icons.Default.AudioFile else Icons.Default.MusicNote,
                    contentDescription = "${track.title} artwork placeholder",
                    tint = InkPrimary.copy(alpha = 0.9f),
                    modifier = Modifier.size(size * 0.44f)
                )
            }
        }
    }
}

/**
 * Tactile spring press-scale modifier that preserves Material ripples while adding a smooth
 * physical bounce on touch down/release.
 */
fun Modifier.tactilePressScale(
    pressedScale: Float = 0.96f,
    enableHaptic: Boolean = false,
    onClick: () -> Unit
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val haptic = LocalHapticFeedback.current
    val scale by animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1f,
        animationSpec = AuraMotion.AppleSnappySpring,
        label = "tactile_scale"
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            interactionSource = interactionSource,
            indication = androidx.compose.material3.ripple(),
            onClick = {
                if (enableHaptic) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                onClick()
            }
        )
}

@Composable
fun GlassMoodChip(
    label: String,
    selected: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(50)
    val bgColor by animateColorAsState(
        targetValue = if (selected) accentColor.copy(alpha = 0.36f) else GlassFillLight,
        animationSpec = tween(220),
        label = "mood_chip_bg"
    )
    val border by animateColorAsState(
        targetValue = if (selected) accentColor.copy(alpha = 0.88f) else GlassBorderSubtle,
        animationSpec = tween(220),
        label = "mood_chip_border"
    )
    val textColor by animateColorAsState(
        targetValue = if (selected) Color.White else InkSecondary,
        animationSpec = tween(220),
        label = "mood_chip_text"
    )

    Box(
        modifier = modifier
            .clip(shape)
            .background(bgColor)
            .border(1.dp, border, shape)
            .tactilePressScale(pressedScale = 0.93f, enableHaptic = true, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = textColor,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
        )
    }
}

private val DownloadEmerald = Color(0xFF10B981)
private val DownloadAmber = Color(0xFFF59E0B)

@Composable
fun TrackDownloadActionButton(
    status: DownloadStatus,
    onDownload: () -> Unit,
    onRemoveDownload: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    IconButton(
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            when (status) {
                is DownloadStatus.Downloaded -> onRemoveDownload()
                is DownloadStatus.Downloading -> Unit
                DownloadStatus.Idle, is DownloadStatus.Failed -> onDownload()
            }
        },
        modifier = modifier.size(48.dp)
    ) {
        when (status) {
            is DownloadStatus.Downloading -> {
                CircularProgressIndicator(
                    progress = { status.progress.coerceIn(0.06f, 1f) },
                    color = AuraCyan,
                    trackColor = Color.White.copy(alpha = 0.16f),
                    strokeWidth = 2.2.dp,
                    modifier = Modifier.size(20.dp)
                )
            }
            is DownloadStatus.Downloaded -> {
                Icon(
                    imageVector = Icons.Default.DownloadDone,
                    contentDescription = "Downloaded offline — tap to remove",
                    tint = DownloadEmerald,
                    modifier = Modifier.size(21.dp)
                )
            }
            is DownloadStatus.Failed -> {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = "Retry offline download",
                    tint = DownloadAmber,
                    modifier = Modifier.size(20.dp)
                )
            }
            DownloadStatus.Idle -> {
                Icon(
                    imageVector = Icons.Default.Download,
                    contentDescription = "Download for offline playback",
                    tint = InkSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
fun GlassTrackRow(
    track: Track,
    isPlayingNow: Boolean,
    isLiked: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    onLikeClick: () -> Unit,
    onAddToQueue: () -> Unit,
    onAddToPlaylist: () -> Unit,
    modifier: Modifier = Modifier,
    isKaraokeMode: Boolean = false,
    showYouTubeVideoBadge: Boolean = false,
    onPrioritizeKtv: (() -> Unit)? = null,
    downloadStatus: DownloadStatus = DownloadStatus.Idle,
    onDownloadClick: (() -> Unit)? = null,
    onRemoveDownloadClick: (() -> Unit)? = null,
    extraMenuActionLabel: String? = null,
    onExtraMenuAction: (() -> Unit)? = null
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    val supportsOfflineDownload = onDownloadClick != null && track.sourceType != TrackSource.LOCAL

    val rowBg by animateColorAsState(
        targetValue = if (isPlayingNow) accentColor.copy(alpha = 0.24f) else GlassFillLight,
        animationSpec = tween(260),
        label = "track_row_bg"
    )
    val rowBorder by animateColorAsState(
        targetValue = if (isPlayingNow) accentColor.copy(alpha = 0.70f) else GlassBorderSubtle,
        animationSpec = tween(260),
        label = "track_row_border"
    )

    GlassSurface(
        modifier = modifier
            .fillMaxWidth()
            .tactilePressScale(pressedScale = 0.975f, onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        containerColor = rowBg,
        borderColor = rowBorder,
        contentPadding = PaddingValues(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            TrackArtwork(track = track, size = 50.dp, cornerRadius = 12.dp)
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (isPlayingNow) Color.White else InkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(3.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    if (isKaraokeMode) {
                        if (showYouTubeVideoBadge && track.isYouTubeVideo) {
                            KaraokeYouTubeVideoBadge(compact = true)
                        } else {
                            KaraokeBeatBadge(isBeat = track.isKaraokeBeat, compact = true)
                        }
                    } else {
                        TrackSourceBadge(sourceType = track.sourceType, compact = true)
                    }
                    Text(
                        text = track.artist,
                        style = MaterialTheme.typography.bodySmall,
                        color = InkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (track.durationSec > 0) {
                        Text(
                            text = "• ${formatDuration(track.durationSec)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = InkMuted
                        )
                    }
                }
            }
            if (isKaraokeMode) {
                // 1-tap KTV Select Song (+ Add to Room Queue)
                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onAddToQueue()
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("track_ktv_select_${track.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.PlaylistAdd,
                        contentDescription = stringResource(R.string.ktv_select_song),
                        tint = KtvStageCyan,
                        modifier = Modifier.size(22.dp)
                    )
                }
                // 1-tap KTV Prioritize #1 (Sing Next)
                if (onPrioritizeKtv != null) {
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onPrioritizeKtv()
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("track_ktv_prioritize_${track.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.VerticalAlignTop,
                            contentDescription = stringResource(R.string.ktv_prioritize_song),
                            tint = KtvPriorityAmber,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }
            } else {
                // Clean AuraMusic actions: Like Heart + Offline Download
                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onLikeClick()
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("track_like_${track.id}")
                ) {
                    Icon(
                        imageVector = if (isLiked) Icons.Default.Favorite else Icons.Outlined.FavoriteBorder,
                        contentDescription = if (isLiked) "Unlike song" else "Like song",
                        tint = if (isLiked) AuraRose else InkSecondary,
                        modifier = Modifier.size(21.dp)
                    )
                }
                if (supportsOfflineDownload) {
                    TrackDownloadActionButton(
                        status = downloadStatus,
                        onDownload = { onDownloadClick?.invoke() },
                        onRemoveDownload = { onRemoveDownloadClick?.invoke() },
                        modifier = Modifier.testTag("track_download_${track.id}")
                    )
                }
            }
            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = "Track options",
                        tint = InkSecondary
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    containerColor = Color(0xFF171926)
                ) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = stringResource(
                                    if (isKaraokeMode) R.string.ktv_select_song else R.string.add_to_queue
                                ),
                                color = if (isKaraokeMode) KtvStageCyan else InkPrimary
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onAddToQueue()
                        }
                    )
                    if (onPrioritizeKtv != null) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = stringResource(
                                        if (isKaraokeMode) R.string.ktv_prioritize_song else R.string.play_next
                                    ),
                                    color = if (isKaraokeMode) KtvPriorityAmber else AuraChampagne
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onPrioritizeKtv()
                            }
                        )
                    }
                    if (isKaraokeMode) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = if (isLiked) "♥ ${stringResource(R.string.liked_songs)}" else "♡ ${stringResource(R.string.liked_songs)}",
                                    color = if (isLiked) AuraRose else InkPrimary
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onLikeClick()
                            }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.add_to_playlist), color = InkPrimary) },
                        onClick = {
                            menuExpanded = false
                            onAddToPlaylist()
                        }
                    )
                    if (supportsOfflineDownload) {
                        when (downloadStatus) {
                            is DownloadStatus.Downloaded -> {
                                DropdownMenuItem(
                                    text = { Text("Remove Offline Download", color = AuraRose) },
                                    onClick = {
                                        menuExpanded = false
                                        onRemoveDownloadClick?.invoke()
                                    }
                                )
                            }
                            is DownloadStatus.Downloading -> {
                                DropdownMenuItem(
                                    text = { Text("Downloading (${(downloadStatus.progress * 100).toInt()}%)…", color = AuraCyan) },
                                    onClick = { menuExpanded = false }
                                )
                            }
                            is DownloadStatus.Failed -> {
                                DropdownMenuItem(
                                    text = { Text("Retry Offline Download", color = DownloadAmber) },
                                    onClick = {
                                        menuExpanded = false
                                        onDownloadClick?.invoke()
                                    }
                                )
                            }
                            DownloadStatus.Idle -> {
                                DropdownMenuItem(
                                    text = { Text("Download for Offline", color = AuraCyan) },
                                    onClick = {
                                        menuExpanded = false
                                        onDownloadClick?.invoke()
                                    }
                                )
                            }
                        }
                    }
                    if (extraMenuActionLabel != null && onExtraMenuAction != null) {
                        DropdownMenuItem(
                            text = { Text(extraMenuActionLabel, color = AuraRose) },
                            onClick = {
                                menuExpanded = false
                                onExtraMenuAction()
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun FrostedToastOverlay(
    message: String?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = !message.isNullOrBlank(),
        enter = fadeIn(tween(180)) +
            slideInVertically(animationSpec = spring(dampingRatio = 0.78f, stiffness = 420f)) { -it } +
            scaleIn(initialScale = 0.90f, animationSpec = AuraMotion.ApplePopSpring),
        exit = fadeOut(tween(150)) +
            slideOutVertically(tween(160)) { -it / 2 } +
            scaleOut(targetScale = 0.92f, animationSpec = tween(150)),
        modifier = modifier
    ) {
        val pillShape = RoundedCornerShape(50)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .liquidBackdropGlass(
                    shape = pillShape,
                    cornerRadius = 24.dp,
                    blurRadius = 5.dp,
                    refractionHeight = 14.dp,
                    refractionAmount = 24.dp,
                    surfaceTint = Color(0x400A0D15),
                    fallbackColor = Color(0xE212141E),
                    borderHighlightAlpha = 0.50f,
                    overscanMargin = 14.dp
                )
                .clip(pillShape)
                .clickable(onClick = onDismiss)
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .testTag("frosted_toast")
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(AuraCyan)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = message.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = InkPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun GlassShimmerRow(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "shimmer")
    val alpha by transition.animateFloat(
        initialValue = 0.08f,
        targetValue = 0.20f,
        animationSpec = infiniteRepeatable(tween(950), RepeatMode.Reverse),
        label = "shimmer_alpha"
    )
    GlassSurface(
        modifier = modifier
            .fillMaxWidth()
            .height(72.dp),
        shape = RoundedCornerShape(18.dp),
        containerColor = Color.White.copy(alpha = alpha),
        borderColor = GlassBorderSubtle
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.White.copy(alpha = alpha + 0.06f))
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.58f)
                        .height(14.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.White.copy(alpha = alpha + 0.06f))
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.36f)
                        .height(10.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(Color.White.copy(alpha = alpha))
                )
            }
        }
    }
}
