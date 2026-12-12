package com.metrolist.shared.ui.utils

import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.graphicsLayer

internal expect fun gooeyMeltRenderEffect(blurRadiusPx: Float): RenderEffect?

/**
 * MELORA-style liquid "gooey" meltdown modifier: blurs into an offscreen layer and applies an
 * alpha-threshold filter so merging/splitting chrome edges melt organically instead of fading flat.
 * Zero cost when [blurRadiusPx] evaluates <= 0f.
 */
fun Modifier.gooeyMelt(blurRadiusPx: () -> Float): Modifier =
    graphicsLayer {
        val radius = blurRadiusPx()
        val effect = if (radius > 0.5f) gooeyMeltRenderEffect(radius) else null
        if (effect != null) {
            compositingStrategy = CompositingStrategy.Offscreen
            renderEffect = effect
        } else {
            compositingStrategy = CompositingStrategy.Auto
            renderEffect = null
        }
    }
