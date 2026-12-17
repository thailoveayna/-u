package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.AuraCyan
import com.example.ui.theme.GlassBorderBright
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Centralized Apple Music-inspired spring physics & motion primitives for AuraMusic.
 */
object AuraMotion {
    /** Smooth full-screen sheet slide with subtle Apple Music settle bounce. */
    val AppleSheetSpring = spring<Float>(
        dampingRatio = 0.84f,
        stiffness = 360f
    )

    /** Expressive popup dialog / sheet scale-rise spring. */
    val ApplePopSpring = spring<Float>(
        dampingRatio = 0.78f,
        stiffness = 430f
    )

    /** Snappy tactile press rebound for cards, chips, and buttons. */
    val AppleSnappySpring = spring<Float>(
        dampingRatio = 0.72f,
        stiffness = 520f
    )

    /** Fluid tab pager & sliding glass pill transition. */
    val AppleTabSpring = spring<Float>(
        dampingRatio = 0.84f,
        stiffness = 380f
    )

    /** Lively icon pop for heart/tab selection micro-interactions. */
    val AppleBouncyIconSpring = spring<Float>(
        dampingRatio = Spring.DampingRatioLowBouncy,
        stiffness = 440f
    )
}

/**
 * Unified Apple Music-style Liquid Glass Spring Popup Dialog.
 * Animates open with a spring scale + upward glide + soft scrim fade,
 * and animates smoothly shut before unmounting on dismiss.
 */
@Composable
fun AuraSpringDialog(
    onDismiss: () -> Unit,
    accentColor: Color = AuraCyan,
    content: @Composable ColumnScope.(animatedDismiss: () -> Unit) -> Unit
) {
    val scope = rememberCoroutineScope()
    val progress = remember { Animatable(0f) }
    var isClosing by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        progress.animateTo(
            targetValue = 1f,
            animationSpec = AuraMotion.ApplePopSpring
        )
    }

    val animatedDismiss: () -> Unit = {
        if (!isClosing) {
            isClosing = true
            scope.launch {
                progress.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = 145, easing = FastOutLinearInEasing)
                )
                onDismiss()
            }
        }
    }

    Dialog(
        onDismissRequest = animatedDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        val p = progress.value
        val clamped = p.coerceIn(0f, 1f)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.62f * clamped))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = animatedDismiss
                )
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 18.dp, vertical = 20.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 420.dp)
                    .graphicsLayer {
                        val scale = 0.88f + (0.12f * p)
                        scaleX = scale
                        scaleY = scale
                        translationY = (1f - p) * 56f
                        alpha = clamped
                        transformOrigin = TransformOrigin(0.5f, 0.55f)
                    }
                    .clip(RoundedCornerShape(28.dp))
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xF5151929),
                                Color(0xFA0B0E18)
                            )
                        )
                    )
                    .border(
                        width = 1.dp,
                        brush = Brush.linearGradient(
                            colors = listOf(
                                accentColor.copy(alpha = 0.50f),
                                GlassBorderBright,
                                AuraCyan.copy(alpha = 0.34f)
                            )
                        ),
                        shape = RoundedCornerShape(28.dp)
                    )
                    // Consume clicks inside dialog card so scrim click does not dismiss it
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .padding(22.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    content(animatedDismiss)
                }
            }
        }
    }
}

private val revealedMotionKeys: MutableSet<String> =
    java.util.Collections.synchronizedSet(LinkedHashSet())

/**
 * Scroll-safe lightweight entrance for the initial visible viewport of a newly loaded feed.
 * Plays at most once per unique key (and only for the top 6 items), so fast vertical scrolling
 * never hides, blanks, or lags recycled LazyColumn/LazyRow rows behind the user's thumb.
 */
fun Modifier.appleSlidePopIn(
    index: Int,
    key: Any? = Unit
): Modifier = composed {
    if (index >= 6) return@composed this

    val shouldAnimate = remember(key) {
        val k = key?.toString()
        if (k.isNullOrBlank()) {
            false
        } else {
            synchronized(revealedMotionKeys) {
                if (revealedMotionKeys.size > 360) {
                    val iterator = revealedMotionKeys.iterator()
                    repeat(120) {
                        if (iterator.hasNext()) {
                            iterator.next()
                            iterator.remove()
                        }
                    }
                }
                revealedMotionKeys.add(k)
            }
        }
    }

    if (!shouldAnimate) return@composed this

    val progress = remember(key) { Animatable(0f) }

    LaunchedEffect(key) {
        val staggerMs = (index.coerceIn(0, 5) * 14L)
        if (staggerMs > 0L) delay(staggerMs)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 160)
        )
    }

    this.graphicsLayer {
        val p = progress.value.coerceIn(0f, 1f)
        alpha = 0.65f + (0.35f * p)
        translationY = (1f - p) * 12f
    }
}
