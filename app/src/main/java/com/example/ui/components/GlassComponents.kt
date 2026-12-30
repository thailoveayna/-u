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
import androidx.compose.ui.platform.LocalDensity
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
import com.example.R
import com.example.data.AppPreferences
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

private val FlatCardSurface = Color(0xFF181818)
private val FlatPlaceholderSurface = Color(0xFF282828)

/**
 * Static, zero-infinite-animation Spotify-dark ambient backdrop softly tinted by the active
 * track's album palette. Eliminates per-frame 60fps radial-gradient Canvas redraws while
 * preserving smooth cross-fades when the playing track changes.
 */
@Composable
fun AmbientGlowBackground(
    palette: AmbientPalette,
    modifier: Modifier = Modifier,
    intensity: Float = 1.0f
) {
    val liquidGlassEnabled = LocalLiquidGlassEnabled.current
    val primaryColor by animateColorAsState(
        targetValue = palette.primary,
        animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
        label = "ambient_primary"
    )

    if (!liquidGlassEnabled) {
        val topTintAlpha = (0.14f * intensity).coerceIn(0.04f, 0.24f)
        val gradientBrush = remember(primaryColor, topTintAlpha) {
            Brush.verticalGradient(
                0.0f to primaryColor.copy(alpha = topTintAlpha),
                0.38f to ObsidianBase,
                1.0f to ObsidianBase
            )
        }
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(ObsidianBase)
                .background(gradientBrush)
        )
        return
    }

    val secondaryColor by animateColorAsState(
        targetValue = palette.secondary,
        animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
        label = "ambient_secondary"
    )
    val tertiaryColor by animateColorAsState(
        targetValue = palette.tertiary,
        animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
        label = "ambient_tertiary"
    )

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBase)
    ) {
        val w = size.width
        val h = size.height
        if (w <= 1f || h <= 1f) return@Canvas

        // Static ambient halos — redrawn only when palette or size changes (0fps idle GPU cost)
        val center1 = Offset(x = w * 0.24f, y = h * 0.12f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    primaryColor.copy(alpha = (0.18f * intensity).coerceAtMost(0.34f)),
                    primaryColor.copy(alpha = (0.06f * intensity).coerceAtMost(0.14f)),
                    Color.Transparent
                ),
                center = center1,
                radius = w * 0.85f
            ),
            radius = w * 0.85f,
            center = center1
        )

        val center2 = Offset(x = w * 0.82f, y = h * 0.38f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    secondaryColor.copy(alpha = (0.12f * intensity).coerceAtMost(0.24f)),
                    secondaryColor.copy(alpha = (0.04f * intensity).coerceAtMost(0.09f)),
                    Color.Transparent
                ),
                center = center2,
                radius = w * 0.75f
            ),
            radius = w * 0.75f,
            center = center2
        )

        val center3 = Offset(x = w * 0.28f, y = h * 0.84f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    tertiaryColor.copy(alpha = (0.10f * intensity).coerceAtMost(0.22f)),
                    Color.Transparent
                ),
                center = center3,
                radius = w * 0.72f
            ),
            radius = w * 0.72f,
            center = center3
        )
    }
}

/**
 * Clean high-contrast dark surface for content cards, tiles, and list rows.
 * When [LocalLiquidGlassEnabled] is false, renders a flat solid Spotify-dark surface (`#181818`
 * or the solid `containerColor`) with ZERO multi-stop alpha gradient overdraw.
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
    val liquidGlassEnabled = LocalLiquidGlassEnabled.current
    if (!liquidGlassEnabled) {
        val flatColor = if (containerColor == GlassFillLight) FlatCardSurface else containerColor
        Box(
            modifier = modifier
                .clip(shape)
                .background(flatColor)
                .border(BorderStroke(0.85.dp, borderColor), shape)
                .padding(contentPadding)
        ) {
            content()
        }
        return
    }

    val transparency = LocalGlassTransparency.current.coerceIn(0f, 1f)
    // transparency 0f -> opaque/frosted (1.42x alpha), 0.55f -> balanced (~0.92x), 1f -> crystal clear (0.45x)
    val alphaScale = (1.42f - transparency * 0.97f).coerceIn(0.45f, 1.45f)
    val effectiveContainer = containerColor.copy(
        alpha = (containerColor.alpha * alphaScale).coerceIn(0.06f, 0.95f)
    )
    val brush = remember(effectiveContainer, highlightTop) {
        if (highlightTop) {
            Brush.verticalGradient(
                colors = listOf(
                    effectiveContainer.copy(alpha = (effectiveContainer.alpha + 0.06f).coerceAtMost(0.95f)),
                    effectiveContainer,
                    effectiveContainer.copy(alpha = (effectiveContainer.alpha * 0.88f).coerceAtLeast(0.05f))
                )
            )
        } else {
            null
        }
    }

    Box(
        modifier = modifier
            .clip(shape)
            .then(
                if (brush != null) Modifier.background(brush)
                else Modifier.background(effectiveContainer)
            )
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
    isHero: Boolean = false,
    enableCrossfade: Boolean = false
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val shape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }
    val demoDrawable = remember(track.thumbnailUrl) {
        DemoCatalog.drawableResForKey(track.thumbnailUrl)
    }
    val candidateUrls = remember(track.id, track.thumbnailUrl, track.sourceType, isHero) {
        if (demoDrawable != null) {
            emptyList()
        } else {
            OfflineArtworkPathIndex.warmAsync(context)
            val offlineArt = OfflineArtworkPathIndex.getCachedPath(track.id)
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
            .background(FlatPlaceholderSurface)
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
                val rawTargetPx = with(density) { size.roundToPx() }.coerceAtLeast(48)
                val isLowEnd = AppPreferences.isLowEndDeviceCached
                val targetPx = if (isHero) {
                    rawTargetPx.coerceIn(256, if (isLowEnd) 512 else 960)
                } else {
                    rawTargetPx.coerceIn(64, if (isLowEnd) 256 else 480)
                }
                val imageRequest = remember(activeUrl, isHero, targetPx, enableCrossfade, isLowEnd) {
                    val dataModel: Any = when {
                        activeUrl.startsWith("/") -> File(activeUrl)
                        else -> activeUrl
                    }
                    val useCompactOnMobile = !activeUrl.startsWith("/") &&
                        ArtworkUrlResolver.shouldUseCompactArtworkCached(context)
                    val resolvedPx = if (useCompactOnMobile) targetPx.coerceAtMost(256) else targetPx
                    val needsTrim = ArtworkUrlResolver.needsLetterboxTrimCheck(activeUrl, isHero = isHero)
                    ImageRequest.Builder(context)
                        .data(dataModel)
                        .size(resolvedPx, resolvedPx)
                        .precision(Precision.INEXACT)
                        .allowRgb565(isLowEnd && !isHero)
                        .apply {
                            if (enableCrossfade) {
                                crossfade(180)
                            } else {
                                crossfade(false)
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
                    filterQuality = if (isHero) FilterQuality.Medium else FilterQuality.Low,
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
 * physical bounce on touch down/release. When [LocalLiquidGlassEnabled] is false, uses a
 * lightweight direct [clickable] without per-row Animatable/Coroutine/graphicsLayer allocations.
 */
fun Modifier.tactilePressScale(
    pressedScale: Float = 0.96f,
    enableHaptic: Boolean = false,
    onClick: () -> Unit
): Modifier = composed {
    val haptic = LocalHapticFeedback.current
    if (!LocalLiquidGlassEnabled.current) {
        return@composed this.clickable(
            onClick = {
                if (enableHaptic) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                onClick()
            }
        )
    }

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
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
    val shape = remember { RoundedCornerShape(50) }
    val bgColor = if (selected) accentColor.copy(alpha = 0.36f) else GlassFillLight
    val border = if (selected) accentColor.copy(alpha = 0.88f) else GlassBorderSubtle
    val textColor = if (selected) Color.White else InkSecondary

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

private val TrackRowShape = RoundedCornerShape(18.dp)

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

    val rowBg = if (isPlayingNow) accentColor.copy(alpha = 0.22f) else GlassFillLight
    val rowBorder = if (isPlayingNow) accentColor.copy(alpha = 0.65f) else GlassBorderSubtle

    GlassSurface(
        modifier = modifier
            .fillMaxWidth()
            .tactilePressScale(pressedScale = 0.975f, onClick = onClick),
        shape = TrackRowShape,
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
                if (menuExpanded) {
                    DropdownMenu(
                        expanded = true,
                        onDismissRequest = { menuExpanded = false },
                        containerColor = FlatCardSurface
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
        val pillShape = remember { RoundedCornerShape(50) }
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
                    fallbackColor = FlatPlaceholderSurface,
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
    val shouldAnimate = LocalLiquidGlassEnabled.current && !AppPreferences.isLowEndDeviceCached
    val shimmerAlphaModifier = if (shouldAnimate) {
        val transition = rememberInfiniteTransition(label = "shimmer")
        val pulseAlpha by transition.animateFloat(
            initialValue = 0.58f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(tween(950), RepeatMode.Reverse),
            label = "shimmer_alpha"
        )
        Modifier.graphicsLayer { alpha = pulseAlpha }
    } else {
        Modifier
    }

    GlassSurface(
        modifier = modifier
            .fillMaxWidth()
            .height(72.dp)
            .then(shimmerAlphaModifier),
        shape = TrackRowShape,
        containerColor = FlatCardSurface,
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
                    .background(FlatPlaceholderSurface)
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.58f)
                        .height(14.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(FlatPlaceholderSurface)
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.36f)
                        .height(10.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(Color(0xFF222222))
                )
            }
        }
    }
}
