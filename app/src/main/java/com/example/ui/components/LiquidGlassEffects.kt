package com.example.ui.components

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Global toggle for Liquid Glass optical refraction & artwork distortion, controlled from Settings.
 */
val LocalLiquidGlassEnabled = compositionLocalOf { true }

private const val LIQUID_GLASS_SURFACE_AGSL = """
    uniform shader content;
    uniform float2 resolution;
    uniform float time;
    uniform float strength;

    half4 main(float2 fragCoord) {
        if (resolution.x <= 1.0 || resolution.y <= 1.0) {
            return content.eval(fragCoord);
        }
        float2 uv = fragCoord / resolution;
        float edgeX = min(uv.x, 1.0 - uv.x);
        float edgeY = min(uv.y, 1.0 - uv.y);
        float rimDist = min(edgeX * 2.4, edgeY * 2.4);
        float rimMask = pow(clamp(1.0 - smoothstep(0.0, 0.36, rimDist), 0.0, 1.0), 1.75);

        float2 dir = normalize((uv - float2(0.5)) + float2(0.0001));
        float wave = sin(uv.x * 9.0 + time * 1.45) * cos(uv.y * 7.0 - time * 1.15);
        float2 refractOffset = (dir * 12.5 + float2(wave * 5.0, -wave * 4.0)) * rimMask * strength;

        float2 sampleCoord = clamp(fragCoord - refractOffset, float2(1.0), resolution - float2(1.0));
        float2 chromaShift = dir * (3.2 * rimMask * strength);

        half4 base = content.eval(sampleCoord);
        half r = content.eval(clamp(sampleCoord + chromaShift, float2(1.0), resolution - float2(1.0))).r;
        half b = content.eval(clamp(sampleCoord - chromaShift, float2(1.0), resolution - float2(1.0))).b;

        float topHighlight = smoothstep(0.32, 0.0, uv.y) * smoothstep(0.95, 0.15, abs(uv.x - 0.32));
        float sheen = (topHighlight * 0.10 + rimMask * 0.11) * strength;

        half3 rgb = half3(mix(base.r, r, 0.72), base.g, mix(base.b, b, 0.72));
        rgb = clamp(rgb + half3(sheen * 0.92, sheen * 0.96, sheen * 1.08), 0.0, 1.0);
        return half4(rgb, base.a);
    }
"""

private const val LIQUID_ARTWORK_DISTORTION_AGSL = """
    uniform shader content;
    uniform float2 resolution;
    uniform float time;
    uniform float bass;
    uniform float dragShift;

    half4 main(float2 fragCoord) {
        if (resolution.x <= 1.0 || resolution.y <= 1.0) {
            return content.eval(fragCoord);
        }
        float2 uv = fragCoord / resolution;
        float2 centered = uv * 2.0 - float2(1.0);
        float radius = length(centered);
        float2 dir = centered / max(radius, 0.0001);

        // Curved liquid-glass perimeter lensing (strong near edges, crystal clear in center)
        float lensEdge = smoothstep(0.46, 1.18, radius);
        float barrelWarp = lensEdge * lensEdge * (0.068 + bass * 0.032);

        // Gentle organic liquid ripples pulsing with live bass energy
        float ripple = sin(radius * 15.0 - time * 3.1 + centered.x * 2.2) * (0.0045 + bass * 0.0145);
        float swipeWarp = dragShift * 0.025 * (1.0 - abs(centered.y) * 0.5);

        float2 refractedUv = uv - dir * (barrelWarp + ripple) + float2(swipeWarp, 0.0);
        float2 samplePx = clamp(refractedUv * resolution, float2(1.0), resolution - float2(1.0));

        // Chromatic RGB prism dispersion along the curved liquid lens rim
        float chromaAmount = (2.8 + bass * 4.5) * (0.35 + lensEdge * 1.25);
        float2 chromaVec = dir * chromaAmount;

        half4 centerColor = content.eval(samplePx);
        half r = content.eval(clamp(samplePx + chromaVec, float2(1.0), resolution - float2(1.0))).r;
        half b = content.eval(clamp(samplePx - chromaVec, float2(1.0), resolution - float2(1.0))).b;

        // Curved liquid specular caustic glint on top-left lens surface
        float glintArc = exp(-pow((uv.x * 0.9 + uv.y * 1.25 - 0.34) * 5.2, 2.0));
        float rimGlow = smoothstep(0.68, 1.08, radius) * 0.16;
        float specular = glintArc * (0.14 + bass * 0.08) + rimGlow;

        half3 rgb = half3(r, centerColor.g, b);
        rgb = clamp(rgb + half3(specular * 0.88, specular * 0.96, specular * 1.12), 0.0, 1.0);
        return half4(rgb, centerColor.a);
    }
"""

/**
 * Applies true GPU AGSL Liquid Glass optical edge refraction and subtle chromatic dispersion
 * on Android 13+ (API 33+). Falls back gracefully without error on older devices.
 */
fun Modifier.liquidGlassRefraction(
    enabled: Boolean = true,
    strength: Float = 0.85f
): Modifier = composed {
    val globalEnabled = LocalLiquidGlassEnabled.current
    if (!enabled || !globalEnabled || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        return@composed this
    }

    val shader = remember {
        try {
            RuntimeShader(LIQUID_GLASS_SURFACE_AGSL)
        } catch (_: Throwable) {
            null
        }
    } ?: return@composed this

    val infiniteTransition = rememberInfiniteTransition(label = "liquid_glass_time")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 8400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "liquid_glass_phase"
    )

    this.graphicsLayer {
        if (size.width > 2f && size.height > 2f) {
            shader.setFloatUniform("resolution", size.width, size.height)
            shader.setFloatUniform("time", phase)
            shader.setFloatUniform("strength", strength)
            renderEffect = RenderEffect
                .createRuntimeShaderEffect(shader, "content")
                .asComposeRenderEffect()
        }
    }
}

/**
 * Applies full Liquid Glass image distortion (curved optical barrel refraction, audio-reactive
 * liquid ripple, swipe warp, and RGB chromatic prism rim) directly onto album artwork on API 33+.
 */
fun Modifier.liquidArtworkDistortion(
    enabled: Boolean = true,
    audioBass: Float = 0f,
    dragFraction: Float = 0f
): Modifier = composed {
    val globalEnabled = LocalLiquidGlassEnabled.current
    if (!enabled || !globalEnabled || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        return@composed this
    }

    val shader = remember {
        try {
            RuntimeShader(LIQUID_ARTWORK_DISTORTION_AGSL)
        } catch (_: Throwable) {
            null
        }
    } ?: return@composed this

    val infiniteTransition = rememberInfiniteTransition(label = "liquid_art_time")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 6200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "liquid_art_phase"
    )

    this.graphicsLayer {
        if (size.width > 2f && size.height > 2f) {
            shader.setFloatUniform("resolution", size.width, size.height)
            shader.setFloatUniform("time", phase)
            shader.setFloatUniform("bass", audioBass.coerceIn(0f, 1f))
            shader.setFloatUniform("dragShift", dragFraction.coerceIn(-1f, 1f))
            renderEffect = RenderEffect
                .createRuntimeShaderEffect(shader, "content")
                .asComposeRenderEffect()
        }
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
    val isCrystalStar: Boolean
)

/**
 * Gentle multi-depth Christmas snowfall overlay with soft bokeh glow and delicate drifting flakes.
 * Automatically pauses frame updates when toggled off in Settings.
 */
@Composable
fun ChristmasSnowfallOverlay(
    visible: Boolean,
    modifier: Modifier = Modifier,
    flakeCount: Int = 56
) {
    val particles = remember(flakeCount) {
        val rng = Random(20251225)
        List(flakeCount) { index ->
            val depthLayer = index % 3 // 0 = far, 1 = mid, 2 = foreground bokeh
            SnowflakeParticle(
                xFraction = rng.nextFloat(),
                yFraction = rng.nextFloat(),
                radiusDp = when (depthLayer) {
                    0 -> 1.4f + rng.nextFloat() * 1.1f
                    1 -> 2.3f + rng.nextFloat() * 1.4f
                    else -> 3.4f + rng.nextFloat() * 2.0f
                },
                speedPerSec = when (depthLayer) {
                    0 -> 0.022f + rng.nextFloat() * 0.015f
                    1 -> 0.038f + rng.nextFloat() * 0.022f
                    else -> 0.056f + rng.nextFloat() * 0.028f
                },
                swayAmplitude = 0.012f + rng.nextFloat() * 0.024f,
                swayFrequency = 0.6f + rng.nextFloat() * 1.1f,
                phaseOffset = rng.nextFloat() * (2.0 * PI).toFloat(),
                baseAlpha = when (depthLayer) {
                    0 -> 0.24f + rng.nextFloat() * 0.16f
                    1 -> 0.42f + rng.nextFloat() * 0.22f
                    else -> 0.58f + rng.nextFloat() * 0.24f
                },
                isCrystalStar = depthLayer == 2 && index % 6 == 2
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
        enter = fadeIn(tween(650)),
        exit = fadeOut(tween(500)),
        modifier = modifier
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Read elapsedSec inside DrawScope to drive frame invalidation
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
                val alpha = (flake.baseAlpha * twinkle).coerceIn(0.10f, 0.90f)

                // Soft frosted halo around each snowflake
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFFEAF7FF).copy(alpha = alpha),
                            Color(0xFFC8E9FF).copy(alpha = alpha * 0.38f),
                            Color.Transparent
                        ),
                        center = Offset(cx, cy),
                        radius = rPx * 2.3f
                    ),
                    radius = rPx * 2.3f,
                    center = Offset(cx, cy)
                )

                // Crisp icy core
                drawCircle(
                    color = Color.White.copy(alpha = (alpha * 1.15f).coerceAtMost(0.95f)),
                    radius = rPx * 0.58f,
                    center = Offset(cx, cy)
                )

                // Subtle 6-point crystal glint on select foreground flakes
                if (flake.isCrystalStar) {
                    val arm = rPx * 1.55f
                    val starColor = Color.White.copy(alpha = alpha * 0.72f)
                    for (k in 0 until 3) {
                        val angle = (k * PI / 3.0) + t * 0.25 + flake.phaseOffset
                        val dx = (cos(angle) * arm).toFloat()
                        val dy = (sin(angle) * arm).toFloat()
                        drawLine(
                            color = starColor,
                            start = Offset(cx - dx, cy - dy),
                            end = Offset(cx + dx, cy + dy),
                            strokeWidth = 1.1f * density
                        )
                    }
                }
            }
        }
    }
}
