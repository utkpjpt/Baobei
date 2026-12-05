package com.metrolist.shared.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Paint
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import coil3.Image
import coil3.compose.LocalPlatformContext
import coil3.toBitmap

internal actual fun isArtworkMeltShaderSupported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

@Composable
internal actual fun MeltArtworkCanvas(
    fromImage: Image,
    toImage: Image,
    progress: () -> Float,
    timeSeconds: () -> Float,
    contentScale: ContentScale,
    modifier: Modifier,
) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val currentBitmap = remember(fromImage) { runCatching { fromImage.toBitmap() }.getOrNull()?.ensureShaderSafe() }
    val nextBitmap = remember(toImage) { runCatching { toImage.toBitmap() }.getOrNull()?.ensureShaderSafe() }
    if (currentBitmap == null || nextBitmap == null || currentBitmap.width <= 0 || nextBitmap.width <= 0) return

    MeltArtworkCanvasTiramisu(
        currentBitmap = currentBitmap,
        nextBitmap = nextBitmap,
        progress = progress,
        timeSeconds = timeSeconds,
        fitInside = contentScale == ContentScale.Fit || contentScale == ContentScale.Inside,
        modifier = modifier,
    )
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun MeltArtworkCanvasTiramisu(
    currentBitmap: Bitmap,
    nextBitmap: Bitmap,
    progress: () -> Float,
    timeSeconds: () -> Float,
    fitInside: Boolean,
    modifier: Modifier,
) {
    val shader = remember { runCatching { RuntimeShader(MELT_SHADER_SOURCE) }.getOrNull() } ?: return
    val currentShader =
        remember(currentBitmap) {
            BitmapShader(currentBitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                setFilterMode(BitmapShader.FILTER_MODE_LINEAR)
            }
        }
    val nextShader =
        remember(nextBitmap) {
            BitmapShader(nextBitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                setFilterMode(BitmapShader.FILTER_MODE_LINEAR)
            }
        }
    val paint = remember { Paint().apply { isAntiAlias = true } }
    val fitMode = if (fitInside) 1f else 0f

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas
        val p = progress().coerceIn(0f, 1f)
        shader.setFloatUniform("uResolution", w, h)
        shader.setFloatUniform("uCurrentSize", currentBitmap.width.toFloat(), currentBitmap.height.toFloat())
        shader.setFloatUniform("uNextSize", nextBitmap.width.toFloat(), nextBitmap.height.toFloat())
        shader.setFloatUniform("uProgress", p)
        shader.setFloatUniform("uIntensity", MELT_INTENSITY)
        shader.setFloatUniform("uScale", MELT_SCALE)
        shader.setFloatUniform("uAberration", MELT_ABERRATION)
        shader.setFloatUniform("uTime", timeSeconds())
        shader.setFloatUniform("uFitMode", fitMode)
        shader.setInputShader("tCurrent", currentShader)
        shader.setInputShader("tNext", nextShader)
        paint.shader = shader
        drawIntoCanvas { canvas ->
            canvas.nativeCanvas.drawRect(0f, 0f, w, h, paint)
        }
    }
}

private fun Bitmap.ensureShaderSafe(): Bitmap {
    if (isRecycled) return this
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && config == Bitmap.Config.HARDWARE) {
        copy(Bitmap.Config.ARGB_8888, false) ?: this
    } else {
        this
    }
}

private const val MELT_INTENSITY = 0.55f
private const val MELT_SCALE = 2.4f
private const val MELT_ABERRATION = 0.35f

/**
 * Exact AGSL port of Convx/Melora's MorphSlider Melt shader: shared fbm noise field displaces both
 * outgoing and incoming covers, and the same noise gates the reveal threshold while chromatic R/B
 * aberration peaks mid-morph.
 */
private const val MELT_SHADER_SOURCE = """
uniform shader tCurrent;
uniform shader tNext;
uniform float2 uResolution;
uniform float2 uCurrentSize;
uniform float2 uNextSize;
uniform float uProgress;
uniform float uIntensity;
uniform float uScale;
uniform float uAberration;
uniform float uTime;
uniform float uFitMode;

float hash21(float2 p) {
    float3 p3 = fract(p.xyx * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

float noise(float2 p) {
    float2 i = floor(p);
    float2 f = fract(p);
    float2 u = f * f * (3.0 - 2.0 * f);
    float a = hash21(i);
    float b = hash21(i + float2(1.0, 0.0));
    float c = hash21(i + float2(0.0, 1.0));
    float d = hash21(i + float2(1.0, 1.0));
    return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
}

float fbm(float2 p) {
    float v = 0.0;
    float a = 0.5;
    for (int i = 0; i < 5; i++) {
        v += a * noise(p);
        p *= 2.0;
        a *= 0.5;
    }
    return v;
}

float2 sampleCoord(float2 uv, float2 res, float2 img) {
    float rA = res.x / max(res.y, 1.0);
    float iA = img.x / max(img.y, 1.0);
    float2 s = float2(1.0, 1.0);
    float ratio = rA / max(iA, 0.0001);
    if (uFitMode < 0.5) {
        if (ratio > 1.0) {
            s.y = 1.0 / ratio;
        } else {
            s.x = ratio;
        }
    } else {
        if (ratio > 1.0) {
            s.x = ratio;
        } else {
            s.y = 1.0 / ratio;
        }
    }
    float2 mapped = (uv - 0.5) * s + 0.5;
    return clamp(mapped, float2(0.0), float2(1.0)) * img;
}

half4 main(float2 fragCoord) {
    float2 uv = fragCoord / max(uResolution, float2(1.0));
    float p = clamp(uProgress, 0.0, 1.0);
    if (p <= 0.0001) return tCurrent.eval(sampleCoord(uv, uResolution, uCurrentSize));
    if (p >= 0.9999) return tNext.eval(sampleCoord(uv, uResolution, uNextSize));

    float env = sin(p * 3.14159265359);
    float nn = fbm(uv * uScale + uTime * 0.03);
    float warp = fbm(uv * uScale * 1.7 - uTime * 0.02);
    float2 g = float2(nn, warp) - 0.5;

    float2 uvC = uv + g * uIntensity * 0.5 * p;
    float2 uvN = uv - g * uIntensity * 0.5 * (1.0 - p);
    float m = smoothstep(nn - 0.15, nn + 0.15, p);

    float2 sC = sampleCoord(uvC, uResolution, uCurrentSize);
    float2 sN = sampleCoord(uvN, uResolution, uNextSize);

    float2 caPxC = float2(uAberration * env * 0.03 * uCurrentSize.x, 0.0);
    float2 caPxN = float2(uAberration * env * 0.03 * uNextSize.x, 0.0);

    half4 baseC = tCurrent.eval(sC);
    half3 colC = half3(
        tCurrent.eval(clamp(sC + caPxC, float2(0.0), uCurrentSize)).r,
        baseC.g,
        tCurrent.eval(clamp(sC - caPxC, float2(0.0), uCurrentSize)).b
    );

    half4 baseN = tNext.eval(sN);
    half3 colN = half3(
        tNext.eval(clamp(sN + caPxN, float2(0.0), uNextSize)).r,
        baseN.g,
        tNext.eval(clamp(sN - caPxN, float2(0.0), uNextSize)).b
    );

    half3 col = mix(colC, colN, half(m));
    return half4(col, mix(baseC.a, baseN.a, half(m)));
}
"""
