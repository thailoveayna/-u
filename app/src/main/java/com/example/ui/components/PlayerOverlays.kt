package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.YouTubeMusicService
import com.example.model.AudioQuality
import com.example.model.SleepTimerMode
import com.example.model.Track
import com.example.model.UserPlaylist
import com.example.model.UserSettings
import com.example.model.formatDurationMs
import com.example.player.PlayerState
import com.example.ui.theme.AuraCyan
import com.example.ui.theme.AuraRose
import com.example.ui.theme.GlassBorderBright
import com.example.ui.theme.GlassBorderSubtle
import com.example.ui.theme.GlassFillDark
import com.example.ui.theme.GlassFillLight
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary

enum class MainNavTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    HOME("Home", Icons.Filled.Home, Icons.Outlined.Home),
    SEARCH("Search", Icons.Filled.Search, Icons.Outlined.Search),
    LIBRARY("Library", Icons.Filled.LibraryMusic, Icons.Outlined.LibraryMusic)
}

@Composable
fun FloatingMiniPlayer(
    playerState: PlayerState,
    isLiked: Boolean,
    onExpand: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onToggleLike: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    modifier: Modifier = Modifier
) {
    val track = playerState.currentTrack ?: return
    val accent = playerState.ambientPalette.primary
    val progress = if (playerState.durationMs > 0L) {
        (playerState.positionMs.toFloat() / playerState.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f
    var swipeAccum by remember { mutableFloatStateOf(0f) }

    GlassSurface(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 560.dp)
            .pointerInput(track.id) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        if (swipeAccum < -75f) onSkipNext()
                        else if (swipeAccum > 75f) onSkipPrevious()
                        swipeAccum = 0f
                    },
                    onDragCancel = { swipeAccum = 0f },
                    onHorizontalDrag = { _, delta -> swipeAccum += delta }
                )
            }
            .clickable(onClick = onExpand)
            .testTag("floating_mini_player"),
        shape = RoundedCornerShape(22.dp),
        containerColor = GlassFillDark,
        borderColor = accent.copy(alpha = 0.55f)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 9.dp)
            ) {
                TrackArtwork(track = track, size = 46.dp, cornerRadius = 12.dp)
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = InkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = track.artist,
                        style = MaterialTheme.typography.bodySmall,
                        color = InkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onToggleLike,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("mini_player_like_button")
                ) {
                    Icon(
                        imageVector = if (isLiked) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                        contentDescription = if (isLiked) "Unlike track" else "Like track",
                        tint = if (isLiked) AuraRose else InkSecondary
                    )
                }
                IconButton(
                    onClick = onTogglePlayPause,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("mini_player_play_pause")
                ) {
                    if (playerState.isBuffering) {
                        CircularProgressIndicator(
                            color = accent,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(22.dp)
                        )
                    } else {
                        Icon(
                            imageVector = if (playerState.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (playerState.isPlaying) "Pause" else "Play",
                            tint = Color.White,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
            }
            // Hairline glowing progress bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.5.dp)
                    .background(Color.White.copy(alpha = 0.10f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress)
                        .fillMaxHeight()
                        .background(
                            Brush.horizontalGradient(
                                listOf(accent, playerState.ambientPalette.secondary)
                            )
                        )
                )
            }
        }
    }
}

@Composable
fun FloatingBottomNavBar(
    selectedTab: MainNavTab,
    accentColor: Color,
    onSelectTab: (MainNavTab) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        GlassSurface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp),
            shape = RoundedCornerShape(30.dp),
            containerColor = GlassFillDark,
            borderColor = GlassBorderBright,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                MainNavTab.entries.forEach { tab ->
                    val selected = tab == selectedTab
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(24.dp))
                            .background(
                                if (selected) accentColor.copy(alpha = 0.30f) else Color.Transparent
                            )
                            .border(
                                width = if (selected) 1.dp else 0.dp,
                                color = if (selected) accentColor.copy(alpha = 0.65f) else Color.Transparent,
                                shape = RoundedCornerShape(24.dp)
                            )
                            .clickable { onSelectTab(tab) }
                            .padding(vertical = 11.dp, horizontal = 8.dp)
                            .testTag("nav_tab_${tab.name.lowercase()}")
                    ) {
                        Icon(
                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                            contentDescription = tab.label,
                            tint = if (selected) Color.White else InkSecondary,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) Color.White else InkSecondary,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun GlassNavigationRail(
    selectedTab: MainNavTab,
    accentColor: Color,
    onSelectTab: (MainNavTab) -> Unit,
    modifier: Modifier = Modifier
) {
    GlassSurface(
        modifier = modifier
            .fillMaxHeight()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(12.dp)
            .width(88.dp),
        shape = RoundedCornerShape(28.dp),
        containerColor = GlassFillDark,
        borderColor = GlassBorderBright,
        contentPadding = PaddingValues(vertical = 20.dp, horizontal = 8.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxHeight(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            MainNavTab.entries.forEach { tab ->
                val selected = tab == selectedTab
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(if (selected) accentColor.copy(alpha = 0.30f) else Color.Transparent)
                        .clickable { onSelectTab(tab) }
                        .padding(vertical = 12.dp)
                        .testTag("rail_tab_${tab.name.lowercase()}")
                ) {
                    Icon(
                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                        contentDescription = tab.label,
                        tint = if (selected) Color.White else InkSecondary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) Color.White else InkSecondary
                    )
                }
            }
        }
    }
}

@Composable
fun SleepTimerModal(
    currentMode: SleepTimerMode,
    remainingMs: Long?,
    accentColor: Color,
    onSelectMode: (SleepTimerMode) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF131524),
        title = {
            Column {
                Text(stringResource(R.string.sleep_timer), color = InkPrimary)
                if (remainingMs != null && currentMode != SleepTimerMode.OFF) {
                    Text(
                        text = "Pausing in ${formatDurationMs(remainingMs)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = AuraCyan
                    )
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SleepTimerMode.entries.forEach { mode ->
                    val selected = mode == currentMode
                    GlassSurface(
                        shape = RoundedCornerShape(16.dp),
                        containerColor = if (selected) accentColor.copy(alpha = 0.30f) else GlassFillLight,
                        borderColor = if (selected) accentColor else GlassBorderSubtle,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onSelectMode(mode)
                                onDismiss()
                            }
                            .testTag("sleep_timer_option_${mode.name.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(mode.label, color = InkPrimary, style = MaterialTheme.typography.titleSmall)
                            if (selected) {
                                Icon(Icons.Default.Check, contentDescription = "Selected", tint = Color.White, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = InkSecondary)
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlaybackSpeedModal(
    currentSpeed: Float,
    accentColor: Color,
    onSelectSpeed: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    val speeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF131524),
        title = { Text(stringResource(R.string.playback_speed), color = InkPrimary) },
        text = {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                speeds.forEach { speed ->
                    val selected = kotlin.math.abs(speed - currentSpeed) < 0.01f
                    GlassSurface(
                        shape = RoundedCornerShape(50),
                        containerColor = if (selected) accentColor.copy(alpha = 0.35f) else GlassFillLight,
                        borderColor = if (selected) accentColor else GlassBorderSubtle,
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                        modifier = Modifier
                            .clickable {
                                onSelectSpeed(speed)
                                onDismiss()
                            }
                            .testTag("speed_option_$speed")
                    ) {
                        Text(
                            text = "${speed}x",
                            color = if (selected) Color.White else InkPrimary,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = InkSecondary)
            }
        }
    )
}

@Composable
fun AddToPlaylistModal(
    track: Track,
    playlists: List<UserPlaylist>,
    accentColor: Color,
    onToggleTrackInPlaylist: (UserPlaylist, Track) -> Unit,
    onCreatePlaylistWithTrack: (String, Track) -> Unit,
    onDismiss: () -> Unit
) {
    var newPlaylistName by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF131524),
        title = {
            Column {
                Text(stringResource(R.string.add_to_playlist), color = InkPrimary)
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.bodySmall,
                    color = InkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = newPlaylistName,
                        onValueChange = { if (it.length <= 100) newPlaylistName = it },
                        label = { Text("Quick new playlist") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = {
                            if (newPlaylistName.isNotBlank()) {
                                onCreatePlaylistWithTrack(newPlaylistName, track)
                                newPlaylistName = ""
                                onDismiss()
                            }
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(accentColor)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Create and add", tint = Color.White)
                    }
                }

                if (playlists.isNotEmpty()) {
                    HorizontalDivider(color = GlassBorderSubtle)
                    playlists.forEach { playlist ->
                        val contains = playlist.tracks.any { it.id == track.id }
                        GlassSurface(
                            shape = RoundedCornerShape(14.dp),
                            containerColor = if (contains) accentColor.copy(alpha = 0.24f) else GlassFillLight,
                            borderColor = if (contains) accentColor else GlassBorderSubtle,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onToggleTrackInPlaylist(playlist, track) }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(playlist.name, color = InkPrimary, style = MaterialTheme.typography.titleSmall)
                                    Text("${playlist.tracks.size} tracks", color = InkSecondary, style = MaterialTheme.typography.labelSmall)
                                }
                                if (contains) {
                                    Icon(Icons.Default.Check, contentDescription = "In playlist", tint = AuraCyan)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Done", color = AuraCyan)
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ServerSettingsModal(
    isGuest: Boolean,
    userEmail: String?,
    settings: UserSettings,
    activeInstance: String?,
    accentColor: Color,
    onSave: (String, AudioQuality) -> Unit,
    onSignOut: () -> Unit,
    onDismiss: () -> Unit
) {
    var instanceUrl by remember(settings.customInstanceUrl) { mutableStateOf(settings.customInstanceUrl) }
    var selectedQuality by remember(settings.preferredQuality) { mutableStateOf(settings.preferredQuality) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF131524),
        title = { Text(stringResource(R.string.server_settings), color = InkPrimary) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                // Account / Guest Sync Status
                GlassSurface(
                    shape = RoundedCornerShape(16.dp),
                    containerColor = GlassFillLight,
                    contentPadding = PaddingValues(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        Text(
                            text = if (isGuest) "Guest Mode (On This Device)"
                            else settings.displayName.ifBlank { "Signed in with Google" },
                            style = MaterialTheme.typography.titleSmall,
                            color = InkPrimary
                        )
                        if (isGuest) {
                            Text(
                                text = "Likes, playlists & history are stored locally",
                                style = MaterialTheme.typography.bodySmall,
                                color = InkSecondary
                            )
                        } else if (!userEmail.isNullOrBlank()) {
                            Text(
                                text = userEmail,
                                style = MaterialTheme.typography.bodySmall,
                                color = InkSecondary
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Active server: ${activeInstance ?: "Built-in Demo Fallback"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = AuraCyan
                        )
                    }
                }

                // Custom Piped / Invidious Instance Input
                OutlinedTextField(
                    value = instanceUrl,
                    onValueChange = { if (it.length <= 300) instanceUrl = it },
                    label = { Text(stringResource(R.string.custom_instance_label)) },
                    placeholder = { Text(stringResource(R.string.custom_instance_hint)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_instance_input")
                )

                Text("Quick Preset Instances", style = MaterialTheme.typography.labelMedium, color = InkSecondary)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val presets = YouTubeMusicService.DEFAULT_PIPED_INSTANCES + YouTubeMusicService.FALLBACK_INVIDIOUS_INSTANCES.first()
                    presets.forEach { preset ->
                        GlassSurface(
                            shape = RoundedCornerShape(50),
                            containerColor = if (instanceUrl == preset) accentColor.copy(alpha = 0.30f) else GlassFillLight,
                            borderColor = if (instanceUrl == preset) accentColor else GlassBorderSubtle,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.clickable { instanceUrl = preset }
                        ) {
                            Text(
                                text = preset.removePrefix("https://"),
                                style = MaterialTheme.typography.labelSmall,
                                color = InkPrimary
                            )
                        }
                    }
                }

                // Audio Quality Selector
                Text("Preferred Stream Quality", style = MaterialTheme.typography.labelMedium, color = InkSecondary)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    AudioQuality.entries.forEach { quality ->
                        val selected = quality == selectedQuality
                        GlassSurface(
                            shape = RoundedCornerShape(14.dp),
                            containerColor = if (selected) accentColor.copy(alpha = 0.25f) else GlassFillLight,
                            borderColor = if (selected) accentColor else GlassBorderSubtle,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedQuality = quality }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(quality.label, style = MaterialTheme.typography.bodySmall, color = InkPrimary)
                                if (selected) {
                                    Icon(Icons.Default.Check, contentDescription = null, tint = AuraCyan, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = GlassBorderSubtle)

                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onSignOut()
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sign_out_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Logout,
                        contentDescription = null,
                        tint = if (isGuest) AuraCyan else AuraRose,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isGuest) stringResource(R.string.sign_in_with_google)
                        else stringResource(R.string.sign_out),
                        color = if (isGuest) AuraCyan else AuraRose
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(instanceUrl, selectedQuality)
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                modifier = Modifier.testTag("save_settings_button")
            ) {
                Text(if (isGuest) "Save Locally" else stringResource(R.string.save_settings))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = InkMuted)
            }
        }
    )
}
