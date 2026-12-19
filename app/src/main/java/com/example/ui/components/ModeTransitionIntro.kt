package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.AppExperienceMode
import com.example.ui.theme.AuraCyan
import com.example.ui.theme.AuraRose
import com.example.ui.theme.AuraViolet
import com.example.viewmodel.ModeIntroState
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Top-left Liquid Glass segmented pill to switch seamlessly between AuraMusic and AuraKaraoke.
 * Meets 48.dp minimum touch target height and uses pure Compose styling (no RenderNode capture)
 * so it can live safely inside LAYER A on every screen.
 */
@Composable
fun TopLeftModeSwitcherPill(
    currentMode: AppExperienceMode,
    ktvQueueCount: Int,
    onSwitchMode: (AppExperienceMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val isKaraoke = currentMode == AppExperienceMode.KARAOKE
    val switchCd = stringResource(R.string.mode_switch_cd)
    val musicLabel = stringResource(R.string.mode_music_label)
    val karaokeLabel = stringResource(R.string.mode_karaoke_label)

    val outerBorderColor by animateColorAsState(
        targetValue = if (isKaraoke) AuraRose.copy(alpha = 0.62f) else AuraCyan.copy(alpha = 0.42f),
        animationSpec = tween(320),
        label = "mode_pill_border"
    )
    val containerFill by animateColorAsState(
        targetValue = if (isKaraoke) Color(0xD61A0E2E) else Color(0xCC0D111E),
        animationSpec = tween(320),
        label = "mode_pill_fill"
    )

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(50))
            .background(containerFill)
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(
                    colors = listOf(
                        outerBorderColor,
                        Color.White.copy(alpha = 0.18f),
                        if (isKaraoke) AuraCyan.copy(alpha = 0.48f) else AuraViolet.copy(alpha = 0.42f)
                    )
                ),
                shape = RoundedCornerShape(50)
            )
            .padding(horizontal = 4.dp, vertical = 4.dp)
            .semantics { contentDescription = switchCd }
            .testTag("mode_switcher_pill")
    ) {
        ModeSegmentChip(
            label = musicLabel,
            selected = !isKaraoke,
            isKaraokeChip = false,
            badgeCount = 0,
            onClick = {
                if (isKaraoke) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onSwitchMode(AppExperienceMode.MUSIC)
                }
            },
            modifier = Modifier.testTag("mode_switch_music_button")
        )

        ModeSegmentChip(
            label = karaokeLabel,
            selected = isKaraoke,
            isKaraokeChip = true,
            badgeCount = if (isKaraoke && ktvQueueCount > 0) ktvQueueCount else 0,
            onClick = {
                if (!isKaraoke) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onSwitchMode(AppExperienceMode.KARAOKE)
                }
            },
            modifier = Modifier.testTag("mode_switch_karaoke_button")
        )
    }
}

@Composable
private fun ModeSegmentChip(
    label: String,
    selected: Boolean,
    isKaraokeChip: Boolean,
    badgeCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeBrush = if (isKaraokeChip) {
        Brush.horizontalGradient(
            colors = listOf(
                AuraRose.copy(alpha = 0.94f),
                AuraViolet.copy(alpha = 0.92f),
                AuraCyan.copy(alpha = 0.88f)
            )
        )
    } else {
        Brush.horizontalGradient(
            colors = listOf(
                AuraViolet.copy(alpha = 0.92f),
                AuraCyan.copy(alpha = 0.86f)
            )
        )
    }

    val contentColor by animateColorAsState(
        targetValue = if (selected) Color.White else Color.White.copy(alpha = 0.62f),
        animationSpec = tween(260),
        label = "mode_chip_fg"
    )

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = modifier
            .defaultMinSize(minHeight = 40.dp)
            .clip(RoundedCornerShape(50))
            .background(
                brush = if (selected) activeBrush else Brush.horizontalGradient(
                    listOf(Color.Transparent, Color.Transparent)
                )
            )
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 8.dp)
    ) {
        Icon(
            imageVector = if (isKaraokeChip) Icons.Rounded.Mic else Icons.Rounded.MusicNote,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (badgeCount > 0) {
            Spacer(modifier = Modifier.width(5.dp))
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color(0x55000000))
                    .border(0.7.dp, Color.White.copy(alpha = 0.45f), CircleShape)
                    .padding(horizontal = 5.dp, vertical = 1.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = badgeCount.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Black,
                    color = Color.White
                )
            }
        }
    }
}

/**
 * Full-screen smooth Neon Stage Spotlight Intro played whenever switching between
 * AuraMusic and AuraKaraoke (~1.42s). Built purely with Compose Canvas + graphicsLayer
 * for 60fps smoothness and zero RenderThread backdrop recursion risk.
 */
@Composable
fun NeonStageModeIntroOverlay(
    introState: ModeIntroState,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = introState.isVisible,
        enter = fadeIn(animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)),
        exit = fadeOut(animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing)),
        modifier = modifier.fillMaxSize()
    ) {
        val isKaraoke = introState.targetMode == AppExperienceMode.KARAOKE
        val progress = remember(introState.triggerId) { Animatable(0f) }

        LaunchedEffect(introState.triggerId) {
            progress.snapTo(0f)
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = 1360,
                    easing = CubicBezierEasing(0.20f, 0.85f, 0.25f, 1.0f)
                )
            )
        }

        val p = progress.value
        val primaryNeon = if (isKaraoke) AuraRose else AuraViolet
        val secondaryNeon = if (isKaraoke) AuraCyan else Color(0xFF38BDF8)
        val accentNeon = if (isKaraoke) AuraViolet else AuraCyan

        val emblemScale = when {
            p < 0.36f -> 0.55f + (p / 0.36f) * 0.53f
            p < 0.55f -> 1.08f - ((p - 0.36f) / 0.19f) * 0.08f
            else -> 1.0f + ((p - 0.55f) * 0.04f)
        }
        val titleAlpha = ((p - 0.14f) / 0.28f).coerceIn(0f, 1f)
        val titleOffsetY = (1f - titleAlpha) * 26f
        val subtitleAlpha = ((p - 0.26f) / 0.28f).coerceIn(0f, 1f)

        val titleText = stringResource(
            if (isKaraoke) R.string.intro_karaoke_title else R.string.intro_music_title
        )
        val subtitleText = stringResource(
            if (isKaraoke) R.string.intro_karaoke_subtitle else R.string.intro_music_subtitle
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = if (isKaraoke) {
                            listOf(Color(0xFA090516), Color(0xFA140726), Color(0xFA070B18))
                        } else {
                            listOf(Color(0xFA060914), Color(0xFA0C1226), Color(0xFA060812))
                        }
                    )
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .testTag("mode_intro_overlay"),
            contentAlignment = Alignment.Center
        ) {
            // Sweeping dual neon spotlights, harmonic rings & subtle floating stage particles
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                if (w <= 1f || h <= 1f) return@Canvas
                val center = Offset(w * 0.5f, h * 0.45f)

                // 1) Ambient central neon bloom
                val bloomRadius = (w.coerceAtLeast(h) * (0.36f + 0.34f * sin(p * PI).toFloat()))
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            primaryNeon.copy(alpha = 0.34f * sin(p * PI).toFloat().coerceAtLeast(0.18f)),
                            accentNeon.copy(alpha = 0.16f),
                            Color.Transparent
                        ),
                        center = center,
                        radius = bloomRadius.coerceAtLeast(1f)
                    ),
                    radius = bloomRadius,
                    center = center
                )

                // 2) Sweeping Left Neon Spotlight Beam (Cyan)
                val leftAngleSweep = -0.35f + p * 0.78f
                val leftOrigin = Offset(w * 0.08f, -h * 0.04f)
                val leftTargetX = w * (0.28f + leftAngleSweep * 0.85f)
                val leftBeamWidth = w * 0.34f
                val leftPath = Path().apply {
                    moveTo(leftOrigin.x, leftOrigin.y)
                    lineTo(leftTargetX - leftBeamWidth * 0.5f, h * 1.05f)
                    lineTo(leftTargetX + leftBeamWidth * 0.5f, h * 1.05f)
                    close()
                }
                drawPath(
                    path = leftPath,
                    brush = Brush.linearGradient(
                        colors = listOf(
                            secondaryNeon.copy(alpha = 0.38f),
                            secondaryNeon.copy(alpha = 0.12f),
                            Color.Transparent
                        ),
                        start = leftOrigin,
                        end = Offset(leftTargetX, h * 0.95f)
                    )
                )

                // 3) Sweeping Right Neon Spotlight Beam (Magenta / Violet)
                val rightAngleSweep = 0.35f - p * 0.78f
                val rightOrigin = Offset(w * 0.92f, -h * 0.04f)
                val rightTargetX = w * (0.72f + rightAngleSweep * 0.85f)
                val rightBeamWidth = w * 0.34f
                val rightPath = Path().apply {
                    moveTo(rightOrigin.x, rightOrigin.y)
                    lineTo(rightTargetX - rightBeamWidth * 0.5f, h * 1.05f)
                    lineTo(rightTargetX + rightBeamWidth * 0.5f, h * 1.05f)
                    close()
                }
                drawPath(
                    path = rightPath,
                    brush = Brush.linearGradient(
                        colors = listOf(
                            primaryNeon.copy(alpha = 0.42f),
                            primaryNeon.copy(alpha = 0.13f),
                            Color.Transparent
                        ),
                        start = rightOrigin,
                        end = Offset(rightTargetX, h * 0.95f)
                    )
                )

                // 4) Expanding Neon Harmonic Rings around stage center
                for (ring in 0 until 3) {
                    val ringProgress = ((p - ring * 0.13f) / 0.72f).coerceIn(0f, 1f)
                    if (ringProgress > 0f && ringProgress < 1f) {
                        val radius = (w * 0.12f) + ringProgress * (w * 0.52f)
                        val ringAlpha = (1f - ringProgress) * 0.52f
                        drawCircle(
                            brush = Brush.sweepGradient(
                                colors = listOf(
                                    secondaryNeon.copy(alpha = ringAlpha),
                                    primaryNeon.copy(alpha = ringAlpha),
                                    accentNeon.copy(alpha = ringAlpha),
                                    secondaryNeon.copy(alpha = ringAlpha)
                                ),
                                center = center
                            ),
                            radius = radius,
                            center = center,
                            style = Stroke(width = (3.4f - ringProgress * 2.2f).dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                }

                // 5) Subtle floating neon sparks rising from the stage floor
                for (i in 0 until 14) {
                    val angle = (i * 2.39996f) + p * 0.8f
                    val dist = w * (0.14f + ((i * 37) % 38) / 100f) * (0.7f + 0.4f * p)
                    val sx = center.x + cos(angle) * dist
                    val sy = center.y + sin(angle) * dist * 0.65f - (p * h * 0.08f)
                    val sparkAlpha = sin(((p + i * 0.09f) % 1f) * PI).toFloat().coerceIn(0f, 1f) * 0.7f
                    drawCircle(
                        color = if (i % 2 == 0) secondaryNeon.copy(alpha = sparkAlpha) else primaryNeon.copy(alpha = sparkAlpha),
                        radius = (2.2f + (i % 3) * 1.4f).dp.toPx(),
                        center = Offset(sx, sy)
                    )
                }
            }

            // Central glowing emblem + stage typography
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.padding(horizontal = 32.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(104.dp)
                        .graphicsLayer {
                            scaleX = emblemScale
                            scaleY = emblemScale
                        }
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    primaryNeon.copy(alpha = 0.92f),
                                    accentNeon.copy(alpha = 0.88f),
                                    secondaryNeon.copy(alpha = 0.92f)
                                )
                            )
                        )
                        .border(
                            width = 2.dp,
                            brush = Brush.linearGradient(
                                listOf(Color.White.copy(alpha = 0.85f), secondaryNeon.copy(alpha = 0.55f))
                            ),
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isKaraoke) Icons.Rounded.Mic else Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(52.dp)
                    )
                }

                Spacer(modifier = Modifier.height(24.dp))

                Text(
                    text = titleText,
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontWeight = FontWeight.Black,
                        letterSpacing = (-0.8).sp,
                        shadow = Shadow(
                            color = primaryNeon.copy(alpha = 0.78f),
                            offset = Offset(0f, 4f),
                            blurRadius = 26f
                        )
                    ),
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.graphicsLayer {
                        alpha = titleAlpha
                        translationY = titleOffsetY
                    }
                )

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = subtitleText,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 0.2.sp
                    ),
                    color = Color.White.copy(alpha = 0.82f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.graphicsLayer {
                        alpha = subtitleAlpha
                        translationY = (1f - subtitleAlpha) * 18f
                    }
                )
            }
        }
    }
}
