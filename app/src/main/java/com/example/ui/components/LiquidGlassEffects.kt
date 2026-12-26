package com.example.ui.components

import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * Global toggle for Liquid Glass optical backdrop refraction, controlled from Settings.
 */
val LocalLiquidGlassEnabled = compositionLocalOf { true }

/**
 * Global Liquid Glass transparency (0f = deeply frosted/opaque, 1f = crystal clear),
 * controlled live from Settings so every glass surface updates in real time.
 */
val LocalGlassTransparency = compositionLocalOf { 0.55f }

/**
 * Shared sibling backdrop state for AuraMusic optical Liquid Glass chrome.
 * Floating glass chrome reads the recorded background layer without ever distorting its own text/icons
 * and without creating render-feedback loops.
 */
val LocalLiquidBackdropState = compositionLocalOf<LiquidBackdropState?> { null }

@Stable
class LiquidBackdropState(
    val sourceLayer: GraphicsLayer
) {
    var sourceRootOffset by mutableStateOf(Offset.Zero)
    var hasRecorded by mutableStateOf(false)
    @Volatile
    var isRecording: Boolean = false
}

@Composable
fun rememberLiquidBackdropState(): LiquidBackdropState {
    val layer = rememberGraphicsLayer()
    return remember(layer) { LiquidBackdropState(layer) }
}

/**
 * Marks the underlying scrollable content layer as the backdrop source for sibling glass elements.
 * Must be placed on a sibling node (never an ancestor) of [liquidBackdropGlass] elements to avoid
 * render-feedback loops in AuraMusic's optical glass pipeline.
 */
fun Modifier.liquidBackdropSource(
    state: LiquidBackdropState
): Modifier = composed {
    val liquidEnabled = LocalLiquidGlassEnabled.current
    if (!liquidEnabled || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
        return@composed this
    }
    this
        .onGloballyPositioned { coordinates ->
            state.sourceRootOffset = coordinates.positionInRoot()
        }
        .drawWithContent {
            val w = size.width.roundToInt()
            val h = size.height.roundToInt()
            if (w >= 2 && h >= 2 && !state.isRecording) {
                state.isRecording = true
                try {
                    state.sourceLayer.record(size = IntSize(w, h)) {
                        this@drawWithContent.drawContent()
                    }
                    state.hasRecorded = true
                } finally {
                    state.isRecording = false
                }
                drawLayer(state.sourceLayer)
            } else {
                drawContent()
            }
        }
}

/**
 * Rounded-rectangle Signed Distance Field (SDF) spherical-meniscus Liquid Glass shader (AGSL, API 33+).
 * Runs over an overscanned backdrop slice so rim refraction pulls real neighboring pixels with zero
 * clamping artifacts, creating AuraMusic's optical water-lens curvature, subtle body magnification,
 * chromatic prism dispersion along the bevel, and dual-specular Fresnel caustics.
 */
private const val SIMP_LIQUID_GLASS_LENS_AGSL = """
    uniform shader content;
    uniform float2 resolution;
    uniform float overscan;
    uniform float cornerRadius;
    uniform float refractionHeight;
    uniform float refractionAmount;
    uniform float chromaStrength;

    float sdRoundedBox(float2 p, float2 halfSize, float r) {
        float2 q = abs(p) - halfSize + float2(r);
        return length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - r;
    }

    half4 main(float2 fragCoord) {
        if (resolution.x <= 2.0 || resolution.y <= 2.0) {
            return content.eval(fragCoord);
        }

        float2 totalSize = resolution + float2(overscan * 2.0);
        float2 minCoord = float2(1.0);
        float2 maxCoord = totalSize - float2(1.0);

        // Convert overscanned buffer coordinate into pill-local coordinates
        float2 localCoord = fragCoord - float2(overscan);
        float2 halfSize = resolution * 0.5;
        float r = clamp(cornerRadius, 1.0, min(halfSize.x, halfSize.y));
        float2 p = localCoord - halfSize;

        float dist = sdRoundedBox(p, halfSize, r);
        float depth = max(-dist, 0.0);
        float band = max(refractionHeight, 1.0);

        // Subtle convex lens magnification across the entire glass body (~3.2%)
        float2 bodyShift = p * 0.032;

        if (depth >= band) {
            float2 centerSample = clamp(fragCoord - bodyShift, minCoord, maxCoord);
            half4 c = content.eval(centerSample);
            return half4(c.rgb, 1.0);
        }

        // Analytical outward surface normal via central differences on the rounded-box SDF
        float eps = 1.0;
        float gx = sdRoundedBox(p + float2(eps, 0.0), halfSize, r) - sdRoundedBox(p - float2(eps, 0.0), halfSize, r);
        float gy = sdRoundedBox(p + float2(0.0, eps), halfSize, r) - sdRoundedBox(p - float2(0.0, eps), halfSize, r);
        float2 normal = normalize(float2(gx, gy) + float2(0.0001));

        // Steep spherical water-meniscus refraction profile along the curved outer bevel
        float t = clamp(1.0 - depth / band, 0.0, 1.0);
        float meniscus = pow(t, 1.75) * (0.85 + 0.45 * t);

        float2 offset = normal * (meniscus * refractionAmount) + bodyShift * (1.0 - 0.5 * t);
        float2 sampleCoord = clamp(fragCoord - offset, minCoord, maxCoord);

        half4 baseColor = content.eval(sampleCoord);
        half3 rgb = baseColor.rgb;

        // Visible prism chromatic aberration concentrated on the curved glass rim
        if (chromaStrength > 0.05 && meniscus > 0.04) {
            float2 chromaShift = normal * (meniscus * chromaStrength);
            half redCh = content.eval(clamp(sampleCoord + chromaShift, minCoord, maxCoord)).r;
            half blueCh = content.eval(clamp(sampleCoord - chromaShift, minCoord, maxCoord)).b;
            rgb = half3(mix(rgb.r, redCh, 0.78), rgb.g, mix(rgb.b, blueCh, 0.78));
        }

        // Dual-specular Fresnel rim caustics (crisp luminous water-glass edge)
        float2 lightDir = normalize(float2(-0.46, -0.89));
        float topLeftRim = max(dot(normal, lightDir), 0.0);
        float bottomRightBounce = max(dot(normal, -lightDir), 0.0);
        float fresnel = smoothstep(0.62, 1.0, t);
        float caustic = (topLeftRim * 0.30 + bottomRightBounce * 0.14) * smoothstep(0.18, 1.0, t)
            + fresnel * 0.11;

        rgb = clamp(rgb + half3(caustic * 0.96, caustic * 0.99, caustic * 1.06), 0.0, 1.0);
        return half4(rgb, 1.0);
    }
"""

/**
 * Renders crystal-clear AuraMusic optical Liquid Glass behind this composable by
 * sampling an overscanned slice of the sibling [LiquidBackdropState] through a 3-stage GPU chain:
 *   1. Color Vibrancy + micro-contrast lift (vivid pass-through)
 *   2. Crisp Light Backdrop Blur (API 31+, keeps scrolling art sharp enough to visibly refract)
 *   3. Overscanned Rounded-Box SDF Spherical Meniscus Lens Refraction + Prism Caustics (API 33+)
 *
 * Foreground child content (text, icons, thumbnails) is drawn AFTER the glass layer and remains
 * 100% sharp and undistorted.
 */
fun Modifier.liquidBackdropGlass(
    shape: Shape = RoundedCornerShape(28.dp),
    cornerRadius: Dp = 28.dp,
    backdropState: LiquidBackdropState? = null,
    blurRadius: Dp = 5.dp,
    refractionHeight: Dp = 18.dp,
    refractionAmount: Dp = 32.dp,
    chromaticAberration: Boolean = true,
    surfaceTint: Color = Color(0x2A0B0E16),
    fallbackColor: Color = Color(0xD912151E),
    borderHighlightAlpha: Float = 0.54f,
    accentBorderTint: Color? = null,
    overscanMargin: Dp = 18.dp
): Modifier = composed {
    val liquidEnabled = LocalLiquidGlassEnabled.current
    val glassTransparency = LocalGlassTransparency.current.coerceIn(0f, 1f)
    // 0f = frosted opaque (1.45x tint/blur), 0.55f = balanced, 1f = crystal clear (0.28x tint, crisp refraction)
    val opacityFactor = (1.45f - glassTransparency * 1.17f).coerceIn(0.28f, 1.48f)
    val blurScale = (1.35f - glassTransparency * 0.72f).coerceIn(0.55f, 1.38f)
    val effectiveSurfaceTint = surfaceTint.copy(
        alpha = (surfaceTint.alpha * opacityFactor).coerceIn(0.03f, 0.74f)
    )
    val effectiveFallbackColor = fallbackColor.copy(
        alpha = (fallbackColor.alpha * opacityFactor).coerceIn(0.20f, 0.94f)
    )
    val resolvedBackdrop = backdropState ?: LocalLiquidBackdropState.current
    val glassLayer = rememberGraphicsLayer()
    var targetRootOffset by remember { mutableStateOf(Offset.Zero) }

    val lensShader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            try {
                RuntimeShader(SIMP_LIQUID_GLASS_LENS_AGSL)
            } catch (_: Throwable) {
                null
            }
        } else {
            null
        }
    }

    val vibrancyFilter = remember {
        val satMatrix = ColorMatrix().apply { setSaturation(1.38f) }
        val contrastMatrix = ColorMatrix(
            floatArrayOf(
                1.06f, 0f, 0f, 0f, 4f,
                0f, 1.06f, 0f, 0f, 4f,
                0f, 0f, 1.06f, 0f, 6f,
                0f, 0f, 0f, 1f, 0f
            )
        )
        satMatrix.postConcat(contrastMatrix)
        ColorMatrixColorFilter(satMatrix)
    }

    val borderColors = remember(borderHighlightAlpha, accentBorderTint) {
        val topSpec = Color.White.copy(alpha = borderHighlightAlpha)
        val midSpec = (accentBorderTint ?: Color.White).copy(alpha = borderHighlightAlpha * 0.24f)
        val lowSpec = Color.White.copy(alpha = borderHighlightAlpha * 0.16f)
        val bottomBounce = (accentBorderTint ?: Color.White).copy(alpha = borderHighlightAlpha * 0.52f)
        listOf(topSpec, midSpec, lowSpec, bottomBounce)
    }

    val topGlassGlossBrush = remember {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.13f),
                Color.White.copy(alpha = 0.02f),
                Color.Transparent,
                Color.Black.copy(alpha = 0.10f)
            )
        )
    }

    val fallbackGlossBrush = remember {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.09f),
                Color.Transparent,
                Color.Black.copy(alpha = 0.14f)
            )
        )
    }

    val renderCache = remember {
        object {
            var cachedW = -1
            var cachedH = -1
            var cachedOverscan = -1
            var cachedDensity = -1f
            var cachedBlurPx = -1f
            var cachedCornerPx = -1f
            var cachedRefractH = -1f
            var cachedRefractAmt = -1f
            var cachedChroma = false
            var cachedBorderKey: List<Color>? = null
            var outline: androidx.compose.ui.graphics.Outline? = null
            var clipPath: Path? = null
            var borderBrush: Brush? = null
            var composeRenderEffect: androidx.compose.ui.graphics.RenderEffect? = null
        }
    }

    this
        .onGloballyPositioned { coordinates ->
            targetRootOffset = coordinates.positionInRoot()
        }
        .drawWithContent {
            val w = size.width.roundToInt()
            val h = size.height.roundToInt()

            val sizeChanged = renderCache.cachedW != w ||
                renderCache.cachedH != h ||
                renderCache.cachedDensity != density ||
                renderCache.outline == null ||
                renderCache.clipPath == null

            if (sizeChanged || renderCache.cachedBorderKey !== borderColors) {
                val createdOutline = shape.createOutline(size, layoutDirection, this)
                renderCache.outline = createdOutline
                renderCache.clipPath = Path().apply { addOutline(createdOutline) }
                renderCache.borderBrush = Brush.linearGradient(
                    colors = borderColors,
                    start = Offset.Zero,
                    end = Offset(size.width, size.height)
                )
                renderCache.cachedBorderKey = borderColors
            }

            val outline = renderCache.outline!!
            val clipShapePath = renderCache.clipPath!!
            val borderBrush = renderCache.borderBrush!!

            val canUseRealBackdrop = liquidEnabled &&
                resolvedBackdrop != null &&
                resolvedBackdrop.hasRecorded &&
                !resolvedBackdrop.isRecording &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                w >= 2 && h >= 2

            if (canUseRealBackdrop && resolvedBackdrop != null) {
                val dx = targetRootOffset.x - resolvedBackdrop.sourceRootOffset.x
                val dy = targetRootOffset.y - resolvedBackdrop.sourceRootOffset.y
                val overscanPx = overscanMargin.toPx().roundToInt().coerceIn(0, 96)
                val blurPx = (blurRadius.toPx() * blurScale).coerceAtLeast(1f)
                val maxRadius = min(size.width, size.height) * 0.5f
                val radiusPx = cornerRadius.toPx().coerceIn(1f, maxRadius.coerceAtLeast(1f))
                val refractH = refractionHeight.toPx().coerceIn(6f, maxRadius.coerceAtLeast(6f))
                val refractAmt = refractionAmount.toPx().coerceAtLeast(0f)

                val effectDirty = sizeChanged ||
                    renderCache.composeRenderEffect == null ||
                    renderCache.cachedOverscan != overscanPx ||
                    renderCache.cachedBlurPx != blurPx ||
                    renderCache.cachedCornerPx != radiusPx ||
                    renderCache.cachedRefractH != refractH ||
                    renderCache.cachedRefractAmt != refractAmt ||
                    renderCache.cachedChroma != chromaticAberration

                if (effectDirty) {
                    val vibrancyEffect = RenderEffect.createColorFilterEffect(vibrancyFilter)
                    val blurEffect = RenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP)
                    val blurredVibrant = RenderEffect.createChainEffect(blurEffect, vibrancyEffect)

                    val finalEffect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && lensShader != null) {
                        val chromaPx = if (chromaticAberration) 3.2f * density else 0f
                        lensShader.setFloatUniform("resolution", size.width, size.height)
                        lensShader.setFloatUniform("overscan", overscanPx.toFloat())
                        lensShader.setFloatUniform("cornerRadius", radiusPx)
                        lensShader.setFloatUniform("refractionHeight", refractH)
                        lensShader.setFloatUniform("refractionAmount", refractAmt)
                        lensShader.setFloatUniform("chromaStrength", chromaPx)

                        val lensEffect = RenderEffect.createRuntimeShaderEffect(lensShader, "content")
                        RenderEffect.createChainEffect(lensEffect, blurredVibrant)
                    } else {
                        blurredVibrant
                    }

                    renderCache.composeRenderEffect = finalEffect.asComposeRenderEffect()
                    renderCache.cachedW = w
                    renderCache.cachedH = h
                    renderCache.cachedOverscan = overscanPx
                    renderCache.cachedDensity = density
                    renderCache.cachedBlurPx = blurPx
                    renderCache.cachedCornerPx = radiusPx
                    renderCache.cachedRefractH = refractH
                    renderCache.cachedRefractAmt = refractAmt
                    renderCache.cachedChroma = chromaticAberration
                    glassLayer.renderEffect = renderCache.composeRenderEffect
                    glassLayer.clip = true
                }

                val recordedW = w + overscanPx * 2
                val recordedH = h + overscanPx * 2
                glassLayer.record(size = IntSize(recordedW, recordedH)) {
                    translate(left = overscanPx - dx, top = overscanPx - dy) {
                        drawLayer(resolvedBackdrop.sourceLayer)
                    }
                }

                clipPath(clipShapePath) {
                    translate(left = -overscanPx.toFloat(), top = -overscanPx.toFloat()) {
                        drawLayer(glassLayer)
                    }
                    drawRect(color = effectiveSurfaceTint)
                    drawRect(brush = topGlassGlossBrush)
                }
            } else {
                renderCache.cachedW = w
                renderCache.cachedH = h
                renderCache.cachedDensity = density
                clipPath(clipShapePath) {
                    drawRect(color = effectiveFallbackColor)
                    drawRect(brush = fallbackGlossBrush)
                }
            }

            // Crisp 3D directional Fresnel glass rim border
            drawOutline(
                outline = outline,
                brush = borderBrush,
                style = Stroke(width = 1.15.dp.toPx())
            )

            // Draw foreground children completely crisp and undistorted
            drawContent()
        }
}

private data class SnowflakeParticle(
    var xFraction: Float,
    var yFraction: Float,
    val radiusDp: Float,
    val speedPerSec: Float,
    val swayAmplitude: Float,
    val swayFrequency: Float,
    val phaseOffset: Float,
    val baseAlpha: Float,
    val isRedEnvelope: Boolean,
    val isGoldenBlossom: Boolean
)

/**
 * Zero-allocation multi-depth Tết Flying Red Envelopes (Lì Xì bay) + golden Mai & pink Đào blossom
 * petals overlay. Keeps the `ChristmasSnowfallOverlay` symbol for seamless drop-in compatibility.
 * Engineered to stay locked at 60–120fps even during rapid LazyColumn flings.
 */
@Composable
fun ChristmasSnowfallOverlay(
    visible: Boolean,
    modifier: Modifier = Modifier,
    flakeCount: Int = 34
) {
    val particles = remember(flakeCount) {
        val rng = Random(20270206)
        List(flakeCount) { index ->
            val depthLayer = index % 3 // 0 = far gold sparkles/petals, 1 = mid petals & small lì xì, 2 = foreground lì xì
            val isEnvelope = (depthLayer == 2) || (depthLayer == 1 && index % 4 == 1)
            val isBlossom = !isEnvelope && (index % 2 == 0)
            SnowflakeParticle(
                xFraction = rng.nextFloat(),
                yFraction = rng.nextFloat(),
                radiusDp = when {
                    isEnvelope && depthLayer == 2 -> 8.5f + rng.nextFloat() * 4.5f
                    isEnvelope -> 6.0f + rng.nextFloat() * 3.0f
                    isBlossom -> 3.0f + rng.nextFloat() * 2.2f
                    else -> 2.0f + rng.nextFloat() * 1.4f
                },
                speedPerSec = when (depthLayer) {
                    0 -> 0.022f + rng.nextFloat() * 0.014f
                    1 -> 0.034f + rng.nextFloat() * 0.018f
                    else -> 0.044f + rng.nextFloat() * 0.022f
                },
                swayAmplitude = 0.018f + rng.nextFloat() * 0.026f,
                swayFrequency = 0.7f + rng.nextFloat() * 1.1f,
                phaseOffset = rng.nextFloat() * (2.0 * PI).toFloat(),
                baseAlpha = when {
                    isEnvelope && depthLayer == 2 -> 0.78f + rng.nextFloat() * 0.16f
                    isEnvelope -> 0.54f + rng.nextFloat() * 0.18f
                    else -> 0.42f + rng.nextFloat() * 0.24f
                },
                isRedEnvelope = isEnvelope,
                isGoldenBlossom = isBlossom
            )
        }
    }

    var elapsedSec by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(visible) {
        if (!visible) return@LaunchedEffect
        var lastNanos = 0L
        while (true) {
            withFrameNanos { frameNanos ->
                if (lastNanos != 0L) {
                    val dt = ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    elapsedSec += dt
                    for (p in particles) {
                        p.yFraction += p.speedPerSec * dt
                        if (p.yFraction > 1.06f) {
                            p.yFraction = -0.06f
                            p.xFraction = (p.xFraction + 0.37f) % 1.0f
                        }
                    }
                }
                lastNanos = frameNanos
            }
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(500)),
        exit = fadeOut(tween(400)),
        modifier = modifier
    ) {
        val crimsonRed = Color(0xFFD91E2A)
        val deepCrimson = Color(0xFFA6111C)
        val imperialGold = Color(0xFFFFD54F)
        val warmGold = Color(0xFFFFB300)
        val peachPink = Color(0xFFFF8A9B)

        Canvas(modifier = Modifier.fillMaxSize()) {
            val t = elapsedSec
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@Canvas

            for (p in particles) {
                val swayX = sin(t * p.swayFrequency + p.phaseOffset) * p.swayAmplitude
                val cx = ((p.xFraction + swayX + 1f) % 1f) * w
                val cy = p.yFraction * h
                val sizePx = p.radiusDp * density
                val twinkle = 0.84f + 0.16f * cos(t * 2.0f + p.phaseOffset)
                val alpha = (p.baseAlpha * twinkle).coerceIn(0.12f, 0.94f)
                val center = Offset(cx, cy)

                if (p.isRedEnvelope) {
                    // Flying Tết Red Envelope (Bao Lì Xì đỏ viền vàng + đồng xu vàng giữa)
                    val envW = sizePx * 1.12f
                    val envH = sizePx * 1.54f
                    val tiltDeg = sin(t * (p.swayFrequency * 1.3f) + p.phaseOffset) * 22f
                    val topLeft = Offset(cx - envW * 0.5f, cy - envH * 0.5f)
                    val corner = CornerRadius(sizePx * 0.18f, sizePx * 0.18f)

                    rotate(degrees = tiltDeg, pivot = center) {
                        // Subtle warm golden aura behind envelope
                        drawCircle(
                            color = imperialGold.copy(alpha = alpha * 0.16f),
                            radius = envH * 0.72f,
                            center = center
                        )
                        // Red envelope body
                        drawRoundRect(
                            color = crimsonRed.copy(alpha = alpha),
                            topLeft = topLeft,
                            size = Size(envW, envH),
                            cornerRadius = corner
                        )
                        // Top crimson flap accent
                        drawRoundRect(
                            color = deepCrimson.copy(alpha = alpha * 0.9f),
                            topLeft = topLeft,
                            size = Size(envW, envH * 0.30f),
                            cornerRadius = corner
                        )
                        // Golden rim border
                        drawRoundRect(
                            color = imperialGold.copy(alpha = alpha * 0.92f),
                            topLeft = topLeft,
                            size = Size(envW, envH),
                            cornerRadius = corner,
                            style = Stroke(width = (1.1f * density).coerceAtLeast(1f))
                        )
                        // Golden flap divider line
                        val flapY = topLeft.y + envH * 0.30f
                        drawLine(
                            color = imperialGold.copy(alpha = alpha * 0.85f),
                            start = Offset(topLeft.x + envW * 0.08f, flapY),
                            end = Offset(topLeft.x + envW * 0.92f, flapY),
                            strokeWidth = (0.95f * density).coerceAtLeast(1f)
                        )
                        // Center lucky golden coin seal
                        drawCircle(
                            color = imperialGold.copy(alpha = alpha),
                            radius = envW * 0.22f,
                            center = Offset(cx, topLeft.y + envH * 0.54f)
                        )
                        drawCircle(
                            color = crimsonRed.copy(alpha = alpha * 0.95f),
                            radius = envW * 0.08f,
                            center = Offset(cx, topLeft.y + envH * 0.54f)
                        )
                    }
                } else if (p.isGoldenBlossom) {
                    // Drifting golden Hoa Mai petal / sparkle
                    val petalTint = if ((p.phaseOffset * 10f).toInt() % 3 == 0) peachPink else imperialGold
                    val spinDeg = (t * 36f + p.phaseOffset * 57f) % 360f
                    rotate(degrees = spinDeg, pivot = center) {
                        drawOval(
                            color = petalTint.copy(alpha = alpha * 0.88f),
                            topLeft = Offset(cx - sizePx * 0.75f, cy - sizePx * 0.42f),
                            size = Size(sizePx * 1.5f, sizePx * 0.84f)
                        )
                        drawCircle(
                            color = warmGold.copy(alpha = alpha * 0.95f),
                            radius = sizePx * 0.24f,
                            center = center
                        )
                    }
                } else {
                    // Warm golden Tết bokeh sparkle
                    drawCircle(
                        color = imperialGold.copy(alpha = alpha * 0.28f),
                        radius = sizePx * 2.0f,
                        center = center
                    )
                    drawCircle(
                        color = imperialGold.copy(alpha = (alpha * 0.95f).coerceAtMost(0.92f)),
                        radius = sizePx * 0.65f,
                        center = center
                    )
                }
            }
        }
    }
}
