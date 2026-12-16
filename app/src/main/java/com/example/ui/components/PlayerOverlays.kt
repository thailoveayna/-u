package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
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
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import kotlinx.coroutines.launch
import kotlin.math.abs
import com.example.R
import com.example.auth.onGoogleSignInClicked
import com.example.data.MusicRegion
import com.example.data.RegionCatalog
import com.example.data.VisualEffectsPrefs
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
    val rawProgress = if (playerState.durationMs > 0L) {
        (playerState.positionMs.toFloat() / playerState.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val animatedProgress by animateFloatAsState(
        targetValue = rawProgress,
        animationSpec = tween(durationMillis = 220),
        label = "mini_progress"
    )
    val animatedBorder by animateColorAsState(
        targetValue = accent.copy(alpha = 0.58f),
        animationSpec = tween(500),
        label = "mini_border"
    )

    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val dragOffsetX = remember { Animatable(0f) }
    val dragOffsetY = remember { Animatable(0f) }

    GlassSurface(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 560.dp)
            .graphicsLayer {
                translationX = dragOffsetX.value
                translationY = dragOffsetY.value
                val horizontalFraction = (abs(dragOffsetX.value) / 220f).coerceIn(0f, 0.35f)
                alpha = 1f - horizontalFraction
                val liftScale = 1f + (-dragOffsetY.value / 1400f).coerceIn(0f, 0.04f)
                scaleX = liftScale
                scaleY = liftScale
            }
            .pointerInput(track.id) {
                detectDragGestures(
                    onDragEnd = {
                        val dx = dragOffsetX.value
                        val dy = dragOffsetY.value
                        scope.launch {
                            when {
                                dy < -55f && abs(dy) > abs(dx) -> {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    dragOffsetY.snapTo(0f)
                                    dragOffsetX.snapTo(0f)
                                    onExpand()
                                }
                                dx < -85f -> {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSkipNext()
                                    dragOffsetX.animateTo(
                                        0f,
                                        spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium)
                                    )
                                }
                                dx > 85f -> {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSkipPrevious()
                                    dragOffsetX.animateTo(
                                        0f,
                                        spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium)
                                    )
                                }
                                else -> {
                                    launch {
                                        dragOffsetX.animateTo(
                                            0f,
                                            spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium)
                                        )
                                    }
                                    launch {
                                        dragOffsetY.animateTo(
                                            0f,
                                            spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium)
                                        )
                                    }
                                }
                            }
                        }
                    },
                    onDragCancel = {
                        scope.launch {
                            launch { dragOffsetX.animateTo(0f, spring(stiffness = Spring.StiffnessMedium)) }
                            launch { dragOffsetY.animateTo(0f, spring(stiffness = Spring.StiffnessMedium)) }
                        }
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        scope.launch {
                            if (abs(dragAmount.x) >= abs(dragAmount.y) && abs(dragOffsetY.value) < 12f) {
                                dragOffsetX.snapTo((dragOffsetX.value + dragAmount.x).coerceIn(-180f, 180f))
                            } else if (dragAmount.y < 0f || dragOffsetY.value < 0f) {
                                dragOffsetY.snapTo((dragOffsetY.value + dragAmount.y).coerceIn(-110f, 0f))
                            }
                        }
                    }
                )
            }
            .tactilePressScale(pressedScale = 0.98f, onClick = onExpand)
            .testTag("floating_mini_player"),
        shape = RoundedCornerShape(22.dp),
        containerColor = GlassFillDark,
        borderColor = animatedBorder,
        applyLiquidRefraction = true
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 9.dp)
            ) {
                AnimatedContent(
                    targetState = track,
                    transitionSpec = {
                        (fadeIn(tween(220)) + slideInHorizontally(
                            animationSpec = spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow)
                        ) { it / 5 }) togetherWith
                            (fadeOut(tween(160)) + slideOutHorizontally(tween(180)) { -it / 5 })
                    },
                    contentKey = { it.id },
                    modifier = Modifier.weight(1f),
                    label = "mini_player_track_switch"
                ) { animatedTrack ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        TrackArtwork(track = animatedTrack, size = 46.dp, cornerRadius = 12.dp)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = animatedTrack.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = InkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = animatedTrack.artist,
                                style = MaterialTheme.typography.bodySmall,
                                color = InkSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                val likeScale by animateFloatAsState(
                    targetValue = if (isLiked) 1.15f else 1.0f,
                    animationSpec = spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMedium),
                    label = "mini_like_scale"
                )
                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToggleLike()
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("mini_player_like_button")
                ) {
                    Icon(
                        imageVector = if (isLiked) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                        contentDescription = if (isLiked) "Unlike track" else "Like track",
                        tint = if (isLiked) AuraRose else InkSecondary,
                        modifier = Modifier.graphicsLayer {
                            scaleX = likeScale
                            scaleY = likeScale
                        }
                    )
                }
                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onTogglePlayPause()
                    },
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
                        .fillMaxWidth(animatedProgress)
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
            applyLiquidRefraction = true,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                MainNavTab.entries.forEach { tab ->
                    val selected = tab == selectedTab
                    val pillBg by animateColorAsState(
                        targetValue = if (selected) accentColor.copy(alpha = 0.32f) else Color.Transparent,
                        animationSpec = tween(240),
                        label = "nav_pill_bg"
                    )
                    val pillBorder by animateColorAsState(
                        targetValue = if (selected) accentColor.copy(alpha = 0.68f) else Color.Transparent,
                        animationSpec = tween(240),
                        label = "nav_pill_border"
                    )
                    val contentTint by animateColorAsState(
                        targetValue = if (selected) Color.White else InkSecondary,
                        animationSpec = tween(220),
                        label = "nav_content_tint"
                    )
                    val iconScale by animateFloatAsState(
                        targetValue = if (selected) 1.08f else 0.96f,
                        animationSpec = spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium),
                        label = "nav_icon_scale"
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(24.dp))
                            .background(pillBg)
                            .border(
                                width = 1.dp,
                                color = pillBorder,
                                shape = RoundedCornerShape(24.dp)
                            )
                            .tactilePressScale(
                                pressedScale = 0.94f,
                                enableHaptic = true,
                                onClick = { onSelectTab(tab) }
                            )
                            .padding(vertical = 11.dp, horizontal = 8.dp)
                            .testTag("nav_tab_${tab.name.lowercase()}")
                    ) {
                        Icon(
                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                            contentDescription = tab.label,
                            tint = contentTint,
                            modifier = Modifier
                                .size(22.dp)
                                .graphicsLayer {
                                    scaleX = iconScale
                                    scaleY = iconScale
                                }
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = contentTint,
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
    visualEffects: VisualEffectsPrefs,
    activeRegion: MusicRegion,
    activeInstance: String?,
    accentColor: Color,
    onToggleSnowfall: (Boolean) -> Unit,
    onToggleLiquidGlass: (Boolean) -> Unit,
    onToggleFadeTransition: (Boolean) -> Unit,
    onSelectFadeDurationMs: (Int) -> Unit,
    onOpenRegionPicker: () -> Unit,
    onSave: (String, AudioQuality) -> Unit,
    onGoogleSignInSuccess: () -> Unit,
    onSignOut: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var instanceUrl by remember(settings.customInstanceUrl) { mutableStateOf(settings.customInstanceUrl) }
    var selectedQuality by remember(settings.preferredQuality) { mutableStateOf(settings.preferredQuality) }
    var isSigningIn by remember { mutableStateOf(false) }
    var signInError by remember { mutableStateOf<String?>(null) }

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
                                text = "Likes, playlists & history are stored locally. Sign in anytime below for Cloud Sync.",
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
                            text = "Catalog: ${activeInstance ?: "YouTube + SoundCloud"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = AuraCyan
                        )
                    }
                }

                // Music Region Row (Opens Country Picker / Location Detection)
                Text(stringResource(R.string.region_section_title), style = MaterialTheme.typography.labelMedium, color = InkSecondary)
                GlassSurface(
                    shape = RoundedCornerShape(16.dp),
                    containerColor = GlassFillLight,
                    borderColor = AuraCyan.copy(alpha = 0.45f),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            onDismiss()
                            onOpenRegionPicker()
                        }
                        .testTag("settings_region_row")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Public,
                            contentDescription = null,
                            tint = AuraCyan,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${activeRegion.flag} ${activeRegion.name}",
                                style = MaterialTheme.typography.titleSmall,
                                color = InkPrimary
                            )
                            Text(
                                text = "Tap to detect via location or switch country",
                                style = MaterialTheme.typography.labelSmall,
                                color = InkSecondary
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "Change country",
                            tint = InkSecondary
                        )
                    }
                }

                // Visual & Audio Effects Toggles: Snowfall, Liquid Glass, Smooth Track Fade
                Text("Effects & Playback", style = MaterialTheme.typography.labelMedium, color = InkSecondary)
                GlassSurface(
                    shape = RoundedCornerShape(16.dp),
                    containerColor = GlassFillLight,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.GraphicEq,
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.fade_toggle_title),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = InkPrimary
                                )
                                Text(
                                    text = stringResource(R.string.fade_toggle_subtitle),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = InkSecondary
                                )
                            }
                            Switch(
                                checked = visualEffects.fadeTransitionEnabled,
                                onCheckedChange = onToggleFadeTransition,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = accentColor
                                ),
                                modifier = Modifier.testTag("fade_toggle_switch")
                            )
                        }

                        if (visualEffects.fadeTransitionEnabled) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 30.dp, bottom = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                val durations = listOf(1200 to "1.2s", 1800 to "1.8s", 2800 to "2.8s")
                                durations.forEach { (ms, label) ->
                                    val selected = visualEffects.fadeDurationMs == ms
                                    GlassSurface(
                                        shape = RoundedCornerShape(50),
                                        containerColor = if (selected) accentColor.copy(alpha = 0.34f) else GlassFillDark,
                                        borderColor = if (selected) accentColor else GlassBorderSubtle,
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp),
                                        modifier = Modifier.clickable { onSelectFadeDurationMs(ms) }
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (selected) Color.White else InkSecondary
                                        )
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = GlassBorderSubtle)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.AcUnit,
                                contentDescription = null,
                                tint = AuraCyan,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.snowfall_toggle_title),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = InkPrimary
                                )
                                Text(
                                    text = stringResource(R.string.snowfall_toggle_subtitle),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = InkSecondary
                                )
                            }
                            Switch(
                                checked = visualEffects.snowfallEnabled,
                                onCheckedChange = onToggleSnowfall,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = accentColor
                                ),
                                modifier = Modifier.testTag("snowfall_toggle_switch")
                            )
                        }

                        HorizontalDivider(color = GlassBorderSubtle)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.liquid_glass_toggle_title),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = InkPrimary
                                )
                                Text(
                                    text = stringResource(R.string.liquid_glass_toggle_subtitle),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = InkSecondary
                                )
                            }
                            Switch(
                                checked = visualEffects.liquidGlassEnabled,
                                onCheckedChange = onToggleLiquidGlass,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = accentColor
                                ),
                                modifier = Modifier.testTag("liquid_glass_toggle_switch")
                            )
                        }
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

                if (!signInError.isNullOrBlank()) {
                    Text(
                        text = signInError.orEmpty(),
                        style = MaterialTheme.typography.labelSmall,
                        color = AuraRose
                    )
                }

                OutlinedButton(
                    enabled = !isSigningIn,
                    onClick = {
                        if (isGuest) {
                            signInError = null
                            isSigningIn = true
                            onGoogleSignInClicked(
                                context = context,
                                credentialManager = credentialManager,
                                onAuthSuccess = {
                                    isSigningIn = false
                                    onGoogleSignInSuccess()
                                    onDismiss()
                                },
                                onAuthError = { err ->
                                    isSigningIn = false
                                    signInError = err
                                },
                                onAuthCancelled = {
                                    isSigningIn = false
                                },
                                scope = scope
                            )
                        } else {
                            onDismiss()
                            onSignOut()
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sign_out_button")
                ) {
                    if (isSigningIn) {
                        CircularProgressIndicator(
                            color = AuraCyan,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Signing in...", color = AuraCyan)
                    } else {
                        Icon(
                            imageVector = if (isGuest) Icons.AutoMirrored.Filled.Login else Icons.AutoMirrored.Filled.Logout,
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

@Composable
fun LocationPermissionPromptModal(
    accentColor: Color,
    onAllowLocation: () -> Unit,
    onChooseManually: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF131524),
        icon = {
            Icon(
                imageVector = Icons.Default.LocationOn,
                contentDescription = null,
                tint = AuraCyan,
                modifier = Modifier.size(34.dp)
            )
        },
        title = {
            Text(
                text = stringResource(R.string.location_prompt_title),
                color = InkPrimary
            )
        },
        text = {
            Text(
                text = stringResource(R.string.location_prompt_body),
                style = MaterialTheme.typography.bodyMedium,
                color = InkSecondary
            )
        },
        confirmButton = {
            Button(
                onClick = onAllowLocation,
                colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                modifier = Modifier.testTag("allow_location_button")
            ) {
                Icon(
                    imageVector = Icons.Default.MyLocation,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.allow_location_button))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onChooseManually,
                modifier = Modifier.testTag("choose_region_manually_button")
            ) {
                Text(stringResource(R.string.choose_region_manually), color = AuraCyan)
            }
        }
    )
}

@Composable
fun RegionPickerModal(
    activeRegion: MusicRegion,
    isDetecting: Boolean,
    accentColor: Color,
    onDetectViaLocation: () -> Unit,
    onSelectRegion: (MusicRegion) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF131524),
        title = {
            Column {
                Text(stringResource(R.string.region_section_title), color = InkPrimary)
                Text(
                    text = "Tailors YouTube & SoundCloud trending picks to your country",
                    style = MaterialTheme.typography.bodySmall,
                    color = InkSecondary
                )
            }
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                GlassSurface(
                    shape = RoundedCornerShape(16.dp),
                    containerColor = AuraCyan.copy(alpha = 0.22f),
                    borderColor = AuraCyan.copy(alpha = 0.72f),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !isDetecting) { onDetectViaLocation() }
                        .testTag("detect_region_location_button")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        if (isDetecting) {
                            CircularProgressIndicator(
                                color = AuraCyan,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Detecting country…", color = Color.White, style = MaterialTheme.typography.titleSmall)
                        } else {
                            Icon(
                                imageVector = Icons.Default.MyLocation,
                                contentDescription = null,
                                tint = AuraCyan,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.detect_location_action),
                                color = Color.White,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                HorizontalDivider(color = GlassBorderSubtle)

                val allOptions = remember(activeRegion) {
                    if (RegionCatalog.presets.any { it.code == activeRegion.code }) {
                        RegionCatalog.presets
                    } else {
                        listOf(activeRegion) + RegionCatalog.presets
                    }
                }

                allOptions.forEach { region ->
                    val selected = region.code == activeRegion.code
                    GlassSurface(
                        shape = RoundedCornerShape(14.dp),
                        containerColor = if (selected) accentColor.copy(alpha = 0.28f) else GlassFillLight,
                        borderColor = if (selected) accentColor else GlassBorderSubtle,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 11.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onSelectRegion(region)
                                onDismiss()
                            }
                            .testTag("region_option_${region.code.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${region.flag}  ${region.name}",
                                style = MaterialTheme.typography.titleSmall,
                                color = if (selected) Color.White else InkPrimary
                            )
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = "Selected",
                                    tint = AuraCyan,
                                    modifier = Modifier.size(18.dp)
                                )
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
