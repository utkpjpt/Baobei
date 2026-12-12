package com.metrolist.shared.ui.utils

import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.TileMode
import kotlin.math.roundToInt

internal actual fun gooeyMeltRenderEffect(blurRadiusPx: Float): RenderEffect? {
    val key = blurRadiusPx.roundToInt().coerceIn(1, 48).toFloat()
    return BlurEffect(key, key, TileMode.Decal)
}
