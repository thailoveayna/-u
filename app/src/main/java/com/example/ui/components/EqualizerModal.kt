package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Hearing
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Speaker
import androidx.compose.material.icons.filled.SurroundSound
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Waves
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.CustomEqPreset
import com.example.player.EqualizerPreset
import com.example.player.EqualizerSettings
import com.example.ui.theme.AuraCyan
import com.example.ui.theme.GlassBorderSubtle
import com.example.ui.theme.GlassFillDark
import com.example.ui.theme.GlassFillLight
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import kotlin.math.roundToInt

/**
 * Interactive 5-band Studio DSP Equalizer modal with smooth frequency curve,
 * presets, vertical frequency faders, Bass Boost, 3D Surround, and Preamp.
 */
@Composable
fun EqualizerModal(
    settings: EqualizerSettings,
    accentColor: Color,
    onToggleEnabled: (Boolean) -> Unit,
    onSelectPreset: (EqualizerPreset) -> Unit,
    onChangeBandGain: (Int, Float) -> Unit,
    onChangeBassBoost: (Float) -> Unit,
    onChangeVirtualizer: (Float) -> Unit,
    onChangePreampDb: (Float) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
    activeOutputName: String = "Phone Speaker",
    perOutputEnabled: Boolean = true,
    onTogglePerOutput: (Boolean) -> Unit = {},
    customPresets: List<CustomEqPreset> = emptyList(),
    onSaveCustomPreset: (String) -> Unit = {},
    onApplyCustomPreset: (CustomEqPreset) -> Unit = {},
    onDeleteCustomPreset: (String) -> Unit = {},
    onToggleMonoAudio: (Boolean) -> Unit = {},
    onChangeStereoBalance: (Float) -> Unit = {},
    onToggleCrossfeed: (Boolean) -> Unit = {},
    onToggleNightMode: (Boolean) -> Unit = {},
    onToggleSoundCheck: (Boolean) -> Unit = {},
    onChangeChorusDepth: (Float) -> Unit = {},
    onChangeFlangerDepth: (Float) -> Unit = {},
    onChangeDistortionDrive: (Float) -> Unit = {}
) {
    var showSavePresetRow by remember { mutableStateOf(false) }
    var customPresetName by remember { mutableStateOf("") }

    AuraSpringDialog(
        onDismiss = onDismiss,
        accentColor = accentColor
    ) { animatedDismiss ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header: Icon + Title + Power Switch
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
                                listOf(
                                    accentColor.copy(alpha = if (settings.enabled) 0.42f else 0.16f),
                                    AuraCyan.copy(alpha = if (settings.enabled) 0.32f else 0.12f)
                                )
                            )
                        )
                        .border(
                            1.dp,
                            if (settings.enabled) AuraCyan.copy(alpha = 0.65f) else GlassBorderSubtle,
                            CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.GraphicEq,
                        contentDescription = stringResource(R.string.equalizer_title),
                        tint = if (settings.enabled) AuraCyan else InkSecondary,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.equalizer_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = InkPrimary
                    )
                    Text(
                        text = if (settings.enabled) {
                            "${settings.preset.label} • ${stringResource(R.string.equalizer_subtitle)}"
                        } else {
                            "Off • Tap switch to activate EQ"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (settings.enabled) AuraCyan else InkMuted,
                        maxLines = 1
                    )
                }

                Switch(
                    checked = settings.enabled,
                    onCheckedChange = onToggleEnabled,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = accentColor
                    ),
                    modifier = Modifier.testTag("eq_enable_switch")
                )
            }

            // Per-Output Auto-EQ Profile Banner (v2.9)
            GlassSurface(
                shape = RoundedCornerShape(16.dp),
                containerColor = GlassFillLight,
                borderColor = if (perOutputEnabled) AuraCyan.copy(alpha = 0.42f) else GlassBorderSubtle,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("eq_per_output_card")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Headphones,
                        contentDescription = null,
                        tint = if (perOutputEnabled) AuraCyan else InkMuted,
                        modifier = Modifier.size(18.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.v29_eq_per_output_title),
                            style = MaterialTheme.typography.labelMedium,
                            color = InkPrimary,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = activeOutputName,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (perOutputEnabled) AuraCyan else InkMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Switch(
                        checked = perOutputEnabled,
                        onCheckedChange = onTogglePerOutput,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = AuraCyan.copy(alpha = 0.72f)
                        ),
                        modifier = Modifier.testTag("eq_per_output_switch")
                    )
                }
            }

            // Live Frequency Response Curve Preview
            EqualizerCurvePreview(
                bandGainsDb = settings.bandGainsDb,
                bassBoost = settings.bassBoost,
                enabled = settings.enabled,
                accentColor = accentColor,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(68.dp)
            )

            // Scrollable Studio Presets Row + Save Custom Preset Chip
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                item(key = "save_custom_preset_chip") {
                    Box(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(50))
                            .background(AuraCyan.copy(alpha = 0.16f))
                            .border(1.dp, AuraCyan.copy(alpha = 0.55f), RoundedCornerShape(50))
                            .tactilePressScale(pressedScale = 0.94f, enableHaptic = true) {
                                showSavePresetRow = !showSavePresetRow
                            }
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                            .testTag("eq_save_custom_preset_chip"),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = null,
                                tint = AuraCyan,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = stringResource(R.string.v29_eq_save_preset),
                                style = MaterialTheme.typography.labelMedium,
                                color = AuraCyan,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
                items(customPresets, key = { "custom_${it.id}" }) { custom ->
                    Row(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(50))
                            .background(accentColor.copy(alpha = 0.20f))
                            .border(1.dp, accentColor.copy(alpha = 0.55f), RoundedCornerShape(50))
                            .tactilePressScale(pressedScale = 0.95f, enableHaptic = true) {
                                onApplyCustomPreset(custom)
                            }
                            .padding(start = 14.dp, end = 4.dp)
                            .testTag("eq_custom_preset_${custom.id}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = custom.name,
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                        IconButton(
                            onClick = { onDeleteCustomPreset(custom.id) },
                            modifier = Modifier.testTag("eq_delete_preset_${custom.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = stringResource(R.string.delete_action),
                                tint = InkSecondary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
                items(EqualizerPreset.entries.filter { it != EqualizerPreset.CUSTOM }) { preset ->
                    val selected = settings.preset == preset
                    val chipBg by animateColorAsState(
                        targetValue = if (selected) accentColor.copy(alpha = 0.34f) else GlassFillLight,
                        animationSpec = tween(180),
                        label = "eq_preset_bg"
                    )
                    val chipBorder by animateColorAsState(
                        targetValue = if (selected) AuraCyan.copy(alpha = 0.78f) else GlassBorderSubtle,
                        animationSpec = tween(180),
                        label = "eq_preset_border"
                    )
                    Box(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(50))
                            .background(chipBg)
                            .border(1.dp, chipBorder, RoundedCornerShape(50))
                            .tactilePressScale(pressedScale = 0.94f, enableHaptic = true) {
                                onSelectPreset(preset)
                            }
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                            .testTag("eq_preset_${preset.name.lowercase()}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = preset.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) Color.White else InkSecondary,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }

            if (showSavePresetRow) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = customPresetName,
                        onValueChange = { customPresetName = it },
                        placeholder = {
                            Text(
                                text = stringResource(R.string.v29_eq_preset_name_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = InkMuted
                            )
                        },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = InkPrimary,
                            unfocusedTextColor = InkPrimary,
                            focusedBorderColor = AuraCyan,
                            unfocusedBorderColor = GlassBorderSubtle
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("eq_custom_preset_input")
                    )
                    TextButton(
                        onClick = {
                            val trimmed = customPresetName.trim()
                            if (trimmed.isNotEmpty()) {
                                onSaveCustomPreset(trimmed)
                                customPresetName = ""
                                showSavePresetRow = false
                            }
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("eq_save_custom_preset_confirm")
                    ) {
                        Text(
                            text = stringResource(R.string.save_action),
                            color = AuraCyan,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // 5-Band Vertical Frequency Faders (-12dB .. +12dB)
            GlassSurface(
                shape = RoundedCornerShape(20.dp),
                containerColor = GlassFillDark,
                borderColor = GlassBorderSubtle,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(if (settings.enabled) 1f else 0.52f)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    EqualizerSettings.BAND_LABELS.forEachIndexed { index, label ->
                        val gain = settings.bandGainsDb.getOrElse(index) { 0f }
                        VerticalEqBandFader(
                            label = label,
                            gainDb = gain,
                            enabled = settings.enabled,
                            accentColor = accentColor,
                            onGainChange = { newGain -> onChangeBandGain(index, newGain) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("eq_band_$index")
                        )
                    }
                }
            }

            // Bass Boost, 3D Surround, and Preamp Controls
            GlassSurface(
                shape = RoundedCornerShape(20.dp),
                containerColor = GlassFillLight,
                borderColor = GlassBorderSubtle,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(if (settings.enabled) 1f else 0.52f)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    EqEffectSliderRow(
                        icon = Icons.Default.Speaker,
                        label = stringResource(R.string.equalizer_bass_boost),
                        valueText = "${(settings.bassBoost * 100f).roundToInt()}%",
                        value = settings.bassBoost,
                        valueRange = 0f..1f,
                        enabled = settings.enabled,
                        accentColor = accentColor,
                        onValueChange = onChangeBassBoost,
                        testTag = "eq_bass_slider"
                    )
                    EqEffectSliderRow(
                        icon = Icons.Default.SurroundSound,
                        label = stringResource(R.string.equalizer_virtualizer),
                        valueText = "${(settings.virtualizer * 100f).roundToInt()}%",
                        value = settings.virtualizer,
                        valueRange = 0f..1f,
                        enabled = settings.enabled,
                        accentColor = AuraCyan,
                        onValueChange = onChangeVirtualizer,
                        testTag = "eq_virtualizer_slider"
                    )
                    EqEffectSliderRow(
                        icon = Icons.Default.VolumeUp,
                        label = stringResource(R.string.equalizer_preamp),
                        valueText = formatDb(settings.preampDb),
                        value = settings.preampDb,
                        valueRange = -6f..6f,
                        enabled = settings.enabled,
                        accentColor = accentColor,
                        onValueChange = onChangePreampDb,
                        testTag = "eq_preamp_slider"
                    )
                }
            }

            // v2.9 Studio DSP Effects (Crossfeed, Night Mode, Mono, Balance, Chorus, Flanger, Distortion)
            GlassSurface(
                shape = RoundedCornerShape(20.dp),
                containerColor = GlassFillDark,
                borderColor = GlassBorderSubtle,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(if (settings.enabled) 1f else 0.52f)
                    .testTag("eq_v29_studio_effects_card")
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.v29_studio_effects_title),
                        style = MaterialTheme.typography.labelMedium,
                        color = AuraCyan,
                        fontWeight = FontWeight.Bold
                    )

                    EqEffectToggleRow(
                        icon = Icons.Default.Headphones,
                        label = stringResource(R.string.v29_fx_crossfeed),
                        checked = settings.headphoneCrossfeed,
                        enabled = settings.enabled,
                        accentColor = AuraCyan,
                        onCheckedChange = onToggleCrossfeed,
                        testTag = "eq_crossfeed_switch"
                    )
                    EqEffectToggleRow(
                        icon = Icons.Default.Bedtime,
                        label = stringResource(R.string.v29_fx_night_mode),
                        checked = settings.nightMode,
                        enabled = settings.enabled,
                        accentColor = accentColor,
                        onCheckedChange = onToggleNightMode,
                        testTag = "eq_night_mode_switch"
                    )
                    EqEffectToggleRow(
                        icon = Icons.Default.Tune,
                        label = stringResource(R.string.sound_check_label),
                        checked = settings.soundCheck,
                        enabled = true,
                        accentColor = AuraCyan,
                        onCheckedChange = onToggleSoundCheck,
                        testTag = "eq_sound_check_switch"
                    )
                    EqEffectToggleRow(
                        icon = Icons.Default.Hearing,
                        label = stringResource(R.string.v29_fx_mono_audio),
                        checked = settings.monoAudio,
                        enabled = settings.enabled,
                        accentColor = accentColor,
                        onCheckedChange = onToggleMonoAudio,
                        testTag = "eq_mono_switch"
                    )

                    val balanceText = when {
                        settings.stereoBalance < -0.05f -> "L ${(-settings.stereoBalance * 100f).roundToInt()}%"
                        settings.stereoBalance > 0.05f -> "R ${(settings.stereoBalance * 100f).roundToInt()}%"
                        else -> "Center"
                    }
                    EqEffectSliderRow(
                        icon = Icons.Default.Tune,
                        label = stringResource(R.string.v29_fx_balance),
                        valueText = balanceText,
                        value = settings.stereoBalance,
                        valueRange = -1f..1f,
                        enabled = settings.enabled,
                        accentColor = AuraCyan,
                        onValueChange = onChangeStereoBalance,
                        testTag = "eq_balance_slider"
                    )
                    var showAdvancedDsp by remember { mutableStateOf(false) }
                    TextButton(
                        onClick = { showAdvancedDsp = !showAdvancedDsp },
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = if (showAdvancedDsp) "▾ Chorus / Flanger / Distortion" else "▸ Chorus / Flanger / Distortion",
                            style = MaterialTheme.typography.labelSmall,
                            color = InkSecondary
                        )
                    }
                    if (showAdvancedDsp) {
                        EqEffectSliderRow(
                            icon = Icons.Default.Waves,
                            label = stringResource(R.string.v29_fx_chorus),
                            valueText = "${(settings.chorusDepth * 100f).roundToInt()}%",
                            value = settings.chorusDepth,
                            valueRange = 0f..1f,
                            enabled = settings.enabled,
                            accentColor = AuraCyan,
                            onValueChange = onChangeChorusDepth,
                            testTag = "eq_chorus_slider"
                        )
                        EqEffectSliderRow(
                            icon = Icons.Default.Equalizer,
                            label = stringResource(R.string.v29_fx_flanger),
                            valueText = "${(settings.flangerDepth * 100f).roundToInt()}%",
                            value = settings.flangerDepth,
                            valueRange = 0f..1f,
                            enabled = settings.enabled,
                            accentColor = accentColor,
                            onValueChange = onChangeFlangerDepth,
                            testTag = "eq_flanger_slider"
                        )
                        EqEffectSliderRow(
                            icon = Icons.Default.Whatshot,
                            label = stringResource(R.string.v29_fx_distortion),
                            valueText = "${(settings.distortionDrive * 100f).roundToInt()}%",
                            value = settings.distortionDrive,
                            valueRange = 0f..1f,
                            enabled = settings.enabled,
                            accentColor = Color(0xFFFF7A59),
                            onValueChange = onChangeDistortionDrive,
                            testTag = "eq_distortion_slider"
                        )
                    }
                }
            }

            // Footer: Reset + Done
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onReset,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("eq_reset_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = null,
                        tint = InkSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.equalizer_reset),
                        color = InkSecondary
                    )
                }

                TextButton(
                    onClick = animatedDismiss,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("eq_done_button")
                ) {
                    Text(
                        text = "Done",
                        color = AuraCyan,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun EqualizerCurvePreview(
    bandGainsDb: List<Float>,
    bassBoost: Float,
    enabled: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val animatedGains = List(5) { idx ->
        val raw = if (enabled) {
            val boostExtra = if (idx == 0) bassBoost * 3.5f else 0f
            (bandGainsDb.getOrElse(idx) { 0f } + boostExtra).coerceIn(-12f, 12f)
        } else {
            0f
        }
        animateFloatAsState(
            targetValue = raw,
            animationSpec = AuraMotion.AppleSnappySpring,
            label = "eq_curve_$idx"
        ).value
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0x88080A12))
            .border(0.75.dp, GlassBorderSubtle, RoundedCornerShape(16.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val midY = h * 0.5f

            // Subtle 0 dB reference line
            drawLine(
                color = Color.White.copy(alpha = 0.14f),
                start = Offset(0f, midY),
                end = Offset(w, midY),
                strokeWidth = 1.dp.toPx()
            )

            val pts = animatedGains.mapIndexed { idx, db ->
                val x = if (animatedGains.size <= 1) w / 2f else (idx.toFloat() / (animatedGains.size - 1)) * w
                val norm = (db / 12f).coerceIn(-1f, 1f)
                val y = midY - norm * (h * 0.42f)
                Offset(x, y)
            }

            val strokePath = Path().apply {
                moveTo(pts.first().x, pts.first().y)
                for (i in 0 until pts.lastIndex) {
                    val p0 = pts[i]
                    val p1 = pts[i + 1]
                    val cx = (p0.x + p1.x) * 0.5f
                    cubicTo(cx, p0.y, cx, p1.y, p1.x, p1.y)
                }
            }

            val fillPath = Path().apply {
                addPath(strokePath)
                lineTo(pts.last().x, h)
                lineTo(pts.first().x, h)
                close()
            }

            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        (if (enabled) accentColor else InkMuted).copy(alpha = 0.34f),
                        Color.Transparent
                    )
                )
            )

            drawPath(
                path = strokePath,
                brush = Brush.horizontalGradient(
                    colors = if (enabled) listOf(accentColor, AuraCyan) else listOf(InkMuted, InkMuted)
                ),
                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
            )

            pts.forEach { pt ->
                drawCircle(
                    color = if (enabled) Color.White else InkMuted,
                    radius = 3.2.dp.toPx(),
                    center = pt
                )
            }
        }
    }
}

@Composable
private fun VerticalEqBandFader(
    label: String,
    gainDb: Float,
    enabled: Boolean,
    accentColor: Color,
    onGainChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val animatedGain by animateFloatAsState(
        targetValue = gainDb,
        animationSpec = AuraMotion.AppleSnappySpring,
        label = "eq_fader_$label"
    )

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = formatDb(gainDb),
            style = MaterialTheme.typography.labelSmall,
            color = if (enabled && kotlin.math.abs(gainDb) >= 0.4f) AuraCyan else InkMuted,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            maxLines = 1
        )

        Box(
            modifier = Modifier
                .width(48.dp)
                .height(144.dp)
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    detectVerticalDragGestures(
                        onVerticalDrag = { change, _ ->
                            change.consume()
                            val h = size.height.toFloat().coerceAtLeast(1f)
                            val normalized = (1f - (change.position.y / h)).coerceIn(0f, 1f)
                            val db = EqualizerSettings.MIN_GAIN_DB +
                                normalized * (EqualizerSettings.MAX_GAIN_DB - EqualizerSettings.MIN_GAIN_DB)
                            // Snap to 0.5 dB steps for crisp studio feel
                            val snapped = (db * 2f).roundToInt() / 2f
                            onGainChange(snapped)
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(
                modifier = Modifier
                    .width(24.dp)
                    .fillMaxHeight()
                    .padding(vertical = 8.dp)
            ) {
                val trackW = 5.dp.toPx()
                val centerX = size.width * 0.5f
                val midY = size.height * 0.5f
                val norm = ((animatedGain - EqualizerSettings.MIN_GAIN_DB) /
                    (EqualizerSettings.MAX_GAIN_DB - EqualizerSettings.MIN_GAIN_DB)).coerceIn(0f, 1f)
                val thumbY = size.height * (1f - norm)

                // Background rail
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.14f),
                    topLeft = Offset(centerX - trackW / 2f, 0f),
                    size = Size(trackW, size.height),
                    cornerRadius = CornerRadius(trackW / 2f, trackW / 2f)
                )

                // Center 0 dB tick
                drawLine(
                    color = Color.White.copy(alpha = 0.28f),
                    start = Offset(centerX - 7.dp.toPx(), midY),
                    end = Offset(centerX + 7.dp.toPx(), midY),
                    strokeWidth = 1.dp.toPx()
                )

                // Active fill from 0 dB to thumb
                val topFill = minOf(midY, thumbY)
                val fillHeight = kotlin.math.abs(midY - thumbY)
                if (fillHeight > 1f) {
                    drawRoundRect(
                        brush = Brush.verticalGradient(listOf(AuraCyan, accentColor)),
                        topLeft = Offset(centerX - trackW / 2f, topFill),
                        size = Size(trackW, fillHeight),
                        cornerRadius = CornerRadius(trackW / 2f, trackW / 2f)
                    )
                }

                // Glowing thumb knob
                drawCircle(
                    color = accentColor.copy(alpha = if (enabled) 0.38f else 0.12f),
                    radius = 11.dp.toPx(),
                    center = Offset(centerX, thumbY)
                )
                drawCircle(
                    color = Color.White,
                    radius = 7.dp.toPx(),
                    center = Offset(centerX, thumbY)
                )
            }
        }

        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = InkSecondary,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            maxLines = 1
        )
    }
}

@Composable
private fun EqEffectSliderRow(
    icon: ImageVector,
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    enabled: Boolean,
    accentColor: Color,
    onValueChange: (Float) -> Unit,
    testTag: String
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall,
                    color = InkPrimary,
                    fontWeight = FontWeight.Medium
                )
            }
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelSmall,
                color = AuraCyan,
                fontWeight = FontWeight.SemiBold
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            enabled = enabled,
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = accentColor,
                inactiveTrackColor = Color.White.copy(alpha = 0.16f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(32.dp)
                .testTag(testTag)
        )
    }
}

@Composable
private fun EqEffectToggleRow(
    icon: ImageVector,
    label: String,
    checked: Boolean,
    enabled: Boolean,
    accentColor: Color,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (checked) accentColor else InkSecondary,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = InkPrimary,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = accentColor
            ),
            modifier = Modifier.testTag(testTag)
        )
    }
}

private fun formatDb(db: Float): String {
    val rounded = (db * 10f).roundToInt() / 10f
    return if (rounded > 0.05f) "+${"%.1f".format(rounded)}dB"
    else if (rounded < -0.05f) "${"%.1f".format(rounded)}dB"
    else "0.0dB"
}
