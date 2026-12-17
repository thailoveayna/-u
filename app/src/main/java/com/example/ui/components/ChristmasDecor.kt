package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.SeasonalEventInfo
import com.example.data.SeasonalEventType
import com.example.model.Track
import com.example.model.formatStreamCount
import com.example.ui.theme.AuraCyan
import com.example.ui.theme.GlassBorderBright
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import kotlin.math.PI
import kotlin.math.sin

private val FestiveGold = Color(0xFFFFD68A)
private val FestiveRuby = Color(0xFFFF5C77)
private val FestivePine = Color(0xFF4BE0B4)
private val FestiveFrost = Color(0xFF8BE8FF)

/**
 * Delicate draped Christmas fairy-light garland rendered on a lightweight GPU Canvas along the
 * top screen edge. Uses zero object allocations per frame and never intercepts touch events.
 */
@Composable
fun ChristmasFairyLightsBar(
    visible: Boolean,
    modifier: Modifier = Modifier
) {
    var elapsedSec by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(visible) {
        if (!visible) return@LaunchedEffect
        var lastNanos = 0L
        while (true) {
            withFrameNanos { frameNanos ->
                if (lastNanos != 0L) {
                    val dt = ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    elapsedSec += dt
                }
                lastNanos = frameNanos
            }
        }
    }

    val bulbColors = remember {
        listOf(FestiveGold, FestiveRuby, FestiveFrost, FestivePine, FestiveGold, FestiveRuby)
    }
    val wirePath = remember { Path() }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(450)),
        exit = fadeOut(tween(350)),
        modifier = modifier
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .height(22.dp)
        ) {
            val w = size.width
            val h = size.height
            if (w <= 4f || h <= 4f) return@Canvas

            val festoonCount = 3
            val segmentW = w / festoonCount
            wirePath.reset()
            wirePath.moveTo(0f, 2f * density)
            for (s in 0 until festoonCount) {
                val startX = s * segmentW
                val endX = (s + 1) * segmentW
                val midX = (startX + endX) * 0.5f
                wirePath.quadraticTo(midX, h * 0.72f, endX, 2f * density)
            }
            drawPath(
                path = wirePath,
                color = Color.White.copy(alpha = 0.22f),
                style = Stroke(width = 1.dp.toPx(), cap = StrokeCap.Round)
            )

            val totalBulbs = 15
            for (i in 0 until totalBulbs) {
                val frac = (i + 0.5f) / totalBulbs
                val x = frac * w
                // Approximate draped parabola along each festoon segment
                val localT = (frac * festoonCount) % 1f
                val sag = 4f * localT * (1f - localT)
                val y = (2f * density) + sag * (h * 0.36f) + (2.4f * density)

                val bulbColor = bulbColors[i % bulbColors.size]
                val twinkle = 0.52f + 0.48f * sin(elapsedSec * 2.4f + i * 0.95f)
                val center = Offset(x, y)

                // Soft glow halo
                drawCircle(
                    color = bulbColor.copy(alpha = 0.24f * twinkle),
                    radius = 7.5f * density,
                    center = center
                )
                // Inner warm bulb core
                drawCircle(
                    color = bulbColor.copy(alpha = 0.88f * twinkle + 0.12f),
                    radius = 2.4f * density,
                    center = center
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.75f * twinkle),
                    radius = 1.05f * density,
                    center = Offset(x - 0.5f * density, y - 0.5f * density)
                )
            }
        }
    }
}

/**
 * Seasonal Hot Trend hero banner + event filter pills + ranked stream-count carousel.
 */
@Composable
fun SeasonalHotTrendSection(
    events: List<SeasonalEventInfo>,
    selectedEvent: SeasonalEventInfo?,
    tracks: List<Track>,
    isLoading: Boolean,
    isChristmasDecorEnabled: Boolean,
    currentTrackId: String?,
    accentColor: Color,
    onSelectEvent: (SeasonalEventInfo) -> Unit,
    onToggleChristmasDecor: () -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    modifier: Modifier = Modifier
) {
    val activeEvent = selectedEvent ?: events.firstOrNull() ?: return
    val eventAccent = when (activeEvent.type) {
        SeasonalEventType.CHRISTMAS -> FestiveGold
        SeasonalEventType.LUNAR_NEW_YEAR -> FestiveRuby
        SeasonalEventType.TOP_STREAMS -> AuraCyan
        SeasonalEventType.VALENTINE -> Color(0xFFFF7AA8)
        SeasonalEventType.SUMMER_FEST -> Color(0xFFFFB74D)
    }

    Column(modifier = modifier.fillMaxWidth()) {
        // Festive Hot Trend Hero Banner Card
        val heroShape = RoundedCornerShape(24.dp)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .height(178.dp)
                .clip(heroShape)
                .border(
                    width = 1.dp,
                    brush = Brush.linearGradient(
                        colors = listOf(
                            eventAccent.copy(alpha = 0.62f),
                            Color.White.copy(alpha = 0.20f),
                            FestiveFrost.copy(alpha = 0.34f)
                        )
                    ),
                    shape = heroShape
                )
                .testTag("hot_trend_hero_card")
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_christmas_hot_trend_banner_1797503832458),
                contentDescription = activeEvent.headline,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )

            // Scrim tuned to keep left typography 100% legible while letting festive lights shine on right
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            0.0f to Color(0xE8070B16),
                            0.55f to Color(0xBA0A0E1B),
                            1.0f to Color(0x52080C17)
                        )
                    )
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color.Transparent,
                            0.65f to Color(0x55060912),
                            1.0f to Color(0xD9060912)
                        )
                    )
            )

            // Top-right quick Christmas snowfall/fairy-lights toggle (48dp touch target)
            IconButton(
                onClick = onToggleChristmasDecor,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
                    .size(48.dp)
                    .testTag("toggle_christmas_decor_button")
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(
                            if (isChristmasDecorEnabled) FestiveGold.copy(alpha = 0.24f)
                            else Color(0x880B0F1A)
                        )
                        .border(
                            0.85.dp,
                            if (isChristmasDecorEnabled) FestiveGold.copy(alpha = 0.72f)
                            else Color.White.copy(alpha = 0.24f),
                            CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.AcUnit,
                        contentDescription = stringResource(R.string.christmas_toggle_cd),
                        tint = if (isChristmasDecorEnabled) FestiveGold else Color.White.copy(alpha = 0.65f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 16.dp, end = 52.dp, top = 14.dp, bottom = 14.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Countdown / Live Event Pill
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(eventAccent.copy(alpha = 0.24f))
                            .border(0.75.dp, eventAccent.copy(alpha = 0.65f), RoundedCornerShape(50))
                            .padding(horizontal = 9.dp, vertical = 4.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.LocalFireDepartment,
                                contentDescription = null,
                                tint = eventAccent,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.hot_trend_badge),
                                style = MaterialTheme.typography.labelSmall,
                                color = eventAccent,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.6.sp
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color(0x99101625))
                            .border(0.75.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(50))
                            .padding(horizontal = 9.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = activeEvent.countdownBadge,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.94f),
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Event Title & Subtitle
                Column {
                    Text(
                        text = activeEvent.headline,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontSize = 21.sp,
                            fontWeight = FontWeight.ExtraBold
                        ),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = activeEvent.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.78f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Play All CTA pill
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .defaultMinSize(minHeight = 40.dp)
                        .clip(RoundedCornerShape(50))
                        .background(eventAccent)
                        .tactilePressScale(pressedScale = 0.95f, enableHaptic = true) {
                            val first = tracks.firstOrNull()
                            if (first != null) {
                                onPlayTrack(first, tracks)
                            }
                        }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                        .testTag("hot_trend_play_all_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = null,
                        tint = Color(0xFF0A0D16),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.hot_trend_play_all),
                        style = MaterialTheme.typography.labelLarge,
                        color = Color(0xFF0A0D16),
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Event Filter Pills (Giáng Sinh / Sắp Tết / Top Stream)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(events, key = { it.type.name }) { event ->
                val isSelected = event.type == activeEvent.type
                val pillBg by animateColorAsState(
                    targetValue = if (isSelected) eventAccent.copy(alpha = 0.24f) else Color(0x88131826),
                    animationSpec = tween(180),
                    label = "event_pill_bg"
                )
                val pillBorder by animateColorAsState(
                    targetValue = if (isSelected) eventAccent.copy(alpha = 0.78f) else Color.White.copy(alpha = 0.16f),
                    animationSpec = tween(180),
                    label = "event_pill_border"
                )
                Box(
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(RoundedCornerShape(50))
                        .background(pillBg)
                        .border(1.dp, pillBorder, RoundedCornerShape(50))
                        .tactilePressScale(pressedScale = 0.95f, enableHaptic = true) {
                            onSelectEvent(event)
                        }
                        .padding(horizontal = 15.dp, vertical = 10.dp)
                        .testTag("seasonal_event_chip_${event.type.name.lowercase()}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = event.tabLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (isSelected) Color.White else InkSecondary,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Ranked Hot Trend Tracks Carousel
        if (isLoading && tracks.isEmpty()) {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                GlassShimmerRow()
            }
        } else if (tracks.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                itemsIndexed(tracks.take(12), key = { _, t -> "ht_${activeEvent.type.name}_${t.id}" }) { index, track ->
                    HotTrendRankedCard(
                        rank = index + 1,
                        track = track,
                        isActive = track.id == currentTrackId,
                        accentColor = eventAccent.takeIf { activeEvent.type != SeasonalEventType.TOP_STREAMS } ?: accentColor,
                        onClick = { onPlayTrack(track, tracks) }
                    )
                }
            }
        }
    }
}

@Composable
private fun HotTrendRankedCard(
    rank: Int,
    track: Track,
    isActive: Boolean,
    accentColor: Color,
    onClick: () -> Unit
) {
    val rankBg = when (rank) {
        1 -> Color(0xFFFFD166)
        2 -> Color(0xFFDDE5F0)
        3 -> Color(0xFFE69F6B)
        else -> Color(0xCC0D1220)
    }
    val rankText = if (rank <= 3) Color(0xFF0A0D16) else Color.White
    val formattedStreams = remember(track.streamCount) { formatStreamCount(track.streamCount) }

    Column(
        modifier = Modifier
            .width(148.dp)
            .tactilePressScale(pressedScale = 0.96f, enableHaptic = true, onClick = onClick)
            .testTag("hot_trend_card_${rank}_${track.id}")
    ) {
        Box {
            TrackArtwork(track = track, size = 148.dp, cornerRadius = 16.dp)

            // Rank Badge (#1 Gold, #2 Silver, #3 Bronze)
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(rankBg)
                    .border(
                        0.75.dp,
                        if (rank <= 3) Color.White.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.24f),
                        RoundedCornerShape(8.dp)
                    )
                    .padding(horizontal = 7.dp, vertical = 3.dp)
            ) {
                Text(
                    text = "#$rank",
                    style = MaterialTheme.typography.labelSmall,
                    color = rankText,
                    fontWeight = FontWeight.ExtraBold
                )
            }

            // Stream count badge at bottom-left when available
            if (formattedStreams.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color(0xCC080C17))
                        .border(0.6.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(50))
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = "\uD83D\uDD25 $formattedStreams",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = FestiveGold,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }

            // Play indicator dot
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(if (isActive) accentColor else Color(0xCC0B0F1A))
                    .border(1.dp, if (isActive) GlassBorderBright else Color.White.copy(alpha = 0.28f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = "Play ${track.title}",
                    tint = if (isActive) Color(0xFF0A0D16) else Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(7.dp))
        Text(
            text = track.title,
            style = MaterialTheme.typography.titleSmall,
            color = if (isActive) accentColor else InkPrimary,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = if (formattedStreams.isNotEmpty()) {
                "${track.artist} • $formattedStreams ${stringResource(R.string.hot_trend_streams_suffix)}"
            } else {
                track.artist
            },
            style = MaterialTheme.typography.labelSmall,
            color = InkMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
