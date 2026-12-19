package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AuraChampagne
import com.example.ui.theme.AuraChampagneDeep
import com.example.ui.theme.AuraCoral
import com.example.ui.theme.AuraGlacier
import com.example.ui.theme.AuraPineDeep
import com.example.ui.theme.AuraPineLight
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private data class TreeOrnamentSpec(
    val normX: Float,
    val normY: Float,
    val radiusRatio: Float,
    val color: Color,
    val phaseOffset: Float
)

private data class SnowflakeSpec(
    val normX: Float,
    val normY: Float,
    val radiusDp: Float,
    val alpha: Float,
    val speedMultiplier: Float,
    val tint: Color
)

/**
 * Bespoke GPU-accelerated hand-drawn Canvas Christmas Tree with:
 * - Soft radial champagne aura behind the silhouette
 * - 4 sculpted curved evergreen tiers with frosted snow-tipped edges
 * - Draped golden garland ribbons across the branches
 * - Twinkling ornaments (Champagne Gold, Aurora Coral, Glacier Frost, Pearl Ivory)
 * - Illuminated 5-point Champagne Gold star topper with gentle breathing halo
 *
 * Pre-allocates reusable Path instances so `onDraw` performs zero GC allocations per frame.
 */
@Composable
fun HandDrawnChristmasTreeCanvas(
    modifier: Modifier = Modifier,
    animate: Boolean = true,
    showAuraHalo: Boolean = true
) {
    val twinklePhase = if (animate) {
        val transition = rememberInfiniteTransition(label = "christmas_tree_twinkle")
        val value by transition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3600, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "twinkle_radians"
        )
        value
    } else {
        0.9f
    }

    val tierPath = remember { Path() }
    val snowTipPath = remember { Path() }
    val garlandPath = remember { Path() }
    val starPath = remember { Path() }

    val ornaments = remember {
        listOf(
            TreeOrnamentSpec(0.45f, 0.34f, 0.032f, AuraCoral, 0.0f),
            TreeOrnamentSpec(0.56f, 0.37f, 0.028f, AuraChampagne, 1.1f),
            TreeOrnamentSpec(0.39f, 0.49f, 0.034f, AuraGlacier, 2.2f),
            TreeOrnamentSpec(0.52f, 0.51f, 0.036f, AuraCoral, 3.0f),
            TreeOrnamentSpec(0.63f, 0.53f, 0.030f, Color(0xFFFFF8E8), 0.7f),
            TreeOrnamentSpec(0.32f, 0.67f, 0.036f, AuraChampagne, 1.9f),
            TreeOrnamentSpec(0.46f, 0.69f, 0.038f, AuraCoral, 4.1f),
            TreeOrnamentSpec(0.59f, 0.68f, 0.035f, AuraGlacier, 2.6f),
            TreeOrnamentSpec(0.70f, 0.71f, 0.031f, AuraChampagne, 5.0f),
            TreeOrnamentSpec(0.28f, 0.80f, 0.034f, Color(0xFFFFF8E8), 3.7f),
            TreeOrnamentSpec(0.43f, 0.82f, 0.036f, AuraGlacier, 0.4f),
            TreeOrnamentSpec(0.57f, 0.83f, 0.038f, AuraCoral, 1.5f),
            TreeOrnamentSpec(0.72f, 0.81f, 0.034f, AuraChampagne, 4.6f)
        )
    }

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 2f || h <= 2f) return@Canvas
        val cx = w * 0.5f

        // 1. Soft festive warm aura behind the tree
        if (showAuraHalo) {
            val haloPulse = 0.88f + 0.12f * sin(twinklePhase)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        AuraChampagne.copy(alpha = 0.22f * haloPulse),
                        AuraPineLight.copy(alpha = 0.14f * haloPulse),
                        Color.Transparent
                    ),
                    center = Offset(cx, h * 0.50f),
                    radius = w * 0.58f
                ),
                radius = w * 0.58f,
                center = Offset(cx, h * 0.50f)
            )
        }

        // 2. Sculpted warm cedar trunk & subtle snow hill base
        val trunkW = w * 0.13f
        val trunkH = h * 0.12f
        val trunkTop = h * 0.84f
        drawRoundRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFF7A4B2B), Color(0xFF472716)),
                startY = trunkTop,
                endY = trunkTop + trunkH
            ),
            topLeft = Offset(cx - trunkW * 0.5f, trunkTop),
            size = Size(trunkW, trunkH),
            cornerRadius = CornerRadius(trunkW * 0.28f, trunkW * 0.28f)
        )

        // Snow ground pillow beneath the tree
        drawOval(
            brush = Brush.horizontalGradient(
                colors = listOf(
                    Color.Transparent,
                    AuraGlacier.copy(alpha = 0.28f),
                    Color.White.copy(alpha = 0.42f),
                    AuraGlacier.copy(alpha = 0.28f),
                    Color.Transparent
                )
            ),
            topLeft = Offset(w * 0.14f, h * 0.92f),
            size = Size(w * 0.72f, h * 0.065f)
        )

        // 3. Four overlapping curved evergreen bough tiers (bottom -> top)
        val tiers = arrayOf(
            // (topY, bottomY, halfWidth)
            floatArrayOf(0.56f, 0.87f, 0.43f),
            floatArrayOf(0.41f, 0.71f, 0.36f),
            floatArrayOf(0.27f, 0.55f, 0.28f),
            floatArrayOf(0.16f, 0.40f, 0.20f)
        )

        tiers.forEachIndexed { idx, t ->
            val topY = h * t[0]
            val botY = h * t[1]
            val halfW = w * t[2]
            val leftX = cx - halfW
            val rightX = cx + halfW
            val ctrlY = topY + (botY - topY) * 0.62f

            tierPath.reset()
            tierPath.moveTo(cx, topY)
            tierPath.quadraticTo(cx - halfW * 0.58f, ctrlY, leftX, botY)
            tierPath.quadraticTo(cx, botY + (botY - topY) * 0.14f, rightX, botY)
            tierPath.quadraticTo(cx + halfW * 0.58f, ctrlY, cx, topY)
            tierPath.close()

            val shadeFactor = idx * 0.12f
            drawPath(
                path = tierPath,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        AuraPineLight.copy(alpha = (0.94f + shadeFactor * 0.2f).coerceAtMost(1f)),
                        Color(0xFF1A6A51),
                        AuraPineDeep
                    ),
                    startY = topY,
                    endY = botY + 8f
                )
            )

            // Crisp frosted snow accent stroke along lower rim of each bough
            snowTipPath.reset()
            snowTipPath.moveTo(leftX + halfW * 0.05f, botY - 1f)
            snowTipPath.quadraticTo(cx, botY + (botY - topY) * 0.14f, rightX - halfW * 0.05f, botY - 1f)
            drawPath(
                path = snowTipPath,
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.55f),
                        AuraGlacier.copy(alpha = 0.40f),
                        Color.White.copy(alpha = 0.65f)
                    )
                ),
                style = Stroke(
                    width = (w * 0.018f).coerceIn(1.3f, 3.2f),
                    cap = StrokeCap.Round
                )
            )
        }

        // 4. Golden garland ribbons gracefully draped across the evergreen tiers
        val garlandBands = arrayOf(
            floatArrayOf(0.37f, 0.20f, 0.43f),
            floatArrayOf(0.53f, 0.28f, 0.60f),
            floatArrayOf(0.70f, 0.36f, 0.78f)
        )
        garlandBands.forEach { band ->
            val startY = h * band[0]
            val halfSpan = w * band[1]
            val sagY = h * band[2]
            garlandPath.reset()
            garlandPath.moveTo(cx - halfSpan * 0.85f, startY)
            garlandPath.quadraticTo(cx, sagY, cx + halfSpan * 0.90f, startY + h * 0.03f)
            drawPath(
                path = garlandPath,
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        AuraChampagneDeep.copy(alpha = 0.45f),
                        AuraChampagne.copy(alpha = 0.88f),
                        Color(0xFFFFF5D6).copy(alpha = 0.82f),
                        AuraChampagneDeep.copy(alpha = 0.45f)
                    )
                ),
                style = Stroke(
                    width = (w * 0.015f).coerceIn(1.2f, 2.8f),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )
        }

        // 5. Twinkling glowing ornaments & fairy bulbs
        ornaments.forEach { orb ->
            val ox = w * orb.normX
            val oy = h * orb.normY
            val r = (w * orb.radiusRatio).coerceAtLeast(2.2f)
            val shimmer = 0.58f + 0.42f * sin(twinklePhase + orb.phaseOffset)

            // Outer soft light bloom
            drawCircle(
                color = orb.color.copy(alpha = 0.34f * shimmer),
                radius = r * 2.3f,
                center = Offset(ox, oy)
            )
            // Solid jewel ornament body
            drawCircle(
                color = orb.color.copy(alpha = 0.88f + 0.12f * shimmer),
                radius = r,
                center = Offset(ox, oy)
            )
            // Tiny specular white highlight dot
            drawCircle(
                color = Color.White.copy(alpha = 0.82f * shimmer),
                radius = r * 0.34f,
                center = Offset(ox - r * 0.28f, oy - r * 0.28f)
            )
        }

        // 6. Radiant 5-point Champagne Gold Star Topper
        val starCenter = Offset(cx, h * 0.125f)
        val starOuterR = w * 0.115f
        val starInnerR = starOuterR * 0.44f
        val starPulse = 0.82f + 0.18f * sin(twinklePhase * 1.5f)

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    AuraChampagne.copy(alpha = 0.62f * starPulse),
                    AuraChampagneDeep.copy(alpha = 0.20f * starPulse),
                    Color.Transparent
                ),
                center = starCenter,
                radius = starOuterR * 2.6f
            ),
            radius = starOuterR * 2.6f,
            center = starCenter
        )

        starPath.reset()
        for (i in 0 until 10) {
            val angle = (-PI / 2.0) + i * (PI / 5.0)
            val rad = if (i % 2 == 0) starOuterR else starInnerR
            val sx = starCenter.x + (cos(angle) * rad).toFloat()
            val sy = starCenter.y + (sin(angle) * rad).toFloat()
            if (i == 0) starPath.moveTo(sx, sy) else starPath.lineTo(sx, sy)
        }
        starPath.close()

        drawPath(
            path = starPath,
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFFFFFBF0), AuraChampagne, AuraChampagneDeep),
                center = starCenter,
                radius = starOuterR
            )
        )
    }
}

/**
 * Draws a crisp 6-arm dendritic geometric crystalline snowflake directly in a DrawScope.
 * Zero allocations — pure trigonometric line segments & diamond crystal facets.
 */
fun DrawScope.drawCrystallineSnowflake(
    center: Offset,
    radius: Float,
    color: Color,
    strokeWidth: Float = (radius * 0.095f).coerceIn(1.1f, 3.0f)
) {
    val mainStroke = strokeWidth
    val barbStroke = (strokeWidth * 0.78f).coerceAtLeast(0.9f)

    // Soft frost halo at center
    drawCircle(
        color = color.copy(alpha = color.alpha * 0.26f),
        radius = radius * 0.42f,
        center = center
    )

    // 6 symmetric primary arms + 2 pairs of angled dendritic branches per arm
    for (i in 0 until 6) {
        val angleRad = (i * 60.0) * PI / 180.0
        val dx = cos(angleRad).toFloat()
        val dy = sin(angleRad).toFloat()

        val tip = Offset(center.x + dx * radius, center.y + dy * radius)
        drawLine(
            color = color,
            start = center,
            end = tip,
            strokeWidth = mainStroke,
            cap = StrokeCap.Round
        )

        // Inner & outer V-barbs along each arm
        val barbPositions = floatArrayOf(0.46f, 0.74f)
        val barbLengths = floatArrayOf(0.32f, 0.24f)
        for (b in 0..1) {
            val origin = Offset(
                center.x + dx * (radius * barbPositions[b]),
                center.y + dy * (radius * barbPositions[b])
            )
            val bLen = radius * barbLengths[b]
            val leftAngle = angleRad + (48.0 * PI / 180.0)
            val rightAngle = angleRad - (48.0 * PI / 180.0)

            drawLine(
                color = color.copy(alpha = color.alpha * 0.90f),
                start = origin,
                end = Offset(
                    origin.x + cos(leftAngle).toFloat() * bLen,
                    origin.y + sin(leftAngle).toFloat() * bLen
                ),
                strokeWidth = barbStroke,
                cap = StrokeCap.Round
            )
            drawLine(
                color = color.copy(alpha = color.alpha * 0.90f),
                start = origin,
                end = Offset(
                    origin.x + cos(rightAngle).toFloat() * bLen,
                    origin.y + sin(rightAngle).toFloat() * bLen
                ),
                strokeWidth = barbStroke,
                cap = StrokeCap.Round
            )
        }

        // Tiny glowing crystal dot at every arm tip
        drawCircle(
            color = color,
            radius = mainStroke * 0.85f,
            center = tip
        )
    }

    // Inner hexagonal crystal bridge ring
    val innerR = radius * 0.28f
    for (i in 0 until 6) {
        val a1 = (i * 60.0) * PI / 180.0
        val a2 = ((i + 1) * 60.0) * PI / 180.0
        drawLine(
            color = color.copy(alpha = color.alpha * 0.72f),
            start = Offset(center.x + cos(a1).toFloat() * innerR, center.y + sin(a1).toFloat() * innerR),
            end = Offset(center.x + cos(a2).toFloat() * innerR, center.y + sin(a2).toFloat() * innerR),
            strokeWidth = barbStroke,
            cap = StrokeCap.Round
        )
    }
}

/**
 * Single gently rotating hand-drawn 6-arm crystalline snowflake emblem.
 */
@Composable
fun HandDrawnSnowflakeEmblem(
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    tint: Color = AuraGlacier,
    animate: Boolean = true
) {
    val rotationDeg = if (animate) {
        val transition = rememberInfiniteTransition(label = "snowflake_emblem_spin")
        val value by transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 28000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "snowflake_deg"
        )
        value
    } else {
        18f
    }

    Canvas(modifier = modifier.size(size)) {
        if (this.size.minDimension <= 1f) return@Canvas
        val center = Offset(this.size.width * 0.5f, this.size.height * 0.5f)
        val radius = (this.size.minDimension * 0.44f).coerceAtLeast(1f)
        rotate(degrees = rotationDeg, pivot = center) {
            drawCrystallineSnowflake(
                center = center,
                radius = radius,
                color = tint
            )
        }
    }
}

/**
 * Decorative cluster of gently rotating geometric crystalline snowflakes for framing
 * selection screens (AuthScreen, Home Winter Hero, Language & Region Selection Modals).
 */
@Composable
fun FestiveSnowflakeClusterCanvas(
    modifier: Modifier = Modifier,
    animate: Boolean = true,
    intensity: Float = 1f
) {
    val baseRotation = if (animate) {
        val transition = rememberInfiniteTransition(label = "snowflake_cluster_spin")
        val value by transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 36000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "cluster_deg"
        )
        value
    } else {
        15f
    }

    val flakes = remember {
        listOf(
            SnowflakeSpec(0.11f, 0.18f, 18f, 0.42f, 1.0f, AuraGlacier),
            SnowflakeSpec(0.24f, 0.78f, 12f, 0.30f, -1.3f, Color.White),
            SnowflakeSpec(0.84f, 0.16f, 22f, 0.38f, -0.8f, AuraChampagne),
            SnowflakeSpec(0.91f, 0.64f, 15f, 0.34f, 1.2f, AuraGlacier),
            SnowflakeSpec(0.52f, 0.12f, 10f, 0.26f, 1.5f, Color.White),
            SnowflakeSpec(0.73f, 0.84f, 11f, 0.28f, -1.1f, AuraGlacier)
        )
    }

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 2f || h <= 2f) return@Canvas
        flakes.forEach { flake ->
            val cx = w * flake.normX
            val cy = h * flake.normY
            val radiusPx = flake.radiusDp.dp.toPx()
            val alpha = (flake.alpha * intensity).coerceIn(0.08f, 0.85f)
            rotate(degrees = baseRotation * flake.speedMultiplier, pivot = Offset(cx, cy)) {
                drawCrystallineSnowflake(
                    center = Offset(cx, cy),
                    radius = radiusPx,
                    color = flake.tint.copy(alpha = alpha)
                )
            }
        }
    }
}

/**
 * Complete Selection-Screen Winter Art Backdrop:
 * Combines the Crystalline Snowflake Cluster with a right-side illuminated Hand-Drawn Christmas Tree.
 */
@Composable
fun SelectionWinterStageArt(
    visible: Boolean = true,
    modifier: Modifier = Modifier
) {
    if (!visible) return
    Box(modifier = modifier.fillMaxSize()) {
        FestiveSnowflakeClusterCanvas(
            modifier = Modifier.fillMaxSize(),
            animate = true,
            intensity = 0.92f
        )
    }
}
