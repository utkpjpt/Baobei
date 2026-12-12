package com.metrolist.shared.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.OverscrollEffect
import androidx.compose.foundation.OverscrollFactory
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.PointerInputModifierNode
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastCoerceAtMost
import androidx.compose.ui.util.lerp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.tanh

/** UIKit rubber band constant ported from MELORA. */
private const val RUBBER_BAND_CONSTANT = 0.55f
private const val FALLBACK_CONTAINER_PX = 2000f
private const val FLING_BOUNCE_SCALE = 1f
private const val MAX_BOUNCE_VELOCITY = 10_000f
private const val BOUNCE_SPRING_STIFFNESS = 247f
private const val HIGH_VELOCITY_THRESHOLD = 5_000f
private const val HIGH_VELOCITY_BOUNCE_STIFFNESS = 130f

internal fun iosRubberBand(
    rawDistance: Float,
    containerPx: Float,
): Float {
    val dim = if (containerPx > 0f) containerPx else FALLBACK_CONTAINER_PX
    val d = abs(rawDistance)
    val banded = (1f - 1f / (d * RUBBER_BAND_CONSTANT / dim + 1f)) * dim / RUBBER_BAND_CONSTANT
    return banded * sign(rawDistance)
}

/**
 * App-wide UIKit-style rubber-band overscroll effect ported from MELORA.
 */
class IosOverscrollEffect : OverscrollEffect {
    private val rawPullX = mutableFloatStateOf(0f)
    private val rawPullY = mutableFloatStateOf(0f)
    private val returnPullX = mutableFloatStateOf(0f)
    private val returnPullY = mutableFloatStateOf(0f)

    private var containerWidthPx = 0f
    private var containerHeightPx = 0f

    private var gestureGeneration = 0L
    private var reboundGeneration = 0L
    private var reboundJob: Job? = null

    private val drawOffsetX: Float
        get() = iosRubberBand(rawPullX.floatValue + returnPullX.floatValue, containerWidthPx)

    private val drawOffsetY: Float
        get() = iosRubberBand(rawPullY.floatValue + returnPullY.floatValue, containerHeightPx)

    override val isInProgress: Boolean
        get() = rawPullX.floatValue != 0f || rawPullY.floatValue != 0f

    override fun applyToScroll(
        delta: Offset,
        source: NestedScrollSource,
        performScroll: (Offset) -> Offset,
    ): Offset {
        if (source == NestedScrollSource.UserInput) {
            gestureGeneration++
            resumeReturnIfNeeded()
        }
        val payDownX = payDown(rawPullX, delta.x)
        val payDownY = payDown(rawPullY, delta.y)

        val remaining = Offset(delta.x - payDownX, delta.y - payDownY)
        val consumedByScroll = performScroll(remaining)
        val leftover = remaining - consumedByScroll

        var stretchX = 0f
        var stretchY = 0f
        if (source == NestedScrollSource.UserInput) {
            if (leftover.x != 0f) {
                rawPullX.floatValue += leftover.x
                stretchX = leftover.x
            }
            if (leftover.y != 0f) {
                rawPullY.floatValue += leftover.y
                stretchY = leftover.y
            }
        }

        return Offset(
            consumedByScroll.x + payDownX + stretchX,
            consumedByScroll.y + payDownY + stretchY,
        )
    }

    private fun payDown(
        pull: MutableFloatState,
        delta: Float,
    ): Float {
        val current = pull.floatValue
        if (current == 0f || delta == 0f || sign(delta) == sign(current)) return 0f
        val target = current + delta
        val settled = if (sign(target) != sign(current)) 0f else target
        pull.floatValue = settled
        return settled - current
    }

    override suspend fun applyToFling(
        velocity: Velocity,
        performFling: suspend (Velocity) -> Velocity,
    ) {
        val releasedGesture = gestureGeneration
        val consumed = performFling(velocity)
        if (releasedGesture != gestureGeneration || !overscrollNode.isAttached) return
        val leftoverX = velocity.x - consumed.x
        val leftoverY = velocity.y - consumed.y
        if (rawPullX.floatValue == 0f &&
            rawPullY.floatValue == 0f &&
            returnPullX.floatValue == 0f &&
            returnPullY.floatValue == 0f &&
            leftoverX == 0f &&
            leftoverY == 0f
        ) {
            return
        }
        startRebound(leftoverX, leftoverY)
    }

    private fun startRebound(
        velocityX: Float,
        velocityY: Float,
    ) {
        if (!overscrollNode.isAttached) return
        cancelRebound()
        releaseActivePull()
        val rebound = reboundGeneration
        reboundJob =
            overscrollNode.coroutineScope.launch {
                try {
                    coroutineScope {
                        launch { settleAxis(returnPullX, velocityX) }
                        launch { settleAxis(returnPullY, velocityY) }
                    }
                } finally {
                    if (rebound == reboundGeneration) {
                        returnPullX.floatValue = 0f
                        returnPullY.floatValue = 0f
                        reboundJob = null
                    }
                }
            }
    }

    private fun cancelRebound() {
        reboundGeneration++
        reboundJob?.cancel()
        reboundJob = null
    }

    private fun releaseActivePull() {
        returnPullX.floatValue += rawPullX.floatValue
        returnPullY.floatValue += rawPullY.floatValue
        rawPullX.floatValue = 0f
        rawPullY.floatValue = 0f
    }

    private fun pauseReturnForTouch() {
        gestureGeneration++
        cancelRebound()
        releaseActivePull()
    }

    private fun resumeReturnIfNeeded() {
        if (reboundJob == null && (returnPullX.floatValue != 0f || returnPullY.floatValue != 0f)) {
            startRebound(0f, 0f)
        }
    }

    private fun finishTouch() {
        if (rawPullX.floatValue == 0f && rawPullY.floatValue == 0f) {
            resumeReturnIfNeeded()
        }
    }

    private fun reset() {
        gestureGeneration++
        cancelRebound()
        rawPullX.floatValue = 0f
        rawPullY.floatValue = 0f
        returnPullX.floatValue = 0f
        returnPullY.floatValue = 0f
    }

    private suspend fun settleAxis(
        pull: MutableFloatState,
        leftoverVelocity: Float,
    ) {
        if (pull.floatValue == 0f && leftoverVelocity == 0f) return
        val seedVelocity = (leftoverVelocity * FLING_BOUNCE_SCALE).coerceIn(-MAX_BOUNCE_VELOCITY, MAX_BOUNCE_VELOCITY)
        val stiffness = if (abs(seedVelocity) > HIGH_VELOCITY_THRESHOLD) HIGH_VELOCITY_BOUNCE_STIFFNESS else BOUNCE_SPRING_STIFFNESS
        animate(
            initialValue = pull.floatValue,
            targetValue = 0f,
            initialVelocity = seedVelocity,
            animationSpec =
                spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = stiffness,
                ),
        ) { value, _ -> pull.floatValue = value }
    }

    private val overscrollNode =
        IosOverscrollNode(
            offsetX = { drawOffsetX },
            offsetY = { drawOffsetY },
            onMeasured = { width, height ->
                containerWidthPx = width
                containerHeightPx = height
            },
            onTouchDown = ::pauseReturnForTouch,
            onTouchUp = ::finishTouch,
            onReset = ::reset,
        )

    override val node: DelegatableNode = overscrollNode
}

private class IosOverscrollNode(
    private val offsetX: () -> Float,
    private val offsetY: () -> Float,
    private val onMeasured: (width: Float, height: Float) -> Unit,
    private val onTouchDown: () -> Unit,
    private val onTouchUp: () -> Unit,
    private val onReset: () -> Unit,
) : Modifier.Node(),
    LayoutModifierNode,
    PointerInputModifierNode {
    override fun onPointerEvent(
        pointerEvent: PointerEvent,
        pass: PointerEventPass,
        bounds: IntSize,
    ) {
        if (pass != PointerEventPass.Initial) return
        if (
            pointerEvent.changes.none { it.previousPressed } &&
            pointerEvent.changes.any { it.changedToDownIgnoreConsumed() }
        ) {
            onTouchDown()
        } else if (
            pointerEvent.changes.none { it.pressed } &&
            pointerEvent.changes.any { it.previousPressed }
        ) {
            onTouchUp()
        }
    }

    override fun onCancelPointerInput() = onReset()

    override fun onDetach() = onReset()

    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints,
    ): MeasureResult {
        val placeable = measurable.measure(constraints)
        onMeasured(
            (if (constraints.hasBoundedWidth) constraints.maxWidth else placeable.width).toFloat(),
            (if (constraints.hasBoundedHeight) constraints.maxHeight else placeable.height).toFloat(),
        )
        return layout(placeable.width, placeable.height) {
            placeable.placeWithLayer(0, 0) {
                translationX = offsetX()
                translationY = offsetY()
            }
        }
    }
}

private class IosOverscrollFactory(
    private val density: Density,
    private val scope: CoroutineScope,
) : OverscrollFactory {
    override fun createOverscrollEffect(): OverscrollEffect = IosOverscrollEffect()

    override fun equals(other: Any?): Boolean =
        other is IosOverscrollFactory && other.density == density && other.scope === scope

    override fun hashCode(): Int = 31 * density.hashCode() + scope.hashCode()
}

@Composable
fun rememberIosOverscrollFactory(): OverscrollFactory {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    return remember(density, scope) { IosOverscrollFactory(density, scope) }
}

private class EdgeAwareFlingBehavior(
    private val state: ScrollableState,
    private val delegate: FlingBehavior,
) : FlingBehavior {
    override suspend fun ScrollScope.performFling(initialVelocity: Float): Float {
        val atEdge = if (initialVelocity < 0f) !state.canScrollForward else !state.canScrollBackward
        if (atEdge) return initialVelocity
        return with(delegate) { performFling(initialVelocity) }
    }
}

@Composable
fun rememberEdgeAwareFlingBehavior(
    state: ScrollableState,
    snap: FlingBehavior,
): FlingBehavior = remember(state, snap) { EdgeAwareFlingBehavior(state, snap) }

/**
 * Press-driven elastic stretch + luminous touch spot ported from MELORA's InteractiveHighlight.
 */
class ElasticInteractiveHighlight(
    private val animationScope: CoroutineScope,
    private val radiusScale: Float = 1.5f,
    private val sheenAlpha: Float = 0.08f,
    private val spotAlpha: Float = 0.14f,
) {
    private val pressProgressAnimationSpec = spring(0.5f, 300f, 0.001f)
    private val positionAnimationSpec = spring(0.5f, 300f, Offset.VisibilityThreshold)
    private val pressProgressAnimation = Animatable(0f, 0.001f)
    private val positionAnimation = Animatable(Offset.Zero, Offset.VectorConverter, Offset.VisibilityThreshold)
    private var startPosition = Offset.Zero

    val pressProgress: Float get() = pressProgressAnimation.value
    val offset: Offset get() = positionAnimation.value - startPosition

    val drawModifier: Modifier =
        Modifier.drawWithContent {
            val progress = pressProgressAnimation.value
            if (progress > 0f) {
                drawRect(
                    color = Color.White.copy(alpha = sheenAlpha * progress),
                    blendMode = BlendMode.Plus,
                )
                val pos = positionAnimation.value
                val radius = (size.minDimension * radiusScale).coerceAtLeast(1f)
                val center = Offset(pos.x.coerceIn(0f, size.width), pos.y.coerceIn(0f, size.height))
                val spotColor = Color.White.copy(alpha = spotAlpha * progress)
                drawRect(
                    brush =
                        Brush.radialGradient(
                            colorStops =
                                arrayOf(
                                    0.0f to spotColor,
                                    0.5f to spotColor,
                                    1.0f to Color.White.copy(alpha = 0f),
                                ),
                            center = center,
                            radius = radius,
                        ),
                    blendMode = BlendMode.Plus,
                )
            }
            drawContent()
        }

    val gestureModifier: Modifier =
        Modifier.pointerInput(animationScope) {
            awaitPointerEventScope {
                while (true) {
                    val down = awaitPointerEvent(PointerEventPass.Initial)
                    val firstDown = down.changes.firstOrNull { it.changedToDownIgnoreConsumed() } ?: continue
                    startPosition = firstDown.position
                    animationScope.launch {
                        launch { pressProgressAnimation.animateTo(1f, pressProgressAnimationSpec) }
                        launch { positionAnimation.snapTo(firstDown.position) }
                    }
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val active = event.changes.firstOrNull { it.id == firstDown.id }
                        if (active == null || !active.pressed) {
                            animationScope.launch {
                                launch { pressProgressAnimation.animateTo(0f, pressProgressAnimationSpec) }
                                launch { positionAnimation.animateTo(startPosition, positionAnimationSpec) }
                            }
                            break
                        } else {
                            val currentPos = active.position
                            animationScope.launch { positionAnimation.snapTo(currentPos) }
                        }
                    }
                }
            }
        }
}

@Composable
fun rememberElasticStretch(): ElasticInteractiveHighlight {
    val animationScope = rememberCoroutineScope()
    return remember(animationScope) { ElasticInteractiveHighlight(animationScope) }
}

fun elasticStretchLayerBlock(
    highlight: ElasticInteractiveHighlight,
    magnitude: Float = 1f,
): GraphicsLayerScope.() -> Unit =
    {
        val width = size.width
        val height = size.height
        val safeHeight = height.coerceAtLeast(1f)
        val safeWidth = width.coerceAtLeast(1f)
        val progress = highlight.pressProgress
        val scale = lerp(1f, 1f + magnitude * 4f.dp.toPx() / safeHeight, progress)
        val maxOffset = size.minDimension.coerceAtLeast(1f)
        val offset = highlight.offset
        translationX = magnitude * maxOffset * tanh(0.05f * offset.x / maxOffset)
        translationY = magnitude * maxOffset * tanh(0.05f * offset.y / maxOffset)
        val maxDragScale = magnitude * 4f.dp.toPx() / safeHeight
        val angle = atan2(offset.y, offset.x)
        scaleX = scale + maxDragScale * abs(cos(angle) * offset.x / size.maxDimension.coerceAtLeast(1f)) * (safeWidth / safeHeight).fastCoerceAtMost(1f)
        scaleY = scale + maxDragScale * abs(sin(angle) * offset.y / size.maxDimension.coerceAtLeast(1f)) * (safeHeight / safeWidth).fastCoerceAtMost(1f)
    }

@Composable
fun Modifier.iosBouncePress(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.94f,
): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec =
            spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMediumLow,
            ),
        label = "iosBouncePress",
    )
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}
