package com.example.ui.components

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
import com.example.R
import com.example.data.MusicRegion
import com.example.model.CuratedSoundCloudPlaylist
import com.example.model.DownloadStatus
import com.example.model.Track
import com.example.model.TrackSource
import com.example.ui.theme.GlassBorderSubtle
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary

private val SoundCloudOrange = Color(0xFFFF5500)
private val SoundCloudAmber = Color(0xFFFF8A3D)

/**
 * Editorial horizontal carousel showcasing ready-made popular playlists fetched live from SoundCloud.
 * Lives inside LAYER A (HomeScreen) so it uses pure Compose gradients/borders (zero liquidBackdropGlass).
 */
@Composable
fun PopularSoundCloudPlaylistsSection(
    playlists: List<CuratedSoundCloudPlaylist>,
    isLoading: Boolean,
    activeRegion: MusicRegion,
    onOpenPlaylist: (CuratedSoundCloudPlaylist) -> Unit,
    onQuickPlayPlaylist: (CuratedSoundCloudPlaylist) -> Unit,
    modifier: Modifier = Modifier
) {
    if (!isLoading && playlists.isEmpty()) return

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("soundcloud_playlists_section")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(SoundCloudOrange, SoundCloudAmber)
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.CloudQueue,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(19.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = stringResource(R.string.sc_playlists_section_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = InkPrimary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (activeRegion.code != "GLOBAL") {
                        Text(
                            text = activeRegion.flag,
                            fontSize = 16.sp
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.sc_playlists_section_subtitle),
                    style = MaterialTheme.typography.labelMedium,
                    color = InkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (isLoading && playlists.isEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(13.dp)
            ) {
                items(4) {
                    SoundCloudPlaylistSkeletonCard()
                }
            }
        } else {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(13.dp),
                modifier = Modifier.testTag("soundcloud_playlists_row")
            ) {
                itemsIndexed(
                    items = playlists,
                    key = { _, pl -> pl.id }
                ) { idx, playlist ->
                    SoundCloudPlaylistCard(
                        playlist = playlist,
                        onOpen = { onOpenPlaylist(playlist) },
                        onQuickPlay = { onQuickPlayPlaylist(playlist) },
                        modifier = Modifier.appleSlidePopIn(
                            index = idx,
                            key = "sc_pl_card_${playlist.id}"
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun SoundCloudPlaylistCard(
    playlist: CuratedSoundCloudPlaylist,
    onOpen: () -> Unit,
    onQuickPlay: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cardShape = RoundedCornerShape(20.dp)
    Column(
        modifier = modifier
            .width(164.dp)
            .clip(cardShape)
            .background(Color(0xFF10131C).copy(alpha = 0.86f))
            .border(
                width = 0.9.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        SoundCloudOrange.copy(alpha = 0.36f),
                        Color.White.copy(alpha = 0.08f)
                    )
                ),
                shape = cardShape
            )
            .tactilePressScale(
                pressedScale = 0.96f,
                enableHaptic = true,
                onClick = onOpen
            )
            .padding(10.dp)
            .testTag("soundcloud_playlist_card_${playlist.id}")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(144.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFF1A1D29))
        ) {
            val coverTrack = remember(playlist.id, playlist.thumbnailUrl) {
                Track(
                    id = playlist.id,
                    title = playlist.title,
                    artist = playlist.curator,
                    thumbnailUrl = playlist.thumbnailUrl,
                    sourceType = TrackSource.SOUNDCLOUD
                )
            }
            TrackArtwork(
                track = coverTrack,
                size = 144.dp,
                cornerRadius = 14.dp,
                isHero = true,
                modifier = Modifier.fillMaxSize()
            )
            // Scrim for crisp badge & FAB contrast
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color.Black.copy(alpha = 0.34f),
                            0.45f to Color.Transparent,
                            1.0f to Color.Black.copy(alpha = 0.78f)
                        )
                    )
            )

            // Top-left vibe pill
            if (playlist.vibeTag.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(7.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(SoundCloudOrange.copy(alpha = 0.90f))
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = playlist.vibeTag,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }

            // Bottom-left track count chip
            if (playlist.trackCount > 0) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 8.dp, bottom = 8.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.Black.copy(alpha = 0.64f))
                        .border(0.6.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 6.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.QueueMusic,
                        contentDescription = null,
                        tint = SoundCloudAmber,
                        modifier = Modifier.size(11.dp)
                    )
                    Text(
                        text = stringResource(R.string.sc_playlists_track_count, playlist.trackCount),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }

            // Bottom-right 48.dp touch-target Quick Play button
            IconButton(
                onClick = onQuickPlay,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(48.dp)
                    .testTag("soundcloud_playlist_play_${playlist.id}")
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                colors = listOf(SoundCloudOrange, SoundCloudAmber)
                            )
                        )
                        .border(1.dp, Color.White.copy(alpha = 0.55f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = stringResource(R.string.sc_playlists_play_now_cd),
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(9.dp))

        Text(
            text = playlist.title,
            style = MaterialTheme.typography.titleSmall,
            color = InkPrimary,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            minLines = 2,
            overflow = TextOverflow.Ellipsis,
            lineHeight = 18.sp
        )
        Spacer(modifier = Modifier.height(3.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Default.CloudQueue,
                contentDescription = null,
                tint = SoundCloudAmber,
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = playlist.curator,
                style = MaterialTheme.typography.bodySmall,
                color = InkMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SoundCloudPlaylistSkeletonCard() {
    Column(
        modifier = Modifier
            .width(164.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0xFF10131C).copy(alpha = 0.72f))
            .border(0.8.dp, GlassBorderSubtle, RoundedCornerShape(20.dp))
            .padding(10.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(144.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color.White.copy(alpha = 0.08f))
        )
        Spacer(modifier = Modifier.height(10.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth(0.85f)
                .height(14.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Color.White.copy(alpha = 0.10f))
        )
        Spacer(modifier = Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth(0.55f)
                .height(11.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(Color.White.copy(alpha = 0.07f))
        )
    }
}

/**
 * Full-screen detail overlay for a SoundCloud popular playlist showing live tracks,
 * Play All, and Save to Library controls.
 */
@Composable
fun SoundCloudPlaylistDetailModal(
    playlist: CuratedSoundCloudPlaylist,
    tracks: List<Track>,
    isLoading: Boolean,
    currentTrackId: String?,
    likedTrackIds: Set<String>,
    downloadStates: Map<String, DownloadStatus>,
    accentColor: Color,
    isKaraokeMode: Boolean,
    onDismiss: () -> Unit,
    onPlayAll: () -> Unit,
    onSaveToLibrary: () -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onToggleLike: (Track) -> Unit,
    onDownloadTrack: (Track) -> Unit,
    onRemoveOfflineTrack: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onPrioritizeKtvSong: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onDismiss)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    0.0f to Color(0xFF21120B),
                    0.28f to Color(0xFF0E0F17),
                    1.0f to Color(0xFF07080E)
                )
            )
            .clickable(enabled = true, onClick = {}) // Intercept clicks cleanly
            .testTag("soundcloud_playlist_detail_modal")
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(key = "sc_detail_header") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("soundcloud_playlist_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.sc_playlists_close_cd),
                                tint = InkPrimary
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(SoundCloudOrange.copy(alpha = 0.18f))
                                .border(0.8.dp, SoundCloudOrange.copy(alpha = 0.50f), RoundedCornerShape(50))
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CloudQueue,
                                contentDescription = null,
                                tint = SoundCloudAmber,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "SoundCloud",
                                style = MaterialTheme.typography.labelMedium,
                                color = SoundCloudAmber,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val heroThumb = playlist.thumbnailUrl.ifBlank { tracks.firstOrNull()?.thumbnailUrl.orEmpty() }
                        val heroCoverTrack = remember(playlist.id, heroThumb) {
                            Track(
                                id = playlist.id,
                                title = playlist.title,
                                artist = playlist.curator,
                                thumbnailUrl = heroThumb,
                                sourceType = TrackSource.SOUNDCLOUD
                            )
                        }
                        TrackArtwork(
                            track = heroCoverTrack,
                            size = 120.dp,
                            cornerRadius = 20.dp,
                            isHero = true
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            if (playlist.vibeTag.isNotBlank()) {
                                Text(
                                    text = playlist.vibeTag.uppercase(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SoundCloudAmber,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 0.8.sp
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                            }
                            Text(
                                text = playlist.title,
                                style = MaterialTheme.typography.titleLarge,
                                color = InkPrimary,
                                fontWeight = FontWeight.Bold,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            val resolvedCount = if (tracks.isNotEmpty()) tracks.size else playlist.trackCount
                            val countText = if (resolvedCount > 0) {
                                " · " + stringResource(R.string.sc_playlists_track_count, resolvedCount)
                            } else ""
                            Text(
                                text = "${playlist.curator}$countText",
                                style = MaterialTheme.typography.bodyMedium,
                                color = InkSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Action CTAs (Play All + Save to Library), both >= 48.dp touch target height
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(
                                    Brush.horizontalGradient(
                                        colors = listOf(SoundCloudOrange, SoundCloudAmber)
                                    )
                                )
                                .tactilePressScale(
                                    pressedScale = 0.96f,
                                    enableHaptic = true,
                                    onClick = onPlayAll
                                )
                                .testTag("soundcloud_playlist_play_all_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PlayArrow,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                                Text(
                                    text = stringResource(R.string.sc_playlists_play_all),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color.White.copy(alpha = 0.08f))
                                .border(0.9.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(16.dp))
                                .tactilePressScale(
                                    pressedScale = 0.96f,
                                    enableHaptic = true,
                                    onClick = onSaveToLibrary
                                )
                                .testTag("soundcloud_playlist_save_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.PlaylistAdd,
                                    contentDescription = null,
                                    tint = InkPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = stringResource(R.string.sc_playlists_save_library),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = InkPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                }
            }

            if (isLoading && tracks.isEmpty()) {
                item(key = "sc_detail_loading") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(
                            color = SoundCloudOrange,
                            strokeWidth = 2.6.dp,
                            modifier = Modifier.size(30.dp)
                        )
                        Text(
                            text = stringResource(R.string.sc_playlists_loading_tracks),
                            style = MaterialTheme.typography.bodyMedium,
                            color = InkSecondary
                        )
                        GlassShimmerRow()
                        GlassShimmerRow()
                        GlassShimmerRow()
                    }
                }
            } else if (tracks.isEmpty()) {
                item(key = "sc_detail_empty") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 36.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.MusicNote,
                            contentDescription = null,
                            tint = InkMuted,
                            modifier = Modifier.size(36.dp)
                        )
                        Text(
                            text = stringResource(R.string.sc_playlists_empty_tracks),
                            style = MaterialTheme.typography.bodyMedium,
                            color = InkSecondary
                        )
                    }
                }
            } else {
                itemsIndexed(
                    items = tracks,
                    key = { idx, t -> "sc_pl_tr_${idx}_${t.id}" }
                ) { idx, track ->
                    GlassTrackRow(
                        track = track,
                        isPlayingNow = track.id == currentTrackId,
                        isLiked = track.id in likedTrackIds,
                        accentColor = accentColor,
                        isKaraokeMode = isKaraokeMode,
                        onClick = { onPlayTrack(track, tracks) },
                        onLikeClick = { onToggleLike(track) },
                        onAddToQueue = { onAddToQueue(track) },
                        onPrioritizeKtv = { onPrioritizeKtvSong(track) },
                        onAddToPlaylist = { onAddToPlaylist(track) },
                        downloadStatus = downloadStates[track.id] ?: DownloadStatus.Idle,
                        onDownloadClick = { onDownloadTrack(track) },
                        onRemoveDownloadClick = { onRemoveOfflineTrack(track) },
                        modifier = Modifier
                            .padding(horizontal = 16.dp)
                            .appleSlidePopIn(index = idx, key = "sc_detail_row_${track.id}")
                    )
                }
            }
        }
    }
}
