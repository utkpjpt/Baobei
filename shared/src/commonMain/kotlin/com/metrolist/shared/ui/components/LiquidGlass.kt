package com.metrolist.shared.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Shared zero-allocation Liquid Glass surface styling for Baobei.
 *
 * Uses `drawWithCache` so gradients, outlines, and strokes are cached per size/palette
 * change and never reallocated during scroll or 90/120 Hz animations.
 */
object LiquidGlassDefaults {
    const val DARK_SURFACE_ALPHA = 0.62f
    const val LIGHT_SURFACE_ALPHA = 0.74f
    const val DARK_CARD_ALPHA = 0.56f
    const val LIGHT_CARD_ALPHA = 0.70f
    const val DARK_CONTROL_ALPHA = 0.44f
    const val LIGHT_CONTROL_ALPHA = 0.62f

    @Composable
    fun isDarkTheme(): Boolean = MaterialTheme.colorScheme.surface.luminance() < 0.5f

    @Composable
    fun barContainerColor(
        base: Color = MaterialTheme.colorScheme.surfaceContainer,
        darkAlpha: Float = DARK_SURFACE_ALPHA,
        lightAlpha: Float = LIGHT_SURFACE_ALPHA,
    ): Color {
        val dark = isDarkTheme()
        return base.copy(alpha = if (dark) darkAlpha else lightAlpha)
    }

    @Composable
    fun cardContainerColor(
        base: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ): Color {
        val dark = isDarkTheme()
        return base.copy(alpha = if (dark) DARK_CARD_ALPHA else LIGHT_CARD_ALPHA)
    }

    @Composable
    fun controlContainerColor(
        base: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    ): Color {
        val dark = isDarkTheme()
        return base.copy(alpha = if (dark) DARK_CONTROL_ALPHA else LIGHT_CONTROL_ALPHA)
    }

    @Composable
    fun indicatorContainerColor(
        accent: Color = MaterialTheme.colorScheme.primary,
    ): Color {
        val dark = isDarkTheme()
        return accent.copy(alpha = if (dark) 0.24f else 0.16f)
    }
}

/**
 * Draws a translucent Liquid Glass sheen + diagonal specular bevel rim around [shape]
 * using `drawWithCache` to avoid per-frame allocations.
 */
@Composable
fun Modifier.liquidGlassOverlay(
    shape: Shape,
    borderWidth: Dp = 1.dp,
    highlightColor: Color = Color.White,
    accentTint: Color = MaterialTheme.colorScheme.primary,
    isDark: Boolean = LiquidGlassDefaults.isDarkTheme(),
    sheenIntensity: Float = 1f,
): Modifier =
    drawWithCache {
        val outline: Outline = shape.createOutline(size, layoutDirection, this)
        val strokePx = borderWidth.toPx()
        val diagEnd = Offset(size.width, size.height)

        val topSheenAlpha = (if (isDark) 0.11f else 0.34f) * sheenIntensity
        val midSheenAlpha = (if (isDark) 0.02f else 0.08f) * sheenIntensity
        val bottomAccentAlpha = (if (isDark) 0.07f else 0.10f) * sheenIntensity

        val sheenBrush =
            Brush.linearGradient(
                0f to highlightColor.copy(alpha = topSheenAlpha),
                0.48f to highlightColor.copy(alpha = midSheenAlpha),
                1f to accentTint.copy(alpha = bottomAccentAlpha),
                start = Offset.Zero,
                end = diagEnd,
            )

        val rimTopAlpha = if (isDark) 0.32f else 0.72f
        val rimMidAlpha = if (isDark) 0.07f else 0.18f
        val rimBottomAlpha = if (isDark) 0.20f else 0.28f

        val rimBrush =
            Brush.linearGradient(
                0f to highlightColor.copy(alpha = rimTopAlpha),
                0.5f to highlightColor.copy(alpha = rimMidAlpha),
                1f to accentTint.copy(alpha = rimBottomAlpha),
                start = Offset.Zero,
                end = diagEnd,
            )

        val strokeStyle = Stroke(width = strokePx)

        onDrawWithContent {
            drawOutline(outline = outline, brush = sheenBrush)
            drawContent()
            drawOutline(outline = outline, brush = rimBrush, style = strokeStyle)
        }
    }

/**
 * Full Liquid Glass background fill + specular diagonal sheen + refractive bevel rim.
 * Ideal for non-`Surface` boxes (like `floatingBarCircle`, cards, and player pills).
 */
@Composable
fun Modifier.liquidGlassBackground(
    shape: Shape,
    baseColor: Color = LiquidGlassDefaults.barContainerColor(),
    borderWidth: Dp = 1.dp,
    accentTint: Color = MaterialTheme.colorScheme.primary,
    isDark: Boolean = LiquidGlassDefaults.isDarkTheme(),
    sheenIntensity: Float = 1f,
): Modifier =
    drawWithCache {
        val outline: Outline = shape.createOutline(size, layoutDirection, this)
        val strokePx = borderWidth.toPx()
        val diagEnd = Offset(size.width, size.height)

        val topSheenAlpha = (if (isDark) 0.12f else 0.36f) * sheenIntensity
        val midSheenAlpha = (if (isDark) 0.02f else 0.10f) * sheenIntensity
        val bottomAccentAlpha = (if (isDark) 0.08f else 0.12f) * sheenIntensity

        val sheenBrush =
            Brush.linearGradient(
                0f to Color.White.copy(alpha = topSheenAlpha),
                0.46f to Color.White.copy(alpha = midSheenAlpha),
                1f to accentTint.copy(alpha = bottomAccentAlpha),
                start = Offset.Zero,
                end = diagEnd,
            )

        val rimTopAlpha = if (isDark) 0.34f else 0.74f
        val rimMidAlpha = if (isDark) 0.08f else 0.20f
        val rimBottomAlpha = if (isDark) 0.22f else 0.30f

        val rimBrush =
            Brush.linearGradient(
                0f to Color.White.copy(alpha = rimTopAlpha),
                0.5f to Color.White.copy(alpha = rimMidAlpha),
                1f to accentTint.copy(alpha = rimBottomAlpha),
                start = Offset.Zero,
                end = diagEnd,
            )

        val strokeStyle = Stroke(width = strokePx)

        onDrawWithContent {
            drawOutline(outline = outline, color = baseColor)
            drawOutline(outline = outline, brush = sheenBrush)
            drawContent()
            drawOutline(outline = outline, brush = rimBrush, style = strokeStyle)
        }
    }
