package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothAudio
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Speaker
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.model.Track
import com.example.player.AudioOutputDevice
import com.example.player.AudioOutputType
import com.example.player.AudioStudioState
import com.example.player.EqualizerSettings
import com.example.ui.theme.AuraChampagne
import com.example.ui.theme.AuraChampagneDeep
import com.example.ui.theme.AuraCoral
import com.example.ui.theme.AuraEmerald
import com.example.ui.theme.AuraGlacier
import com.example.ui.theme.GlassBorderBright
import com.example.ui.theme.GlassBorderSubtle
import com.example.ui.theme.GlassFillLight
import com.example.ui.theme.GlassFillMedium
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.ObsidianBase
import com.example.ui.theme.ObsidianSurface
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Bespoke Obsidian Aurora Sound & Output Studio Sheet.
 * Replaces Android's dull stock gray Settings.Panel.ACTION_VOLUME with a tactile,
 * track-adaptive frosted glass studio controller featuring real hardware volume sliders,
 * live connected output devices, Studio EQ shortcut, and Android 14+ output switching.
 */
@Composable
fun AudioOutputStudioModal(
    audioState: AudioStudioState,
    currentTrack: Track?,
    isPlaying: Boolean,
    equalizerSettings: EqualizerSettings,
    isChristmasDecorEnabled: Boolean,
    accentColor: Color,
    onSetMediaVolume: (Int) -> Unit,
    onToggleMediaMute: () -> Unit,
    onSetNotificationVolume: (Int) -> Unit,
    onSetAlarmVolume: (Int) -> Unit,
    onSwitchSystemOutput: () -> Unit,
    onOpenBluetoothSettings: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenSystemSoundSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val sheetProgress = remember { Animatable(0f) }
    var isDismissing by remember { mutableStateOf(false) }
    var showSystemVolumes by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        sheetProgress.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = 0.84f,
                stiffness = Spring.StiffnessMediumLow
            )
        )
    }

    val animatedDismiss: () -> Unit = {
        if (!isDismissing) {
            isDismissing = true
            scope.launch {
                sheetProgress.animateTo(0f, tween(170, easing = FastOutSlowInEasing))
                onDismiss()
            }
        }
    }

    val sheetShape = RoundedCornerShape(30.dp)

    Dialog(
        onDismissRequest = animatedDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.BottomCenter
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.64f * sheetProgress.value))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = animatedDismiss
                    )
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 460.dp)
                    .navigationBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .graphicsLayer {
                        val p = sheetProgress.value
                        alpha = p.coerceIn(0f, 1f)
                        translationY = (1f - p) * 140f
                        val scale = 0.96f + 0.04f * p
                        scaleX = scale
                        scaleY = scale
                    }
                    .clip(sheetShape)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xF5191326),
                                Color(0xFA110D1B),
                                Color(0xFC0A0810)
                            )
                        )
                    )
                    .drawBehind {
                        val w = size.width
                        val h = size.height
                        if (w > 1f && h > 1f) {
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        accentColor.copy(alpha = 0.22f),
                                        AuraChampagne.copy(alpha = 0.09f),
                                        Color.Transparent
                                    ),
                                    center = Offset(w * 0.5f, 0f),
                                    radius = (w * 0.78f).coerceAtLeast(1f)
                                ),
                                radius = (w * 0.78f).coerceAtLeast(1f),
                                center = Offset(w * 0.5f, 0f)
                            )
                        }
                    }
                    .border(
                        width = 1.dp,
                        brush = Brush.linearGradient(
                            colors = listOf(
                                AuraChampagne.copy(alpha = 0.52f),
                                AuraGlacier.copy(alpha = 0.24f),
                                Color.White.copy(alpha = 0.10f)
                            )
                        ),
                        shape = sheetShape
                    )
                    .pointerInput(Unit) {
                        detectTapGestures {}
                    }
                    .testTag("audio_output_studio_sheet")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Sculpted drag pill
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .width(42.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.24f))
                    )

                    // Editorial Studio Header + Active Song Mini-Chip
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                if (isChristmasDecorEnabled) {
                                    HandDrawnSnowflakeEmblem(
                                        size = 16.dp,
                                        tint = AuraChampagne,
                                        animate = true
                                    )
                                }
                                Text(
                                    text = stringResource(R.string.audio_studio_title),
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = InkPrimary,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (currentTrack != null) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(Color.White.copy(alpha = 0.06f))
                                        .border(0.75.dp, GlassBorderSubtle, RoundedCornerShape(50))
                                        .padding(start = 4.dp, end = 10.dp, top = 4.dp, bottom = 4.dp)
                                ) {
                                    TrackArtwork(
                                        track = currentTrack,
                                        size = 24.dp,
                                        cornerRadius = 12.dp
                                    )
                                    Text(
                                        text = "${currentTrack.title} • ${currentTrack.artist}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = InkSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (isPlaying) {
                                        LiveMiniEqBars(
                                            color = AuraChampagne,
                                            modifier = Modifier.height(12.dp)
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        // Instant Mute / Unmute Button (48.dp touch target)
                        IconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onToggleMediaMute()
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(
                                    if (audioState.isMediaMuted) AuraCoral.copy(alpha = 0.22f)
                                    else AuraChampagne.copy(alpha = 0.14f)
                                )
                                .border(
                                    width = 0.85.dp,
                                    color = if (audioState.isMediaMuted) AuraCoral.copy(alpha = 0.6f)
                                    else AuraChampagne.copy(alpha = 0.45f),
                                    shape = CircleShape
                                )
                                .testTag("audio_studio_mute_button")
                        ) {
                            Icon(
                                imageVector = when {
                                    audioState.isMediaMuted -> Icons.AutoMirrored.Filled.VolumeOff
                                    audioState.mediaPercent < 45 -> Icons.AutoMirrored.Filled.VolumeDown
                                    else -> Icons.AutoMirrored.Filled.VolumeUp
                                },
                                contentDescription = stringResource(R.string.audio_studio_media_volume),
                                tint = if (audioState.isMediaMuted) AuraCoral else AuraChampagne,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }

                    // 1. HERO MEDIA VOLUME STUDIO FADER
                    StudioHeroVolumeFader(
                        label = stringResource(R.string.audio_studio_media_volume),
                        mutedLabel = stringResource(R.string.audio_studio_muted),
                        level = audioState.mediaVolume,
                        maxLevel = audioState.mediaMax,
                        accentStart = AuraChampagne,
                        accentEnd = accentColor,
                        onVolumeChange = onSetMediaVolume,
                        modifier = Modifier.testTag("audio_studio_media_fader")
                    )

                    // 2. PLAY AURAMUSIC ON (REAL CONNECTED OUTPUT DEVICES)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(R.string.audio_studio_play_on),
                                style = MaterialTheme.typography.titleSmall,
                                color = InkPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(50))
                                    .background(AuraGlacier.copy(alpha = 0.14f))
                                    .border(0.85.dp, AuraGlacier.copy(alpha = 0.45f), RoundedCornerShape(50))
                                    .tactilePressScale(
                                        pressedScale = 0.94f,
                                        enableHaptic = true,
                                        onClick = onSwitchSystemOutput
                                    )
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                                    .testTag("audio_studio_switch_device_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.SwapHoriz,
                                    contentDescription = null,
                                    tint = AuraGlacier,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = stringResource(R.string.audio_studio_switch_device),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AuraGlacier,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            audioState.connectedDevices.forEach { device ->
                                OutputDeviceStudioRow(
                                    device = device,
                                    isPlaying = isPlaying,
                                    onClick = onSwitchSystemOutput
                                )
                            }
                        }
                    }

                    // 3. STUDIO QUICK TOOLS (STUDIO EQ + BLUETOOTH)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StudioQuickChip(
                            icon = Icons.Default.GraphicEq,
                            title = stringResource(R.string.audio_studio_equalizer_shortcut),
                            subtitle = if (equalizerSettings.enabled) {
                                equalizerSettings.preset.label
                            } else {
                                "OFF"
                            },
                            isHighlighted = equalizerSettings.enabled,
                            accent = AuraChampagne,
                            onClick = {
                                animatedDismiss()
                                onOpenEqualizer()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("audio_studio_eq_button")
                        )
                        StudioQuickChip(
                            icon = Icons.Default.Bluetooth,
                            title = stringResource(R.string.audio_studio_bluetooth),
                            subtitle = if (audioState.activeDevice.type == AudioOutputType.BLUETOOTH) {
                                audioState.activeDevice.name
                            } else {
                                stringResource(R.string.audio_studio_switch_device)
                            },
                            isHighlighted = audioState.activeDevice.type == AudioOutputType.BLUETOOTH,
                            accent = AuraGlacier,
                            onClick = onOpenBluetoothSettings,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("audio_studio_bluetooth_button")
                        )
                    }

                    // 4. SYSTEM VOLUMES (NOTIFICATIONS & ALARM) IN MATCHING OBSIDIAN GLASS
                    GlassSurface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        containerColor = Color(0xAA171324),
                        borderColor = GlassBorderSubtle,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { showSystemVolumes = !showSystemVolumes }
                                    .padding(horizontal = 2.dp, vertical = 4.dp)
                                    .testTag("audio_studio_system_toggle"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = stringResource(R.string.audio_studio_system_volumes),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = InkSecondary,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Icon(
                                    imageVector = if (showSystemVolumes) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                    contentDescription = null,
                                    tint = InkSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            AnimatedVisibility(
                                visible = showSystemVolumes,
                                enter = expandVertically(tween(200)) + fadeIn(tween(180)),
                                exit = shrinkVertically(tween(170)) + fadeOut(tween(140))
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    CompactGlassVolumeRow(
                                        icon = Icons.Default.Notifications,
                                        label = stringResource(R.string.audio_studio_notifications),
                                        level = audioState.notificationVolume,
                                        maxLevel = audioState.notificationMax,
                                        tint = AuraGlacier,
                                        onVolumeChange = onSetNotificationVolume,
                                        modifier = Modifier.testTag("audio_studio_notif_fader")
                                    )
                                    CompactGlassVolumeRow(
                                        icon = Icons.Default.Alarm,
                                        label = stringResource(R.string.audio_studio_alarm),
                                        level = audioState.alarmVolume,
                                        maxLevel = audioState.alarmMax,
                                        tint = AuraCoral,
                                        onVolumeChange = onSetAlarmVolume,
                                        modifier = Modifier.testTag("audio_studio_alarm_fader")
                                    )
                                }
                            }
                        }
                    }

                    // 5. BOTTOM ACTION BAR (Cài đặt | Hoàn tất)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = onOpenSystemSoundSettings,
                            shape = RoundedCornerShape(18.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = GlassFillLight,
                                contentColor = InkPrimary
                            ),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 50.dp)
                                .border(0.9.dp, GlassBorderBright, RoundedCornerShape(18.dp))
                                .testTag("audio_studio_settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Settings,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = InkSecondary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.audio_studio_settings),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }

                        Button(
                            onClick = animatedDismiss,
                            shape = RoundedCornerShape(18.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AuraChampagne,
                                contentColor = ObsidianBase
                            ),
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                            modifier = Modifier
                                .weight(1.15f)
                                .defaultMinSize(minHeight = 50.dp)
                                .testTag("audio_studio_done_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.audio_studio_done),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StudioHeroVolumeFader(
    label: String,
    mutedLabel: String,
    level: Int,
    maxLevel: Int,
    accentStart: Color,
    accentEnd: Color,
    onVolumeChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val safeMax = maxLevel.coerceAtLeast(1)
    val externalFraction = (level.toFloat() / safeMax.toFloat()).coerceIn(0f, 1f)

    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(externalFraction) }
    var barWidthPx by remember { mutableIntStateOf(1) }
    var lastHapticStep by remember { mutableIntStateOf(level) }

    val latestOnVolumeChange by rememberUpdatedState(onVolumeChange)
    val latestMax by rememberUpdatedState(safeMax)

    LaunchedEffect(externalFraction, isDragging) {
        if (!isDragging) {
            dragFraction = externalFraction
            lastHapticStep = level
        }
    }

    val displayFraction by animateFloatAsState(
        targetValue = if (isDragging) dragFraction else externalFraction,
        animationSpec = if (isDragging) tween(25) else spring(dampingRatio = 0.85f, stiffness = 500f),
        label = "hero_volume_fill"
    )
    val displayPercent = (displayFraction * 100f).roundToInt().coerceIn(0, 100)

    fun updateFromX(xPx: Float) {
        val frac = (xPx / barWidthPx.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
        dragFraction = frac
        val targetStep = (frac * latestMax).roundToInt().coerceIn(0, latestMax)
        if (targetStep != lastHapticStep) {
            lastHapticStep = targetStep
            if (targetStep == 0 || targetStep == latestMax || targetStep % 2 == 0) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            latestOnVolumeChange(targetStep)
        }
    }

    val shape = RoundedCornerShape(22.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(60.dp)
            .clip(shape)
            .background(ObsidianSurface.copy(alpha = 0.92f))
            .border(
                width = if (isDragging) 1.3.dp else 0.9.dp,
                color = if (isDragging) accentStart.copy(alpha = 0.82f) else GlassBorderBright,
                shape = shape
            )
            .onSizeChanged { barWidthPx = it.width.coerceAtLeast(1) }
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    isDragging = true
                    updateFromX(offset.x)
                    isDragging = false
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        isDragging = true
                        updateFromX(offset.x)
                    },
                    onDragEnd = { isDragging = false },
                    onDragCancel = { isDragging = false },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        updateFromX(change.position.x)
                    }
                )
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            if (w <= 1f || h <= 1f) return@Canvas

            val fillW = (w * displayFraction).coerceIn(0f, w)
            val corner = 22.dp.toPx()

            // Subtle studio dB scale ticks along track background
            val tickCount = 15
            for (i in 1 until tickCount) {
                val tx = w * (i.toFloat() / tickCount.toFloat())
                val tickH = if (i % 5 == 0) h * 0.24f else h * 0.13f
                drawLine(
                    color = Color.White.copy(alpha = if (tx <= fillW) 0.18f else 0.10f),
                    start = Offset(tx, h - tickH - 6.dp.toPx()),
                    end = Offset(tx, h - 6.dp.toPx()),
                    strokeWidth = 1.2.dp.toPx()
                )
            }

            // Luminous liquid Champagne -> Track Accent fill
            if (fillW > 2f) {
                drawRoundRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            accentStart.copy(alpha = 0.92f),
                            accentEnd.copy(alpha = 0.86f)
                        ),
                        startX = 0f,
                        endX = fillW.coerceAtLeast(1f)
                    ),
                    topLeft = Offset.Zero,
                    size = Size(fillW, h),
                    cornerRadius = CornerRadius(corner, corner)
                )

                // Specular gloss bar near top edge of active fill
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.24f),
                    topLeft = Offset(10.dp.toPx(), 5.dp.toPx()),
                    size = Size((fillW - 20.dp.toPx()).coerceAtLeast(0f), 3.dp.toPx()),
                    cornerRadius = CornerRadius(4f, 4f)
                )

                // Crisp studio fader thumb capsule near leading edge
                val thumbX = (fillW - 10.dp.toPx()).coerceIn(10.dp.toPx(), w - 10.dp.toPx())
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.92f),
                    topLeft = Offset(thumbX - 2.dp.toPx(), h * 0.28f),
                    size = Size(4.dp.toPx(), h * 0.44f),
                    cornerRadius = CornerRadius(6f, 6f)
                )
            }
        }

        // Foreground label & crisp live percentage
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val leftOnFill = displayFraction > 0.18f
                Icon(
                    imageVector = when {
                        displayPercent == 0 -> Icons.AutoMirrored.Filled.VolumeOff
                        displayPercent < 45 -> Icons.AutoMirrored.Filled.VolumeDown
                        else -> Icons.AutoMirrored.Filled.VolumeUp
                    },
                    contentDescription = null,
                    tint = if (leftOnFill) ObsidianBase else InkPrimary,
                    modifier = Modifier.size(22.dp)
                )
                Column {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (displayFraction > 0.34f) ObsidianBase else InkPrimary
                    )
                    if (displayPercent == 0) {
                        Text(
                            text = mutedLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = AuraCoral,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(ObsidianBase.copy(alpha = 0.72f))
                    .border(0.75.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(50))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "$displayPercent%",
                    style = MaterialTheme.typography.labelMedium,
                    color = AuraChampagne,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.4.sp
                )
            }
        }
    }
}

@Composable
private fun CompactGlassVolumeRow(
    icon: ImageVector,
    label: String,
    level: Int,
    maxLevel: Int,
    tint: Color,
    onVolumeChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val safeMax = maxLevel.coerceAtLeast(1)
    val externalFraction = (level.toFloat() / safeMax.toFloat()).coerceIn(0f, 1f)
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(externalFraction) }
    var trackWidthPx by remember { mutableIntStateOf(1) }
    var lastStep by remember { mutableIntStateOf(level) }

    val latestOnChange by rememberUpdatedState(onVolumeChange)
    val latestMax by rememberUpdatedState(safeMax)

    LaunchedEffect(externalFraction, isDragging) {
        if (!isDragging) {
            dragFraction = externalFraction
            lastStep = level
        }
    }

    val fillFrac by animateFloatAsState(
        targetValue = if (isDragging) dragFraction else externalFraction,
        animationSpec = if (isDragging) tween(25) else spring(dampingRatio = 0.85f, stiffness = 500f),
        label = "compact_vol_fill"
    )

    fun applyX(xPx: Float) {
        val frac = (xPx / trackWidthPx.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
        dragFraction = frac
        val target = (frac * latestMax).roundToInt().coerceIn(0, latestMax)
        if (target != lastStep) {
            lastStep = target
            latestOnChange(target)
        }
    }

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(tint.copy(alpha = 0.16f))
                .border(0.75.dp, tint.copy(alpha = 0.38f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(17.dp)
            )
        }

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = InkPrimary,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = "${(fillFrac * 100f).roundToInt()}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = InkSecondary,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(28.dp)
                    .onSizeChanged { trackWidthPx = it.width.coerceAtLeast(1) }
                    .pointerInput(Unit) {
                        detectTapGestures { offset ->
                            isDragging = true
                            applyX(offset.x)
                            isDragging = false
                        }
                    }
                    .pointerInput(Unit) {
                        detectHorizontalDragGestures(
                            onDragStart = { offset ->
                                isDragging = true
                                applyX(offset.x)
                            },
                            onDragEnd = { isDragging = false },
                            onDragCancel = { isDragging = false },
                            onHorizontalDrag = { change, _ ->
                                change.consume()
                                applyX(change.position.x)
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                ) {
                    val w = size.width
                    val h = size.height
                    if (w <= 1f || h <= 1f) return@Canvas
                    val radius = CornerRadius(h * 0.5f, h * 0.5f)
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.12f),
                        size = size,
                        cornerRadius = radius
                    )
                    val activeW = (w * fillFrac).coerceIn(0f, w)
                    if (activeW > 1f) {
                        drawRoundRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(tint.copy(alpha = 0.72f), tint),
                                startX = 0f,
                                endX = activeW.coerceAtLeast(1f)
                            ),
                            size = Size(activeW, h),
                            cornerRadius = radius
                        )
                    }
                    val thumbX = activeW.coerceIn(h * 0.6f, w - h * 0.6f)
                    drawCircle(
                        color = Color.White,
                        radius = h * 0.72f,
                        center = Offset(thumbX, h * 0.5f)
                    )
                }
            }
        }
    }
}

@Composable
private fun OutputDeviceStudioRow(
    device: AudioOutputDevice,
    isPlaying: Boolean,
    onClick: () -> Unit
) {
    val icon = when (device.type) {
        AudioOutputType.BLUETOOTH -> Icons.Default.BluetoothAudio
        AudioOutputType.WIRED_HEADSET -> Icons.Default.Headphones
        AudioOutputType.USB_AUDIO -> Icons.Default.Usb
        AudioOutputType.EXTERNAL_OTHER -> Icons.Default.Speaker
        AudioOutputType.SPEAKER -> Icons.Default.PhoneAndroid
    }
    val displayTitle = if (device.type == AudioOutputType.SPEAKER) {
        stringResource(R.string.audio_studio_this_phone)
    } else {
        device.name
    }
    val shape = RoundedCornerShape(18.dp)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .clip(shape)
            .background(
                if (device.isActive) {
                    Brush.horizontalGradient(
                        colors = listOf(
                            AuraChampagne.copy(alpha = 0.18f),
                            AuraGlacier.copy(alpha = 0.08f)
                        )
                    )
                } else {
                    Brush.horizontalGradient(
                        colors = listOf(GlassFillMedium, GlassFillLight)
                    )
                }
            )
            .border(
                width = if (device.isActive) 1.15.dp else 0.75.dp,
                color = if (device.isActive) AuraChampagne.copy(alpha = 0.68f) else GlassBorderSubtle,
                shape = shape
            )
            .tactilePressScale(pressedScale = 0.97f, enableHaptic = true, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(
                    if (device.isActive) AuraChampagne.copy(alpha = 0.22f)
                    else Color.White.copy(alpha = 0.08f)
                )
                .border(
                    width = 0.85.dp,
                    color = if (device.isActive) AuraChampagne.copy(alpha = 0.65f) else GlassBorderSubtle,
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = displayTitle,
                tint = if (device.isActive) AuraChampagne else InkSecondary,
                modifier = Modifier.size(20.dp)
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = displayTitle,
                style = MaterialTheme.typography.titleSmall,
                color = if (device.isActive) InkPrimary else InkSecondary,
                fontWeight = if (device.isActive) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (device.isActive) {
                Text(
                    text = stringResource(R.string.audio_studio_active_badge),
                    style = MaterialTheme.typography.labelSmall,
                    color = AuraEmerald,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        if (device.isActive) {
            if (isPlaying) {
                LiveMiniEqBars(
                    color = AuraChampagne,
                    modifier = Modifier
                        .padding(end = 4.dp)
                        .height(16.dp)
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(AuraEmerald)
                )
            }
        }
    }
}

@Composable
private fun StudioQuickChip(
    icon: ImageVector,
    title: String,
    subtitle: String,
    isHighlighted: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier = modifier
            .defaultMinSize(minHeight = 54.dp)
            .clip(shape)
            .background(
                if (isHighlighted) accent.copy(alpha = 0.16f) else GlassFillLight
            )
            .border(
                width = if (isHighlighted) 1.dp else 0.75.dp,
                color = if (isHighlighted) accent.copy(alpha = 0.56f) else GlassBorderSubtle,
                shape = shape
            )
            .tactilePressScale(pressedScale = 0.96f, enableHaptic = true, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = title,
            tint = if (isHighlighted) accent else InkSecondary,
            modifier = Modifier.size(20.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = InkPrimary,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = if (isHighlighted) accent else InkMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun LiveMiniEqBars(
    color: Color,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "studio_mini_eq")
    val b1 by transition.animateFloat(
        initialValue = 0.28f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(420), RepeatMode.Reverse),
        label = "eq_bar_1"
    )
    val b2 by transition.animateFloat(
        initialValue = 0.92f,
        targetValue = 0.30f,
        animationSpec = infiniteRepeatable(tween(340), RepeatMode.Reverse),
        label = "eq_bar_2"
    )
    val b3 by transition.animateFloat(
        initialValue = 0.38f,
        targetValue = 0.96f,
        animationSpec = infiniteRepeatable(tween(480), RepeatMode.Reverse),
        label = "eq_bar_3"
    )

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(2.5.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        listOf(b1, b2, b3).forEach { heightRatio ->
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height((14f * heightRatio).dp)
                    .clip(CircleShape)
                    .background(color)
            )
        }
    }
}
