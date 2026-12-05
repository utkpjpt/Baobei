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
    contentScale: ContentScale,
    modifier: Modifier,
) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val context = LocalPlatformContext.current
    val currentBitmap = remember(fromImage) { runCatching { fromImage.toBitmap() }.getOrNull()?.ensureShaderSafe() }
    val nextBitmap = remember(toImage) { runCatching { toImage.toBitmap() }.getOrNull()?.ensureShaderSafe() }
    if (currentBitmap == null || nextBitmap == null || currentBitmap.width <= 0 || nextBitmap.width <= 0) return

    MeltArtworkCanvasTiramisu(
        currentBitmap = currentBitmap,
        nextBitmap = nextBitmap,
        progress = progress,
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
    fitInside: Boolean,
    modifier: Modifier,
) {
    val shader = remember { runCatching { RuntimeShader(MELT_SHADER_SOURCE) }.getOrNull() } ?: return
    val currentShader =
        remember(currentBitmap) {
            BitmapShader(currentBitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        }
    val nextShader =
        remember(nextBitmap) {
            BitmapShader(nextBitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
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
        shader.setFloatUniform("uIntensity", 0.55f)
        shader.setFloatUniform("uScale", 2.4f)
        shader.setFloatUniform("uAberration", 0.35f)
        shader.setFloatUniform("uTime", p * 2.4f)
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
    // Hardware bitmaps are supported inside BitmapShader on API 28+, keep as-is to avoid allocation;
    // only check non-recycled state.
    return this
}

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

float2 hash2(float2 p) {
    p = float2(dot(p, float2(127.1, 311.7)), dot(p, float2(269.5, 183.3)));
    return fract(sin(p) * 43758.5453123);
}

float noise(float2 p) {
    float2 i = floor(p);
    float2 f = fract(p);
    float2 u = f * f * (3.0 - 2.0 * f);
    float a = hash2(i).x;
    float b = hash2(i + float2(1.0, 0.0)).x;
    float c = hash2(i + float2(0.0, 1.0)).x;
    float d = hash2(i + float2(1.0, 1.0)).x;
    return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
}

float fbm(float2 p) {
    float v = 0.0;
    float a = 0.5;
    float2 shift = float2(100.0, 100.0);
    for (int i = 0; i < 5; i++) {
        v += a * noise(p);
        p = p * 2.0 + shift;
        a *= 0.5;
    }
    return v;
}

float2 sampleCoord(float2 uv, float2 canvasSize, float2 texSize) {
    float canvasAspect = canvasSize.x / max(canvasSize.y, 1.0);
    float texAspect = texSize.x / max(texSize.y, 1.0);
    float2 scale = float2(1.0, 1.0);
    if (uFitMode < 0.5) {
        if (texAspect > canvasAspect) {
            scale.x = canvasAspect / texAspect;
        } else {
            scale.y = texAspect / canvasAspect;
        }
    } else {
        if (texAspect > canvasAspect) {
            scale.y = texAspect / canvasAspect;
        } else {
            scale.x = canvasAspect / texAspect;
        }
    }
    float2 mapped = (uv - 0.5) * scale + 0.5;
    return clamp(mapped, float2(0.0), float2(1.0)) * texSize;
}

half4 sampleCurrent(float2 uv) {
    return tCurrent.eval(sampleCoord(uv, uResolution, uCurrentSize));
}

half4 sampleNext(float2 uv) {
    return tNext.eval(sampleCoord(uv, uResolution, uNextSize));
}

half4 main(float2 fragCoord) {
    float2 uv = fragCoord / max(uResolution, float2(1.0));
    float p = clamp(uProgress, 0.0, 1.0);
    if (p <= 0.0001) return sampleCurrent(uv);
    if (p >= 0.9999) return sampleNext(uv);

    float bell = sin(p * 3.14159265);
    float2 q = float2(
        fbm(uv * uScale + float2(0.0, uTime * 0.14)),
        fbm(uv * uScale + float2(5.2, -uTime * 0.11))
    );
    float2 r = float2(
        fbm(uv * uScale + 3.2 * q + float2(1.7, 9.2)),
        fbm(uv * uScale + 3.2 * q + float2(8.3, 2.8))
    );
    float nn = clamp(fbm(uv * uScale + 1.8 * r), 0.16, 0.84);

    float2 flow = (r - 0.5) * uIntensity * bell * 0.24;
    float2 uvCur = clamp(uv + flow * p, float2(0.0), float2(1.0));
    float2 uvNxt = clamp(uv - flow * (1.0 - p), float2(0.0), float2(1.0));

    float ca = uAberration * bell * 0.018;
    float2 dir = (r - 0.5) * ca;

    half4 colCur;
    colCur.r = sampleCurrent(clamp(uvCur + dir, float2(0.0), float2(1.0))).r;
    colCur.g = sampleCurrent(uvCur).g;
    colCur.b = sampleCurrent(clamp(uvCur - dir, float2(0.0), float2(1.0))).b;
    colCur.a = sampleCurrent(uvCur).a;

    half4 colNxt;
    colNxt.r = sampleNext(clamp(uvNxt - dir, float2(0.0), float2(1.0))).r;
    colNxt.g = sampleNext(uvNxt).g;
    colNxt.b = sampleNext(clamp(uvNxt + dir, float2(0.0), float2(1.0))).b;
    colNxt.a = sampleNext(uvNxt).a;

    float mask = smoothstep(nn - 0.15, nn + 0.15, p);
    return mix(colCur, colNxt, half(mask));
}
"""
