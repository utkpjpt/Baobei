/*
 * Nothing-inspired solid tile reflection and dot-matrix primitives.
 */

package com.metrolist.shared.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.ndot_57_aligned
import org.jetbrains.compose.resources.Font

val NothingRedAccent = Color(0xFFEA1537)

@Composable
fun ndot57FontFamily(): FontFamily = FontFamily(Font(Res.font.ndot_57_aligned))

/**
 * Draws a crisp solid-tile specular reflection band and hairline border over opaque Nothing tiles.
 */
@Composable
fun Modifier.nothingSolidTileReflection(
    shape: Shape,
    isDark: Boolean = LiquidGlassDefaults.isDarkTheme(),
    borderColor: Color = MaterialTheme.colorScheme.outlineVariant,
    borderWidth: Dp = 1.dp,
): Modifier =
    drawWithCache {
        val outline = shape.createOutline(size, layoutDirection, this)
        val strokePx = borderWidth.toPx()
        val reflectionAlpha = if (isDark) 0.085f else 0.55f
        val edgeHighlightAlpha = if (isDark) 0.12f else 0.70f
        val reflectionBrush =
            Brush.linearGradient(
                0.0f to Color.White.copy(alpha = edgeHighlightAlpha),
                0.18f to Color.White.copy(alpha = reflectionAlpha),
                0.42f to Color.Transparent,
                0.68f to Color.White.copy(alpha = reflectionAlpha * 0.45f),
                1.0f to Color.Transparent,
                start = Offset.Zero,
                end = Offset(size.width, size.height),
            )
        val stroke = Stroke(width = strokePx)
        onDrawWithContent {
            drawContent()
            drawOutline(outline = outline, brush = reflectionBrush)
            drawOutline(outline = outline, color = borderColor, style = stroke)
        }
    }

/**
 * Monochrome dot-matrix gradient backdrop: fades dot brightness smoothly from top to bottom.
 */
@Composable
fun NothingDotMatrixCanvas(
    modifier: Modifier = Modifier,
    dotColor: Color = MaterialTheme.colorScheme.onSurface,
    spacing: Dp = 14.dp,
    dotRadius: Dp = 1.dp,
) {
    val isDark = dotColor.luminance() > 0.5f
    Canvas(modifier = modifier) {
        val wash =
            Brush.verticalGradient(
                0f to (if (isDark) Color(0xFF141418) else Color(0xFFE6E6EC)).copy(alpha = 0.55f),
                0.55f to Color.Transparent,
                1f to (if (isDark) Color(0xFF0A0A0D) else Color(0xFFECECF2)).copy(alpha = 0.45f),
            )
        drawRect(brush = wash)

        val step = spacing.toPx()
        val r = dotRadius.toPx()
        if (step <= 0f || size.height <= 0f) return@Canvas
        var y = step * 0.5f
        while (y < size.height) {
            val yRatio = (y / size.height).coerceIn(0f, 1f)
            // Matrix gradient: higher contrast dots near top and subtle diagonal fade across screen
            var x = step * 0.5f
            while (x < size.width) {
                val xRatio = (x / size.width.coerceAtLeast(1f)).coerceIn(0f, 1f)
                val alphaFactor = (0.14f - 0.085f * yRatio + 0.03f * (1f - xRatio)).coerceIn(0.03f, 0.16f)
                drawCircle(color = dotColor.copy(alpha = alphaFactor), radius = r, center = Offset(x, y))
                x += step
            }
            y += step
        }
    }
}

/**
 * Shiny chrome metallic highlight sweep for Wrapped / featured cards.
 */
@Composable
fun Modifier.shinyWrappedEffect(shape: Shape): Modifier =
    drawWithCache {
        val outline = shape.createOutline(size, layoutDirection, this)
        val chromeBrush =
            Brush.linearGradient(
                0.0f to Color.White.copy(alpha = 0.28f),
                0.28f to Color.White.copy(alpha = 0.06f),
                0.48f to Color.White.copy(alpha = 0.34f),
                0.68f to Color.White.copy(alpha = 0.08f),
                1.0f to Color.White.copy(alpha = 0.22f),
                start = Offset.Zero,
                end = Offset(size.width, size.height),
            )
        val borderStroke = Stroke(width = 1.4.dp.toPx())
        onDrawWithContent {
            drawContent()
            drawOutline(outline = outline, brush = chromeBrush)
            drawOutline(outline = outline, color = Color.White.copy(alpha = 0.55f), style = borderStroke)
        }
    }

/**
 * Lightweight, low-CPU/GPU Nothing-style gliding entrance for cards and matrix tiles.
 */
fun Modifier.nothingGlideAppear(index: Int = 0): Modifier =
    composed {
        val progress = remember { Animatable(0f) }
        LaunchedEffect(Unit) {
            val delayMs = (index.coerceIn(0, 6) * 28)
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 220, delayMillis = delayMs, easing = FastOutSlowInEasing),
            )
        }
        graphicsLayer {
            val p = progress.value
            alpha = p
            translationY = (1f - p) * 18f
            val s = 0.97f + 0.03f * p
            scaleX = s
            scaleY = s
        }
    }
