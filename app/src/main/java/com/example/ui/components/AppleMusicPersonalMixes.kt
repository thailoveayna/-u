package com.example.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AnalyticsSnapshot
import com.example.model.ListeningHistoryEntry
import com.example.model.Track
import com.example.ui.theme.AuraChampagne
import com.example.ui.theme.AuraCoral
import com.example.ui.theme.AuraCyan
import com.example.ui.theme.AuraRose
import com.example.ui.theme.AuraViolet
import com.example.ui.theme.GlassBorderSubtle
import com.example.ui.theme.GlassFillLight
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary

data class ApplePersonalMix(
    val id: String,
    @StringRes val titleRes: Int,
    @StringRes val subtitleRes: Int,
    val badgeLabel: String,
    val tracks: List<Track>,
    val gradientStart: Color,
    val gradientEnd: Color,
    val isReplayCard: Boolean = false
)

data class AppleSmartPlaylist(
    val id: String,
    @StringRes val titleRes: Int,
    val accent: Color,
    val icon: ImageVector,
    val tracks: List<Track>
)

private val CHILL_KEYWORDS = listOf(
    "chill", "ballad", "acoustic", "lofi", "lo-fi", "night", "piano", "rain", "slow", "sleep", "buồn", "mưa", "đêm", "thư giãn"
)

private val ENERGY_KEYWORDS = listOf(
    "remix", "dance", "pop", "edm", "trap", "party", "upbeat", "vpop", "kpop", "hip hop", "bass", "sôi động", "quẩy", "gym"
)

fun buildApplePersonalMixes(
    likedSongs: List<Track>,
    listeningHistory: List<ListeningHistoryEntry>,
    homePool: List<Track>,
    analytics: AnalyticsSnapshot
): List<ApplePersonalMix> {
    val allPool = (likedSongs + listeningHistory.map { it.track } + homePool).distinctBy { it.id }
    if (allPool.isEmpty()) return emptyList()

    val replayTracks = listeningHistory
        .sortedByDescending { it.playCount }
        .map { it.track }
        .ifEmpty { likedSongs + homePool }
        .distinctBy { it.id }
        .take(25)

    val favoritesTracks = (likedSongs + listeningHistory.filter { it.playCount >= 2 }.map { it.track })
        .ifEmpty { homePool }
        .distinctBy { it.id }
        .take(25)

    val chillMatches = allPool.filter { t ->
        val haystack = "${t.title} ${t.artist}".lowercase()
        CHILL_KEYWORDS.any { haystack.contains(it) }
    }
    val chillTracks = (chillMatches + if (chillMatches.size < 5) allPool.sortedByDescending { it.durationSec } else emptyList())
        .distinctBy { it.id }
        .take(20)

    val energyMatches = allPool.filter { t ->
        val haystack = "${t.title} ${t.artist}".lowercase()
        ENERGY_KEYWORDS.any { haystack.contains(it) }
    }
    val energyTracks = (energyMatches + if (energyMatches.size < 5) allPool.sortedBy { if (it.durationSec > 0) it.durationSec else 999 } else emptyList())
        .distinctBy { it.id }
        .take(20)

    val replayBadge = if (analytics.totalListenedMs >= 60_000L) {
        "${analytics.totalListenedMs / 60_000L}m"
    } else {
        "${replayTracks.size}"
    }

    return listOf(
        ApplePersonalMix(
            id = "mix_replay",
            titleRes = R.string.mix_replay_title,
            subtitleRes = R.string.mix_replay_subtitle,
            badgeLabel = replayBadge,
            tracks = replayTracks,
            gradientStart = AuraChampagne,
            gradientEnd = AuraViolet,
            isReplayCard = true
        ),
        ApplePersonalMix(
            id = "mix_favorites",
            titleRes = R.string.mix_favorites_title,
            subtitleRes = R.string.mix_favorites_subtitle,
            badgeLabel = "${favoritesTracks.size}",
            tracks = favoritesTracks,
            gradientStart = AuraRose,
            gradientEnd = AuraViolet
        ),
        ApplePersonalMix(
            id = "mix_chill",
            titleRes = R.string.mix_chill_title,
            subtitleRes = R.string.mix_chill_subtitle,
            badgeLabel = "${chillTracks.size}",
            tracks = chillTracks,
            gradientStart = AuraCyan,
            gradientEnd = Color(0xFF312E81)
        ),
        ApplePersonalMix(
            id = "mix_energy",
            titleRes = R.string.mix_energy_title,
            subtitleRes = R.string.mix_energy_subtitle,
            badgeLabel = "${energyTracks.size}",
            tracks = energyTracks,
            gradientStart = AuraCoral,
            gradientEnd = AuraChampagne
        )
    ).filter { it.tracks.isNotEmpty() }
}

fun buildAppleSmartPlaylists(
    likedSongs: List<Track>,
    listeningHistory: List<ListeningHistoryEntry>
): List<AppleSmartPlaylist> {
    val topPlayed = listeningHistory
        .sortedByDescending { it.playCount }
        .take(25)
        .map { it.track }

    val recentlyPlayed = listeningHistory
        .sortedByDescending { it.lastPlayedAtMs }
        .take(30)
        .map { it.track }

    val favorites = (likedSongs + listeningHistory.filter { it.playCount >= 2 }.map { it.track })
        .distinctBy { it.id }
        .take(30)

    val recentIds = listeningHistory.take(4).map { it.track.id }.toSet()
    val rediscover = (listeningHistory.drop(4).map { it.track } + likedSongs.filter { it.id !in recentIds })
        .distinctBy { it.id }
        .take(25)

    return listOf(
        AppleSmartPlaylist(
            id = "top_25",
            titleRes = R.string.smart_top_played_title,
            accent = AuraChampagne,
            icon = Icons.Default.BarChart,
            tracks = topPlayed
        ),
        AppleSmartPlaylist(
            id = "recently_played",
            titleRes = R.string.smart_recently_played_title,
            accent = AuraCyan,
            icon = Icons.Default.History,
            tracks = recentlyPlayed
        ),
        AppleSmartPlaylist(
            id = "favorites_mix",
            titleRes = R.string.mix_favorites_title,
            accent = AuraRose,
            icon = Icons.Default.Favorite,
            tracks = favorites
        ),
        AppleSmartPlaylist(
            id = "rediscover_gems",
            titleRes = R.string.smart_rediscover_title,
            accent = AuraViolet,
            icon = Icons.Default.AutoAwesome,
            tracks = rediscover
        )
    ).filter { it.tracks.isNotEmpty() }
}

@Composable
fun AppleListenNowMixesSection(
    mixes: List<ApplePersonalMix>,
    onPlayMix: (ApplePersonalMix) -> Unit,
    onOpenReplayStats: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (mixes.isEmpty()) return
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            Text(
                text = stringResource(R.string.listen_now_mixes_title),
                style = MaterialTheme.typography.headlineSmall,
                color = InkPrimary,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = stringResource(R.string.listen_now_mixes_subtitle),
                style = MaterialTheme.typography.labelMedium,
                color = InkSecondary
            )
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.testTag("apple_listen_now_mixes_row")
        ) {
            items(mixes, key = { it.id }) { mix ->
                GlassSurface(
                    shape = RoundedCornerShape(24.dp),
                    containerColor = GlassFillLight,
                    borderColor = GlassBorderSubtle,
                    contentPadding = PaddingValues(10.dp),
                    modifier = Modifier
                        .width(172.dp)
                        .tactilePressScale(pressedScale = 0.96f, enableHaptic = true) {
                            if (mix.isReplayCard) onOpenReplayStats() else onPlayMix(mix)
                        }
                        .testTag("personal_mix_card_${mix.id}")
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(132.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(
                                    Brush.linearGradient(
                                        colors = listOf(
                                            mix.gradientStart.copy(alpha = 0.65f),
                                            mix.gradientEnd.copy(alpha = 0.78f)
                                        )
                                    )
                                )
                                .border(0.75.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(18.dp))
                                .padding(8.dp)
                        ) {
                            if (mix.tracks.size >= 4) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.align(Alignment.Center)
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        TrackArtwork(track = mix.tracks[0], size = 52.dp, cornerRadius = 10.dp)
                                        TrackArtwork(track = mix.tracks[1], size = 52.dp, cornerRadius = 10.dp)
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        TrackArtwork(track = mix.tracks[2], size = 52.dp, cornerRadius = 10.dp)
                                        TrackArtwork(track = mix.tracks[3], size = 52.dp, cornerRadius = 10.dp)
                                    }
                                }
                            } else {
                                TrackArtwork(
                                    track = mix.tracks.first(),
                                    size = 86.dp,
                                    cornerRadius = 14.dp,
                                    modifier = Modifier.align(Alignment.Center)
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .clip(RoundedCornerShape(50))
                                    .background(Color.Black.copy(alpha = 0.45f))
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = if (mix.isReplayCard) "REPLAY • ${mix.badgeLabel}" else mix.badgeLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            IconButton(
                                onClick = { onPlayMix(mix) },
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.56f))
                                    .border(0.75.dp, Color.White.copy(alpha = 0.32f), CircleShape)
                                    .testTag("play_mix_button_${mix.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PlayArrow,
                                    contentDescription = stringResource(mix.titleRes),
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        Column(
                            modifier = Modifier.padding(horizontal = 2.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = stringResource(mix.titleRes),
                                style = MaterialTheme.typography.titleSmall,
                                color = InkPrimary,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = stringResource(mix.subtitleRes),
                                style = MaterialTheme.typography.labelSmall,
                                color = InkSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}
