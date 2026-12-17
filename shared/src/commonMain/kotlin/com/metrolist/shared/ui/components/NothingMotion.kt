/*
 * Nothing OS tactile motion primitives implementing the 19 UX & Animation principles
 * with zero offscreen blur or heavy GPU passes.
 */

package com.metrolist.shared.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * Principle 1: Rolling Numbers — each digit rolls vertically on change so direction is readable.
 */
@Composable
fun RollingNumberText(
    text: String,
    style: TextStyle = MaterialTheme.typography.labelMedium,
    color: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier: Modifier = Modifier,
) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        text.forEachIndexed { index, ch ->
            if (ch.isDigit()) {
                AnimatedContent(
                    targetState = ch,
                    transitionSpec = {
                        ContentTransform(
                            targetContentEnter =
                                slideInVertically(tween(170, easing = FastOutSlowInEasing)) { it / 2 } +
                                    fadeIn(tween(140)),
                            initialContentExit =
                                slideOutVertically(tween(150, easing = FastOutSlowInEasing)) { -it / 2 } +
                                    fadeOut(tween(110)),
                        )
                    },
                    label = "rollDigit_$index",
                ) { digit ->
                    Text(text = digit.toString(), style = style, color = color, maxLines = 1)
                }
            } else {
                Text(text = ch.toString(), style = style, color = color, maxLines = 1)
            }
        }
    }
}

/**
 * Principle 2: Staggering — GPU-cheap entrance staggered by index.
 */
fun Modifier.nothingStaggerAppear(
    index: Int = 0,
    staggerMs: Int = 24,
): Modifier =
    composed {
        val progress = remember { Animatable(0f) }
        LaunchedEffect(Unit) {
            val delay = index.coerceIn(0, 6) * staggerMs
            kotlinx.coroutines.delay(delay.toLong())
            progress.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.58f, stiffness = Spring.StiffnessMediumLow),
            )
        }
        graphicsLayer {
            val p = progress.value
            alpha = p
            translationY = (1f - p) * 16f
            val s = 0.97f + 0.03f * p
            scaleX = s
            scaleY = s
        }
    }

/**
 * Principles 8, 12, 17: Squash & Stretch + Anticipation + Interruptible Motion on touch.
 */
fun Modifier.nothingTactilePress(
    enabled: Boolean = true,
    pressedScaleX: Float = 0.95f,
    pressedScaleY: Float = 1.02f,
): Modifier =
    composed {
        if (!enabled) return@composed this
        val scaleXAnim = remember { Animatable(1f) }
        val scaleYAnim = remember { Animatable(1f) }
        val scope = rememberCoroutineScope()

        pointerInput(enabled) {
            awaitPointerEventScope {
                while (true) {
                    awaitFirstDown(requireUnconsumed = false)
                    scope.launch {
                        scaleXAnim.animateTo(
                            pressedScaleX,
                            spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMedium),
                        )
                    }
                    scope.launch {
                        scaleYAnim.animateTo(
                            pressedScaleY,
                            spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMedium),
                        )
                    }
                    waitForUpOrCancellation()
                    scope.launch {
                        scaleXAnim.animateTo(
                            1f,
                            spring(dampingRatio = 0.42f, stiffness = Spring.StiffnessMediumLow),
                        )
                    }
                    scope.launch {
                        scaleYAnim.animateTo(
                            1f,
                            spring(dampingRatio = 0.42f, stiffness = Spring.StiffnessMediumLow),
                        )
                    }
                }
            }
        }.graphicsLayer {
            scaleX = scaleXAnim.value
            scaleY = scaleYAnim.value
        }
    }

/**
 * Principle 3: Exaggeration — subtle horizontal shake when an action is rejected/blocked.
 */
fun Modifier.nothingRejectShake(triggerCount: Int): Modifier =
    composed {
        val offset = remember { Animatable(0f) }
        var handled by remember { mutableStateOf(triggerCount) }
        LaunchedEffect(triggerCount) {
            if (triggerCount != handled) {
                handled = triggerCount
                for (target in listOf(-10f, 10f, -6f, 6f, 0f)) {
                    offset.animateTo(target, tween(45))
                }
            }
        }
        graphicsLayer { translationX = offset.value }
    }

/**
 * Principle 13: Skeleton Screens — lightweight pulsing squarish Nothing placeholder tiles.
 */
@Composable
fun NothingSkeletonTile(
    modifier: Modifier = Modifier,
    height: Dp = 140.dp,
    cornerRadius: Dp = 8.dp,
) {
    val pulse by rememberInfiniteTransition(label = "nothingSkeleton").animateFloat(
        initialValue = 0.35f,
        targetValue = 0.72f,
        animationSpec = infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "skeletonAlpha",
    )
    Box(
        modifier =
            modifier
                .height(height)
                .clip(RoundedCornerShape(cornerRadius))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = pulse)),
    )
}

@Composable
fun NothingSkeletonRow(
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        NothingSkeletonTile(modifier = Modifier.size(52.dp), height = 52.dp, cornerRadius = 6.dp)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            NothingSkeletonTile(modifier = Modifier.fillMaxWidth(0.7f), height = 14.dp, cornerRadius = 4.dp)
            NothingSkeletonTile(modifier = Modifier.fillMaxWidth(0.45f), height = 10.dp, cornerRadius = 4.dp)
        }
        Spacer(Modifier.width(4.dp))
    }
}
