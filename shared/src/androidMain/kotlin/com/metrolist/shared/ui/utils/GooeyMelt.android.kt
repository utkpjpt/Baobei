package com.metrolist.shared.ui.utils

import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.graphics.asComposeRenderEffect
import kotlin.math.roundToInt

private const val THRESHOLD_SLOPE = 10f
private const val THRESHOLD_MIDPOINT_255 = 0.5f * 255f

private val thresholdColorFilter by lazy {
    ColorMatrixColorFilter(
        ColorMatrix(
            floatArrayOf(
                1f, 0f, 0f, 0f, 0f,
                0f, 1f, 0f, 0f, 0f,
                0f, 0f, 1f, 0f, 0f,
                0f, 0f, 0f, THRESHOLD_SLOPE, -THRESHOLD_SLOPE * THRESHOLD_MIDPOINT_255,
            ),
        ),
    )
}

private val gooeyCache = HashMap<Int, androidx.compose.ui.graphics.RenderEffect>()

@RequiresApi(Build.VERSION_CODES.S)
private fun cachedAndroidGooeyEffect(radiusInt: Int): androidx.compose.ui.graphics.RenderEffect =
    synchronized(gooeyCache) {
        gooeyCache.getOrPut(radiusInt) {
            val r = radiusInt.toFloat()
            val blur = RenderEffect.createBlurEffect(r, r, Shader.TileMode.DECAL)
            val threshold = RenderEffect.createColorFilterEffect(thresholdColorFilter)
            RenderEffect.createChainEffect(threshold, blur).asComposeRenderEffect()
        }
    }

internal actual fun gooeyMeltRenderEffect(blurRadiusPx: Float): androidx.compose.ui.graphics.RenderEffect? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
    val key = blurRadiusPx.roundToInt().coerceIn(1, 48)
    return cachedAndroidGooeyEffect(key)
}
