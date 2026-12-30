package com.example.ui.components

import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Global toggle for Liquid Glass optical backdrop refraction, controlled from Settings.
 * Defaults to false so tests, previews, and low-end devices incur zero offscreen GPU cost.
 */
val LocalLiquidGlassEnabled = compositionLocalOf { false }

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
    sourceLayer: GraphicsLayer? = null
) {
    internal var activeSourceLayer: GraphicsLayer? = sourceLayer
    var sourceRootOffset by mutableStateOf(Offset.Zero)
    var hasRecorded by mutableStateOf(false)
    @Volatile
    var isRecording: Boolean = false
}

/**
 * Creates a lightweight backdrop state holder without allocating any GPU [GraphicsLayer] up front.
 * The backing [GraphicsLayer] is allocated lazily inside [Modifier.liquidBackdropSource] ONLY
 * when [LocalLiquidGlassEnabled] is true on Android 12+ (API 31+).
 */
@Composable
fun rememberLiquidBackdropState(): LiquidBackdropState {
    return remember { LiquidBackdropState(null) }
}

/**
 * Marks the underlying scrollable content layer as the backdrop source for sibling glass elements.
 * Must be placed on a sibling node (never an ancestor) of [liquidBackdropGlass] elements to avoid
 * render-feedback loops in AuraMusic's optical glass pipeline.
 *
 * When [LocalLiquidGlassEnabled] is false (or API < 31), returns `this` immediately with ZERO
 * `rememberGraphicsLayer()`, `onGloballyPositioned`, or `drawWithContent` overhead.
 */
fun Modifier.liquidBackdropSource(
    state: LiquidBackdropState
): Modifier = composed {
    val liquidEnabled = LocalLiquidGlassEnabled.current
    if (!liquidEnabled || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
        return@composed this
    }

    val layer = rememberGraphicsLayer()
    state.activeSourceLayer = layer
    DisposableEffect(state, layer) {
        state.activeSourceLayer = layer
        onDispose {
            state.hasRecorded = false
            if (state.activeSourceLayer === layer) {
                state.activeSourceLayer = null
            }
        }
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
                    layer.record(size = IntSize(w, h)) {
                        this@drawWithContent.drawContent()
                    }
                    state.hasRecorded = true
                } finally {
                    state.isRecording = false
                }
                drawLayer(layer)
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
 * When [LocalLiquidGlassEnabled] is false, this modifier short-circuits BEFORE allocating any
 * `GraphicsLayer`, `RuntimeShader`, `ColorMatrixColorFilter`, `onGloballyPositioned`, `Path`,
 * or `drawWithContent`, returning a single flat background + subtle 1dp border with ZERO
 * offscreen GPU layers, ZERO `RenderEffect`, ZERO blur, and ZERO dynamic shadows.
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
    fallbackColor: Color = Color(0xFF181818),
    borderHighlightAlpha: Float = 0.54f,
    accentBorderTint: Color? = null,
    overscanMargin: Dp = 18.dp
): Modifier = composed {
    val liquidEnabled = LocalLiquidGlassEnabled.current
    if (!liquidEnabled) {
        val flatBorder = (accentBorderTint ?: Color.White).copy(
            alpha = (borderHighlightAlpha * 0.28f).coerceIn(0.08f, 0.20f)
        )
        return@composed this
            .background(color = fallbackColor, shape = shape)
            .border(width = 1.dp, color = flatBorder, shape = shape)
    }

    val glassTransparency = LocalGlassTransparency.current.coerceIn(0f, 1f)
    // 0f = frosted opaque (1.45x tint/blur), 0.55f = balanced, 1f = crystal clear (0.28x tint, crisp refraction)
    val opacityFactor = (1.45f - glassTransparency * 1.17f).coerceIn(0.28f, 1.48f)
    val effectiveFallbackColor = fallbackColor.copy(
        alpha = (fallbackColor.alpha * opacityFactor).coerceIn(0.20f, 0.94f)
    )

    // Pre-Android 12 devices cannot run RenderEffect blur/refraction: skip GPU layer & layout observers.
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
        val flatBorder = (accentBorderTint ?: Color.White).copy(
            alpha = (borderHighlightAlpha * 0.36f).coerceIn(0.10f, 0.28f)
        )
        return@composed this
            .background(color = effectiveFallbackColor, shape = shape)
            .border(width = 1.dp, color = flatBorder, shape = shape)
    }

    val blurScale = (1.35f - glassTransparency * 0.72f).coerceIn(0.55f, 1.38f)
    val effectiveSurfaceTint = surfaceTint.copy(
        alpha = (surfaceTint.alpha * opacityFactor).coerceIn(0.03f, 0.74f)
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

            val sourceLayer = resolvedBackdrop?.activeSourceLayer
            val canUseRealBackdrop = sourceLayer != null &&
                resolvedBackdrop.hasRecorded &&
                !resolvedBackdrop.isRecording &&
                w >= 2 && h >= 2

            if (canUseRealBackdrop && sourceLayer != null && resolvedBackdrop != null) {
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
                        drawLayer(sourceLayer)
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

/**
 * Retained as a zero-cost empty no-op for source/binary compatibility with callers and tests.
 * Continuous full-screen flying "Lì Xì" / snowfall particle loops have been completely removed
 * to eliminate constant per-frame CPU/GPU overhead on low-end devices.
 */
@Composable
fun ChristmasSnowfallOverlay(
    visible: Boolean,
    modifier: Modifier = Modifier,
    flakeCount: Int = 34
) {
    return
}
