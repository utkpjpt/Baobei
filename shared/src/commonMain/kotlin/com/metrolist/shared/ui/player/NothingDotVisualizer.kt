/*
 * Monochrome dot-matrix interactive scrubber & beat visualizer for audio playback.
 */

package com.metrolist.shared.ui.player

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.metrolist.shared.ui.components.NothingRedAccent
import com.metrolist.shared.ui.components.ndot57FontFamily
import kotlin.math.abs
import kotlin.math.sin

/**
 * Interactive 28-column dot-matrix progress scrubber & equalizer bar with a signature red thumb dot.
 */
@Composable
fun NothingDotMatrixBar(
    isPlaying: Boolean,
    progress: Float,
    modifier: Modifier = Modifier,
    dotColor: Color = MaterialTheme.colorScheme.onSurface,
    enabled: Boolean = true,
    onSeekChange: ((Float) -> Unit)? = null,
    onSeekFinished: ((Float) -> Unit)? = null,
) {
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(progress.coerceIn(0f, 1f)) }
    val latestOnSeekChange by rememberUpdatedState(onSeekChange)
    val latestOnSeekFinished by rememberUpdatedState(onSeekFinished)
    val activeProgress = if (dragging) dragFraction else progress.coerceIn(0f, 1f)
    val swell by animateFloatAsState(
        targetValue = if (dragging) 1f else 0f,
        animationSpec = tween(160),
        label = "dotThumbSwell",
    )

    val phase =
        if (isPlaying) {
            val anim by rememberInfiniteTransition(label = "nothingDots").animateFloat(
                initialValue = 0f,
                targetValue = 6.28318f,
                animationSpec = infiniteRepeatable(tween(1400, easing = FastOutSlowInEasing), RepeatMode.Restart),
                label = "dotPhase",
            )
            anim
        } else {
            0f
        }

    val seekModifier =
        if (enabled && (onSeekChange != null || onSeekFinished != null)) {
            Modifier.pointerInput(enabled) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val w = size.width.toFloat().coerceAtLeast(1f)
                    dragging = true
                    var frac = (down.position.x / w).coerceIn(0f, 1f)
                    dragFraction = frac
                    latestOnSeekChange?.invoke(frac)
                    down.consume()

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull() ?: break
                        if (!change.pressed) {
                            change.consume()
                            break
                        }
                        frac = (change.position.x / w).coerceIn(0f, 1f)
                        dragFraction = frac
                        latestOnSeekChange?.invoke(frac)
                        change.consume()
                    }

                    dragging = false
                    latestOnSeekFinished?.invoke(frac)
                }
            }
        } else {
            Modifier
        }

    Canvas(modifier = modifier.fillMaxWidth().height(36.dp).then(seekModifier)) {
        val cols = 28
        val stepX = size.width / cols
        val r = (1.6f + 0.9f * swell).dp.toPx()
        val headCol = (activeProgress.coerceIn(0f, 1f) * (cols - 1)).toInt()
        val cy = size.height / 2f

        for (c in 0 until cols) {
            val x = c * stepX + stepX * 0.5f
            val amp =
                if (isPlaying) {
                    (0.32f + 0.68f * abs(sin(phase + c * 0.45f))).coerceIn(0.18f, 1f)
                } else {
                    0.22f
                }
            val dy = amp * (size.height * 0.30f)
            val isPassed = c <= headCol
            val color =
                when {
                    c == headCol -> NothingRedAccent
                    isPassed -> dotColor.copy(alpha = 0.9f)
                    else -> dotColor.copy(alpha = 0.24f)
                }
            if (c == headCol) {
                val thumbR = (3.4f + 2.4f * swell).dp.toPx()
                if (swell > 0.01f) {
                    drawCircle(
                        color = NothingRedAccent.copy(alpha = 0.20f * swell),
                        radius = thumbR * 2.1f,
                        center = Offset(x, cy),
                    )
                }
                drawCircle(color = NothingRedAccent, radius = thumbR, center = Offset(x, cy))
            } else {
                drawCircle(color = color, radius = r, center = Offset(x, cy))
                if (isPlaying && c % 2 == 0) {
                    drawCircle(color = color.copy(alpha = color.alpha * 0.5f), radius = r * 0.85f, center = Offset(x, cy - dy))
                    drawCircle(color = color.copy(alpha = color.alpha * 0.5f), radius = r * 0.85f, center = Offset(x, cy + dy))
                }
            }
        }
    }
}

/**
 * Minimalist Audio channel/source status strip with pulsing Red live dot.
 */
@Composable
fun NothingAudioStatusHeader(
    isPlaying: Boolean,
    sourceBadge: String?,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier =
                Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(if (isPlaying) NothingRedAccent else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)),
        )
        Text(
            text = if (!sourceBadge.isNullOrBlank()) "STEREO // $sourceBadge" else "AUDIO // STEREO",
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = ndot57FontFamily()),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}
