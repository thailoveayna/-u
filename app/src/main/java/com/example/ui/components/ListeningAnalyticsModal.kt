package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import com.example.R
import com.example.model.AnalyticsRange
import com.example.model.AnalyticsSnapshot
import com.example.ui.theme.AuraCyan
import com.example.ui.theme.AuraEmerald
import com.example.ui.theme.AuraViolet
import com.example.ui.theme.GlassBorderSubtle
import com.example.ui.theme.GlassFillDark
import com.example.ui.theme.GlassFillLight
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * SimpMusic v2.9 Listening Analytics & History dashboard in Obsidian Aurora glass:
 * - Date range filter chips (7 Days, 30 Days, All Time)
 * - Total listening time & session count hero
 * - Top Genres / Moods breakdown with proportion bars
 * - Top Artists with first-listened date, total playtime, and top song by artist
 * - Detailed listening history sessions
 */
@Composable
fun ListeningAnalyticsModal(
    snapshot: AnalyticsSnapshot,
    accentColor: Color,
    onSelectRange: (AnalyticsRange) -> Unit,
    onDismiss: () -> Unit
) {
    AuraSpringDialog(
        onDismiss = onDismiss,
        accentColor = accentColor
    ) { animatedDismiss ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .testTag("listening_analytics_modal"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                listOf(accentColor.copy(alpha = 0.40f), AuraCyan.copy(alpha = 0.30f))
                            )
                        )
                        .border(1.dp, AuraCyan.copy(alpha = 0.55f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.BarChart,
                        contentDescription = null,
                        tint = AuraCyan,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.v29_analytics_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = InkPrimary
                    )
                    Text(
                        text = stringResource(R.string.v29_analytics_subtitle),
                        style = MaterialTheme.typography.labelSmall,
                        color = InkSecondary
                    )
                }
            }

            // Date Range Filter Chips
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val rangeOptions = listOf(
                    AnalyticsRange.SEVEN_DAYS to stringResource(R.string.v29_analytics_7d),
                    AnalyticsRange.THIRTY_DAYS to stringResource(R.string.v29_analytics_30d),
                    AnalyticsRange.ALL_TIME to stringResource(R.string.v29_analytics_all)
                )
                rangeOptions.forEach { (range, label) ->
                    val selected = snapshot.range == range
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (selected) accentColor.copy(alpha = 0.32f) else GlassFillLight)
                            .border(
                                1.dp,
                                if (selected) AuraCyan.copy(alpha = 0.75f) else GlassBorderSubtle,
                                RoundedCornerShape(14.dp)
                            )
                            .tactilePressScale { onSelectRange(range) }
                            .testTag("analytics_range_${range.name.lowercase()}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) Color.White else InkSecondary,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }

            // Hero Stat Card
            GlassSurface(
                shape = RoundedCornerShape(20.dp),
                containerColor = GlassFillDark,
                borderColor = AuraCyan.copy(alpha = 0.38f),
                contentPadding = PaddingValues(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = stringResource(R.string.v29_analytics_total_time),
                            style = MaterialTheme.typography.labelSmall,
                            color = InkSecondary
                        )
                        Text(
                            text = formatDurationHuman(snapshot.totalListenedMs),
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White
                        )
                    }
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.v29_analytics_sessions),
                            style = MaterialTheme.typography.labelSmall,
                            color = InkSecondary
                        )
                        Text(
                            text = "${snapshot.totalSessions}",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = AuraCyan
                        )
                    }
                }
            }

            if (snapshot.totalSessions == 0) {
                GlassSurface(
                    shape = RoundedCornerShape(18.dp),
                    containerColor = GlassFillLight,
                    borderColor = GlassBorderSubtle,
                    contentPadding = PaddingValues(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.v29_analytics_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = InkSecondary
                    )
                }
            } else {
                // Top Genres / Moods
                if (snapshot.topGenres.isNotEmpty()) {
                    GlassSurface(
                        shape = RoundedCornerShape(20.dp),
                        containerColor = GlassFillLight,
                        borderColor = GlassBorderSubtle,
                        contentPadding = PaddingValues(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = stringResource(R.string.v29_analytics_top_genres),
                                style = MaterialTheme.typography.labelMedium,
                                color = AuraCyan,
                                fontWeight = FontWeight.Bold
                            )
                            snapshot.topGenres.forEach { genre ->
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = genre.mood.label,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = InkPrimary,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = "${formatDurationHuman(genre.totalListenedMs)} • ${(genre.shareFraction * 100).toInt()}%",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = InkSecondary
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(7.dp)
                                            .clip(RoundedCornerShape(50))
                                            .background(Color.White.copy(alpha = 0.10f))
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(genre.shareFraction.coerceIn(0.06f, 1f))
                                                .fillMaxHeight()
                                                .clip(RoundedCornerShape(50))
                                                .background(
                                                    Brush.horizontalGradient(listOf(accentColor, AuraCyan))
                                                )
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Top Artists (with First Listened Date, Playtime & Top Song)
                if (snapshot.topArtists.isNotEmpty()) {
                    GlassSurface(
                        shape = RoundedCornerShape(20.dp),
                        containerColor = GlassFillDark,
                        borderColor = GlassBorderSubtle,
                        contentPadding = PaddingValues(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = stringResource(R.string.v29_analytics_top_artists),
                                style = MaterialTheme.typography.labelMedium,
                                color = AuraEmerald,
                                fontWeight = FontWeight.Bold
                            )
                            snapshot.topArtists.take(6).forEachIndexed { idx, artist ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(GlassFillLight)
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(AuraViolet.copy(alpha = 0.30f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "#${idx + 1}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Person,
                                                contentDescription = null,
                                                tint = AuraCyan,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Text(
                                                text = artist.artist,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = InkPrimary,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Text(
                                            text = "${formatDurationHuman(artist.totalListenedMs)} • ${artist.playCount} plays • Since ${formatShortDate(artist.firstListenedAtMs)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = InkSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (artist.topTrackTitle.isNotBlank()) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.MusicNote,
                                                    contentDescription = null,
                                                    tint = AuraEmerald,
                                                    modifier = Modifier.size(12.dp)
                                                )
                                                Text(
                                                    text = "${stringResource(R.string.v29_analytics_top_song)}: ${artist.topTrackTitle}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = AuraEmerald,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Recent Detailed Listening Sessions
                if (snapshot.recentSessions.isNotEmpty()) {
                    GlassSurface(
                        shape = RoundedCornerShape(20.dp),
                        containerColor = GlassFillLight,
                        borderColor = GlassBorderSubtle,
                        contentPadding = PaddingValues(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.History,
                                    contentDescription = null,
                                    tint = AuraCyan,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = stringResource(R.string.v29_analytics_recent_sessions),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = AuraCyan,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            snapshot.recentSessions.take(8).forEach { session ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = session.title,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = InkPrimary,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${session.artist} • ${formatShortDateTime(session.timestampMs)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = InkMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = formatDurationHuman(session.listenedMs),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = AuraCyan,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(
                    onClick = animatedDismiss,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("listening_analytics_close")
                ) {
                    Text(
                        text = stringResource(R.string.close_action),
                        color = AuraCyan,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

private fun formatDurationHuman(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val hrs = totalSec / 3600L
    val mins = (totalSec % 3600L) / 60L
    val secs = totalSec % 60L
    return when {
        hrs > 0 -> "${hrs}h ${mins}m"
        mins > 0 -> "${mins}m ${secs}s"
        else -> "${secs}s"
    }
}

private fun formatShortDate(timestampMs: Long): String {
    if (timestampMs <= 0L) return "—"
    return SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(timestampMs))
}

private fun formatShortDateTime(timestampMs: Long): String {
    if (timestampMs <= 0L) return "—"
    return SimpleDateFormat("MMM d • HH:mm", Locale.getDefault()).format(Date(timestampMs))
}
