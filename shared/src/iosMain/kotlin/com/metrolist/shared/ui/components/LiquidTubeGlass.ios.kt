package com.metrolist.shared.ui.components

import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp

actual fun Modifier.liquidTubeGlass(
    backdrop: LiquidGlassBackdropState,
    style: LiquidTubeGlassStyle,
    corner: Dp,
): Modifier = liquidTubeGlassChip(tint = style.tint, corner = corner, rim = style.rim)

actual fun Modifier.liquidTubeScrollEdge(
    backdrop: LiquidGlassBackdropState,
    tint: Color,
    blur: Dp,
    fade: Dp,
): Modifier = this

actual fun Modifier.liquidTubeBlurredBackdrop(
    backdrop: LiquidGlassBackdropState,
    blur: Dp,
): Modifier = this
