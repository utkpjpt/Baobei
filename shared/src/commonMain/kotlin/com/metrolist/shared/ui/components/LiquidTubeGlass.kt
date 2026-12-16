/*
 * LiquidTube Liquid Glass ported into Baobei.
 * Uses LiquidTube's AGSL lens refraction + half-res RenderEffect blur on Android 12+/13+.
 */

package com.metrolist.shared.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.min

@Immutable
data class LiquidTubeGlassStyle(
    val tint: Color,
    val blur: Dp = 14.dp,
    val refraction: Dp = 22.dp,
    val band: Dp = 26.dp,
    val chroma: Float = 0.12f,
    val sheen: Float = 0.10f,
    val rim: Float = 0.55f,
    val edge: Color = Color.Transparent,
)

object LiquidTubeGlassPresets {
    fun chromeGlass(dark: Boolean): LiquidTubeGlassStyle =
        if (dark) {
            LiquidTubeGlassStyle(
                tint = Color(0x8A2A2A2E),
                blur = 16.dp,
                refraction = 18.dp,
                band = 22.dp,
                sheen = 0.05f,
                rim = 0.42f,
                edge = Color.White.copy(alpha = 0.045f),
            )
        } else {
            LiquidTubeGlassStyle(
                tint = Color(0xC2FBFBFD),
                blur = 14.dp,
                refraction = 18.dp,
                band = 22.dp,
                sheen = 0.25f,
                rim = 1f,
                edge = Color.Black.copy(alpha = 0.10f),
            )
        }

    fun menuGlass(dark: Boolean): LiquidTubeGlassStyle =
        if (dark) {
            LiquidTubeGlassStyle(
                tint = Color(0xBA2A2A2E),
                blur = 20.dp,
                refraction = 24.dp,
                band = 28.dp,
                sheen = 0.12f,
                rim = 0.5f,
            )
        } else {
            LiquidTubeGlassStyle(
                tint = Color(0xDDFBFBFD),
                blur = 18.dp,
                refraction = 24.dp,
                band = 28.dp,
                sheen = 0.22f,
                rim = 1f,
                edge = Color.Black.copy(alpha = 0.10f),
            )
        }

    fun buttonGlass(dark: Boolean): LiquidTubeGlassStyle =
        if (dark) {
            LiquidTubeGlassStyle(
                tint = Color(0x663A3A3C),
                blur = 14.dp,
                refraction = 16.dp,
                band = 18.dp,
                sheen = 0.12f,
                rim = 0.55f,
            )
        } else {
            LiquidTubeGlassStyle(
                tint = Color(0xA6FFFFFF),
                blur = 14.dp,
                refraction = 16.dp,
                band = 18.dp,
                sheen = 0.2f,
                rim = 0.9f,
                edge = Color.Black.copy(alpha = 0.12f),
            )
        }
}

expect fun Modifier.liquidTubeGlass(
    backdrop: LiquidGlassBackdropState,
    style: LiquidTubeGlassStyle,
    corner: Dp = 1000.dp,
): Modifier

expect fun Modifier.liquidTubeScrollEdge(
    backdrop: LiquidGlassBackdropState,
    tint: Color,
    blur: Dp = 22.dp,
    fade: Dp = 22.dp,
): Modifier

expect fun Modifier.liquidTubeBlurredBackdrop(
    backdrop: LiquidGlassBackdropState,
    blur: Dp,
): Modifier

internal fun DrawScope.drawLiquidTubeSpecularRim(
    radius: Float,
    strength: Float,
) {
    val w = 1.dp.toPx()
    drawRoundRect(
        brush =
            Brush.linearGradient(
                0f to Color.White.copy(alpha = strength),
                0.35f to Color.White.copy(alpha = strength * 0.12f),
                0.65f to Color.White.copy(alpha = strength * 0.08f),
                1f to Color.White.copy(alpha = strength * 0.6f),
                start = Offset.Zero,
                end = Offset(size.width, size.height),
            ),
        topLeft = Offset(w / 2, w / 2),
        size = Size(size.width - w, size.height - w),
        cornerRadius = CornerRadius((radius - w / 2).coerceAtLeast(0f)),
        style = Stroke(w),
    )
}

fun Modifier.liquidTubeGlassChip(
    tint: Color = Color.White.copy(alpha = 0.16f),
    corner: Dp = 1000.dp,
    rim: Float = 0.5f,
): Modifier =
    this
        .clip(RoundedCornerShape(corner))
        .background(tint)
        .drawBehind {
            val r = min(corner.toPx(), size.minDimension / 2f)
            drawRect(
                Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.10f), Color.Transparent),
                    endY = size.height * 0.6f,
                ),
            )
            drawLiquidTubeSpecularRim(r, rim)
        }
