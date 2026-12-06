package com.metrolist.shared.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalGraphicsContext
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.ui.utils.supportsNativeBlur
import kotlin.math.max
import kotlin.math.roundToInt

private const val LIQUID_GLASS_BLUR_DOWNSAMPLE = 0.25f
private const val LIQUID_GLASS_DP_PER_UNIT = 0.50f

@Composable
internal fun rememberManagedGraphicsLayer(): GraphicsLayer {
    val graphicsContext = LocalGraphicsContext.current
    val layer = remember(graphicsContext) { graphicsContext.createGraphicsLayer() }
    DisposableEffect(graphicsContext, layer) {
        onDispose { graphicsContext.releaseGraphicsLayer(layer) }
    }
    return layer
}

@Stable
class LiquidGlassBackdropState internal constructor(
    internal val sourceLayer: GraphicsLayer,
    internal val blurredLayer: GraphicsLayer,
) {
    internal var rootOffset by mutableStateOf(Offset.Zero)
    internal var blurredSize by mutableStateOf(Size.Zero)
    internal var blurredIntSize by mutableStateOf(IntSize.Zero)
    private var nextTick = 0L
    internal var frameTick by mutableLongStateOf(0L)

    internal fun advanceFrameTick() {
        frameTick = ++nextTick
    }
}

val LocalLiquidGlassBackdrop = staticCompositionLocalOf<LiquidGlassBackdropState?> { null }

@Composable
fun rememberLiquidGlassBackdropState(): LiquidGlassBackdropState {
    val sourceLayer = rememberManagedGraphicsLayer()
    val blurredLayer = rememberManagedGraphicsLayer()
    return remember(sourceLayer, blurredLayer) { LiquidGlassBackdropState(sourceLayer, blurredLayer) }
}

/**
 * Records background content on the GPU RenderThread and prepares a single downsampled GPU-blurred
 * backdrop layer per draw pass so floating navigation, top bar, and mini-player blur live content.
 */
@Composable
fun Modifier.liquidGlassBackdropSource(state: LiquidGlassBackdropState): Modifier {
    val blurStrength = Settings.shared.liquidGlassBlur
    val active = supportsNativeBlur() && blurStrength > 0.5f
    if (!active) {
        state.blurredSize = Size.Zero
        state.blurredIntSize = IntSize.Zero
        return this
    }
    val blurRadiusPx = liquidGlassBlurRadiusPx(LocalDensity.current, blurStrength)
    return this
        .onGloballyPositioned { coords ->
            if (coords.isAttached) {
                state.rootOffset = coords.positionInRoot()
            }
        }.drawWithContent {
            state.sourceLayer.record {
                this@drawWithContent.drawContent()
            }
            drawLayer(state.sourceLayer)
            val dsW = max(1, (size.width * LIQUID_GLASS_BLUR_DOWNSAMPLE).roundToInt())
            val dsH = max(1, (size.height * LIQUID_GLASS_BLUR_DOWNSAMPLE).roundToInt())
            val sigmaPx = (blurRadiusPx * LIQUID_GLASS_BLUR_DOWNSAMPLE).coerceIn(1f, 64f)
            state.blurredLayer.renderEffect = BlurEffect(sigmaPx, sigmaPx, TileMode.Clamp)
            state.blurredLayer.record(size = IntSize(dsW, dsH)) {
                scale(scaleX = LIQUID_GLASS_BLUR_DOWNSAMPLE, scaleY = LIQUID_GLASS_BLUR_DOWNSAMPLE, pivot = Offset.Zero) {
                    drawLayer(state.sourceLayer)
                }
            }
            state.blurredSize = size
            state.blurredIntSize = IntSize(dsW, dsH)
            state.advanceFrameTick()
        }
}

internal fun liquidGlassBlurRadiusPx(
    density: Density,
    blurStrength: Float = Settings.shared.liquidGlassBlur,
): Float = with(density) { (blurStrength.coerceIn(0f, 80f) * LIQUID_GLASS_DP_PER_UNIT).dp.toPx() }

internal fun DrawScope.drawBlurredBackdropRegion(
    backdrop: LiquidGlassBackdropState,
    elementRootOffset: Offset,
    blurRadiusPx: Float,
    clipOutline: Outline? = null,
) {
    // Observe frameTick in draw phase so overlays update live as content scrolls underneath.
    backdrop.frameTick
    val srcSize = backdrop.blurredSize
    val dsSize = backdrop.blurredIntSize
    if (blurRadiusPx <= 0.5f || srcSize.width <= 1f || srcSize.height <= 1f || dsSize.width <= 0 || dsSize.height <= 0) {
        return
    }
    val dx = elementRootOffset.x - backdrop.rootOffset.x
    val dy = elementRootOffset.y - backdrop.rootOffset.y
    val sx = srcSize.width / dsSize.width.toFloat()
    val sy = srcSize.height / dsSize.height.toFloat()
    val drawAligned: DrawScope.() -> Unit = {
        translate(left = -dx, top = -dy) {
            scale(scaleX = sx, scaleY = sy, pivot = Offset.Zero) {
                drawLayer(backdrop.blurredLayer)
            }
        }
    }
    when (clipOutline) {
        null -> drawAligned()
        is Outline.Rectangle ->
            clipRect(clipOutline.rect.left, clipOutline.rect.top, clipOutline.rect.right, clipOutline.rect.bottom) {
                drawAligned()
            }
        is Outline.Rounded -> {
            val path = Path().apply { addRoundRect(clipOutline.roundRect) }
            clipPath(path) { drawAligned() }
        }
        is Outline.Generic -> clipPath(clipOutline.path) { drawAligned() }
    }
}

/**
 * Shared GPU-accelerated Liquid Glass surface styling for Baobei.
 *
 * Uses `drawWithCache` + shared downsampled GPU `GraphicsLayer` `BlurEffect` when a
 * [LocalLiquidGlassBackdrop] host is active (default intensity 43).
 */
object LiquidGlassDefaults {
    const val DARK_SURFACE_ALPHA = 0.62f
    const val LIGHT_SURFACE_ALPHA = 0.74f
    const val DARK_BLURRED_SURFACE_ALPHA = 0.34f
    const val LIGHT_BLURRED_SURFACE_ALPHA = 0.48f
    const val DARK_CARD_ALPHA = 0.56f
    const val LIGHT_CARD_ALPHA = 0.70f
    const val DARK_CONTROL_ALPHA = 0.44f
    const val LIGHT_CONTROL_ALPHA = 0.62f

    @Composable
    fun isDarkTheme(): Boolean = MaterialTheme.colorScheme.surface.luminance() < 0.5f

    @Composable
    fun isBackdropBlurActive(): Boolean =
        LocalLiquidGlassBackdrop.current != null && supportsNativeBlur() && Settings.shared.liquidGlassBlur > 0.5f

    @Composable
    fun barContainerColor(
        base: Color = MaterialTheme.colorScheme.surfaceContainer,
        darkAlpha: Float = if (isBackdropBlurActive()) DARK_BLURRED_SURFACE_ALPHA else DARK_SURFACE_ALPHA,
        lightAlpha: Float = if (isBackdropBlurActive()) LIGHT_BLURRED_SURFACE_ALPHA else LIGHT_SURFACE_ALPHA,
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
    enableBackdropBlur: Boolean = true,
): Modifier {
    val backdrop = if (enableBackdropBlur && supportsNativeBlur()) LocalLiquidGlassBackdrop.current else null
    val blurStrength = Settings.shared.liquidGlassBlur
    val blurRadiusPx = if (backdrop != null && blurStrength > 0.5f) liquidGlassBlurRadiusPx(LocalDensity.current, blurStrength) else 0f
    var rootOffset by remember(backdrop) { mutableStateOf(Offset.Zero) }
    val tracked =
        if (backdrop != null && blurRadiusPx > 0.5f) {
            onGloballyPositioned { coords ->
                if (coords.isAttached) {
                    rootOffset = coords.positionInRoot()
                }
            }
        } else {
            Modifier
        }
    return then(tracked).drawWithCache {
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
            if (backdrop != null && blurRadiusPx > 0.5f) {
                drawBlurredBackdropRegion(
                    backdrop = backdrop,
                    elementRootOffset = rootOffset,
                    blurRadiusPx = blurRadiusPx,
                    clipOutline = outline,
                )
            }
            drawOutline(outline = outline, brush = sheenBrush)
            drawContent()
            drawOutline(outline = outline, brush = rimBrush, style = strokeStyle)
        }
    }
}

/**
 * Full Liquid Glass background fill + blurred backdrop (when available) + specular diagonal sheen
 * + refractive bevel rim. Ideal for non-`Surface` boxes (like `floatingBarCircle`, cards, and player pills).
 */
@Composable
fun Modifier.liquidGlassBackground(
    shape: Shape,
    baseColor: Color = LiquidGlassDefaults.barContainerColor(),
    borderWidth: Dp = 1.dp,
    accentTint: Color = MaterialTheme.colorScheme.primary,
    isDark: Boolean = LiquidGlassDefaults.isDarkTheme(),
    sheenIntensity: Float = 1f,
    enableBackdropBlur: Boolean = true,
): Modifier {
    val backdrop = if (enableBackdropBlur && supportsNativeBlur()) LocalLiquidGlassBackdrop.current else null
    val blurStrength = Settings.shared.liquidGlassBlur
    val blurRadiusPx = if (backdrop != null && blurStrength > 0.5f) liquidGlassBlurRadiusPx(LocalDensity.current, blurStrength) else 0f
    var rootOffset by remember(backdrop) { mutableStateOf(Offset.Zero) }
    val tracked =
        if (backdrop != null && blurRadiusPx > 0.5f) {
            onGloballyPositioned { coords ->
                if (coords.isAttached) {
                    rootOffset = coords.positionInRoot()
                }
            }
        } else {
            Modifier
        }
    return then(tracked).drawWithCache {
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
            if (backdrop != null && blurRadiusPx > 0.5f) {
                drawBlurredBackdropRegion(
                    backdrop = backdrop,
                    elementRootOffset = rootOffset,
                    blurRadiusPx = blurRadiusPx,
                    clipOutline = outline,
                )
            }
            drawOutline(outline = outline, color = baseColor)
            drawOutline(outline = outline, brush = sheenBrush)
            drawContent()
            drawOutline(outline = outline, brush = rimBrush, style = strokeStyle)
        }
    }
}
