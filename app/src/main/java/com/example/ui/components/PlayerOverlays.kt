package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Explore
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.abs
import com.example.R
import com.example.data.MusicRegion
import com.example.data.RegionCatalog
import com.example.data.VisualEffectsPrefs
import com.example.data.YouTubeMusicService
import com.example.model.AppLanguage
import com.example.model.AudioQuality
import com.example.model.SleepTimerMode
import com.example.model.Track
import com.example.model.UserPlaylist
import com.example.model.UserSettings
import com.example.model.formatDurationMs
import com.example.model.isKaraokeBeat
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

// Navigation dock & Vinyl Mini-Player live in AuraNavigationDock.kt

@Composable
fun SleepTimerModal(
    currentMode: SleepTimerMode,
    remainingMs: Long?,
    accentColor: Color,
    onSelectMode: (SleepTimerMode) -> Unit,
    onDismiss: () -> Unit
) {
    AuraSpringDialog(onDismiss = onDismiss, accentColor = accentColor) { animatedDismiss ->
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column {
                Text(
                    text = stringResource(R.string.sleep_timer),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = InkPrimary
                )
                if (remainingMs != null && currentMode != SleepTimerMode.OFF) {
                    Text(
                        text = "Pausing in ${formatDurationMs(remainingMs)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = AuraCyan
                    )
                }
            }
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
                            .tactilePressScale(pressedScale = 0.97f) {
                                onSelectMode(mode)
                                animatedDismiss()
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
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(
                    onClick = animatedDismiss,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Close", color = InkSecondary)
                }
            }
        }
    }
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
    AuraSpringDialog(onDismiss = onDismiss, accentColor = accentColor) { animatedDismiss ->
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(
                text = stringResource(R.string.playback_speed),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = InkPrimary
            )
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
                            .tactilePressScale(pressedScale = 0.93f) {
                                onSelectSpeed(speed)
                                animatedDismiss()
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
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(
                    onClick = animatedDismiss,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Close", color = InkSecondary)
                }
            }
        }
    }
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

    AuraSpringDialog(onDismiss = onDismiss, accentColor = accentColor) { animatedDismiss ->
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column {
                Text(
                    text = stringResource(R.string.add_to_playlist),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = InkPrimary
                )
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.bodySmall,
                    color = InkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .heightIn(max = 320.dp)
                    .verticalScroll(rememberScrollState())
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
                                animatedDismiss()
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
                                .tactilePressScale(pressedScale = 0.97f) { onToggleTrackInPlaylist(playlist, track) }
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
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(
                    onClick = animatedDismiss,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Done", color = AuraCyan)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ServerSettingsModal(
    settings: UserSettings,
    account: AuraAccountInfo,
    isAuthBusy: Boolean = false,
    visualEffects: VisualEffectsPrefs,
    activeLanguage: AppLanguage,
    activeRegion: MusicRegion,
    activeInstance: String?,
    appUpdateState: com.example.viewmodel.AppUpdateUiState,
    offlineTrackCount: Int,
    offlineStorageBytes: Long,
    accentColor: Color,
    onSignInWithGoogle: () -> Unit,
    onSignOut: () -> Unit,
    onSelectLanguage: (AppLanguage) -> Unit,
    onToggleSnowfall: (Boolean) -> Unit,
    onToggleLiquidGlass: (Boolean) -> Unit,
    onGlassTransparencyChange: (Float) -> Unit = {},
    onToggleFadeTransition: (Boolean) -> Unit,
    onSelectFadeDurationMs: (Int) -> Unit,
    onToggleAiCrossfade: (Boolean) -> Unit = {},
    onToggleAiLosslessUpscale: (Boolean) -> Unit = {},
    onSelectAiLosslessMode: (com.example.player.AiLosslessMode) -> Unit = {},
    onToggleAutoCheckUpdates: (Boolean) -> Unit,
    onCheckUpdatesNow: (String) -> Unit,
    onSaveGithubRepo: (String) -> Unit,
    onOpenUpdateModal: () -> Unit,
    onOpenRegionPicker: () -> Unit,
    onClearAllOfflineDownloads: () -> Unit,
    onExportLibraryJson: () -> Unit,
    onImportLibraryJson: () -> Unit,
    onSave: (String, AudioQuality) -> Unit,
    onDismiss: () -> Unit,
    onOpenV29SettingsHub: () -> Unit = {},
    isIgnoringBatteryOptimizations: Boolean = false,
    onOpenBatterySettings: () -> Unit = {}
) {
    var instanceUrl by remember(settings.customInstanceUrl) { mutableStateOf(settings.customInstanceUrl) }
    var selectedQuality by remember(settings.preferredQuality) { mutableStateOf(settings.preferredQuality) }
    var githubRepoInput by remember(appUpdateState.githubRepo) { mutableStateOf(appUpdateState.githubRepo) }

    AuraSpringDialog(onDismiss = onDismiss, accentColor = accentColor) { animatedDismiss ->
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.server_settings),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = InkPrimary
                )
                Text(
                    text = "Aura Studio",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = accentColor,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(accentColor.copy(alpha = 0.16f))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .weight(1f, fill = false)
                    .heightIn(max = 530.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                // =====================================================================
                // SECTION 1: APPEARANCE, LIQUID GLASS & GLASS TRANSPARENCY
                // =====================================================================
                SettingsGroupHeader(
                    title = stringResource(R.string.settings_group_appearance),
                    accentColor = AuraCyan
                )
                GlassSurface(
                    shape = RoundedCornerShape(18.dp),
                    containerColor = GlassFillLight,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        // Liquid Glass Toggle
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

                        HorizontalDivider(color = GlassBorderSubtle)

                        // Glass Transparency Fine-Tuning Slider (0% Frosted -> 100% Crystal Clear)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.glass_transparency_title),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = InkPrimary
                                    )
                                    Text(
                                        text = stringResource(R.string.glass_transparency_subtitle),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = InkSecondary
                                    )
                                }
                                Text(
                                    text = "${(visualEffects.glassTransparency * 100).toInt()}%",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = AuraCyan,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(AuraCyan.copy(alpha = 0.16f))
                                        .padding(horizontal = 9.dp, vertical = 3.dp)
                                )
                            }
                            androidx.compose.material3.Slider(
                                value = visualEffects.glassTransparency,
                                onValueChange = onGlassTransparencyChange,
                                valueRange = 0f..1f,
                                colors = androidx.compose.material3.SliderDefaults.colors(
                                    thumbColor = Color.White,
                                    activeTrackColor = AuraCyan,
                                    inactiveTrackColor = Color.White.copy(alpha = 0.18f)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("glass_transparency_slider")
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = stringResource(R.string.glass_transparency_frosted),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = InkMuted
                                )
                                Text(
                                    text = stringResource(R.string.glass_transparency_clear),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = InkMuted
                                )
                            }
                        }

                        HorizontalDivider(color = GlassBorderSubtle)

                        // Tết Flying Red Envelopes Toggle
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.AcUnit,
                                contentDescription = null,
                                tint = Color(0xFFFFD54F),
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
                    }
                }

                // Language & Region
                LanguageSettingsSection(
                    activeLanguage = activeLanguage,
                    accentColor = accentColor,
                    onSelectLanguage = onSelectLanguage
                )

                GlassSurface(
                    shape = RoundedCornerShape(16.dp),
                    containerColor = GlassFillLight,
                    borderColor = AuraCyan.copy(alpha = 0.45f),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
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
                                text = stringResource(R.string.settings_region_tap_hint),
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

                // =====================================================================
                // SECTION 2: AUDIO & AI STUDIO
                // =====================================================================
                SettingsGroupHeader(
                    title = stringResource(R.string.settings_group_audio),
                    accentColor = Color(0xFFF5D08A)
                )

                // SimpMusic v2.9 Pro Studio Hub
                GlassSurface(
                    shape = RoundedCornerShape(18.dp),
                    containerColor = accentColor.copy(alpha = 0.22f),
                    borderColor = AuraCyan.copy(alpha = 0.62f),
                    contentPadding = PaddingValues(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .tactilePressScale {
                            animatedDismiss()
                            onOpenV29SettingsHub()
                        }
                        .testTag("settings_open_v29_hub_card")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.v29_hub_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Text(
                                text = stringResource(R.string.v29_hub_subtitle),
                                style = MaterialTheme.typography.labelSmall,
                                color = AuraCyan
                            )
                        }
                        Text(
                            text = stringResource(R.string.v29_open_action),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = AuraCyan
                        )
                    }
                }

                // AI Lossless Audio Upscaler + AI Crossfade Card
                GlassSurface(
                    shape = RoundedCornerShape(18.dp),
                    containerColor = GlassFillLight,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        // AI Audio Upscaler -> Lossless 24-bit Studio Mastering DSP
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = null,
                                tint = Color(0xFFF5D08A),
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.ai_lossless_toggle_title),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = InkPrimary
                                )
                                Text(
                                    text = stringResource(R.string.ai_lossless_toggle_subtitle),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = InkSecondary
                                )
                            }
                            Switch(
                                checked = visualEffects.aiLosslessUpscaleEnabled,
                                onCheckedChange = onToggleAiLosslessUpscale,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = Color(0xFFD4A24C)
                                ),
                                modifier = Modifier.testTag("ai_lossless_toggle_switch")
                            )
                        }

                        if (visualEffects.aiLosslessUpscaleEnabled) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 30.dp, top = 2.dp, bottom = 2.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                val losslessModes = listOf(
                                    com.example.player.AiLosslessMode.STUDIO_LOSSLESS to stringResource(R.string.ai_lossless_mode_studio),
                                    com.example.player.AiLosslessMode.HI_RES_MASTER to stringResource(R.string.ai_lossless_mode_hires),
                                    com.example.player.AiLosslessMode.VOCAL_CRYSTAL to stringResource(R.string.ai_lossless_mode_vocal)
                                )
                                losslessModes.forEach { (mode, label) ->
                                    val selected = visualEffects.aiLosslessMode == mode
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(
                                                if (selected) Color(0xFFF5D08A).copy(alpha = 0.24f) else GlassFillDark
                                            )
                                            .border(
                                                width = 1.dp,
                                                color = if (selected) Color(0xFFF5D08A) else GlassBorderSubtle,
                                                shape = RoundedCornerShape(10.dp)
                                            )
                                            .clickable { onSelectAiLosslessMode(mode) }
                                            .padding(horizontal = 6.dp, vertical = 7.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (selected) Color(0xFFF5D08A) else InkSecondary,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                            Text(
                                text = stringResource(R.string.hi_res_dsp_disclaimer),
                                style = MaterialTheme.typography.labelSmall,
                                color = InkMuted,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 30.dp, top = 4.dp, bottom = 2.dp)
                            )
                        }

                        HorizontalDivider(color = GlassBorderSubtle)

                        // Smooth Crossfade + AI AutoMix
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
                                    .padding(start = 30.dp, bottom = 2.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                val durations = listOf(1800 to "1.8s", 3000 to "3.0s", 5000 to "5.0s", 8000 to "8.0s", 12000 to "12s")
                                durations.forEach { (ms, label) ->
                                    val selected = visualEffects.fadeDurationMs == ms
                                    GlassSurface(
                                        shape = RoundedCornerShape(50),
                                        containerColor = if (selected) accentColor.copy(alpha = 0.34f) else GlassFillDark,
                                        borderColor = if (selected) accentColor else GlassBorderSubtle,
                                        contentPadding = PaddingValues(horizontal = 9.dp, vertical = 5.dp),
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
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 30.dp, top = 4.dp, bottom = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = null,
                                    tint = AuraCyan,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.ai_crossfade_toggle_title),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = InkPrimary
                                    )
                                    Text(
                                        text = stringResource(R.string.ai_crossfade_toggle_subtitle),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = InkSecondary
                                    )
                                }
                                Switch(
                                    checked = visualEffects.aiCrossfadeEnabled,
                                    onCheckedChange = onToggleAiCrossfade,
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color.White,
                                        checkedTrackColor = AuraCyan
                                    ),
                                    modifier = Modifier.testTag("ai_crossfade_toggle_switch")
                                )
                            }
                        }

                        HorizontalDivider(color = GlassBorderSubtle)

                        // Compact Preferred Stream Quality Selector
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Preferred Stream Quality",
                                style = MaterialTheme.typography.labelMedium,
                                color = InkSecondary
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AudioQuality.entries.forEach { quality ->
                                    val selected = quality == selectedQuality
                                    GlassSurface(
                                        shape = RoundedCornerShape(12.dp),
                                        containerColor = if (selected) accentColor.copy(alpha = 0.28f) else GlassFillDark,
                                        borderColor = if (selected) accentColor else GlassBorderSubtle,
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable { selectedQuality = quality }
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.Center,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = quality.label,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                                color = if (selected) Color.White else InkSecondary,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // =====================================================================
                // SECTION 3: ACCOUNT, CLOUD SYNC & BACKUP
                // =====================================================================
                SettingsGroupHeader(
                    title = stringResource(R.string.account_section_title),
                    accentColor = accentColor
                )
                AccountSyncStatusCard(
                    account = account,
                    isAuthBusy = isAuthBusy,
                    onSignInWithGoogle = onSignInWithGoogle,
                    onSignOut = {
                        animatedDismiss()
                        onSignOut()
                    }
                )
                GlassSurface(
                    shape = RoundedCornerShape(16.dp),
                    containerColor = GlassFillLight,
                    contentPadding = PaddingValues(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = if (account.isSignedIn) {
                                stringResource(R.string.account_synced_badge)
                            } else {
                                stringResource(R.string.settings_local_device_title)
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = InkPrimary
                        )
                        Text(
                            text = if (account.isSignedIn) {
                                stringResource(R.string.account_signed_in_body)
                            } else {
                                stringResource(R.string.settings_local_device_body)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = InkSecondary
                        )
                        Text(
                            text = "Catalog: ${activeInstance ?: "YouTube + SoundCloud"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = AuraCyan
                        )
                    }
                }
                LocalLibraryBackupSettingsSection(
                    accentColor = accentColor,
                    onExportJson = onExportLibraryJson,
                    onImportJson = onImportLibraryJson
                )

                // =====================================================================
                // SECTION 4: SYSTEM, STORAGE & SERVER
                // =====================================================================
                SettingsGroupHeader(
                    title = stringResource(R.string.settings_group_system),
                    accentColor = AuraCyan
                )

                // Background Playback & Battery Protection Card
                GlassSurface(
                    shape = RoundedCornerShape(18.dp),
                    containerColor = if (isIgnoringBatteryOptimizations) {
                        AuraCyan.copy(alpha = 0.14f)
                    } else {
                        accentColor.copy(alpha = 0.16f)
                    },
                    borderColor = if (isIgnoringBatteryOptimizations) {
                        AuraCyan.copy(alpha = 0.55f)
                    } else {
                        accentColor.copy(alpha = 0.52f)
                    },
                    contentPadding = PaddingValues(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .tactilePressScale { onOpenBatterySettings() }
                        .testTag("settings_battery_optimization_card")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .background(
                                    color = if (isIgnoringBatteryOptimizations) {
                                        AuraCyan.copy(alpha = 0.22f)
                                    } else {
                                        accentColor.copy(alpha = 0.22f)
                                    },
                                    shape = CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isIgnoringBatteryOptimizations) {
                                    Icons.Filled.VerifiedUser
                                } else {
                                    Icons.Filled.BatteryChargingFull
                                },
                                contentDescription = stringResource(R.string.settings_bg_playback_title),
                                tint = if (isIgnoringBatteryOptimizations) AuraCyan else accentColor,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.settings_bg_playback_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = InkPrimary
                            )
                            Text(
                                text = if (isIgnoringBatteryOptimizations) {
                                    stringResource(R.string.settings_bg_playback_unrestricted)
                                } else {
                                    stringResource(R.string.settings_bg_playback_restricted_hint)
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isIgnoringBatteryOptimizations) AuraCyan else InkSecondary
                            )
                        }
                        Text(
                            text = if (isIgnoringBatteryOptimizations) {
                                stringResource(R.string.settings_bg_playback_active_badge)
                            } else {
                                stringResource(R.string.settings_bg_playback_action)
                            },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (isIgnoringBatteryOptimizations) AuraCyan else accentColor
                        )
                    }
                }

                // Offline Music Storage Manager
                OfflineStorageSettingsSection(
                    offlineTrackCount = offlineTrackCount,
                    offlineStorageBytes = offlineStorageBytes,
                    accentColor = accentColor,
                    onClearAllDownloads = onClearAllOfflineDownloads
                )

                // Streaming Disk Cache Card
                GlassSurface(
                    shape = RoundedCornerShape(16.dp),
                    containerColor = GlassFillLight,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val cacheContext = androidx.compose.ui.platform.LocalContext.current
                    val cacheScope = androidx.compose.runtime.rememberCoroutineScope()
                    var cacheBytes by remember { mutableStateOf<Long?>(null) }
                    var isClearingCache by remember { mutableStateOf(false) }
                    androidx.compose.runtime.LaunchedEffect(Unit) {
                        cacheBytes = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            com.example.player.AuraMediaCache.getStreamingCacheSizeBytes(cacheContext)
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Storage,
                            contentDescription = null,
                            tint = AuraCyan,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.streaming_cache_title),
                                style = MaterialTheme.typography.bodyMedium,
                                color = InkPrimary
                            )
                            Text(
                                text = cacheBytes?.let { com.example.model.formatFileSize(it) } ?: "…",
                                style = MaterialTheme.typography.labelSmall,
                                color = InkSecondary
                            )
                        }
                        GlassSurface(
                            shape = RoundedCornerShape(50),
                            containerColor = if (isClearingCache) GlassFillDark else accentColor.copy(alpha = 0.22f),
                            borderColor = if (isClearingCache) GlassBorderSubtle else accentColor.copy(alpha = 0.55f),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.clickable(enabled = !isClearingCache) {
                                isClearingCache = true
                                cacheScope.launch {
                                    val freed = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                        com.example.player.AuraMediaCache.clearStreamingCache(cacheContext)
                                    }
                                    val remaining = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                        com.example.player.AuraMediaCache.getStreamingCacheSizeBytes(cacheContext)
                                    }
                                    cacheBytes = remaining
                                    isClearingCache = false
                                    android.widget.Toast.makeText(
                                        cacheContext,
                                        cacheContext.getString(R.string.streaming_cache_cleared, com.example.model.formatFileSize(freed)),
                                        android.widget.Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        ) {
                            Text(
                                text = stringResource(R.string.streaming_cache_clear),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White
                            )
                        }
                    }
                }

                // Custom Piped / Invidious Instance Card
                GlassSurface(
                    shape = RoundedCornerShape(16.dp),
                    containerColor = GlassFillLight,
                    contentPadding = PaddingValues(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                        Text("Quick Preset Instances", style = MaterialTheme.typography.labelSmall, color = InkSecondary)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val presets = YouTubeMusicService.DEFAULT_PIPED_INSTANCES + YouTubeMusicService.FALLBACK_INVIDIOUS_INSTANCES.first()
                            presets.forEach { preset ->
                                GlassSurface(
                                    shape = RoundedCornerShape(50),
                                    containerColor = if (instanceUrl == preset) accentColor.copy(alpha = 0.30f) else GlassFillDark,
                                    borderColor = if (instanceUrl == preset) accentColor else GlassBorderSubtle,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp),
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
                    }
                }

                // App Updates via GitHub Releases
                AppUpdatesSettingsSection(
                    updateState = appUpdateState,
                    repoInput = githubRepoInput,
                    onRepoInputChange = { githubRepoInput = it },
                    accentColor = accentColor,
                    onToggleAutoCheck = onToggleAutoCheckUpdates,
                    onCheckNow = { onCheckUpdatesNow(githubRepoInput) },
                    onOpenUpdateModal = {
                        onDismiss()
                        onOpenUpdateModal()
                    }
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = animatedDismiss,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Cancel", color = InkMuted)
                }
                Button(
                    onClick = {
                        if (githubRepoInput.trim() != appUpdateState.githubRepo) {
                            onSaveGithubRepo(githubRepoInput)
                        }
                        onSave(instanceUrl, selectedQuality)
                        animatedDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("save_settings_button")
                ) {
                    Text("Save Settings")
                }
            }
        }
    }
}

@Composable
private fun SettingsGroupHeader(
    title: String,
    accentColor: Color
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(accentColor)
        )
        Text(
            text = title.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = accentColor.copy(alpha = 0.92f)
        )
        HorizontalDivider(
            modifier = Modifier.weight(1f),
            color = GlassBorderSubtle
        )
    }
}

@Composable
fun LocationPermissionPromptModal(
    accentColor: Color,
    onAllowLocation: () -> Unit,
    onChooseManually: () -> Unit,
    onDismiss: () -> Unit
) {
    AuraSpringDialog(onDismiss = onDismiss, accentColor = accentColor) { animatedDismiss ->
        Column(
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Default.LocationOn,
                contentDescription = null,
                tint = AuraCyan,
                modifier = Modifier.size(38.dp)
            )
            Text(
                text = stringResource(R.string.location_prompt_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = InkPrimary
            )
            Text(
                text = stringResource(R.string.location_prompt_body),
                style = MaterialTheme.typography.bodyMedium,
                color = InkSecondary
            )
            Button(
                onClick = {
                    animatedDismiss()
                    onAllowLocation()
                },
                colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("allow_location_button")
            ) {
                Icon(
                    imageVector = Icons.Default.MyLocation,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.allow_location_button))
            }
            TextButton(
                onClick = {
                    animatedDismiss()
                    onChooseManually()
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("choose_region_manually_button")
            ) {
                Text(stringResource(R.string.choose_region_manually), color = AuraCyan)
            }
        }
    }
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
    AuraSpringDialog(onDismiss = onDismiss, accentColor = accentColor) { animatedDismiss ->
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.region_section_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = InkPrimary
                    )
                    Text(
                        text = "Tailors YouTube & SoundCloud trending picks to your country",
                        style = MaterialTheme.typography.bodySmall,
                        color = InkSecondary
                    )
                }
                HandDrawnSnowflakeEmblem(
                    size = 34.dp,
                    tint = AuraCyan,
                    animate = true
                )
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                GlassSurface(
                    shape = RoundedCornerShape(16.dp),
                    containerColor = AuraCyan.copy(alpha = 0.22f),
                    borderColor = AuraCyan.copy(alpha = 0.72f),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .tactilePressScale(pressedScale = 0.97f) {
                            if (!isDetecting) onDetectViaLocation()
                        }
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
                            .tactilePressScale(pressedScale = 0.97f) {
                                onSelectRegion(region)
                                animatedDismiss()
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
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(
                    onClick = animatedDismiss,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Close", color = InkSecondary)
                }
            }
        }
    }
}
