package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BookmarkAdded
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.DaylistUiState
import com.example.model.Track
import com.example.model.formatDuration
import com.example.ui.theme.AuraCyan
import com.example.ui.theme.AuraRose
import com.example.ui.theme.GlassBorderSubtle
import com.example.ui.theme.GlassFillLight
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.ObsidianBase
import com.example.viewmodel.AiDjUiState
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

val SpotifyEmerald = Color(0xFF1ED760)
val SpotifyEmeraldDeep = Color(0xFF0A4D2A)

/**
 * Animated Neon Plasma DJ Orb inspired by Spotify DJ X, rendered in Obsidian Aurora Glass.
 */
@Composable
fun AuraAiDjOrb(
    isActive: Boolean,
    isGenerating: Boolean,
    isSpeaking: Boolean,
    size: Dp = 64.dp,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "ai_dj_orb_anim")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.86f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (isSpeaking || isGenerating) 650 else 1900,
                easing = FastOutSlowInEasing
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orb_pulse"
    )
    val orbitAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (isGenerating) 1200 else 3600,
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "orb_orbit"
    )

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            val baseRadius = this.size.minDimension * 0.34f
            val reactiveRadius = baseRadius * (if (isActive || isGenerating) pulse else 0.96f)

            // Outer ambient halo
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        SpotifyEmerald.copy(alpha = if (isSpeaking) 0.42f else 0.24f),
                        AuraCyan.copy(alpha = if (isActive) 0.16f else 0.08f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = this.size.minDimension * 0.52f
                ),
                radius = this.size.minDimension * 0.52f,
                center = center
            )

            // Outer reactive sonic ring
            drawCircle(
                brush = Brush.sweepGradient(
                    colors = listOf(
                        SpotifyEmerald.copy(alpha = 0.85f),
                        AuraCyan.copy(alpha = 0.72f),
                        Color(0xFF7B61FF).copy(alpha = 0.65f),
                        SpotifyEmerald.copy(alpha = 0.85f)
                    ),
                    center = center
                ),
                radius = reactiveRadius * 1.24f,
                center = center,
                style = Stroke(width = (if (isSpeaking) 3.2.dp else 2.dp).toPx())
            )

            // Core glowing liquid plasma orb
            val highlightOffset = Offset(
                x = center.x + cos(orbitAngle) * reactiveRadius * 0.28f,
                y = center.y + sin(orbitAngle) * reactiveRadius * 0.28f
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFFD8FFF0),
                        SpotifyEmerald,
                        Color(0xFF0E8859),
                        Color(0xFF0A2A3B)
                    ),
                    center = highlightOffset,
                    radius = reactiveRadius * 1.15f
                ),
                radius = reactiveRadius,
                center = center
            )
        }

        if (isGenerating) {
            CircularProgressIndicator(
                color = Color.White,
                strokeWidth = 2.dp,
                modifier = Modifier.size(size * 0.36f)
            )
        } else {
            Icon(
                imageVector = if (isSpeaking) Icons.Default.GraphicEq else Icons.Default.AutoAwesome,
                contentDescription = null,
                tint = ObsidianBase,
                modifier = Modifier.size(size * 0.34f)
            )
        }
    }
}

/**
 * Home Screen Spotlight Card for Aura AI DJ (Gemini + Voice Commentary).
 */
@Composable
fun AuraAiDjHomeCard(
    aiDjState: AiDjUiState,
    onOpenDj: () -> Unit,
    onStartOrSwitchDj: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(24.dp)
    val subtitle = when {
        aiDjState.isGenerating -> stringResource(R.string.ai_dj_curating_status)
        aiDjState.isActive && aiDjState.vibeTitle.isNotBlank() -> aiDjState.vibeTitle
        else -> stringResource(R.string.ai_dj_home_subtitle)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF0B2922),
                        Color(0xFF0E1D34),
                        Color(0xFF101324)
                    )
                )
            )
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(
                    colors = listOf(
                        SpotifyEmerald.copy(alpha = 0.58f),
                        AuraCyan.copy(alpha = 0.32f),
                        GlassBorderSubtle
                    )
                ),
                shape = shape
            )
            .clickable(onClick = onOpenDj)
            .padding(horizontal = 14.dp, vertical = 14.dp)
            .testTag("home_ai_dj_card")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AuraAiDjOrb(
                isActive = aiDjState.isActive,
                isGenerating = aiDjState.isGenerating,
                isSpeaking = aiDjState.isSpeaking,
                size = 58.dp
            )

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = stringResource(R.string.ai_dj_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = InkPrimary,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(SpotifyEmerald.copy(alpha = 0.18f))
                            .border(0.75.dp, SpotifyEmerald.copy(alpha = 0.52f), RoundedCornerShape(50))
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = if (aiDjState.isActive) stringResource(R.string.ai_dj_live_badge) else "BETA",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                            color = SpotifyEmerald,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = InkSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .height(48.dp)
                    .clip(RoundedCornerShape(50))
                    .background(SpotifyEmerald)
                    .tactilePressScale(
                        pressedScale = 0.93f,
                        enableHaptic = true,
                        onClick = onStartOrSwitchDj
                    )
                    .padding(horizontal = 16.dp)
                    .testTag("home_ai_dj_cta_button"),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = if (aiDjState.isActive) Icons.Default.Refresh else Icons.Default.PlayArrow,
                        contentDescription = null,
                        tint = ObsidianBase,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(
                            if (aiDjState.isActive) R.string.ai_dj_switch_vibe_short
                            else R.string.ai_dj_start_short
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        color = ObsidianBase,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/**
 * Spotify-style Dynamic Time-of-Day Daylist Hero Card on Home.
 */
@Composable
fun DaylistHomeHeroCard(
    daylistState: DaylistUiState,
    onOpenDetail: () -> Unit,
    onPlayDaylist: () -> Unit,
    onSaveDaylist: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cardShape = RoundedCornerShape(26.dp)
    val slot = daylistState.slot

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(cardShape)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        slot.gradientStart,
                        slot.gradientMid,
                        slot.gradientEnd.copy(alpha = 0.75f)
                    )
                )
            )
            .border(
                width = 1.dp,
                color = Color.White.copy(alpha = 0.24f),
                shape = cardShape
            )
            .clickable(onClick = onOpenDetail)
            .padding(18.dp)
            .testTag("home_daylist_card")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Top badge row: DAYLIST pill + next-update time countdown
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(ObsidianBase.copy(alpha = 0.42f))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = SpotifyEmerald,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = stringResource(R.string.daylist_badge),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.8.sp
                    )
                }

                if (daylistState.nextUpdateLabel.isNotBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(ObsidianBase.copy(alpha = 0.36f))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Schedule,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.88f),
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = stringResource(R.string.daylist_next_update, daylistState.nextUpdateLabel),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.92f),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = daylistState.title.ifBlank { stringResource(R.string.daylist_default_title) },
                style = MaterialTheme.typography.headlineSmall,
                color = Color.White,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = daylistState.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.88f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            if (daylistState.moodDescriptors.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(daylistState.moodDescriptors, key = { it }) { tag ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(Color.White.copy(alpha = 0.18f))
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = tag,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Bottom artwork mosaic + Play / Save CTAs
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    daylistState.tracks.take(3).forEach { track ->
                        TrackArtwork(
                            track = track,
                            size = 40.dp,
                            cornerRadius = 10.dp
                        )
                    }
                    if (daylistState.tracks.size > 3) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(ObsidianBase.copy(alpha = 0.45f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "+${daylistState.tracks.size - 3}",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onSaveDaylist,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(ObsidianBase.copy(alpha = 0.44f))
                            .testTag("home_daylist_save_button")
                    ) {
                        Icon(
                            imageVector = if (daylistState.isSavedToLibrary) Icons.Default.BookmarkAdded else Icons.Default.BookmarkBorder,
                            contentDescription = stringResource(R.string.daylist_save_playlist),
                            tint = if (daylistState.isSavedToLibrary) SpotifyEmerald else Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .height(48.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color.White)
                            .tactilePressScale(
                                pressedScale = 0.93f,
                                enableHaptic = true,
                                onClick = onPlayDaylist
                            )
                            .padding(horizontal = 16.dp)
                            .testTag("home_daylist_play_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = null,
                                tint = ObsidianBase,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = stringResource(R.string.play_all),
                                style = MaterialTheme.typography.labelLarge,
                                color = ObsidianBase,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Compact live AI DJ status bar shown inside Now Playing whenever a Gemini AI DJ session is active.
 */
@Composable
fun NowPlayingAiDjPill(
    aiDjState: AiDjUiState,
    onOpenDjModal: () -> Unit,
    onSwitchVibe: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pillShape = RoundedCornerShape(50)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(pillShape)
            .background(SpotifyEmerald.copy(alpha = 0.14f))
            .border(0.85.dp, SpotifyEmerald.copy(alpha = 0.50f), pillShape)
            .clickable(onClick = onOpenDjModal)
            .padding(start = 10.dp, end = 6.dp, top = 4.dp, bottom = 4.dp)
            .testTag("now_playing_ai_dj_pill"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AuraAiDjOrb(
            isActive = aiDjState.isActive,
            isGenerating = aiDjState.isGenerating,
            isSpeaking = aiDjState.isSpeaking,
            size = 30.dp
        )
        Spacer(modifier = Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = if (aiDjState.isGenerating) {
                    stringResource(R.string.ai_dj_curating_status)
                } else {
                    aiDjState.vibeTitle.ifBlank { stringResource(R.string.ai_dj_title) }
                },
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (aiDjState.isSpeaking) {
                Text(
                    text = stringResource(R.string.ai_dj_speaking_now),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = SpotifyEmerald,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
        }

        Box(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .height(34.dp)
                .clip(RoundedCornerShape(50))
                .background(SpotifyEmerald)
                .clickable(enabled = !aiDjState.isGenerating, onClick = onSwitchVibe)
                .padding(horizontal = 12.dp)
                .testTag("now_playing_ai_dj_switch_button"),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = stringResource(R.string.ai_dj_switch_vibe_short),
                style = MaterialTheme.typography.labelSmall,
                color = ObsidianBase,
                fontWeight = FontWeight.ExtraBold
            )
        }
    }
}

/**
 * Full-Screen Obsidian Aurora Modal for Aura AI DJ (Spotify DJ X Experience).
 */
@Composable
fun AuraAiDjModal(
    aiDjState: AiDjUiState,
    currentTrackId: String?,
    onDismiss: () -> Unit,
    onStartOrSwitchVibe: (String?) -> Unit,
    onToggleVoiceMute: () -> Unit,
    onReplayCommentary: () -> Unit,
    onStopDj: () -> Unit,
    onPlayDjTrack: (Track, List<Track>) -> Unit
) {
    BackHandler(onBack = onDismiss)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF071B17),
                        Color(0xFF060B18),
                        ObsidianBase
                    )
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("ai_dj_modal"),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .padding(horizontal = 18.dp, vertical = 10.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = SpotifyEmerald,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = stringResource(R.string.ai_dj_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = InkPrimary,
                        fontWeight = FontWeight.ExtraBold
                    )
                }

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("ai_dj_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.close_action),
                        tint = InkPrimary
                    )
                }
            }

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                contentPadding = PaddingValues(vertical = 10.dp)
            ) {
                item(key = "dj_orb_hero") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateContentSize(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        AuraAiDjOrb(
                            isActive = aiDjState.isActive,
                            isGenerating = aiDjState.isGenerating,
                            isSpeaking = aiDjState.isSpeaking,
                            size = 132.dp
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        if (aiDjState.vibeTag.isNotBlank()) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(SpotifyEmerald.copy(alpha = 0.16f))
                                    .border(0.75.dp, SpotifyEmerald.copy(alpha = 0.48f), RoundedCornerShape(50))
                                    .padding(horizontal = 12.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = aiDjState.vibeTag,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = SpotifyEmerald,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                        }
                        Text(
                            text = when {
                                aiDjState.isGenerating -> stringResource(R.string.ai_dj_curating_status)
                                aiDjState.vibeTitle.isNotBlank() -> aiDjState.vibeTitle
                                else -> stringResource(R.string.ai_dj_ready_headline)
                            },
                            style = MaterialTheme.typography.headlineSmall,
                            color = InkPrimary,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }

                // Live Gemini DJ Spoken Commentary Card
                if (aiDjState.commentaryText.isNotBlank()) {
                    item(key = "dj_commentary") {
                        GlassSurface(
                            shape = RoundedCornerShape(20.dp),
                            containerColor = SpotifyEmerald.copy(alpha = 0.10f),
                            borderColor = SpotifyEmerald.copy(alpha = 0.36f),
                            contentPadding = PaddingValues(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.GraphicEq,
                                            contentDescription = null,
                                            tint = SpotifyEmerald,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = stringResource(
                                                if (aiDjState.isSpeaking) R.string.ai_dj_speaking_now
                                                else R.string.ai_dj_commentary_label
                                            ),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = SpotifyEmerald,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }

                                    IconButton(
                                        onClick = onReplayCommentary,
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("ai_dj_replay_voice_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Replay,
                                            contentDescription = stringResource(R.string.ai_dj_replay_voice),
                                            tint = InkPrimary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = "“${aiDjState.commentaryText}”",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = InkPrimary.copy(alpha = 0.94f),
                                    lineHeight = 21.sp
                                )
                            }
                        }
                    }
                }

                // Transparent real error card (never hides AI failures behind fake mock text)
                if (!aiDjState.errorMessage.isNullOrBlank()) {
                    item(key = "dj_error_card") {
                        GlassSurface(
                            shape = RoundedCornerShape(18.dp),
                            containerColor = AuraRose.copy(alpha = 0.14f),
                            borderColor = AuraRose.copy(alpha = 0.50f),
                            contentPadding = PaddingValues(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ai_dj_error_card")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ErrorOutline,
                                    contentDescription = null,
                                    tint = AuraRose,
                                    modifier = Modifier.size(22.dp)
                                )
                                Text(
                                    text = aiDjState.errorMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = InkPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                // Quick Mood Pivot Chips
                item(key = "dj_mood_pivots") {
                    val moodPivots = listOf(
                        stringResource(R.string.ai_dj_pivot_chill),
                        stringResource(R.string.ai_dj_pivot_hype),
                        stringResource(R.string.ai_dj_pivot_focus),
                        stringResource(R.string.ai_dj_pivot_throwback)
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(moodPivots, key = { it }) { pivot ->
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .height(38.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(GlassFillLight)
                                    .border(0.75.dp, GlassBorderSubtle, RoundedCornerShape(50))
                                    .clickable(enabled = !aiDjState.isGenerating) {
                                        onStartOrSwitchVibe(pivot)
                                    }
                                    .padding(horizontal = 14.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = pivot,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = InkPrimary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }

                // Curated 5-track Set
                if (aiDjState.curatedTracks.isNotEmpty()) {
                    item(key = "dj_tracks_header") {
                        Text(
                            text = stringResource(R.string.ai_dj_curated_set_title, aiDjState.curatedTracks.size),
                            style = MaterialTheme.typography.titleMedium,
                            color = InkPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    itemsIndexed(aiDjState.curatedTracks, key = { _, t -> t.id }) { idx, track ->
                        val isPlayingThis = track.id == currentTrackId
                        GlassSurface(
                            shape = RoundedCornerShape(16.dp),
                            containerColor = if (isPlayingThis) SpotifyEmerald.copy(alpha = 0.18f) else GlassFillLight,
                            borderColor = if (isPlayingThis) SpotifyEmerald.copy(alpha = 0.60f) else GlassBorderSubtle,
                            contentPadding = PaddingValues(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPlayDjTrack(track, aiDjState.curatedTracks) }
                                .testTag("ai_dj_track_$idx")
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TrackArtwork(track = track, size = 46.dp, cornerRadius = 11.dp)
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = track.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (isPlayingThis) SpotifyEmerald else InkPrimary,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = track.artist,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = InkSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = formatDuration(track.durationSec),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = InkMuted
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Bottom Action Bar: Voice Mute | Switch Vibe CTA | Stop DJ
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                IconButton(
                    onClick = onToggleVoiceMute,
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(GlassFillLight)
                        .border(0.8.dp, GlassBorderSubtle, CircleShape)
                        .testTag("ai_dj_voice_mute_button")
                ) {
                    Icon(
                        imageVector = if (aiDjState.isVoiceMuted) {
                            Icons.AutoMirrored.Filled.VolumeOff
                        } else {
                            Icons.AutoMirrored.Filled.VolumeUp
                        },
                        contentDescription = stringResource(R.string.ai_dj_toggle_voice),
                        tint = if (aiDjState.isVoiceMuted) InkMuted else SpotifyEmerald
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .clip(RoundedCornerShape(50))
                        .background(SpotifyEmerald)
                        .tactilePressScale(
                            pressedScale = 0.96f,
                            enableHaptic = true,
                            onClick = { if (!aiDjState.isGenerating) onStartOrSwitchVibe(null) }
                        )
                        .testTag("ai_dj_switch_vibe_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (aiDjState.isActive) Icons.Default.Refresh else Icons.Default.PlayArrow,
                            contentDescription = null,
                            tint = ObsidianBase,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = stringResource(
                                if (aiDjState.isActive) R.string.ai_dj_switch_vibe
                                else R.string.ai_dj_start_session
                            ),
                            style = MaterialTheme.typography.titleSmall,
                            color = ObsidianBase,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }

                if (aiDjState.isActive) {
                    IconButton(
                        onClick = onStopDj,
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(AuraRose.copy(alpha = 0.16f))
                            .border(0.8.dp, AuraRose.copy(alpha = 0.45f), CircleShape)
                            .testTag("ai_dj_stop_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Stop,
                            contentDescription = stringResource(R.string.ai_dj_stop_session),
                            tint = AuraRose
                        )
                    }
                }
            }
        }
    }
}

/**
 * Full-Screen Dynamic Daylist Detail Modal with Play All, Refresh, Save to Library, and tracklist.
 */
@Composable
fun DaylistDetailModal(
    daylistState: DaylistUiState,
    currentTrackId: String?,
    onDismiss: () -> Unit,
    onPlayTrackAt: (Int) -> Unit,
    onRefreshDaylist: () -> Unit,
    onSaveDaylist: () -> Unit
) {
    BackHandler(onBack = onDismiss)
    val slot = daylistState.slot

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        slot.gradientStart,
                        slot.gradientMid.copy(alpha = 0.65f),
                        ObsidianBase,
                        ObsidianBase
                    )
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("daylist_detail_modal"),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = SpotifyEmerald,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.daylist_badge),
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                        fontWeight = FontWeight.ExtraBold
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onRefreshDaylist,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("daylist_modal_refresh_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = stringResource(R.string.related_vibe_refresh),
                            tint = Color.White
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("daylist_modal_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.close_action),
                            tint = Color.White
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = daylistState.title,
                style = MaterialTheme.typography.headlineMedium,
                color = Color.White,
                fontWeight = FontWeight.ExtraBold
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = daylistState.subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.86f)
            )
            if (daylistState.nextUpdateLabel.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.daylist_next_update, daylistState.nextUpdateLabel),
                    style = MaterialTheme.typography.labelMedium,
                    color = SpotifyEmerald,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(50))
                        .background(SpotifyEmerald)
                        .tactilePressScale(
                            pressedScale = 0.96f,
                            enableHaptic = true,
                            onClick = { onPlayTrackAt(0) }
                        )
                        .testTag("daylist_modal_play_all_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = null,
                            tint = ObsidianBase
                        )
                        Text(
                            text = stringResource(R.string.play_all),
                            style = MaterialTheme.typography.labelLarge,
                            color = ObsidianBase,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .height(48.dp)
                        .clip(RoundedCornerShape(50))
                        .background(GlassFillLight)
                        .border(0.85.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(50))
                        .clickable(onClick = onSaveDaylist)
                        .padding(horizontal = 16.dp)
                        .testTag("daylist_modal_save_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (daylistState.isSavedToLibrary) Icons.Default.BookmarkAdded else Icons.Default.BookmarkBorder,
                            contentDescription = null,
                            tint = if (daylistState.isSavedToLibrary) SpotifyEmerald else Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = stringResource(
                                if (daylistState.isSavedToLibrary) R.string.daylist_saved_badge
                                else R.string.daylist_save_playlist
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 18.dp)
            ) {
                itemsIndexed(daylistState.tracks, key = { _, t -> t.id }) { idx, track ->
                    val isCurrent = track.id == currentTrackId
                    GlassSurface(
                        shape = RoundedCornerShape(16.dp),
                        containerColor = if (isCurrent) SpotifyEmerald.copy(alpha = 0.18f) else GlassFillLight,
                        borderColor = if (isCurrent) SpotifyEmerald.copy(alpha = 0.56f) else GlassBorderSubtle,
                        contentPadding = PaddingValues(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPlayTrackAt(idx) }
                            .testTag("daylist_track_$idx")
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TrackArtwork(track = track, size = 46.dp, cornerRadius = 10.dp)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = track.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (isCurrent) SpotifyEmerald else InkPrimary,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = track.artist,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = InkSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = formatDuration(track.durationSec),
                                style = MaterialTheme.typography.labelSmall,
                                color = InkMuted
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 3-State Spotify Smart Shuffle Icon Button (OFF -> STANDARD -> SMART ✨).
 */
@Composable
fun SmartShuffleControlButton(
    shuffleMode: com.example.player.ShuffleMode,
    isLoadingSmart: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isSmart = shuffleMode == com.example.player.ShuffleMode.SMART
    val isStandard = shuffleMode == com.example.player.ShuffleMode.STANDARD
    val tint = when (shuffleMode) {
        com.example.player.ShuffleMode.SMART -> SpotifyEmerald
        com.example.player.ShuffleMode.STANDARD -> Color.White
        com.example.player.ShuffleMode.OFF -> Color.White.copy(alpha = 0.55f)
    }

    IconButton(
        onClick = onClick,
        modifier = modifier
            .size(48.dp)
            .testTag("shuffle_button")
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (isLoadingSmart) {
                CircularProgressIndicator(
                    color = SpotifyEmerald,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(22.dp)
                )
            } else {
                Icon(
                    imageVector = Icons.Default.Shuffle,
                    contentDescription = when (shuffleMode) {
                        com.example.player.ShuffleMode.OFF -> stringResource(R.string.smart_shuffle_off)
                        com.example.player.ShuffleMode.STANDARD -> stringResource(R.string.smart_shuffle_standard)
                        com.example.player.ShuffleMode.SMART -> stringResource(R.string.smart_shuffle_active)
                    },
                    tint = tint,
                    modifier = Modifier.size(23.dp)
                )
                if (isSmart) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = SpotifyEmerald,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .size(12.dp)
                    )
                }
                if (isStandard || isSmart) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(top = 28.dp)
                            .size(4.5.dp)
                            .clip(CircleShape)
                            .background(if (isSmart) SpotifyEmerald else Color.White)
                    )
                }
            }
        }
    }
}
