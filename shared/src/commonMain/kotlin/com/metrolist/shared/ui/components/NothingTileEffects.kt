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
 * Draws a crisp solid-tile specular reflection band, layered dot-matrix mesh, and hairline border over tiles.
 */
@Composable
fun Modifier.nothingSolidTileReflection(
    shape: Shape,
    isDark: Boolean = LiquidGlassDefaults.isDarkTheme(),
    borderColor: Color = MaterialTheme.colorScheme.outlineVariant,
    borderWidth: Dp = 1.dp,
    includeDotMesh: Boolean = true,
): Modifier {
    val dotColor = MaterialTheme.colorScheme.onSurface
    return drawWithCache {
        val outline = shape.createOutline(size, layoutDirection, this)
        val strokePx = borderWidth.toPx()
        val reflectionAlpha = if (isDark) 0.085f else 0.42f
        val edgeHighlightAlpha = if (isDark) 0.13f else 0.58f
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
        val meshWash =
            Brush.verticalGradient(
                0f to (if (isDark) Color(0xFF1A1B1F) else Color(0xFFD6D6DE)).copy(alpha = if (isDark) 0.22f else 0.34f),
                0.5f to Color.Transparent,
                1f to (if (isDark) Color(0xFF09090C) else Color(0xFFC8C8D2)).copy(alpha = if (isDark) 0.26f else 0.30f),
            )
        val step = 8.dp.toPx()
        val radius = 0.8.dp.toPx()
        val stroke = Stroke(width = strokePx)
        val clipShapePath =
            when (outline) {
                is Outline.Rounded -> Path().apply { addRoundRect(outline.roundRect) }
                is Outline.Generic -> outline.path
                is Outline.Rectangle -> null
            }
        onDrawWithContent {
            drawContent()
            if (includeDotMesh && step > 0f && size.width > 0f && size.height > 0f) {
                val drawMesh: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit = {
                    drawRect(brush = meshWash)
                    var y = step * 0.5f
                    val h = size.height.coerceAtLeast(1f)
                    val w = size.width.coerceAtLeast(1f)
                    while (y < size.height) {
                        val yr = (y / h).coerceIn(0f, 1f)
                        var x = step * 0.5f
                        while (x < size.width) {
                            val xr = (x / w).coerceIn(0f, 1f)
                            val dotAlpha =
                                if (isDark) {
                                    (0.11f - 0.055f * yr + 0.025f * (1f - xr)).coerceIn(0.03f, 0.14f)
                                } else {
                                    (0.16f - 0.06f * yr + 0.03f * (1f - xr)).coerceIn(0.06f, 0.20f)
                                }
                            drawCircle(color = dotColor.copy(alpha = dotAlpha), radius = radius, center = Offset(x, y))
                            x += step
                        }
                        y += step
                    }
                }
                if (clipShapePath != null) {
                    clipPath(clipShapePath) { drawMesh() }
                } else {
                    clipRect { drawMesh() }
                }
            }
            drawOutline(outline = outline, brush = reflectionBrush)
            drawOutline(outline = outline, color = borderColor, style = stroke)
        }
    }
}

/**
 * Monochrome dot-matrix gradient backdrop: fades dot brightness smoothly from top to bottom.
 * Light mode uses a light-grey matrix surface instead of stark white.
 */
@Composable
fun NothingDotMatrixCanvas(
    modifier: Modifier = Modifier,
    dotColor: Color = MaterialTheme.colorScheme.onSurface,
    spacing: Dp = 12.dp,
    dotRadius: Dp = 1.dp,
) {
    val isDark = dotColor.luminance() > 0.5f
    Canvas(modifier = modifier) {
        val wash =
            Brush.verticalGradient(
                0f to (if (isDark) Color(0xFF141418) else Color(0xFFD4D4DC)).copy(alpha = if (isDark) 0.58f else 0.78f),
                0.52f to (if (isDark) Color.Transparent else Color(0xFFE0E0E7).copy(alpha = 0.42f)),
                1f to (if (isDark) Color(0xFF0A0A0D) else Color(0xFFC8C8D2)).copy(alpha = if (isDark) 0.48f else 0.72f),
            )
        drawRect(brush = wash)

        val step = spacing.toPx()
        val r = dotRadius.toPx()
        if (step <= 0f || size.height <= 0f) return@Canvas
        var y = step * 0.5f
        while (y < size.height) {
            val yRatio = (y / size.height).coerceIn(0f, 1f)
            var x = step * 0.5f
            while (x < size.width) {
                val xRatio = (x / size.width.coerceAtLeast(1f)).coerceIn(0f, 1f)
                val alphaFactor =
                    if (isDark) {
                        (0.15f - 0.085f * yRatio + 0.03f * (1f - xRatio)).coerceIn(0.035f, 0.18f)
                    } else {
                        (0.22f - 0.09f * yRatio + 0.04f * (1f - xRatio)).coerceIn(0.07f, 0.25f)
                    }
                drawCircle(color = dotColor.copy(alpha = alphaFactor), radius = r, center = Offset(x, y))
                x += step
            }
            y += step
        }
    }
}

/**
 * Grid-type mesh overlay with denser grid lines in the upper layers, tapering smoothly downward.
 */
@Composable
fun Modifier.gridMeshOverlay(
    shape: Shape,
    isDark: Boolean = LiquidGlassDefaults.isDarkTheme(),
    lineColor: Color = MaterialTheme.colorScheme.onSurface,
    baseSpacing: Dp = 14.dp,
    tintAlpha: Float = 1f,
): Modifier =
    drawWithCache {
        val outline = shape.createOutline(size, layoutDirection, this)
        val clipShapePath =
            when (outline) {
                is Outline.Rounded -> Path().apply { addRoundRect(outline.roundRect) }
                is Outline.Generic -> outline.path
                is Outline.Rectangle -> null
            }
        val gradBrush =
            Brush.verticalGradient(
                0f to (if (isDark) Color(0xFF1D1E24) else Color(0xFFC8C9D2)).copy(alpha = 0.34f * tintAlpha),
                0.55f to Color.Transparent,
                1f to (if (isDark) Color(0xFF0A0A0D) else Color(0xFFD6D7DF)).copy(alpha = 0.24f * tintAlpha),
            )
        val basePx = baseSpacing.toPx().coerceAtLeast(4f)
        val strokePx = 0.65.dp.toPx()
        onDrawWithContent {
            drawContent()
            if (size.width > 0f && size.height > 0f) {
                val drawGrid: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit = {
                    drawRect(brush = gradBrush)
                    val h = size.height.coerceAtLeast(1f)
                    val w = size.width.coerceAtLeast(1f)
                    // Upper layers have denser horizontal grid spacing
                    var y = basePx * 0.45f
                    while (y < h) {
                        val yr = (y / h).coerceIn(0f, 1f)
                        val alpha =
                            if (isDark) {
                                (0.16f - 0.11f * yr).coerceIn(0.03f, 0.18f) * tintAlpha
                            } else {
                                (0.20f - 0.13f * yr).coerceIn(0.04f, 0.22f) * tintAlpha
                            }
                        drawLine(
                            color = lineColor.copy(alpha = alpha),
                            start = Offset(0f, y),
                            end = Offset(w, y),
                            strokeWidth = strokePx,
                        )
                        val stepY = basePx * (0.55f + 0.75f * yr)
                        y += stepY
                    }
                    // Vertical grid lines with a denser secondary cadence in the upper half
                    var x = basePx * 0.6f
                    val upperSplit = h * 0.55f
                    while (x < w) {
                        val baseAlpha = if (isDark) 0.12f else 0.16f
                        drawLine(
                            color = lineColor.copy(alpha = baseAlpha * tintAlpha),
                            start = Offset(x, 0f),
                            end = Offset(x, upperSplit),
                            strokeWidth = strokePx,
                        )
                        drawLine(
                            color = lineColor.copy(alpha = (baseAlpha * 0.42f) * tintAlpha),
                            start = Offset(x, upperSplit),
                            end = Offset(x, h),
                            strokeWidth = strokePx,
                        )
                        x += basePx * 0.85f
                    }
                }
                if (clipShapePath != null) {
                    clipPath(clipShapePath) { drawGrid() }
                } else {
                    clipRect { drawGrid() }
                }
            }
        }
    }

/**
 * Full-screen grid mesh backdrop with denser upper grid layers for the Player screen.
 */
@Composable
fun GridMeshBackdropCanvas(
    modifier: Modifier = Modifier,
    lineColor: Color = MaterialTheme.colorScheme.onSurface,
    baseSpacing: Dp = 18.dp,
) {
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    Canvas(modifier = modifier) {
        val wash =
            Brush.verticalGradient(
                0f to (if (isDark) Color(0xFF15161B) else Color(0xFFCDCED6)).copy(alpha = if (isDark) 0.62f else 0.74f),
                0.48f to (if (isDark) Color.Transparent else Color(0xFFDADBE2).copy(alpha = 0.45f)),
                1f to (if (isDark) Color(0xFF09090C) else Color(0xFFC2C3CC)).copy(alpha = if (isDark) 0.52f else 0.68f),
            )
        drawRect(brush = wash)

        val basePx = baseSpacing.toPx().coerceAtLeast(6f)
        val strokePx = 0.7.dp.toPx()
        val h = size.height.coerceAtLeast(1f)
        val w = size.width.coerceAtLeast(1f)
        var y = basePx * 0.45f
        while (y < h) {
            val yr = (y / h).coerceIn(0f, 1f)
            val alpha =
                if (isDark) {
                    (0.15f - 0.11f * yr).coerceIn(0.025f, 0.16f)
                } else {
                    (0.18f - 0.12f * yr).coerceIn(0.04f, 0.20f)
                }
            drawLine(
                color = lineColor.copy(alpha = alpha),
                start = Offset(0f, y),
                end = Offset(w, y),
                strokeWidth = strokePx,
            )
            y += basePx * (0.5f + 0.85f * yr)
        }
        var x = basePx * 0.55f
        val upperCutoff = h * 0.52f
        var colIndex = 0
        while (x < w) {
            val isPrimaryCol = colIndex % 2 == 0
            val upperAlpha = if (isDark) 0.12f else 0.15f
            val lowerAlpha = if (isDark) 0.04f else 0.055f
            if (isPrimaryCol) {
                drawLine(
                    color = lineColor.copy(alpha = upperAlpha),
                    start = Offset(x, 0f),
                    end = Offset(x, upperCutoff),
                    strokeWidth = strokePx,
                )
                drawLine(
                    color = lineColor.copy(alpha = lowerAlpha),
                    start = Offset(x, upperCutoff),
                    end = Offset(x, h),
                    strokeWidth = strokePx,
                )
            } else {
                drawLine(
                    color = lineColor.copy(alpha = upperAlpha * 0.75f),
                    start = Offset(x, 0f),
                    end = Offset(x, upperCutoff * 0.78f),
                    strokeWidth = strokePx,
                )
            }
            x += basePx * 0.65f
            colIndex++
        }
    }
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
    drawWithCache {
        val outline = shape.createOutline(size, layoutDirection, this)
        val clipShapePath =
            when (outline) {
                is Outline.Rounded -> Path().apply { addRoundRect(outline.roundRect) }
                is Outline.Generic -> outline.path
                is Outline.Rectangle -> null
            }
        val gradBrush =
            Brush.linearGradient(
                0f to (if (isDark) Color(0xFF1F2026) else Color(0xFFD0D0D8)).copy(alpha = 0.28f * tintAlpha),
                0.5f to Color.Transparent,
                1f to (if (isDark) Color(0xFF0A0A0D) else Color(0xFFC4C4CE)).copy(alpha = 0.34f * tintAlpha),
                start = Offset.Zero,
                end = Offset(size.width, size.height),
            )
        val step = spacing.toPx()
        val r = dotRadius.toPx()
        onDrawWithContent {
            drawContent()
            if (step > 0f && size.width > 0f && size.height > 0f) {
                val drawOverlay: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit = {
                    drawRect(brush = gradBrush)
                    val h = size.height.coerceAtLeast(1f)
                    val w = size.width.coerceAtLeast(1f)
                    var y = step * 0.5f
                    while (y < size.height) {
                        val yr = (y / h).coerceIn(0f, 1f)
                        var x = step * 0.5f
                        while (x < size.width) {
                            val xr = (x / w).coerceIn(0f, 1f)
                            val a =
                                if (isDark) {
                                    (0.14f - 0.06f * yr + 0.03f * (1f - xr)).coerceIn(0.04f, 0.18f) * tintAlpha
                                } else {
                                    (0.19f - 0.065f * yr + 0.035f * (1f - xr)).coerceIn(0.07f, 0.23f) * tintAlpha
                                }
                            drawCircle(color = dotColor.copy(alpha = a), radius = r, center = Offset(x, y))
                            x += step
                        }
                        y += step
                    }
                }
                if (clipShapePath != null) {
                    clipPath(clipShapePath) { drawOverlay() }
                } else {
                    clipRect { drawOverlay() }
                }
            }
        }
    }

/**
 * Layered gradient sheet placed behind song lists, queues, and scrollable media shelves.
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
                0f to surfaceColor.copy(alpha = if (isDark) 0.55f else 0.72f),
                0.28f to surfaceColor.copy(alpha = if (isDark) 0.32f else 0.52f),
                0.75f to surfaceColor.copy(alpha = if (isDark) 0.42f else 0.58f),
                1f to surfaceColor.copy(alpha = if (isDark) 0.65f else 0.78f),
            )
        val step = 10.dp.toPx()
        val r = 0.85.dp.toPx()
        onDrawWithContent {
            drawRect(brush = sheetBrush)
            if (step > 0f && size.width > 0f && size.height > 0f) {
                val h = size.height.coerceAtLeast(1f)
                var y = step * 0.5f
                while (y < size.height) {
                    val yr = (y / h).coerceIn(0f, 1f)
                    val a =
                        if (isDark) {
                            (0.09f - 0.045f * yr).coerceIn(0.025f, 0.10f)
                        } else {
                            (0.13f - 0.05f * yr).coerceIn(0.045f, 0.14f)
                        }
                    var x = step * 0.5f
                    while (x < size.width) {
                        drawCircle(color = dotColor.copy(alpha = a), radius = r, center = Offset(x, y))
                        x += step
                    }
                    y += step
                }
            }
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
                        pressAnim.animateTo(1f, spring(stiffness = Spring.StiffnessHigh))
                    }
                    waitForUpOrCancellation()
                    scope.launch {
                        pressAnim.animateTo(
                            0f,
                            spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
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
