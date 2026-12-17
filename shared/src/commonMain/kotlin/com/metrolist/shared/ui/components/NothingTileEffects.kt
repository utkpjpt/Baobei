/*
 * Nothing-inspired solid tile reflection and dot-matrix primitives.
 */

package com.metrolist.shared.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.ndot_57_aligned
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.Font

val NothingRedAccent = Color(0xFFEA1537)

@Composable
fun ndot57FontFamily(): FontFamily = FontFamily(Font(Res.font.ndot_57_aligned))

/**
 * Dense refractive & reflective liquid glass surface sheen and bevel rim (zero dots/grid).
 */
@Composable
fun Modifier.nothingSolidTileReflection(
    shape: Shape,
    isDark: Boolean = LiquidGlassDefaults.isDarkTheme(),
    borderColor: Color = MaterialTheme.colorScheme.outlineVariant,
    borderWidth: Dp = 1.15.dp,
    includeDotMesh: Boolean = true,
): Modifier =
    liquidGlassOverlay(
        shape = shape,
        borderWidth = borderWidth,
        isDark = isDark,
        sheenIntensity = if (isDark) 1.25f else 1.15f,
    )

/**
 * Dense liquid ambient backdrop canvas (replaces dot-matrix backdrop).
 */
@Composable
fun NothingDotMatrixCanvas(
    modifier: Modifier = Modifier,
    dotColor: Color = MaterialTheme.colorScheme.onSurface,
    spacing: Dp = 12.dp,
    dotRadius: Dp = 1.dp,
) {
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    Canvas(modifier = modifier) {
        val liquidWash =
            Brush.verticalGradient(
                0f to (if (isDark) Color(0xFF1E1B1A) else Color(0xFFE7E4E2)).copy(alpha = if (isDark) 0.62f else 0.72f),
                0.5f to (if (isDark) Color(0xFF121215) else Color(0xFFDCDDE2)).copy(alpha = if (isDark) 0.44f else 0.52f),
                1f to (if (isDark) Color(0xFF0A0A0D) else Color(0xFFCFD2DA)).copy(alpha = if (isDark) 0.68f else 0.76f),
            )
        drawRect(brush = liquidWash)
    }
}

/**
 * Dense liquid glass refraction overlay (replaces grid mesh with pure reflective liquid).
 */
@Composable
fun Modifier.gridMeshOverlay(
    shape: Shape,
    isDark: Boolean = LiquidGlassDefaults.isDarkTheme(),
    lineColor: Color = MaterialTheme.colorScheme.onSurface,
    baseSpacing: Dp = 14.dp,
    tintAlpha: Float = 1f,
): Modifier =
    liquidGlassOverlay(
        shape = shape,
        isDark = isDark,
        sheenIntensity = 1.35f * tintAlpha,
    )

/**
 * Dense liquid backdrop canvas (replaces grid backdrop on Player).
 */
@Composable
fun GridMeshBackdropCanvas(
    modifier: Modifier = Modifier,
    lineColor: Color = MaterialTheme.colorScheme.onSurface,
    baseSpacing: Dp = 18.dp,
) {
    NothingDotMatrixCanvas(modifier = modifier, dotColor = lineColor)
}

/**
 * Elevated lifted-liquid surface rim without dot-matrix texture (for Artist audience & Album song sheet).
 */
@Composable
fun Modifier.liftedLiquidContainer(
    shape: Shape,
    isDark: Boolean = LiquidGlassDefaults.isDarkTheme(),
): Modifier =
    drawWithCache {
        val outline = shape.createOutline(size, layoutDirection, this)
        val topRim =
            Brush.verticalGradient(
                0f to (if (isDark) Color.White.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.78f)),
                0.28f to (if (isDark) Color.White.copy(alpha = 0.05f) else Color.White.copy(alpha = 0.22f)),
                1f to Color.Transparent,
            )
        val borderBrush =
            Brush.verticalGradient(
                0f to (if (isDark) Color.White.copy(alpha = 0.36f) else Color.White.copy(alpha = 0.85f)),
                0.5f to (if (isDark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.10f)),
                1f to (if (isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.14f)),
            )
        val stroke = Stroke(width = 1.25.dp.toPx())
        onDrawWithContent {
            drawContent()
            drawOutline(outline = outline, brush = topRim)
            drawOutline(outline = outline, brush = borderBrush, style = stroke)
        }
    }

/**
 * Lightweight GPU-cached dot-matrix mesh overlay for bars, cards, buttons, and floating surfaces.
 */
@Composable
fun Modifier.dotMatrixMeshOverlay(
    shape: Shape,
    isDark: Boolean = LiquidGlassDefaults.isDarkTheme(),
    dotColor: Color = MaterialTheme.colorScheme.onSurface,
    spacing: Dp = 8.dp,
    dotRadius: Dp = 0.85.dp,
    tintAlpha: Float = 1f,
): Modifier =
    liquidGlassOverlay(
        shape = shape,
        isDark = isDark,
        sheenIntensity = 1.25f * tintAlpha,
    )

/**
 * Dense layered liquid sheet placed behind song lists, queues, and scrollable media shelves.
 */
@Composable
fun Modifier.dotMatrixGradientSheet(
    isDark: Boolean = LiquidGlassDefaults.isDarkTheme(),
    dotColor: Color = MaterialTheme.colorScheme.onSurface,
    surfaceColor: Color = MaterialTheme.colorScheme.surfaceContainer,
): Modifier =
    drawWithCache {
        val sheetBrush =
            Brush.verticalGradient(
                0f to (if (isDark) Color(0xFF231F1E) else Color(0xFFE6E3E1)).copy(alpha = if (isDark) 0.58f else 0.74f),
                0.35f to surfaceColor.copy(alpha = if (isDark) 0.42f else 0.58f),
                1f to surfaceColor.copy(alpha = if (isDark) 0.64f else 0.78f),
            )
        onDrawWithContent {
            drawRect(brush = sheetBrush)
            drawContent()
        }
    }

/**
 * 3D perspective depth & tactile tilt layer (zero heavy blur, hardware graphicsLayer).
 */
fun Modifier.matrix3dTactileTile(
    enabled: Boolean = true,
    restingTiltX: Float = 0f,
    restingTiltY: Float = 0f,
    pressedTiltX: Float = -3.2f,
    pressedScale: Float = 0.975f,
): Modifier =
    composed {
        if (!enabled) return@composed this
        val pressAnim = remember { Animatable(0f) }
        val scope = rememberCoroutineScope()
        pointerInput(enabled) {
            awaitPointerEventScope {
                while (true) {
                    awaitFirstDown(requireUnconsumed = false)
                    scope.launch {
                        pressAnim.animateTo(
                            1f,
                            spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMedium),
                        )
                    }
                    waitForUpOrCancellation()
                    scope.launch {
                        pressAnim.animateTo(
                            0f,
                            spring(dampingRatio = 0.42f, stiffness = Spring.StiffnessMediumLow),
                        )
                    }
                }
            }
        }.graphicsLayer {
            val p = pressAnim.value
            cameraDistance = 14f * density
            rotationX = restingTiltX + (pressedTiltX * p)
            rotationY = restingTiltY * (1f - p * 0.5f)
            val s = 1f - (1f - pressedScale) * p
            scaleX = s
            scaleY = s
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
