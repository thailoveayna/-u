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
 * Shared sibling backdrop state (modeled after Kyant0/AndroidLiquidGlass & SimpMusic).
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
}

@Composable
fun rememberLiquidBackdropState(): LiquidBackdropState {
    val layer = rememberGraphicsLayer()
    return remember(layer) { LiquidBackdropState(layer) }
}

/**
 * Marks the underlying scrollable content layer as the backdrop source for sibling glass elements.
 * Must be placed on a sibling node (never an ancestor) of [liquidBackdropGlass] elements to avoid
 * render-feedback loops, matching SimpMusic's Liquid Glass architecture.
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
            if (w >= 2 && h >= 2) {
                state.sourceLayer.record(size = IntSize(w, h)) {
                    this@drawWithContent.drawContent()
                }
                state.hasRecorded = true
                drawLayer(state.sourceLayer)
            } else {
                drawContent()
            }
        }
}

/**
 * Rounded-rectangle Signed Distance Field (SDF) convex Liquid Glass lens shader (AGSL, API 33+).
 * Applies smooth optical magnification & subtle edge chromatic dispersion strictly along the outer
 * curved glass rim while keeping the interior creamy, readable, and free of boundary bleed.
 */
private const val SIMP_LIQUID_GLASS_LENS_AGSL = """
    uniform shader content;
    uniform float2 resolution;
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

        float2 halfSize = resolution * 0.5;
        float r = clamp(cornerRadius, 1.0, min(halfSize.x, halfSize.y));
        float2 p = fragCoord - halfSize;

        float dist = sdRoundedBox(p, halfSize, r);
        float depth = max(-dist, 0.0);
        float band = max(refractionHeight, 1.0);

        // Flat center interior: return blurred vibrant backdrop cleanly without warping
        if (depth >= band) {
            return content.eval(clamp(fragCoord, float2(0.5), resolution - float2(0.5)));
        }

        // Analytical outward surface normal via central differences on the rounded-box SDF
        float eps = 1.0;
        float gx = sdRoundedBox(p + float2(eps, 0.0), halfSize, r) - sdRoundedBox(p - float2(eps, 0.0), halfSize, r);
        float gy = sdRoundedBox(p + float2(0.0, eps), halfSize, r) - sdRoundedBox(p - float2(0.0, eps), halfSize, r);
        float2 normal = normalize(float2(gx, gy) + float2(0.0001));

        // Smooth convex dome refraction profile: zero slope at inner edge, curved lens bend at rim
        float t = clamp(1.0 - depth / band, 0.0, 1.0);
        float dome = t * t * (2.0 - t);

        float2 offset = normal * (dome * refractionAmount);
        float2 minCoord = float2(0.5);
        float2 maxCoord = resolution - float2(0.5);
        float2 sampleCoord = clamp(fragCoord - offset, minCoord, maxCoord);

        half4 baseColor = content.eval(sampleCoord);
        half3 rgb = baseColor.rgb;

        // Subtle optical dispersion strictly at the outer curved bevel
        if (chromaStrength > 0.05 && dome > 0.06) {
            float2 chromaShift = normal * (dome * chromaStrength);
            half redCh = content.eval(clamp(sampleCoord + chromaShift, minCoord, maxCoord)).r;
            half blueCh = content.eval(clamp(sampleCoord - chromaShift, minCoord, maxCoord)).b;
            rgb = half3(mix(rgb.r, redCh, 0.65), rgb.g, mix(rgb.b, blueCh, 0.65));
        }

        // Directional top-left glass caustic rim sheen (SimpMusic / iOS 26 Liquid Glass highlight)
        float2 lightDir = normalize(float2(-0.52, -0.85));
        float topLeftRim = max(dot(normal, lightDir), 0.0);
        float bottomRightBounce = max(dot(normal, -lightDir), 0.0);
        float caustic = (topLeftRim * 0.22 + bottomRightBounce * 0.08) * smoothstep(0.12, 1.0, t);

        rgb = clamp(rgb + half3(caustic * 0.94, caustic * 0.97, caustic * 1.05), 0.0, 1.0);
        return half4(rgb, 1.0);
    }
"""

/**
 * Renders true SimpMusic / Kyant0-style Liquid Glass behind this composable by sampling the sibling
 * [LiquidBackdropState] through a 3-stage GPU RenderEffect chain:
 *   1. Color Vibrancy boost
 *   2. Gaussian Backdrop Blur (API 31+)
 *   3. Rounded-Box SDF Convex Lens Refraction + Subtle Edge Caustics (API 33+)
 *
 * Foreground child content (text, icons, thumbnails) is drawn AFTER the glass layer and remains
 * 100% sharp and undistorted.
 */
fun Modifier.liquidBackdropGlass(
    shape: Shape = RoundedCornerShape(28.dp),
    cornerRadius: Dp = 28.dp,
    backdropState: LiquidBackdropState? = null,
    blurRadius: Dp = 18.dp,
    refractionHeight: Dp = 14.dp,
    refractionAmount: Dp = 20.dp,
    chromaticAberration: Boolean = true,
    surfaceTint: Color = Color(0x6E0A0C12),
    fallbackColor: Color = Color(0xDB11131B),
    borderHighlightAlpha: Float = 0.36f,
    accentBorderTint: Color? = null
): Modifier = composed {
    val liquidEnabled = LocalLiquidGlassEnabled.current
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
        val satMatrix = ColorMatrix().apply { setSaturation(1.26f) }
        val contrastMatrix = ColorMatrix(
            floatArrayOf(
                1.04f, 0f, 0f, 0f, -4f,
                0f, 1.04f, 0f, 0f, -4f,
                0f, 0f, 1.04f, 0f, -2f,
                0f, 0f, 0f, 1f, 0f
            )
        )
        satMatrix.postConcat(contrastMatrix)
        ColorMatrixColorFilter(satMatrix)
    }

    val borderColors = remember(borderHighlightAlpha, accentBorderTint) {
        val topSpec = Color.White.copy(alpha = borderHighlightAlpha)
        val midSpec = (accentBorderTint ?: Color.White).copy(alpha = borderHighlightAlpha * 0.28f)
        val lowSpec = Color.White.copy(alpha = borderHighlightAlpha * 0.14f)
        val bottomBounce = (accentBorderTint ?: Color.White).copy(alpha = borderHighlightAlpha * 0.44f)
        listOf(topSpec, midSpec, lowSpec, bottomBounce)
    }

    val topGlassGlossBrush = remember {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.09f),
                Color.Transparent,
                Color.Black.copy(alpha = 0.16f)
            )
        )
    }

    val fallbackGlossBrush = remember {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.07f),
                Color.Transparent,
                Color.Black.copy(alpha = 0.14f)
            )
        )
    }

    val renderCache = remember {
        object {
            var cachedW = -1
            var cachedH = -1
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
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                w >= 2 && h >= 2

            if (canUseRealBackdrop && resolvedBackdrop != null) {
                val dx = targetRootOffset.x - resolvedBackdrop.sourceRootOffset.x
                val dy = targetRootOffset.y - resolvedBackdrop.sourceRootOffset.y
                val blurPx = blurRadius.toPx().coerceAtLeast(1f)
                val maxRadius = min(size.width, size.height) * 0.5f
                val radiusPx = cornerRadius.toPx().coerceIn(1f, maxRadius.coerceAtLeast(1f))
                val refractH = refractionHeight.toPx().coerceIn(4f, maxRadius.coerceAtLeast(4f))
                val refractAmt = refractionAmount.toPx().coerceAtLeast(0f)

                val effectDirty = sizeChanged ||
                    renderCache.composeRenderEffect == null ||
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
                        val chromaPx = if (chromaticAberration) 2.2f * density else 0f
                        lensShader.setFloatUniform("resolution", size.width, size.height)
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
                    renderCache.cachedDensity = density
                    renderCache.cachedBlurPx = blurPx
                    renderCache.cachedCornerPx = radiusPx
                    renderCache.cachedRefractH = refractH
                    renderCache.cachedRefractAmt = refractAmt
                    renderCache.cachedChroma = chromaticAberration
                    glassLayer.renderEffect = renderCache.composeRenderEffect
                    glassLayer.clip = true
                }

                glassLayer.record(size = IntSize(w, h)) {
                    translate(left = -dx, top = -dy) {
                        drawLayer(resolvedBackdrop.sourceLayer)
                    }
                }

                clipPath(clipShapePath) {
                    drawLayer(glassLayer)
                    drawRect(color = surfaceTint)
                    drawRect(brush = topGlassGlossBrush)
                }
            } else {
                renderCache.cachedW = w
                renderCache.cachedH = h
                renderCache.cachedDensity = density
                clipPath(clipShapePath) {
                    drawRect(color = fallbackColor)
                    drawRect(brush = fallbackGlossBrush)
                }
            }

            // Crisp 3D directional glass rim border
            drawOutline(
                outline = outline,
                brush = borderBrush,
                style = Stroke(width = 1.dp.toPx())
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
    val isCrystalStar: Boolean,
    val isWarmGoldSparkle: Boolean
)

/**
 * Zero-allocation multi-depth Christmas snowfall & subtle champagne-gold bokeh overlay.
 * Engineered to stay locked at 60–120fps even during rapid LazyColumn flings.
 */
@Composable
fun ChristmasSnowfallOverlay(
    visible: Boolean,
    modifier: Modifier = Modifier,
    flakeCount: Int = 44
) {
    val particles = remember(flakeCount) {
        val rng = Random(20261225)
        List(flakeCount) { index ->
            val depthLayer = index % 3 // 0 = far, 1 = mid, 2 = foreground bokeh
            SnowflakeParticle(
                xFraction = rng.nextFloat(),
                yFraction = rng.nextFloat(),
                radiusDp = when (depthLayer) {
                    0 -> 1.25f + rng.nextFloat() * 0.9f
                    1 -> 2.0f + rng.nextFloat() * 1.1f
                    else -> 2.9f + rng.nextFloat() * 1.6f
                },
                speedPerSec = when (depthLayer) {
                    0 -> 0.020f + rng.nextFloat() * 0.014f
                    1 -> 0.034f + rng.nextFloat() * 0.018f
                    else -> 0.048f + rng.nextFloat() * 0.024f
                },
                swayAmplitude = 0.012f + rng.nextFloat() * 0.020f,
                swayFrequency = 0.6f + rng.nextFloat() * 1.0f,
                phaseOffset = rng.nextFloat() * (2.0 * PI).toFloat(),
                baseAlpha = when (depthLayer) {
                    0 -> 0.22f + rng.nextFloat() * 0.14f
                    1 -> 0.36f + rng.nextFloat() * 0.18f
                    else -> 0.50f + rng.nextFloat() * 0.20f
                },
                isCrystalStar = depthLayer == 2 && index % 6 == 2,
                isWarmGoldSparkle = depthLayer == 1 && index % 9 == 1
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
                    for (flake in particles) {
                        flake.yFraction += flake.speedPerSec * dt
                        if (flake.yFraction > 1.04f) {
                            flake.yFraction = -0.04f
                            flake.xFraction = (flake.xFraction + 0.37f) % 1.0f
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
        val snowHaloTint = Color(0xFFC8E9FF)
        val goldHaloTint = Color(0xFFFFD68A)

        Canvas(modifier = Modifier.fillMaxSize()) {
            val t = elapsedSec
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@Canvas

            for (flake in particles) {
                val swayX = sin(t * flake.swayFrequency + flake.phaseOffset) * flake.swayAmplitude
                val cx = ((flake.xFraction + swayX + 1f) % 1f) * w
                val cy = flake.yFraction * h
                val rPx = flake.radiusDp * density
                val twinkle = 0.78f + 0.22f * cos(t * 1.8f + flake.phaseOffset)
                val alpha = (flake.baseAlpha * twinkle).coerceIn(0.08f, 0.82f)
                val center = Offset(cx, cy)

                // Fast flat halo + core circles (zero Brush allocation per frame)
                val haloTint = if (flake.isWarmGoldSparkle) goldHaloTint else snowHaloTint
                drawCircle(
                    color = haloTint.copy(alpha = alpha * 0.24f),
                    radius = rPx * 2.1f,
                    center = center
                )
                drawCircle(
                    color = (if (flake.isWarmGoldSparkle) goldHaloTint else Color.White)
                        .copy(alpha = (alpha * 1.05f).coerceAtMost(0.90f)),
                    radius = rPx * 0.60f,
                    center = center
                )

                if (flake.isCrystalStar) {
                    val arm = rPx * 1.45f
                    val starColor = Color.White.copy(alpha = alpha * 0.65f)
                    for (k in 0 until 3) {
                        val angle = (k * PI / 3.0) + t * 0.25 + flake.phaseOffset
                        val dx = (cos(angle) * arm).toFloat()
                        val dy = (sin(angle) * arm).toFloat()
                        drawLine(
                            color = starColor,
                            start = Offset(cx - dx, cy - dy),
                            end = Offset(cx + dx, cy + dy),
                            strokeWidth = 1.0f * density
                        )
                    }
                }
            }
        }
    }
}
