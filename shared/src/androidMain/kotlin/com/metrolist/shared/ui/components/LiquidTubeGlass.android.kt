package com.metrolist.shared.ui.components

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.min

private const val LENS_SHADER = """
uniform shader content;
uniform float2 origin;
uniform float2 size;
uniform float radius;
uniform float band;
uniform float amount;
uniform float chroma;

float sdRoundRect(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + r;
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
}

half4 main(float2 coord) {
    float2 hs = size * 0.5;
    float2 p = coord - origin - hs;
    float d = sdRoundRect(p, hs, radius);
    if (d > 0.0 || d < -band) {
        return content.eval(coord);
    }
    float2 n = normalize(float2(
        sdRoundRect(p + float2(1.0, 0.0), hs, radius) - sdRoundRect(p - float2(1.0, 0.0), hs, radius),
        sdRoundRect(p + float2(0.0, 1.0), hs, radius) - sdRoundRect(p - float2(0.0, 1.0), hs, radius)
    ));
    float x = 1.0 + d / band;
    float bend = amount * x * x * x;
    float2 o = n * bend;
    half4 g = content.eval(coord - o);
    half r = content.eval(coord - o * (1.0 + chroma)).r;
    half b = content.eval(coord - o * (1.0 - chroma)).b;
    return half4(r, g.g, b, g.a);
}
"""

private const val GLASS_SCALE = 0.5f

private fun scaledSize(
    w: Float,
    h: Float,
    s: Float,
): IntSize = IntSize((w * s).toInt().coerceAtLeast(1), (h * s).toInt().coerceAtLeast(1))

private class LiquidTubeEffectCache {
    private var key: List<Any>? = null
    private var effect: androidx.compose.ui.graphics.RenderEffect? = null
    private var shapeKey = Triple(-1f, -1f, -1f)
    private var path: Path? = null

    fun get(
        vararg parts: Any,
        build: () -> androidx.compose.ui.graphics.RenderEffect,
    ): androidx.compose.ui.graphics.RenderEffect {
        val k = parts.toList()
        effect?.takeIf { k == key }?.let { return it }
        return build().also {
            effect = it
            key = k
        }
    }

    fun shape(
        w: Float,
        h: Float,
        r: Float,
    ): Path {
        val k = Triple(w, h, r)
        path?.takeIf { k == shapeKey }?.let { return it }
        return Path().apply { addRoundRect(RoundRect(0f, 0f, w, h, CornerRadius(r))) }.also {
            path = it
            shapeKey = k
        }
    }
}

actual fun Modifier.liquidTubeGlass(
    backdrop: LiquidGlassBackdropState,
    style: LiquidTubeGlassStyle,
    corner: Dp,
): Modifier =
    composed {
        val layer = rememberManagedGraphicsLayer()
        var position by remember { mutableStateOf(Offset.Zero) }
        val shader =
            remember(style.refraction) {
                if (Build.VERSION.SDK_INT >= 33 && style.refraction > 0.dp) RuntimeShader(LENS_SHADER) else null
            }
        val effects = remember { LiquidTubeEffectCache() }

        onGloballyPositioned { position = it.positionInRoot() }
            .drawBehind {
                backdrop.frameTick
                val pad = (style.blur * 3).toPx()
                val r = min(corner.toPx(), size.minDimension / 2f)
                val dx = position.x - backdrop.rootOffset.x
                val dy = position.y - backdrop.rootOffset.y

                val s = GLASS_SCALE
                layer.record(size = scaledSize(size.width + pad * 2, size.height + pad * 2, s)) {
                    scale(s, s, pivot = Offset.Zero) {
                        drawRect(backdrop.surfaceColor)
                        translate(-dx + pad, -dy + pad) { drawLayer(backdrop.sourceLayer) }
                    }
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val blurPx = style.blur.toPx().coerceAtLeast(0.1f) * s
                    val band = min(style.band.toPx(), size.minDimension / 2f)
                    layer.renderEffect =
                        effects.get(blurPx, size.width, size.height, r, band, pad, style, shader ?: false) {
                            val blur = RenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP)
                            if (shader != null && Build.VERSION.SDK_INT >= 33) {
                                shader.setFloatUniform("origin", pad * s, pad * s)
                                shader.setFloatUniform("size", size.width * s, size.height * s)
                                shader.setFloatUniform("radius", r * s)
                                shader.setFloatUniform("band", band * s)
                                shader.setFloatUniform("amount", style.refraction.toPx() * s)
                                shader.setFloatUniform("chroma", style.chroma)
                                RenderEffect
                                    .createChainEffect(
                                        RenderEffect.createRuntimeShaderEffect(shader, "content"),
                                        blur,
                                    ).asComposeRenderEffect()
                            } else {
                                blur.asComposeRenderEffect()
                            }
                        }
                }

                val shape = effects.shape(size.width, size.height, r)
                clipPath(shape) {
                    translate(-pad, -pad) { scale(1f / s, 1f / s, pivot = Offset.Zero) { drawLayer(layer) } }
                    drawRect(style.tint)
                    drawRect(
                        Brush.verticalGradient(
                            listOf(Color.White.copy(alpha = style.sheen), Color.Transparent),
                            endY = size.height * 0.6f,
                        ),
                    )
                }
                drawLiquidTubeSpecularRim(r, style.rim)
                if (style.edge.alpha > 0f) {
                    val e = 0.75.dp.toPx()
                    drawRoundRect(
                        color = style.edge,
                        topLeft = Offset(e / 2, e / 2),
                        size = Size(size.width - e, size.height - e),
                        cornerRadius = CornerRadius((r - e / 2).coerceAtLeast(0f)),
                        style = Stroke(e),
                    )
                }
            }
    }

actual fun Modifier.liquidTubeScrollEdge(
    backdrop: LiquidGlassBackdropState,
    tint: Color,
    blur: Dp,
    fade: Dp,
): Modifier =
    composed {
        val layer = rememberManagedGraphicsLayer()
        var position by remember { mutableStateOf(Offset.Zero) }
        val effects = remember { LiquidTubeEffectCache() }
        onGloballyPositioned { position = it.positionInRoot() }
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                backdrop.frameTick
                val pad = (blur * 3).toPx()
                val dx = position.x - backdrop.rootOffset.x
                val dy = position.y - backdrop.rootOffset.y
                val s = GLASS_SCALE
                layer.record(size = scaledSize(size.width + pad * 2, size.height + pad * 2, s)) {
                    scale(s, s, pivot = Offset.Zero) {
                        drawRect(backdrop.surfaceColor)
                        translate(-dx + pad, -dy + pad) { drawLayer(backdrop.sourceLayer) }
                    }
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val b = blur.toPx().coerceAtLeast(0.1f) * s
                    layer.renderEffect =
                        effects.get(b, size.width, size.height, 0f, 0f, pad, false) {
                            RenderEffect.createBlurEffect(b, b, Shader.TileMode.CLAMP).asComposeRenderEffect()
                        }
                }
                translate(-pad, -pad) { scale(1f / s, 1f / s, pivot = Offset.Zero) { drawLayer(layer) } }
                drawRect(tint)
                val f = fade.toPx().coerceAtMost(size.height)
                drawRect(
                    Brush.verticalGradient(
                        0f to Color.Black,
                        ((size.height - f) / size.height).coerceIn(0f, 1f) to Color.Black,
                        1f to Color.Transparent,
                    ),
                    blendMode = BlendMode.DstIn,
                )
                drawContent()
            }
    }

actual fun Modifier.liquidTubeBlurredBackdrop(
    backdrop: LiquidGlassBackdropState,
    blur: Dp,
): Modifier =
    composed {
        val layer = rememberManagedGraphicsLayer()
        var position by remember { mutableStateOf(Offset.Zero) }
        val effects = remember { LiquidTubeEffectCache() }
        onGloballyPositioned { position = it.positionInRoot() }
            .drawBehind {
                backdrop.frameTick
                val pad = (blur * 2).toPx()
                val s = GLASS_SCALE
                layer.record(size = scaledSize(size.width + pad * 2, size.height + pad * 2, s)) {
                    scale(s, s, pivot = Offset.Zero) {
                        drawRect(backdrop.surfaceColor)
                        translate(backdrop.rootOffset.x - position.x + pad, backdrop.rootOffset.y - position.y + pad) {
                            drawLayer(backdrop.sourceLayer)
                        }
                    }
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val b = blur.toPx().coerceAtLeast(0.1f) * s
                    layer.renderEffect =
                        effects.get(b, size.width, size.height, 0f, 0f, pad, false) {
                            RenderEffect.createBlurEffect(b, b, Shader.TileMode.CLAMP).asComposeRenderEffect()
                        }
                }
                translate(-pad, -pad) { scale(1f / s, 1f / s, pivot = Offset.Zero) { drawLayer(layer) } }
            }
    }
