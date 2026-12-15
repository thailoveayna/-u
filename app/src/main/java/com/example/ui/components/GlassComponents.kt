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
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.DemoCatalog
import com.example.model.AmbientPalette
import com.example.model.Track
import com.example.model.TrackSource
import com.example.model.formatDuration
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

        // Top-left primary ambient cloud
        val center1 = Offset(
            x = w * (0.18f + 0.16f * drift1),
            y = h * (0.14f + 0.08f * drift2)
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    primaryColor.copy(alpha = (0.42f * intensity).coerceAtMost(0.75f)),
                    primaryColor.copy(alpha = (0.16f * intensity).coerceAtMost(0.35f)),
                    Color.Transparent
                ),
                center = center1,
                radius = w * 0.92f
            ),
            radius = w * 0.92f,
            center = center1
        )

        // Mid-right secondary ambient cloud
        val center2 = Offset(
            x = w * (0.85f - 0.18f * drift2),
            y = h * (0.42f + 0.12f * drift1)
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    secondaryColor.copy(alpha = (0.34f * intensity).coerceAtMost(0.65f)),
                    secondaryColor.copy(alpha = (0.12f * intensity).coerceAtMost(0.28f)),
                    Color.Transparent
                ),
                center = center2,
                radius = w * 0.85f
            ),
            radius = w * 0.85f,
            center = center2
        )

        // Lower-left tertiary aura cloud
        val center3 = Offset(
            x = w * (0.28f + 0.22f * drift2),
            y = h * (0.84f - 0.10f * drift1)
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    tertiaryColor.copy(alpha = (0.30f * intensity).coerceAtMost(0.58f)),
                    tertiaryColor.copy(alpha = (0.10f * intensity).coerceAtMost(0.22f)),
                    Color.Transparent
                ),
                center = center3,
                radius = w * 0.88f
            ),
            radius = w * 0.88f,
            center = center3
        )
    }
}

/**
 * Reusable Liquid Glass container with layered translucent fills, top-edge specular gradient sheen,
 * prismatic glass rim border, and optional GPU AGSL optical edge refraction (Android 13+).
 */
@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(22.dp),
    containerColor: Color = GlassFillLight,
    borderColor: Color = GlassBorderSubtle,
    highlightTop: Boolean = true,
    applyLiquidRefraction: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    content: @Composable () -> Unit
) {
    val liquidEnabled = LocalLiquidGlassEnabled.current
    val brush = if (highlightTop) {
        Brush.verticalGradient(
            colors = listOf(
                GlassSpecularTop.copy(
                    alpha = (containerColor.alpha * if (liquidEnabled) 1.75f else 1.45f).coerceIn(0.11f, 0.34f)
                ),
                containerColor,
                containerColor.copy(alpha = (containerColor.alpha * 0.76f).coerceAtLeast(0.06f))
            )
        )
    } else {
        Brush.verticalGradient(listOf(containerColor, containerColor))
    }

    val borderStroke = if (liquidEnabled) {
        BorderStroke(
            width = 1.dp,
            brush = Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.42f),
                    AuraCyan.copy(alpha = 0.32f),
                    borderColor,
                    AuraRose.copy(alpha = 0.24f)
                )
            )
        )
    } else {
        BorderStroke(1.dp, borderColor)
    }

    Box(
        modifier = modifier
            .then(
                if (applyLiquidRefraction) {
                    Modifier.liquidGlassRefraction(enabled = true, strength = 0.85f)
                } else {
                    Modifier
                }
            )
            .clip(shape)
            .background(brush)
            .border(borderStroke, shape)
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
    cornerRadius: Dp = 14.dp
) {
    val shape = RoundedCornerShape(cornerRadius)
    val demoDrawable = remember(track.thumbnailUrl) {
        DemoCatalog.drawableResForKey(track.thumbnailUrl)
    }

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
            track.thumbnailUrl.startsWith("http") -> {
                AsyncImage(
                    model = track.thumbnailUrl,
                    contentDescription = "${track.title} album art",
                    contentScale = ContentScale.Crop,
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
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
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
    extraMenuActionLabel: String? = null,
    onExtraMenuAction: (() -> Unit)? = null
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current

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
    val heartScale by animateFloatAsState(
        targetValue = if (isLiked) 1.14f else 1.0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioLowBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "track_row_heart_scale"
    )

    GlassSurface(
        modifier = modifier
            .fillMaxWidth()
            .tactilePressScale(pressedScale = 0.975f, onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        containerColor = rowBg,
        borderColor = rowBorder,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            TrackArtwork(track = track, size = 52.dp, cornerRadius = 12.dp)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (isPlayingNow) Color.White else InkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TrackSourceBadge(sourceType = track.sourceType, compact = true)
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
            IconButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onLikeClick()
                },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = if (isLiked) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                    contentDescription = if (isLiked) "Unlike track" else "Like track",
                    tint = if (isLiked) AuraRose else InkSecondary,
                    modifier = Modifier.graphicsLayer {
                        scaleX = heartScale
                        scaleY = heartScale
                    }
                )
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
                        text = { Text("Add to Up Next", color = InkPrimary) },
                        onClick = {
                            menuExpanded = false
                            onAddToQueue()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Add to Playlist", color = InkPrimary) },
                        onClick = {
                            menuExpanded = false
                            onAddToPlaylist()
                        }
                    )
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
        enter = fadeIn(tween(220)) + slideInVertically { -it / 2 },
        exit = fadeOut(tween(220)) + slideOutVertically { -it / 2 },
        modifier = modifier
    ) {
        Surface(
            color = GlassFillDark,
            shape = RoundedCornerShape(50),
            border = BorderStroke(1.dp, GlassBorderBright),
            modifier = Modifier
                .clickable(onClick = onDismiss)
                .testTag("frosted_toast")
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 11.dp)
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
