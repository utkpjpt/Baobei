package com.metrolist.shared.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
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
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.LayoutCoordinates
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
import kotlinx.coroutines.channels.Channel
import kotlin.math.roundToInt

private const val LIQUID_GLASS_DP_PER_UNIT = 0.65f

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
) {
    internal var rootOffset: Offset = Offset.Zero
    internal var surfaceColor: Color = Color.Transparent
    private var nextTick = 0L
    internal var frameTick by mutableLongStateOf(0L)
    internal val frameSignal = Channel<Unit>(Channel.CONFLATED)

    internal fun notifyBackdropDrawn() {
        frameSignal.trySend(Unit)
    }

    internal fun advanceFrameTick() {
        frameTick = ++nextTick
    }
}

val LocalLiquidGlassBackdrop = staticCompositionLocalOf<LiquidGlassBackdropState?> { null }

@Composable
fun rememberLiquidGlassBackdropState(): LiquidGlassBackdropState {
    val nothingUi = Settings.shared.nothingUiEnabled
    val sourceLayer = rememberManagedGraphicsLayer()
    val state = remember(sourceLayer) { LiquidGlassBackdropState(sourceLayer) }
    LaunchedEffect(state, nothingUi) {
        if (nothingUi) return@LaunchedEffect
        for (ignored in state.frameSignal) {
            withFrameNanos {
                state.advanceFrameTick()
            }
        }
    }
    return state
}

/**
 * Records background content once per draw pass into [state] with zero redundant blur passes
 * or Snapshot writes inside `drawWithContent`, keeping scrolling fluid at 120 Hz.
 */
@Composable
fun Modifier.liquidGlassBackdropSource(
    state: LiquidGlassBackdropState,
    surfaceColor: Color = Color.Transparent,
): Modifier {
    SideEffect {
        state.surfaceColor = surfaceColor
    }
    val active = !Settings.shared.nothingUiEnabled && supportsNativeBlur() && Settings.shared.liquidGlassBlur > 0.5f
    if (!active) return this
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
            state.notifyBackdropDrawn()
        }
}

internal fun liquidGlassBlurRadiusPx(
    density: Density,
    blurStrength: Float = Settings.shared.liquidGlassBlur,
): Float = with(density) { (blurStrength.coerceIn(0f, 80f) * LIQUID_GLASS_DP_PER_UNIT).dp.toPx() }.coerceAtMost(64f)

/**
 * Leaf Compose layer that blurs the live [backdrop] region directly behind the caller using
 * Compose's hardware `Modifier.graphicsLayer { renderEffect = BlurEffect(...) }` node.
 */
@Composable
fun LiquidGlassBackdropBlurLayer(
    shape: Shape,
    modifier: Modifier = Modifier,
    blurStrength: Float = Settings.shared.liquidGlassBlur,
    backdrop: LiquidGlassBackdropState? = LocalLiquidGlassBackdrop.current,
    blurScale: Float = 1f,
) {
    val activeBackdrop = backdrop?.takeIf { supportsNativeBlur() && blurStrength > 0.5f } ?: return
    val blurPx = (liquidGlassBlurRadiusPx(LocalDensity.current, blurStrength) * blurScale).coerceIn(0f, 64f)
    if (blurPx <= 0.5f) return

    val roundedBlurPx = blurPx.roundToInt().toFloat().coerceAtLeast(1f)
    val blurEffect = remember(roundedBlurPx) { BlurEffect(roundedBlurPx, roundedBlurPx, TileMode.Clamp) }
    var elementCoords by remember(activeBackdrop) { mutableStateOf<LayoutCoordinates?>(null) }

    Box(
        modifier =
            modifier
                .onGloballyPositioned { coords ->
                    elementCoords = if (coords.isAttached) coords else null
                }.graphicsLayer {
                    clip = true
                    this.shape = shape
                    renderEffect = blurEffect
                }.drawBehind {
                    // Observe frameTick strictly inside this leaf drawBehind so scrolling never invalidates parent UI.
                    activeBackdrop.frameTick
                    val elementOffset = elementCoords?.takeIf { it.isAttached }?.positionInRoot() ?: return@drawBehind
                    if (activeBackdrop.surfaceColor.alpha > 0f) {
                        drawRect(activeBackdrop.surfaceColor)
                    }
                    val dx = elementOffset.x - activeBackdrop.rootOffset.x
                    val dy = elementOffset.y - activeBackdrop.rootOffset.y
                    translate(left = -dx, top = -dy) {
                        drawLayer(activeBackdrop.sourceLayer)
                    }
                },
    )
}

/**
 * Composable frosted Liquid Glass container: real hardware-blurred backdrop + tinted glass fill +
 * specular diagonal sheen + refractive bevel rim behind [content].
 */
@Composable
fun LiquidGlassSurfaceBox(
    shape: Shape,
    tintColor: Color,
    modifier: Modifier = Modifier,
    borderWidth: Dp = 1.dp,
    highlightColor: Color = Color.White,
    accentTint: Color = MaterialTheme.colorScheme.primary,
    isDark: Boolean = LiquidGlassDefaults.isDarkTheme(),
    sheenIntensity: Float = 1f,
    enableBackdropBlur: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    val nothingUi = Settings.shared.nothingUiEnabled
    val backdrop = if (!nothingUi && enableBackdropBlur && supportsNativeBlur()) LocalLiquidGlassBackdrop.current else null
    val blurStrength = Settings.shared.liquidGlassBlur

    Box(modifier = modifier) {
        if (nothingUi) {
            Box(
                modifier =
                    Modifier
                        .matchParentSize()
                        .background(tintColor, shape)
                        .gridMeshOverlay(shape = shape, isDark = isDark, baseSpacing = 12.dp)
                        .nothingSolidTileReflection(shape = shape, isDark = isDark, includeDotMesh = false),
            )
        } else if (backdrop != null && blurStrength > 0.5f) {
            val baseStyle = LiquidTubeGlassPresets.chromeGlass(isDark)
            val resolvedCorner = if (shape == androidx.compose.foundation.shape.CircleShape) 1000.dp else 22.dp
            Box(
                modifier =
                    Modifier
                        .matchParentSize()
                        .liquidTubeGlass(
                            backdrop = backdrop,
                            style =
                                baseStyle.copy(
                                    tint = tintColor,
                                    blur = (blurStrength * 0.35f).dp.coerceIn(10.dp, 24.dp),
                                ),
                            corner = resolvedCorner,
                        ),
            )
        } else {
            Box(
                modifier =
                    Modifier
                        .matchParentSize()
                        .drawWithCache {
                        val outline = shape.createOutline(size, layoutDirection, this)
                        val strokePx = borderWidth.toPx()
                        val diagEnd = Offset(size.width, size.height)

        val topSheenAlpha = (if (isDark) 0.24f else 0.54f) * sheenIntensity
        val midSheenAlpha = (if (isDark) 0.05f else 0.14f) * sheenIntensity
        val bottomAccentAlpha = (if (isDark) 0.16f else 0.20f) * sheenIntensity

        val rustRefraction = if (isDark) Color(0xFFFFD6BF) else Color(0xFFFFEDE2)
        val sheenBrush =
            Brush.linearGradient(
                0f to highlightColor.copy(alpha = topSheenAlpha),
                0.28f to rustRefraction.copy(alpha = midSheenAlpha * 1.4f),
                0.56f to Color.Transparent,
                1f to accentTint.copy(alpha = bottomAccentAlpha),
                start = Offset.Zero,
                end = diagEnd,
            )

        val rimTopAlpha = if (isDark) 0.52f else 0.86f
        val rimMidAlpha = if (isDark) 0.14f else 0.26f
        val rimBottomAlpha = if (isDark) 0.34f else 0.42f

        val rimBrush =
            Brush.linearGradient(
                0f to highlightColor.copy(alpha = rimTopAlpha),
                0.42f to rustRefraction.copy(alpha = rimMidAlpha),
                1f to if (isDark) accentTint.copy(alpha = rimBottomAlpha) else Color.Black.copy(alpha = 0.14f),
                start = Offset.Zero,
                end = diagEnd,
            )

                        val strokeStyle = Stroke(width = strokePx)
                        onDrawBehind {
                            drawOutline(outline = outline, color = tintColor)
                            drawOutline(outline = outline, brush = sheenBrush)
                            drawOutline(outline = outline, brush = rimBrush, style = strokeStyle)
                        }
                    },
            )
        }
        content()
    }
}

private fun DrawScope.drawBlurredRegionWithLayer(
    backdrop: LiquidGlassBackdropState,
    regionLayer: GraphicsLayer,
    elementRootOffset: Offset,
    blurEffect: BlurEffect,
    clipOutline: Outline? = null,
) {
    backdrop.frameTick
    val w = size.width.roundToInt()
    val h = size.height.roundToInt()
    if (w <= 0 || h <= 0) return

    val dx = elementRootOffset.x - backdrop.rootOffset.x
    val dy = elementRootOffset.y - backdrop.rootOffset.y
    regionLayer.clip = true
    regionLayer.renderEffect = blurEffect
    regionLayer.record(size = IntSize(w, h)) {
        if (backdrop.surfaceColor.alpha > 0f) {
            drawRect(backdrop.surfaceColor)
        }
        translate(left = -dx, top = -dy) {
            drawLayer(backdrop.sourceLayer)
        }
    }
    when (clipOutline) {
        null -> drawLayer(regionLayer)
        is Outline.Rectangle ->
            clipRect(clipOutline.rect.left, clipOutline.rect.top, clipOutline.rect.right, clipOutline.rect.bottom) {
                drawLayer(regionLayer)
            }
        is Outline.Rounded -> {
            val path = Path().apply { addRoundRect(clipOutline.roundRect) }
            clipPath(path) { drawLayer(regionLayer) }
        }
        is Outline.Generic -> clipPath(clipOutline.path) { drawLayer(regionLayer) }
    }
}

/**
 * Shared GPU-accelerated Liquid Glass surface styling for Baobei.
 *
 * Uses Compose's hardware `RenderEffect` (`BlurEffect`) on the clipped glass region when a
 * [LocalLiquidGlassBackdrop] host is active (default intensity 43).
 */
object LiquidGlassDefaults {
    const val DARK_SURFACE_ALPHA = 0.72f
    const val LIGHT_SURFACE_ALPHA = 0.84f
    const val DARK_BLURRED_SURFACE_ALPHA = 0.44f
    const val LIGHT_BLURRED_SURFACE_ALPHA = 0.72f
    const val DARK_CARD_ALPHA = 0.84f
    const val LIGHT_CARD_ALPHA = 0.88f
    const val DARK_CONTROL_ALPHA = 0.58f
    const val LIGHT_CONTROL_ALPHA = 0.80f

    @Composable
    fun isDarkTheme(): Boolean = MaterialTheme.colorScheme.surface.luminance() < 0.5f

    @Composable
    fun isBackdropBlurActive(): Boolean =
        !Settings.shared.nothingUiEnabled &&
            LocalLiquidGlassBackdrop.current != null &&
            supportsNativeBlur() &&
            Settings.shared.liquidGlassBlur > 0.5f

    @Composable
    fun barContainerColor(
        base: Color =
            if (Settings.shared.nothingUiEnabled) {
                MaterialTheme.colorScheme.surfaceContainer
            } else if (isDarkTheme()) {
                Color(0xFF2A2A2E)
            } else {
                Color(0xFFFBFBFD)
            },
        darkAlpha: Float = if (Settings.shared.nothingUiEnabled) 0.86f else if (isBackdropBlurActive()) 0.54f else DARK_SURFACE_ALPHA,
        lightAlpha: Float = if (Settings.shared.nothingUiEnabled) 0.88f else if (isBackdropBlurActive()) 0.76f else LIGHT_SURFACE_ALPHA,
    ): Color {
        val dark = isDarkTheme()
        return base.copy(alpha = if (dark) darkAlpha else lightAlpha)
    }

    @Composable
    fun cardContainerColor(
        base: Color =
            if (Settings.shared.nothingUiEnabled) {
                MaterialTheme.colorScheme.surfaceContainerLow
            } else if (isDarkTheme()) {
                MaterialTheme.colorScheme.surfaceContainerHigh
            } else {
                Color.White
            },
    ): Color {
        if (Settings.shared.nothingUiEnabled) return base.copy(alpha = 0.86f)
        val dark = isDarkTheme()
        return base.copy(alpha = if (dark) DARK_CARD_ALPHA else LIGHT_CARD_ALPHA)
    }

    @Composable
    fun controlContainerColor(
        base: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    ): Color {
        if (Settings.shared.nothingUiEnabled) return base.copy(alpha = 0.86f)
        val dark = isDarkTheme()
        return base.copy(alpha = if (dark) DARK_CONTROL_ALPHA else LIGHT_CONTROL_ALPHA)
    }

    @Composable
    fun indicatorContainerColor(
        accent: Color = MaterialTheme.colorScheme.primary,
    ): Color {
        val dark = isDarkTheme()
        if (Settings.shared.nothingUiEnabled) return NothingRedAccent.copy(alpha = if (dark) 0.24f else 0.16f)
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
    val blurEffect = remember(blurRadiusPx) { if (blurRadiusPx > 0.5f) BlurEffect(blurRadiusPx, blurRadiusPx, TileMode.Clamp) else null }
    val regionLayer = if (backdrop != null && blurEffect != null) rememberManagedGraphicsLayer() else null
    var rootOffset by remember(backdrop) { mutableStateOf(Offset.Zero) }
    val tracked =
        if (backdrop != null && blurEffect != null) {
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

        val topSheenAlpha = (if (isDark) 0.22f else 0.50f) * sheenIntensity
        val midSheenAlpha = (if (isDark) 0.05f else 0.14f) * sheenIntensity
        val bottomAccentAlpha = (if (isDark) 0.15f else 0.18f) * sheenIntensity

        val rustRefraction = if (isDark) Color(0xFFFFD6BF) else Color(0xFFFFEDE2)
        val sheenBrush =
            Brush.linearGradient(
                0f to highlightColor.copy(alpha = topSheenAlpha),
                0.32f to rustRefraction.copy(alpha = midSheenAlpha * 1.4f),
                0.62f to Color.Transparent,
                1f to accentTint.copy(alpha = bottomAccentAlpha),
                start = Offset.Zero,
                end = diagEnd,
            )

        val rimTopAlpha = if (isDark) 0.48f else 0.84f
        val rimMidAlpha = if (isDark) 0.12f else 0.24f
        val rimBottomAlpha = if (isDark) 0.30f else 0.38f

        val rimBrush =
            Brush.linearGradient(
                0f to highlightColor.copy(alpha = rimTopAlpha),
                0.45f to rustRefraction.copy(alpha = rimMidAlpha),
                1f to accentTint.copy(alpha = rimBottomAlpha),
                start = Offset.Zero,
                end = diagEnd,
            )

        val strokeStyle = Stroke(width = strokePx)

        onDrawWithContent {
            if (backdrop != null && blurEffect != null && regionLayer != null) {
                drawBlurredRegionWithLayer(
                    backdrop = backdrop,
                    regionLayer = regionLayer,
                    elementRootOffset = rootOffset,
                    blurEffect = blurEffect,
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
 * + refractive bevel rim.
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
    val blurEffect = remember(blurRadiusPx) { if (blurRadiusPx > 0.5f) BlurEffect(blurRadiusPx, blurRadiusPx, TileMode.Clamp) else null }
    val regionLayer = if (backdrop != null && blurEffect != null) rememberManagedGraphicsLayer() else null
    var rootOffset by remember(backdrop) { mutableStateOf(Offset.Zero) }
    val tracked =
        if (backdrop != null && blurEffect != null) {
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

        val topSheenAlpha = (if (isDark) 0.12f else 0.22f) * sheenIntensity
        val midSheenAlpha = (if (isDark) 0.02f else 0.06f) * sheenIntensity
        val bottomAccentAlpha = (if (isDark) 0.08f else 0.10f) * sheenIntensity

        val sheenBrush =
            Brush.linearGradient(
                0f to Color.White.copy(alpha = topSheenAlpha),
                0.46f to Color.White.copy(alpha = midSheenAlpha),
                1f to accentTint.copy(alpha = bottomAccentAlpha),
                start = Offset.Zero,
                end = diagEnd,
            )

        val rimTopAlpha = if (isDark) 0.34f else 0.72f
        val rimMidAlpha = if (isDark) 0.08f else 0.18f
        val rimBottomAlpha = if (isDark) 0.22f else 0.28f

        val rimBrush =
            Brush.linearGradient(
                0f to Color.White.copy(alpha = rimTopAlpha),
                0.5f to if (isDark) Color.White.copy(alpha = rimMidAlpha) else Color.Black.copy(alpha = 0.08f),
                1f to if (isDark) accentTint.copy(alpha = rimBottomAlpha) else Color.Black.copy(alpha = 0.12f),
                start = Offset.Zero,
                end = diagEnd,
            )

        val strokeStyle = Stroke(width = strokePx)

        onDrawWithContent {
            if (backdrop != null && blurEffect != null && regionLayer != null) {
                drawBlurredRegionWithLayer(
                    backdrop = backdrop,
                    regionLayer = regionLayer,
                    elementRootOffset = rootOffset,
                    blurEffect = blurEffect,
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
