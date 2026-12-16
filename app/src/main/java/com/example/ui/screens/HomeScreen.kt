package com.example.ui.screens

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.MusicRegion
import com.example.model.MoodCategory
import com.example.model.Track
import com.example.model.formatDuration
import com.example.ui.components.GlassMoodChip
import com.example.ui.components.GlassShimmerRow
import com.example.ui.components.GlassSurface
import com.example.ui.components.GlassTrackRow
import com.example.ui.components.TrackArtwork
import com.example.ui.components.TrackSourceBadge
import com.example.ui.components.tactilePressScale
import com.example.ui.theme.AuraCyan
import com.example.ui.theme.AuraEmerald
import com.example.ui.theme.GlassBorderBright
import com.example.ui.theme.GlassBorderSubtle
import com.example.ui.theme.GlassFillLight
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.viewmodel.HomeFeedState

@Composable
fun HomeScreen(
    homeState: HomeFeedState,
    activeRegion: MusicRegion,
    currentTrackId: String?,
    likedTrackIds: Set<String>,
    accentColor: Color,
    bottomContentPadding: Dp,
    onSelectMood: (MoodCategory) -> Unit,
    onRefresh: () -> Unit,
    onOpenRegionPicker: () -> Unit,
    onOpenSettings: () -> Unit,
    onImportLocalAudio: () -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onToggleLike: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 12.dp, bottom = bottomContentPadding),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // Floating Frosted Top Header
        item {
            GlassSurface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                shape = RoundedCornerShape(24.dp),
                containerColor = GlassFillLight,
                borderColor = GlassBorderSubtle,
                applyLiquidRefraction = true,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_aura_launcher_art_1797306503917),
                        contentDescription = "AuraMusic icon",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleLarge,
                            color = InkPrimary
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(if (homeState.isFallbackMode) Color(0xFFF59E0B) else AuraEmerald)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = homeState.activeInstance?.removePrefix("https://")
                                    ?: "Built-in Aura Catalog",
                                style = MaterialTheme.typography.labelSmall,
                                color = InkSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    IconButton(
                        onClick = onImportLocalAudio,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("home_local_audio_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.AudioFile,
                            contentDescription = "Play local audio file",
                            tint = InkPrimary
                        )
                    }
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("open_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Tune,
                            contentDescription = "Account and Piped server settings",
                            tint = InkPrimary
                        )
                    }
                }
            }
        }

        // Mood & Country Region Chips Row
        item {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                item {
                    GlassSurface(
                        shape = RoundedCornerShape(50),
                        containerColor = AuraCyan.copy(alpha = 0.20f),
                        borderColor = AuraCyan.copy(alpha = 0.65f),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        modifier = Modifier
                            .tactilePressScale(
                                pressedScale = 0.93f,
                                enableHaptic = true,
                                onClick = onOpenRegionPicker
                            )
                            .testTag("home_region_chip")
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.LocationOn,
                                contentDescription = "Change music region",
                                tint = AuraCyan,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "${activeRegion.flag} ${activeRegion.name}",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
                items(MoodCategory.entries) { mood ->
                    GlassMoodChip(
                        label = mood.label,
                        selected = homeState.selectedMood == mood,
                        accentColor = accentColor,
                        onClick = { onSelectMood(mood) },
                        modifier = Modifier.testTag("mood_chip_${mood.name.lowercase()}")
                    )
                }
            }
        }

        // Quick Picks 2-Column Compact Frosted Glass Grid
        item {
            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.quick_picks),
                        style = MaterialTheme.typography.headlineSmall,
                        color = InkPrimary
                    )
                    IconButton(
                        onClick = onRefresh,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("refresh_home_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Refresh recommendations",
                            tint = InkSecondary
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                if (homeState.isLoading && homeState.quickPicks.isEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        GlassShimmerRow()
                        GlassShimmerRow()
                    }
                } else {
                    val rows = homeState.quickPicks.chunked(2)
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        rows.forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                pair.forEach { track ->
                                    QuickPickGlassTile(
                                        track = track,
                                        isActive = track.id == currentTrackId,
                                        accentColor = accentColor,
                                        onClick = { onPlayTrack(track, homeState.trendingTracks) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                if (pair.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }

        // Featured Horizontal Glass Album Cards
        item {
            Column {
                Text(
                    text = if (activeRegion.code == "GLOBAL") {
                        stringResource(R.string.trending_now)
                    } else {
                        "Trending in ${activeRegion.name} ${activeRegion.flag}"
                    },
                    style = MaterialTheme.typography.headlineSmall,
                    color = InkPrimary,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
                Spacer(modifier = Modifier.height(12.dp))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    items(homeState.trendingTracks.take(8), key = { "card_${it.id}" }) { track ->
                        TrendingGlassCard(
                            track = track,
                            isActive = track.id == currentTrackId,
                            accentColor = accentColor,
                            onClick = { onPlayTrack(track, homeState.trendingTracks) }
                        )
                    }
                }
            }
        }

        // Full Feed Track List
        item {
            Text(
                text = if (homeState.selectedMood == MoodCategory.ALL) "Up Next Discovery" else "${homeState.selectedMood.label} Mix",
                style = MaterialTheme.typography.titleLarge,
                color = InkPrimary,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }

        if (homeState.isLoading) {
            items(4) {
                GlassShimmerRow(modifier = Modifier.padding(horizontal = 16.dp))
            }
        } else {
            items(homeState.trendingTracks, key = { "row_${it.id}" }) { track ->
                GlassTrackRow(
                    track = track,
                    isPlayingNow = track.id == currentTrackId,
                    isLiked = track.id in likedTrackIds,
                    accentColor = accentColor,
                    onClick = { onPlayTrack(track, homeState.trendingTracks) },
                    onLikeClick = { onToggleLike(track) },
                    onAddToQueue = { onAddToQueue(track) },
                    onAddToPlaylist = { onAddToPlaylist(track) },
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }
        }
    }
}

@Composable
private fun QuickPickGlassTile(
    track: Track,
    isActive: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    GlassSurface(
        modifier = modifier
            .tactilePressScale(pressedScale = 0.95f, enableHaptic = true, onClick = onClick)
            .testTag("quick_pick_${track.id}"),
        shape = RoundedCornerShape(18.dp),
        containerColor = if (isActive) accentColor.copy(alpha = 0.25f) else GlassFillLight,
        borderColor = if (isActive) accentColor.copy(alpha = 0.72f) else GlassBorderSubtle,
        contentPadding = PaddingValues(8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            TrackArtwork(track = track, size = 48.dp, cornerRadius = 12.dp)
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = InkPrimary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    TrackSourceBadge(sourceType = track.sourceType, compact = true)
                    Text(
                        text = track.artist,
                        style = MaterialTheme.typography.labelSmall,
                        color = InkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun TrendingGlassCard(
    track: Track,
    isActive: Boolean,
    accentColor: Color,
    onClick: () -> Unit
) {
    GlassSurface(
        modifier = Modifier
            .width(164.dp)
            .tactilePressScale(pressedScale = 0.95f, enableHaptic = true, onClick = onClick),
        shape = RoundedCornerShape(22.dp),
        containerColor = if (isActive) accentColor.copy(alpha = 0.24f) else GlassFillLight,
        borderColor = if (isActive) accentColor.copy(alpha = 0.75f) else GlassBorderSubtle,
        contentPadding = PaddingValues(10.dp)
    ) {
        Column {
            Box {
                TrackArtwork(track = track, size = 144.dp, cornerRadius = 16.dp)
                TrackSourceBadge(
                    sourceType = track.sourceType,
                    compact = true,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.90f))
                        .border(1.dp, GlassBorderBright, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = "Play ${track.title}",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleMedium,
                color = InkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = track.artist,
                    style = MaterialTheme.typography.bodySmall,
                    color = InkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (track.durationSec > 0) {
                    Spacer(modifier = Modifier.width(6.dp))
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
