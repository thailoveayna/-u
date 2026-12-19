package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.Track
import com.example.model.isKaraokeBeat
import com.example.model.isYouTubeVideo
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.OndemandVideo
import com.example.player.VocalRemoverMode
import com.example.player.VocalRemoverSettings
import com.example.ui.theme.AuraCyan
import com.example.ui.theme.AuraRose
import com.example.viewmodel.KaraokeStageState
import java.util.Locale

val KtvNeonMagenta = Color(0xFFFF4D8D)
val KtvStageCyan = Color(0xFF38E8FF)
val KtvPriorityAmber = Color(0xFFFFD166)

/**
 * Crisp BEAT / VOCAL indicator chip shown across KTV Lobby, Songbook Search, Queue, and Stage.
 */
@Composable
fun KaraokeBeatBadge(
    isBeat: Boolean,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val tint = if (isBeat) KtvStageCyan else Color(0xFFFFB8D2)
    val bg = if (isBeat) KtvStageCyan.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.10f)
    val border = if (isBeat) KtvStageCyan.copy(alpha = 0.56f) else Color.White.copy(alpha = 0.22f)
    val label = stringResource(if (isBeat) R.string.karaoke_beat_badge else R.string.karaoke_vocal_badge)

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .border(0.75.dp, border, RoundedCornerShape(50))
            .padding(
                horizontal = if (compact) 6.dp else 8.dp,
                vertical = if (compact) 1.5.dp else 3.dp
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = if (compact) 9.5.sp else 10.5.sp,
                letterSpacing = 0.4.sp
            ),
            color = tint,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1
        )
    }
}

/**
 * Crisp neon "YT VIDEO" indicator badge for playable YouTube videos inside Karaoke search & stage.
 */
@Composable
fun KaraokeYouTubeVideoBadge(
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(KtvNeonMagenta.copy(alpha = 0.18f))
            .border(0.75.dp, KtvNeonMagenta.copy(alpha = 0.62f), RoundedCornerShape(50))
            .padding(
                horizontal = if (compact) 6.dp else 8.dp,
                vertical = if (compact) 1.5.dp else 3.dp
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(
            imageVector = Icons.Default.OndemandVideo,
            contentDescription = null,
            tint = KtvNeonMagenta,
            modifier = Modifier.size(if (compact) 10.dp else 12.dp)
        )
        Text(
            text = stringResource(R.string.karaoke_yt_video_badge),
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = if (compact) 9.sp else 10.sp,
                letterSpacing = 0.35.sp
            ),
            color = Color(0xFFFFD2E4),
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1
        )
    }
}

/**
 * Neon Stage Karaoke Control Deck docked cleanly inside NowPlayingScreen (Karaoke Stage).
 * Gives singers instant 1-tap access to:
 * - Next #1 KTV Room Queue preview banner (tap to manage queue)
 * - Upgraded LR4 Pro Vocal Separator toggle + 3 presets (Tách chuẩn / Tách cực mạnh / Hát cùng) + depth slider
 * - One-tap "Tìm Beat YT" swap when singing an original studio song
 * - One-tap "Khớp lời" (Tap-Line Instant Sync) + ±0.2s precision lyric offset nudger
 * - Replay from 0:00 & Next KTV song
 */
@Composable
fun KaraokeStageControlDeck(
    track: Track,
    nextQueuedTrack: Track?,
    isNextPrioritized: Boolean,
    upcomingCount: Int,
    vocalRemover: VocalRemoverSettings,
    stageState: KaraokeStageState,
    showLyricSyncControls: Boolean,
    onToggleVocalRemover: () -> Unit,
    onSelectVocalMode: (VocalRemoverMode) -> Unit,
    onVocalStrengthChange: (Float) -> Unit,
    onFindBeat: () -> Unit,
    onReplaySong: () -> Unit,
    onNextSong: () -> Unit,
    onOpenQueue: () -> Unit,
    onToggleTapSyncMode: () -> Unit,
    onNudgeLyricOffset: (Long) -> Unit,
    onResetLyricOffset: () -> Unit,
    isVideoModeActive: Boolean = false,
    onToggleVideoMode: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val vocalChipBg by animateColorAsState(
        targetValue = if (vocalRemover.enabled) KtvNeonMagenta.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.10f),
        animationSpec = tween(200),
        label = "vocal_chip_bg"
    )
    val vocalChipBorder by animateColorAsState(
        targetValue = if (vocalRemover.enabled) KtvNeonMagenta.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.24f),
        animationSpec = tween(200),
        label = "vocal_chip_border"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(Color(0xA60B0E1A))
            .border(0.9.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(22.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Top mini strip: Next #1 KTV song preview + upcoming room count
        if (nextQueuedTrack != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        if (isNextPrioritized) KtvPriorityAmber.copy(alpha = 0.13f)
                        else Color.White.copy(alpha = 0.06f)
                    )
                    .border(
                        width = 0.75.dp,
                        color = if (isNextPrioritized) KtvPriorityAmber.copy(alpha = 0.50f)
                        else Color.White.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(12.dp)
                    )
                    .clickable(onClick = onOpenQueue)
                    .padding(horizontal = 10.dp, vertical = 6.dp)
                    .testTag("stage_next_ktv_banner"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.QueueMusic,
                    contentDescription = null,
                    tint = if (isNextPrioritized) KtvPriorityAmber else KtvStageCyan,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = stringResource(R.string.ktv_next_up_prefix, nextQueuedTrack.title),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.94f),
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (isNextPrioritized) {
                    Text(
                        text = stringResource(R.string.ktv_priority_badge),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                        color = KtvPriorityAmber,
                        fontWeight = FontWeight.ExtraBold
                    )
                } else if (upcomingCount > 1) {
                    Text(
                        text = "+${upcomingCount - 1}",
                        style = MaterialTheme.typography.labelSmall,
                        color = KtvStageCyan,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Scrollable single-row Stage Control Pills (all 48dp accessible touch height via minimumInteractiveComponentSize)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 0) 1-Tap Watch YouTube Video Toggle (available for every YouTube song/video)
            if (track.isYouTubeVideo) {
                Row(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(36.dp)
                        .clip(RoundedCornerShape(50))
                        .background(
                            if (isVideoModeActive) KtvStageCyan.copy(alpha = 0.28f)
                            else KtvNeonMagenta.copy(alpha = 0.16f)
                        )
                        .border(
                            width = 1.dp,
                            color = if (isVideoModeActive) KtvStageCyan else KtvNeonMagenta.copy(alpha = 0.65f),
                            shape = RoundedCornerShape(50)
                        )
                        .tactilePressScale(pressedScale = 0.93f, enableHaptic = true, onClick = onToggleVideoMode)
                        .padding(horizontal = 12.dp)
                        .testTag("stage_video_mode_toggle"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.OndemandVideo,
                        contentDescription = null,
                        tint = if (isVideoModeActive) KtvStageCyan else KtvNeonMagenta,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = stringResource(
                            if (isVideoModeActive) R.string.karaoke_video_toggle_on
                            else R.string.karaoke_video_toggle_off
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1
                    )
                }
            }

            // 1) Real-time LR4 Vocal Separator Toggle
            Row(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .height(36.dp)
                    .clip(RoundedCornerShape(50))
                    .background(vocalChipBg)
                    .border(1.dp, vocalChipBorder, RoundedCornerShape(50))
                    .tactilePressScale(pressedScale = 0.93f, enableHaptic = true, onClick = onToggleVocalRemover)
                    .padding(horizontal = 12.dp)
                    .testTag("stage_vocal_remover_toggle"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = if (vocalRemover.enabled) Icons.Default.MicOff else Icons.Default.Mic,
                    contentDescription = null,
                    tint = if (vocalRemover.enabled) KtvNeonMagenta else Color.White,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = stringResource(
                        if (vocalRemover.enabled) R.string.karaoke_vocal_remove_on
                        else R.string.karaoke_vocal_remove_off
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }

            // 2) 1-Tap "Khớp lời" (Tap-Line Instant Sync) when synced lyrics are visible
            if (showLyricSyncControls) {
                val tapActive = stageState.isTapSyncMode
                Row(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(36.dp)
                        .clip(RoundedCornerShape(50))
                        .background(
                            if (tapActive) KtvStageCyan.copy(alpha = 0.30f)
                            else KtvStageCyan.copy(alpha = 0.12f)
                        )
                        .border(
                            1.dp,
                            if (tapActive) KtvStageCyan else KtvStageCyan.copy(alpha = 0.50f),
                            RoundedCornerShape(50)
                        )
                        .tactilePressScale(pressedScale = 0.93f, enableHaptic = true, onClick = onToggleTapSyncMode)
                        .padding(horizontal = 11.dp)
                        .testTag("stage_tap_sync_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.MyLocation,
                        contentDescription = null,
                        tint = if (tapActive) Color.White else KtvStageCyan,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = stringResource(R.string.karaoke_tap_sync_button),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (tapActive) Color.White else KtvStageCyan,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1
                    )
                }
            }

            // 3) One-tap Switch to Pure YouTube Karaoke Beat (when current track is a studio track)
            if (!track.isKaraokeBeat) {
                Row(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(36.dp)
                        .clip(RoundedCornerShape(50))
                        .background(KtvStageCyan.copy(alpha = 0.14f))
                        .border(0.9.dp, KtvStageCyan.copy(alpha = 0.50f), RoundedCornerShape(50))
                        .tactilePressScale(
                            pressedScale = 0.93f,
                            enableHaptic = true,
                            onClick = { if (!stageState.isFindingBeat) onFindBeat() }
                        )
                        .padding(horizontal = 11.dp)
                        .testTag("stage_find_beat_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    if (stageState.isFindingBeat) {
                        CircularProgressIndicator(
                            color = KtvStageCyan,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(13.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = KtvStageCyan,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    Text(
                        text = stringResource(
                            if (stageState.isFindingBeat) R.string.karaoke_finding_beat
                            else R.string.karaoke_find_beat_action
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = KtvStageCyan,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }

            // 4) KTV Replay Song from 0:00
            Row(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .height(36.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.09f))
                    .border(0.8.dp, Color.White.copy(alpha = 0.20f), RoundedCornerShape(50))
                    .tactilePressScale(pressedScale = 0.93f, enableHaptic = true, onClick = onReplaySong)
                    .padding(horizontal = 10.dp)
                    .testTag("stage_replay_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Replay,
                    contentDescription = stringResource(R.string.ktv_replay_song),
                    tint = Color.White,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = stringResource(R.string.ktv_replay_song),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }

            // 5) KTV Next Song (Qua bài)
            Row(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .height(36.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.09f))
                    .border(0.8.dp, Color.White.copy(alpha = 0.20f), RoundedCornerShape(50))
                    .tactilePressScale(pressedScale = 0.93f, enableHaptic = true, onClick = onNextSong)
                    .padding(horizontal = 10.dp)
                    .testTag("stage_next_song_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.SkipNext,
                    contentDescription = stringResource(R.string.ktv_next_song),
                    tint = KtvPriorityAmber,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = stringResource(R.string.ktv_next_song),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }

            // 6) Precision Live Lyric Timing Sync Nudger (-0.2s / offset / +0.2s)
            if (showLyricSyncControls) {
                val offsetSec = stageState.lyricOffsetMs / 1000f
                val offsetText = if (stageState.lyricOffsetMs == 0L) {
                    stringResource(R.string.karaoke_lyric_offset_label)
                } else {
                    String.format(Locale.US, "%+.1fs", offsetSec)
                }
                Row(
                    modifier = Modifier
                        .height(36.dp)
                        .clip(RoundedCornerShape(50))
                        .background(
                            if (stageState.lyricOffsetMs != 0L) AuraCyan.copy(alpha = 0.16f)
                            else Color.White.copy(alpha = 0.08f)
                        )
                        .border(
                            0.8.dp,
                            if (stageState.lyricOffsetMs != 0L) AuraCyan.copy(alpha = 0.48f)
                            else Color.White.copy(alpha = 0.18f),
                            RoundedCornerShape(50)
                        )
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(30.dp)
                            .clip(CircleShape)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onNudgeLyricOffset(-200L)
                            }
                            .testTag("lyric_offset_minus"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("−", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    }
                    Text(
                        text = offsetText,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (stageState.lyricOffsetMs != 0L) KtvStageCyan else Color.White.copy(alpha = 0.86f),
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clickable {
                                if (stageState.lyricOffsetMs != 0L) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onResetLyricOffset()
                                }
                            }
                            .padding(horizontal = 4.dp)
                            .testTag("lyric_offset_reset")
                    )
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(30.dp)
                            .clip(CircleShape)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onNudgeLyricOffset(200L)
                            }
                            .testTag("lyric_offset_plus"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("+", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    }
                }
            }
        }

        // Smooth expandable LR4 Vocal Separator Mode Presets + Fine Strength Slider when active
        AnimatedVisibility(
            visible = vocalRemover.enabled,
            enter = expandVertically(tween(220)) + fadeIn(tween(180)),
            exit = shrinkVertically(tween(180)) + fadeOut(tween(140))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    VocalModePresetChip(
                        label = stringResource(R.string.karaoke_vocal_preset_standard),
                        selected = vocalRemover.mode == VocalRemoverMode.STANDARD_CUT,
                        onClick = { onSelectVocalMode(VocalRemoverMode.STANDARD_CUT) },
                        modifier = Modifier.weight(1f).testTag("vocal_preset_standard")
                    )
                    VocalModePresetChip(
                        label = stringResource(R.string.karaoke_vocal_preset_ultra),
                        selected = vocalRemover.mode == VocalRemoverMode.ULTRA_CUT,
                        onClick = { onSelectVocalMode(VocalRemoverMode.ULTRA_CUT) },
                        modifier = Modifier.weight(1f).testTag("vocal_preset_ultra")
                    )
                    VocalModePresetChip(
                        label = stringResource(R.string.karaoke_vocal_preset_guide),
                        selected = vocalRemover.mode == VocalRemoverMode.GUIDE_VOCAL,
                        onClick = { onSelectVocalMode(VocalRemoverMode.GUIDE_VOCAL) },
                        modifier = Modifier.weight(1f).testTag("vocal_preset_guide")
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.GraphicEq,
                        contentDescription = null,
                        tint = KtvNeonMagenta,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "${stringResource(R.string.karaoke_vocal_strength_label)} ${(vocalRemover.strength * 100).toInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.90f),
                        fontWeight = FontWeight.SemiBold
                    )
                    Slider(
                        value = vocalRemover.strength,
                        onValueChange = onVocalStrengthChange,
                        valueRange = 0.20f..1.0f,
                        colors = SliderDefaults.colors(
                            thumbColor = KtvNeonMagenta,
                            activeTrackColor = KtvNeonMagenta,
                            inactiveTrackColor = Color.White.copy(alpha = 0.20f)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(28.dp)
                            .testTag("stage_vocal_strength_slider")
                    )
                }
            }
        }
    }
}

@Composable
private fun VocalModePresetChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .height(30.dp)
            .clip(RoundedCornerShape(50))
            .background(
                if (selected) KtvNeonMagenta.copy(alpha = 0.30f)
                else Color.White.copy(alpha = 0.07f)
            )
            .border(
                width = if (selected) 1.dp else 0.7.dp,
                color = if (selected) KtvNeonMagenta else Color.White.copy(alpha = 0.16f),
                shape = RoundedCornerShape(50)
            )
            .tactilePressScale(pressedScale = 0.95f, enableHaptic = true, onClick = onClick)
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) Color.White else Color.White.copy(alpha = 0.72f),
            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
