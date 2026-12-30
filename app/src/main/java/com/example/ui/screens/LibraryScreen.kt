package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.DownloadStatus
import com.example.model.ListeningHistoryEntry
import com.example.model.OfflineTrackRecord
import com.example.model.Track
import com.example.model.UserPlaylist
import com.example.model.formatFileSize
import com.example.ui.components.AccountSyncStatusCard
import com.example.ui.components.AuraAccountInfo
import com.example.ui.components.AuraSpringDialog
import com.example.ui.components.GlassSurface
import com.example.ui.components.GlassTrackRow
import com.example.ui.components.TrackArtwork
import com.example.ui.components.buildAppleSmartPlaylists
import com.example.ui.components.tactilePressScale
import com.example.ui.theme.AuraCyan
import com.example.ui.theme.AuraRose
import com.example.ui.theme.AuraViolet
import com.example.ui.theme.GlassBorderBright
import com.example.ui.theme.GlassBorderSubtle
import com.example.ui.theme.GlassFillDark
import com.example.ui.theme.GlassFillLight
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary

@Composable
fun LibraryScreen(
    account: AuraAccountInfo,
    isAuthBusy: Boolean = false,
    likedSongs: List<Track>,
    playlists: List<UserPlaylist>,
    localTracks: List<Track>,
    offlineTracks: List<OfflineTrackRecord>,
    offlineStorageBytes: Long,
    downloadStates: Map<String, DownloadStatus>,
    currentTrackId: String?,
    likedTrackIds: Set<String>,
    isEqualizerEnabled: Boolean,
    accentColor: Color,
    bottomContentPadding: Dp,
    onSignInWithGoogle: () -> Unit = {},
    onSignOut: () -> Unit = {},
    onPlayTrack: (Track, List<Track>) -> Unit,
    onToggleLike: (Track) -> Unit,
    onDownloadTrack: (Track) -> Unit,
    onRemoveOfflineTrack: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onPrioritizeKtvSong: (Track) -> Unit = {},
    onAddToPlaylist: (Track) -> Unit,
    onCreatePlaylist: (String, String) -> Unit,
    onRenamePlaylist: (String, String) -> Unit,
    onDeletePlaylist: (String) -> Unit,
    onRemoveFromPlaylist: (UserPlaylist, Track) -> Unit,
    onImportLocalAudio: () -> Unit,
    onOpenEqualizer: () -> Unit,
    isKaraokeMode: Boolean = false,
    downloadedOnlyMode: Boolean = false,
    isBulkDownloadsPaused: Boolean = false,
    onOpenAnalytics: () -> Unit = {},
    onToggleDownloadedOnly: (Boolean) -> Unit = {},
    onPauseAllDownloads: () -> Unit = {},
    onResumeAllDownloads: () -> Unit = {},
    onRetryFailedDownloads: () -> Unit = {},
    listeningHistory: List<ListeningHistoryEntry> = emptyList(),
    modifier: Modifier = Modifier
) {
    var selectedPlaylistId by remember { mutableStateOf<String?>(null) }
    var selectedSmartPlaylistId by remember { mutableStateOf<String?>(null) }
    var showLikedDetail by remember { mutableStateOf(false) }
    var showOfflineDetail by remember { mutableStateOf(false) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<UserPlaylist?>(null) }

    val smartPlaylists = remember(likedSongs, listeningHistory) {
        buildAppleSmartPlaylists(likedSongs, listeningHistory)
    }
    val selectedPlaylist = playlists.firstOrNull { it.id == selectedPlaylistId }
    val selectedSmartPlaylist = smartPlaylists.firstOrNull { it.id == selectedSmartPlaylistId }
    val detailRouteKey: String = when {
        selectedPlaylist != null -> "playlist_${selectedPlaylist.id}"
        selectedSmartPlaylist != null -> "smart_${selectedSmartPlaylist.id}"
        showLikedDetail -> "liked"
        showOfflineDetail -> "offline"
        else -> "root"
    }

    if (detailRouteKey != "root") {
        BackHandler {
            selectedPlaylistId = null
            selectedSmartPlaylistId = null
            showLikedDetail = false
            showOfflineDetail = false
        }
    }

    val offlineEmerald = Color(0xFF10B981)
    val offlineTrackList = remember(offlineTracks) { offlineTracks.map { it.track } }
    val uniqueLocalTracks = remember(localTracks) { localTracks.distinctBy { it.id } }
    val liquidGlassEnabled = com.example.ui.components.LocalLiquidGlassEnabled.current

    AnimatedContent(
        targetState = detailRouteKey,
        transitionSpec = {
            if (!liquidGlassEnabled) {
                fadeIn(tween(140)) togetherWith fadeOut(tween(100))
            } else {
                val pushingDetail = initialState == "root" && targetState != "root"
                if (pushingDetail) {
                    (slideInHorizontally(
                        animationSpec = spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow)
                    ) { it / 3 } + fadeIn(tween(220)) + scaleIn(initialScale = 0.97f, animationSpec = tween(220))) togetherWith
                        (slideOutHorizontally(tween(200)) { -it / 5 } + fadeOut(tween(170)) + scaleOut(targetScale = 0.96f, animationSpec = tween(170)))
                } else {
                    (slideInHorizontally(
                        animationSpec = spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow)
                    ) { -it / 5 } + fadeIn(tween(220)) + scaleIn(initialScale = 0.96f, animationSpec = tween(220))) togetherWith
                        (slideOutHorizontally(tween(200)) { it / 3 } + fadeOut(tween(170)) + scaleOut(targetScale = 0.97f, animationSpec = tween(170)))
                }
            }
        },
        modifier = modifier.fillMaxSize(),
        label = "library_navigation_transition"
    ) { route ->
        val activePlaylist = if (route.startsWith("playlist_")) {
            playlists.firstOrNull { "playlist_${it.id}" == route }
        } else null
        val activeSmartPlaylist = if (route.startsWith("smart_")) {
            smartPlaylists.firstOrNull { "smart_${it.id}" == route }
        } else null

        if (activePlaylist != null) {
            PlaylistDetailView(
                title = activePlaylist.name,
                subtitle = "${activePlaylist.tracks.size} saved tracks",
                tracks = activePlaylist.tracks,
                currentTrackId = currentTrackId,
                likedTrackIds = likedTrackIds,
                downloadStates = downloadStates,
                accentColor = accentColor,
                bottomContentPadding = bottomContentPadding,
                onBack = { selectedPlaylistId = null },
                onPlayTrack = onPlayTrack,
                onToggleLike = onToggleLike,
                onDownloadTrack = onDownloadTrack,
                onRemoveOfflineTrack = onRemoveOfflineTrack,
                onAddToQueue = onAddToQueue,
                onPrioritizeKtvSong = onPrioritizeKtvSong,
                onAddToPlaylist = onAddToPlaylist,
                isKaraokeMode = isKaraokeMode,
                onRename = { renameTarget = activePlaylist },
                onDelete = {
                    onDeletePlaylist(activePlaylist.id)
                    selectedPlaylistId = null
                },
                onRemoveTrack = { track -> onRemoveFromPlaylist(activePlaylist, track) }
            )
        } else if (activeSmartPlaylist != null) {
            PlaylistDetailView(
                title = stringResource(activeSmartPlaylist.titleRes),
                subtitle = "${activeSmartPlaylist.tracks.size} tracks",
                tracks = activeSmartPlaylist.tracks,
                currentTrackId = currentTrackId,
                likedTrackIds = likedTrackIds,
                downloadStates = downloadStates,
                accentColor = activeSmartPlaylist.accent,
                bottomContentPadding = bottomContentPadding,
                onBack = { selectedSmartPlaylistId = null },
                onPlayTrack = onPlayTrack,
                onToggleLike = onToggleLike,
                onDownloadTrack = onDownloadTrack,
                onRemoveOfflineTrack = onRemoveOfflineTrack,
                onAddToQueue = onAddToQueue,
                onPrioritizeKtvSong = onPrioritizeKtvSong,
                onAddToPlaylist = onAddToPlaylist,
                isKaraokeMode = isKaraokeMode
            )
        } else if (route == "liked") {
            PlaylistDetailView(
                title = stringResource(R.string.liked_songs),
                subtitle = "${likedSongs.size} saved favorites",
                tracks = likedSongs,
                currentTrackId = currentTrackId,
                likedTrackIds = likedTrackIds,
                downloadStates = downloadStates,
                accentColor = AuraRose,
                bottomContentPadding = bottomContentPadding,
                onBack = { showLikedDetail = false },
                onPlayTrack = onPlayTrack,
                onToggleLike = onToggleLike,
                onDownloadTrack = onDownloadTrack,
                onRemoveOfflineTrack = onRemoveOfflineTrack,
                onAddToQueue = onAddToQueue,
                onPrioritizeKtvSong = onPrioritizeKtvSong,
                onAddToPlaylist = onAddToPlaylist,
                isKaraokeMode = isKaraokeMode
            )
        } else if (route == "offline") {
            PlaylistDetailView(
                title = stringResource(R.string.offline_downloads_title),
                subtitle = stringResource(
                    R.string.offline_downloads_subtitle,
                    offlineTrackList.size,
                    formatFileSize(offlineStorageBytes)
                ),
                tracks = offlineTrackList,
                currentTrackId = currentTrackId,
                likedTrackIds = likedTrackIds,
                downloadStates = downloadStates,
                accentColor = offlineEmerald,
                bottomContentPadding = bottomContentPadding,
                onBack = { showOfflineDetail = false },
                onPlayTrack = onPlayTrack,
                onToggleLike = onToggleLike,
                onDownloadTrack = onDownloadTrack,
                onRemoveOfflineTrack = onRemoveOfflineTrack,
                onAddToQueue = onAddToQueue,
                onPrioritizeKtvSong = onPrioritizeKtvSong,
                onAddToPlaylist = onAddToPlaylist,
                isKaraokeMode = isKaraokeMode,
                emptyMessage = stringResource(R.string.offline_downloads_empty),
                headerExtraContent = {
                    GlassSurface(
                        shape = RoundedCornerShape(18.dp),
                        containerColor = GlassFillLight,
                        borderColor = offlineEmerald.copy(alpha = 0.36f),
                        contentPadding = PaddingValues(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("offline_bulk_controls_card")
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.v29_downloaded_only_mode),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = InkPrimary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = stringResource(R.string.v29_downloaded_only_mode_desc),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = InkSecondary
                                    )
                                }
                                Switch(
                                    checked = downloadedOnlyMode,
                                    onCheckedChange = onToggleDownloadedOnly,
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color.White,
                                        checkedTrackColor = offlineEmerald
                                    ),
                                    modifier = Modifier.testTag("offline_downloaded_only_switch")
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = if (isBulkDownloadsPaused) onResumeAllDownloads else onPauseAllDownloads,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (isBulkDownloadsPaused) offlineEmerald else GlassFillDark,
                                        contentColor = Color.White
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("offline_pause_resume_all_button")
                                ) {
                                    Icon(
                                        imageVector = if (isBulkDownloadsPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(
                                            if (isBulkDownloadsPaused) R.string.v29_resume_all else R.string.v29_pause_all
                                        ),
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1
                                    )
                                }
                                Button(
                                    onClick = onRetryFailedDownloads,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = AuraCyan.copy(alpha = 0.24f),
                                        contentColor = AuraCyan
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("offline_retry_failed_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Refresh,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.v29_retry_failed),
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = bottomContentPadding),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
            item(key = "library_header", contentType = "header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.nav_library),
                        style = MaterialTheme.typography.headlineMedium,
                        color = InkPrimary
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        GlassSurface(
                            shape = CircleShape,
                            containerColor = accentColor.copy(alpha = 0.20f),
                            borderColor = AuraCyan.copy(alpha = 0.55f),
                            modifier = Modifier.size(48.dp)
                        ) {
                            IconButton(
                                onClick = onOpenAnalytics,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("library_analytics_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.BarChart,
                                    contentDescription = stringResource(R.string.v29_analytics_title),
                                    tint = AuraCyan
                                )
                            }
                        }
                        GlassSurface(
                            shape = CircleShape,
                            containerColor = if (isEqualizerEnabled) AuraCyan.copy(alpha = 0.24f) else GlassFillLight,
                            borderColor = if (isEqualizerEnabled) AuraCyan.copy(alpha = 0.72f) else GlassBorderSubtle,
                            modifier = Modifier.size(48.dp)
                        ) {
                            IconButton(
                                onClick = onOpenEqualizer,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("library_equalizer_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.GraphicEq,
                                    contentDescription = stringResource(R.string.equalizer_title),
                                    tint = if (isEqualizerEnabled) AuraCyan else InkPrimary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }

                        Button(
                            onClick = { showCreateDialog = true },
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("create_playlist_button")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.create_playlist), style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }

            // Google Account & Firebase Cloud Sync Card
            item(key = "library_account_card", contentType = "account_card") {
                AccountSyncStatusCard(
                    account = account,
                    isAuthBusy = isAuthBusy,
                    onSignInWithGoogle = onSignInWithGoogle,
                    onSignOut = onSignOut
                )
            }

            // Liked Songs Hero Card
            item(key = "liked_songs_card", contentType = "hero_card") {
                GlassSurface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .tactilePressScale(pressedScale = 0.97f, enableHaptic = true) { showLikedDetail = true }
                        .testTag("liked_songs_card"),
                    shape = RoundedCornerShape(24.dp),
                    containerColor = AuraRose.copy(alpha = 0.18f),
                    borderColor = AuraRose.copy(alpha = 0.45f),
                    contentPadding = PaddingValues(16.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(58.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(LIKED_ICON_BRUSH),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Favorite,
                                contentDescription = "Liked Songs",
                                tint = Color.White,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.liked_songs),
                                style = MaterialTheme.typography.titleLarge,
                                color = InkPrimary
                            )
                            Text(
                                text = if (likedSongs.isEmpty()) {
                                    stringResource(R.string.empty_liked)
                                } else if (account.isSignedIn) {
                                    stringResource(R.string.library_liked_synced_count, likedSongs.size)
                                } else {
                                    stringResource(R.string.library_liked_local_count, likedSongs.size)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = InkSecondary,
                                maxLines = 2
                            )
                        }
                        if (likedSongs.isNotEmpty()) {
                            IconButton(
                                onClick = { onPlayTrack(likedSongs.first(), likedSongs) },
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(AuraRose.copy(alpha = 0.85f))
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = "Play Liked Songs", tint = Color.White)
                            }
                        }
                    }
                }
            }

            // Offline / Downloaded Hero Card
            item(key = "offline_tracks_card", contentType = "hero_card") {
                GlassSurface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .tactilePressScale(pressedScale = 0.97f, enableHaptic = true) { showOfflineDetail = true }
                        .testTag("offline_tracks_card"),
                    shape = RoundedCornerShape(24.dp),
                    containerColor = offlineEmerald.copy(alpha = 0.16f),
                    borderColor = offlineEmerald.copy(alpha = 0.44f),
                    contentPadding = PaddingValues(16.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(58.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(OFFLINE_ICON_BRUSH),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.DownloadDone,
                                contentDescription = stringResource(R.string.offline_downloads_title),
                                tint = Color.White,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.offline_downloads_title),
                                style = MaterialTheme.typography.titleLarge,
                                color = InkPrimary
                            )
                            Text(
                                text = if (offlineTrackList.isEmpty()) {
                                    stringResource(R.string.offline_downloads_empty)
                                } else {
                                    stringResource(
                                        R.string.offline_downloads_subtitle,
                                        offlineTrackList.size,
                                        formatFileSize(offlineStorageBytes)
                                    )
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = InkSecondary,
                                maxLines = 2
                            )
                        }
                        if (offlineTrackList.isNotEmpty()) {
                            IconButton(
                                onClick = { onPlayTrack(offlineTrackList.first(), offlineTrackList) },
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(offlineEmerald.copy(alpha = 0.85f))
                                    .testTag("play_all_offline_button")
                            ) {
                                Icon(
                                    Icons.Default.PlayArrow,
                                    contentDescription = "Play Offline Downloads",
                                    tint = Color.White
                                )
                            }
                        }
                    }
                }
            }

            // Play Local Audio Files Card (Zero-permission SAF)
            item(key = "import_local_audio_card", contentType = "action_card") {
                GlassSurface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .tactilePressScale(pressedScale = 0.97f, enableHaptic = true, onClick = onImportLocalAudio)
                        .testTag("library_import_local_audio"),
                    shape = RoundedCornerShape(22.dp),
                    containerColor = AuraCyan.copy(alpha = 0.14f),
                    borderColor = AuraCyan.copy(alpha = 0.42f),
                    contentPadding = PaddingValues(16.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(RoundedCornerShape(15.dp))
                                .background(AuraCyan.copy(alpha = 0.25f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.FolderOpen,
                                contentDescription = "Open local audio file",
                                tint = AuraCyan,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.local_audio_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = InkPrimary
                            )
                            Text(
                                text = stringResource(R.string.local_audio_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = InkSecondary
                            )
                        }
                    }
                }
            }

            if (uniqueLocalTracks.isNotEmpty()) {
                item(key = "local_files_header", contentType = "section_header") {
                    Text(
                        text = "Opened Local Files",
                        style = MaterialTheme.typography.titleMedium,
                        color = InkSecondary
                    )
                }
                itemsIndexed(
                    items = uniqueLocalTracks,
                    key = { _, it -> "local_${it.id}" },
                    contentType = { _, _ -> "track_row" }
                ) { _, track ->
                    GlassTrackRow(
                        track = track,
                        isPlayingNow = track.id == currentTrackId,
                        isLiked = track.id in likedTrackIds,
                        accentColor = accentColor,
                        onClick = { onPlayTrack(track, uniqueLocalTracks) },
                        onLikeClick = { onToggleLike(track) },
                        onAddToQueue = { onAddToQueue(track) },
                        onPrioritizeKtv = { onPrioritizeKtvSong(track) },
                        onAddToPlaylist = { onAddToPlaylist(track) },
                        isKaraokeMode = isKaraokeMode,
                        modifier = Modifier.animateItem()
                    )
                }
            }

            // Smart Playlists Section (auto-derived from listening history & likes)
            if (smartPlaylists.isNotEmpty()) {
                item(key = "smart_playlists_header", contentType = "section_header") {
                    Text(
                        text = stringResource(R.string.smart_playlists_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = InkPrimary
                    )
                }
                items(
                    items = smartPlaylists,
                    key = { "smart_${it.id}" },
                    contentType = { "smart_playlist_card" }
                ) { sp ->
                    GlassSurface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateItem()
                            .tactilePressScale(pressedScale = 0.97f, enableHaptic = true) { selectedSmartPlaylistId = sp.id }
                            .testTag("smart_playlist_card_${sp.id}"),
                        shape = RoundedCornerShape(20.dp),
                        containerColor = sp.accent.copy(alpha = 0.14f),
                        borderColor = sp.accent.copy(alpha = 0.42f),
                        contentPadding = PaddingValues(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(50.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(sp.accent.copy(alpha = 0.24f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = sp.icon,
                                    contentDescription = stringResource(sp.titleRes),
                                    tint = sp.accent,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(sp.titleRes),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = InkPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${sp.tracks.size} tracks",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = InkSecondary
                                )
                            }
                            IconButton(
                                onClick = { onPlayTrack(sp.tracks.first(), sp.tracks) },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("play_smart_playlist_${sp.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PlayArrow,
                                    contentDescription = stringResource(sp.titleRes),
                                    tint = sp.accent
                                )
                            }
                        }
                    }
                }
            }

            // Custom Playlists Section
            item(key = "your_playlists_header", contentType = "section_header") {
                Text(
                    text = stringResource(R.string.your_playlists),
                    style = MaterialTheme.typography.titleLarge,
                    color = InkPrimary
                )
            }

            if (playlists.isEmpty()) {
                item(key = "empty_playlists_card", contentType = "empty_state") {
                    GlassSurface(
                        shape = RoundedCornerShape(22.dp),
                        contentPadding = PaddingValues(24.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = Icons.Default.QueueMusic,
                                contentDescription = null,
                                tint = InkSecondary,
                                modifier = Modifier.size(36.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = stringResource(R.string.empty_playlists),
                                style = MaterialTheme.typography.bodyMedium,
                                color = InkSecondary
                            )
                        }
                    }
                }
            } else {
                itemsIndexed(
                    items = playlists,
                    key = { _, it -> "playlist_${it.id}" },
                    contentType = { _, _ -> "playlist_card" }
                ) { _, playlist ->
                    GlassSurface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateItem()
                            .tactilePressScale(pressedScale = 0.97f, enableHaptic = true) { selectedPlaylistId = playlist.id }
                            .testTag("playlist_card_${playlist.id}"),
                        shape = RoundedCornerShape(20.dp),
                        containerColor = GlassFillLight,
                        borderColor = GlassBorderSubtle,
                        contentPadding = PaddingValues(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val firstTrack = playlist.tracks.firstOrNull()
                            if (firstTrack != null) {
                                TrackArtwork(track = firstTrack, size = 56.dp, cornerRadius = 14.dp)
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(accentColor.copy(alpha = 0.25f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.QueueMusic,
                                        contentDescription = null,
                                        tint = InkPrimary
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = playlist.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = InkPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${playlist.tracks.size} tracks",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = InkSecondary
                                )
                            }
                            if (playlist.tracks.isNotEmpty()) {
                                IconButton(
                                    onClick = { onPlayTrack(playlist.tracks.first(), playlist.tracks) },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PlayArrow,
                                        contentDescription = "Play ${playlist.name}",
                                        tint = InkPrimary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    }

    if (showCreateDialog) {
        var name by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        AuraSpringDialog(
            onDismiss = { showCreateDialog = false },
            accentColor = accentColor
        ) { animatedDismiss ->
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Create Playlist",
                    style = MaterialTheme.typography.titleLarge,
                    color = InkPrimary,
                    fontWeight = FontWeight.Bold
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= 100) name = it },
                    label = { Text("Playlist name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("playlist_name_input")
                )
                OutlinedTextField(
                    value = desc,
                    onValueChange = { if (it.length <= 200) desc = it },
                    label = { Text("Description (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = animatedDismiss,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("Cancel", color = InkSecondary)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            onCreatePlaylist(name, desc)
                            animatedDismiss()
                        },
                        enabled = name.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("Create")
                    }
                }
            }
        }
    }

    renameTarget?.let { target ->
        var newName by remember(target.id) { mutableStateOf(target.name) }
        AuraSpringDialog(
            onDismiss = { renameTarget = null },
            accentColor = accentColor
        ) { animatedDismiss ->
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Rename Playlist",
                    style = MaterialTheme.typography.titleLarge,
                    color = InkPrimary,
                    fontWeight = FontWeight.Bold
                )
                OutlinedTextField(
                    value = newName,
                    onValueChange = { if (it.length <= 100) newName = it },
                    label = { Text("New name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = animatedDismiss,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("Cancel", color = InkSecondary)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            onRenamePlaylist(target.id, newName)
                            animatedDismiss()
                        },
                        enabled = newName.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("Save")
                    }
                }
            }
        }
    }
}

private val LIKED_ICON_BRUSH = Brush.linearGradient(listOf(AuraRose, AuraViolet))
private val OFFLINE_ICON_BRUSH = Brush.linearGradient(listOf(Color(0xFF10B981), AuraCyan))

@Composable
private fun PlaylistDetailView(
    title: String,
    subtitle: String,
    tracks: List<Track>,
    currentTrackId: String?,
    likedTrackIds: Set<String>,
    downloadStates: Map<String, DownloadStatus>,
    accentColor: Color,
    bottomContentPadding: Dp,
    onBack: () -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onToggleLike: (Track) -> Unit,
    onDownloadTrack: (Track) -> Unit,
    onRemoveOfflineTrack: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onPrioritizeKtvSong: (Track) -> Unit = {},
    onAddToPlaylist: (Track) -> Unit,
    isKaraokeMode: Boolean = false,
    onRename: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    onRemoveTrack: ((Track) -> Unit)? = null,
    emptyMessage: String = "No songs here yet. Tap the menu on any song to add it!",
    headerExtraContent: (@Composable () -> Unit)? = null
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = bottomContentPadding),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "playlist_detail_header", contentType = "detail_header") {
            GlassSurface(
                shape = RoundedCornerShape(24.dp),
                containerColor = accentColor.copy(alpha = 0.20f),
                borderColor = GlassBorderBright,
                contentPadding = PaddingValues(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to Library",
                            tint = InkPrimary
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleLarge,
                            color = InkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = InkSecondary
                        )
                    }
                    if (onRename != null) {
                        IconButton(onClick = onRename, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Default.Edit, contentDescription = "Rename playlist", tint = InkPrimary)
                        }
                    }
                    if (onDelete != null) {
                        IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete playlist", tint = AuraRose)
                        }
                    }
                }
            }
        }

        if (headerExtraContent != null) {
            item(key = "playlist_detail_extra", contentType = "detail_extra") { headerExtraContent() }
        }

        if (tracks.isEmpty()) {
            item(key = "playlist_detail_empty", contentType = "empty_state") {
                GlassSurface(
                    shape = RoundedCornerShape(20.dp),
                    contentPadding = PaddingValues(24.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.AudioFile, contentDescription = null, tint = InkSecondary)
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = emptyMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = InkSecondary
                        )
                    }
                }
            }
        } else {
            item(key = "playlist_detail_play_all", contentType = "play_all_cta") {
                Button(
                    onClick = { onPlayTrack(tracks.first(), tracks) },
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Play All", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
            }
            itemsIndexed(
                items = tracks,
                key = { idx, it -> "pl_track_${idx}_${it.id}" },
                contentType = { _, _ -> "track_row" }
            ) { _, track ->
                GlassTrackRow(
                    track = track,
                    isPlayingNow = track.id == currentTrackId,
                    isLiked = track.id in likedTrackIds,
                    accentColor = accentColor,
                    onClick = { onPlayTrack(track, tracks) },
                    onLikeClick = { onToggleLike(track) },
                    onAddToQueue = { onAddToQueue(track) },
                    onPrioritizeKtv = { onPrioritizeKtvSong(track) },
                    onAddToPlaylist = { onAddToPlaylist(track) },
                    downloadStatus = downloadStates[track.id] ?: DownloadStatus.Idle,
                    onDownloadClick = { onDownloadTrack(track) },
                    onRemoveDownloadClick = { onRemoveOfflineTrack(track) },
                    extraMenuActionLabel = if (onRemoveTrack != null) "Remove from Playlist" else null,
                    onExtraMenuAction = onRemoveTrack?.let { remove -> { remove(track) } },
                    isKaraokeMode = isKaraokeMode,
                    modifier = Modifier.animateItem()
                )
            }
        }
    }
}
