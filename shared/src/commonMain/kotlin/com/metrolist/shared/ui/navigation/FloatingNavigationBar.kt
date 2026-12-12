@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.metrolist.shared.ui.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ShortNavigationBarDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.ui.components.LiquidGlassDefaults
import com.metrolist.shared.ui.components.LiquidGlassSurfaceBox
import com.metrolist.shared.ui.components.elasticStretchLayerBlock
import com.metrolist.shared.ui.components.focusOutline
import com.metrolist.shared.ui.components.iosBouncePress
import com.metrolist.shared.ui.components.rememberElasticStretch
import com.metrolist.shared.ui.utils.gooeyMelt

val LocalFloatingNavBar = compositionLocalOf { false }

private val FloatingBarHeight = 64.dp
private val FloatingItemHeight = 48.dp
private val FloatingBarShadow = 6.dp
internal val VerticalFloatingNavWidth = 68.dp
val VerticalFloatingNavReservedWidth = 82.dp

@Composable
internal fun <T> VerticalFloatingNavigation(
    items: List<AdaptiveNavigationItem<T>>,
    selectedKey: T?,
    onSelect: (T) -> Unit,
    navigationVisible: Boolean,
    separateKey: T?,
    itemModifier: @Composable (T) -> Modifier,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val meltBlurPx = with(density) { 10.dp.toPx() }
    val meltPulse = remember { Animatable(0f) }
    LaunchedEffect(selectedKey, navigationVisible) {
        if (Settings.shared.navBarMeltTransition) {
            meltPulse.snapTo(0f)
            meltPulse.animateTo(1f, tween(130, easing = FastOutSlowInEasing))
            meltPulse.animateTo(0f, tween(210, easing = FastOutSlowInEasing))
        } else {
            meltPulse.snapTo(0f)
        }
    }

    AnimatedVisibility(
        visible = navigationVisible,
        modifier = modifier,
        enter =
            fadeIn(tween(220)) +
                expandHorizontally(
                    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
                    expandFrom = Alignment.Start,
                ),
        exit =
            fadeOut(tween(160)) +
                shrinkHorizontally(
                    animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
                    shrinkTowards = Alignment.Start,
                ),
    ) {
        VerticalFloatingNavigationRail(
            items = items,
            selectedKey = selectedKey,
            onSelect = onSelect,
            separateKey = separateKey,
            itemModifier = itemModifier,
            meltRadiusProvider = { if (Settings.shared.navBarMeltTransition) meltBlurPx * meltPulse.value else 0f },
        )
    }
}

@Composable
private fun <T> VerticalFloatingNavigationRail(
    items: List<AdaptiveNavigationItem<T>>,
    selectedKey: T?,
    onSelect: (T) -> Unit,
    separateKey: T?,
    itemModifier: @Composable (T) -> Modifier,
    meltRadiusProvider: () -> Float,
    modifier: Modifier = Modifier,
) {
    val pillItems = items.filter { it.key != separateKey }
    val separateItem = items.firstOrNull { it.key == separateKey }
    val glassShape = RoundedCornerShape(30.dp)

    Column(
        modifier =
            modifier
                .fillMaxHeight()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(start = 10.dp, end = 4.dp, top = 12.dp, bottom = 12.dp)
                .gooeyMelt(meltRadiusProvider),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Surface(
            modifier = Modifier.width(VerticalFloatingNavWidth).wrapContentHeight(),
            shape = glassShape,
            color = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onSurface,
            shadowElevation = if (LiquidGlassDefaults.isBackdropBlurActive()) 0.dp else FloatingBarShadow,
        ) {
            LiquidGlassSurfaceBox(
                shape = glassShape,
                tintColor = LiquidGlassDefaults.barContainerColor(),
                modifier = Modifier.width(VerticalFloatingNavWidth).wrapContentHeight(),
            ) {
                Column(
                    modifier = Modifier.width(VerticalFloatingNavWidth).padding(vertical = 8.dp, horizontal = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    pillItems.forEach { item ->
                        VerticalFloatingNavigationItem(
                            item = item,
                            selected = item.key == selectedKey,
                            onClick = { onSelect(item.key) },
                            modifier = itemModifier(item.key),
                        )
                    }
                }
            }
        }

        if (separateItem != null) {
            val selected = separateItem.key == selectedKey
            val elastic = rememberElasticStretch()
            val interactionSource = remember { MutableInteractionSource() }
            val container by animateColorAsState(
                targetValue =
                    if (selected) {
                        LiquidGlassDefaults.indicatorContainerColor()
                    } else {
                        LiquidGlassDefaults.barContainerColor()
                    },
                animationSpec = tween(240, easing = FastOutSlowInEasing),
                label = "verticalSearchContainer",
            )
            val content by animateColorAsState(
                targetValue = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                animationSpec = tween(240, easing = FastOutSlowInEasing),
                label = "verticalSearchContent",
            )
            Surface(
                onClick = { onSelect(separateItem.key) },
                interactionSource = interactionSource,
                modifier =
                    Modifier
                        .size(56.dp)
                        .graphicsLayer(elasticStretchLayerBlock(elastic))
                        .iosBouncePress(interactionSource, pressedScale = 0.90f)
                        .then(elastic.gestureModifier)
                        .then(itemModifier(separateItem.key)),
                shape = CircleShape,
                color = Color.Transparent,
                contentColor = content,
                shadowElevation = if (LiquidGlassDefaults.isBackdropBlurActive()) 0.dp else FloatingBarShadow,
            ) {
                LiquidGlassSurfaceBox(
                    shape = CircleShape,
                    tintColor = container,
                    accentTint = if (selected) MaterialTheme.colorScheme.primary else Color.White,
                    modifier = Modifier.fillMaxSize().then(elastic.drawModifier),
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        Icon(
                            imageVector = if (selected) separateItem.selectedIcon else separateItem.icon,
                            contentDescription = separateItem.label,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun <T> VerticalFloatingNavigationItem(
    item: AdaptiveNavigationItem<T>,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val elastic = rememberElasticStretch()
    val indicator by animateColorAsState(
        targetValue = if (selected) LiquidGlassDefaults.indicatorContainerColor() else Color.Transparent,
        animationSpec = tween(240, easing = FastOutSlowInEasing),
        label = "verticalItemIndicator",
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = tween(240, easing = FastOutSlowInEasing),
        label = "verticalItemContent",
    )
    Column(
        modifier =
            modifier
                .width(56.dp)
                .graphicsLayer(elasticStretchLayerBlock(elastic, magnitude = 0.85f))
                .iosBouncePress(interactionSource, pressedScale = 0.90f)
                .clip(RoundedCornerShape(20.dp))
                .background(indicator)
                .focusOutline(RoundedCornerShape(20.dp))
                .then(elastic.drawModifier)
                .then(elastic.gestureModifier)
                .selectable(
                    selected = selected,
                    onClick = onClick,
                    role = Role.Tab,
                    interactionSource = interactionSource,
                    indication = ripple(),
                ).padding(vertical = 10.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
    ) {
        Icon(
            imageVector = if (selected) item.selectedIcon else item.icon,
            contentDescription = item.label,
            tint = contentColor,
            modifier = Modifier.size(22.dp),
        )
        Text(
            text = item.label,
            color = contentColor,
            fontSize = 10.sp,
            lineHeight = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun <T> FloatingNavigation(
    items: List<AdaptiveNavigationItem<T>>,
    selectedKey: T?,
    onSelect: (T) -> Unit,
    navigationVisible: Boolean,
    separateKey: T?,
    itemModifier: @Composable (T) -> Modifier,
    onBarHeightChanged: (Dp) -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val meltBlurPx = with(density) { 10.dp.toPx() }
    val meltPulse = remember { Animatable(0f) }
    LaunchedEffect(selectedKey, navigationVisible) {
        if (Settings.shared.navBarMeltTransition) {
            meltPulse.snapTo(0f)
            meltPulse.animateTo(1f, tween(130, easing = FastOutSlowInEasing))
            meltPulse.animateTo(0f, tween(210, easing = FastOutSlowInEasing))
        } else {
            meltPulse.snapTo(0f)
        }
    }
    AnimatedVisibility(
        visible = navigationVisible,
        modifier = modifier.gooeyMelt { if (Settings.shared.navBarMeltTransition) meltBlurPx * meltPulse.value else 0f },
        enter =
            expandVertically(
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
                expandFrom = Alignment.Bottom,
            ),
        exit =
            shrinkVertically(
                animationSpec = spring(dampingRatio = 0.9f, stiffness = 700f),
                shrinkTowards = Alignment.Bottom,
            ),
    ) {
        FloatingNavigationBar(
            items = items,
            selectedKey = selectedKey,
            onSelect = onSelect,
            separateKey = separateKey,
            itemModifier = itemModifier,
            modifier =
                Modifier.onSizeChanged { size ->
                    onBarHeightChanged(with(density) { size.height.toDp() })
                },
        )
    }
}

@Composable
private fun <T> FloatingNavigationBar(
    items: List<AdaptiveNavigationItem<T>>,
    selectedKey: T?,
    onSelect: (T) -> Unit,
    separateKey: T?,
    itemModifier: @Composable (T) -> Modifier,
    modifier: Modifier = Modifier,
) {
    val pillItems = items.filter { it.key != separateKey }
    val separateItem = items.firstOrNull { it.key == separateKey }

    Row(
        modifier =
            modifier
                .wrapContentWidth()
                .windowInsetsPadding(ShortNavigationBarDefaults.windowInsets)
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            modifier =
                Modifier
                    .wrapContentWidth()
                    .height(FloatingBarHeight),
            shape = CircleShape,
            color = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onSurface,
            shadowElevation = if (LiquidGlassDefaults.isBackdropBlurActive()) 0.dp else FloatingBarShadow,
        ) {
            LiquidGlassSurfaceBox(
                shape = CircleShape,
                tintColor = LiquidGlassDefaults.barContainerColor(),
                modifier = Modifier.wrapContentWidth().height(FloatingBarHeight),
            ) {
                Row(
                    modifier = Modifier.wrapContentWidth().align(Alignment.Center).padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    pillItems.forEach { item ->
                        FloatingNavigationItem(
                            item = item,
                            selected = item.key == selectedKey,
                            onClick = { onSelect(item.key) },
                            modifier = itemModifier(item.key),
                        )
                    }
                }
            }
        }

        if (separateItem != null) {
            val selected = separateItem.key == selectedKey
            val container by animateColorAsState(
                if (selected) {
                    LiquidGlassDefaults.indicatorContainerColor()
                } else {
                    LiquidGlassDefaults.barContainerColor()
                },
                label = "floatingSearchContainer",
            )
            val content by animateColorAsState(
                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                label = "floatingSearchContent",
            )
            Surface(
                onClick = { onSelect(separateItem.key) },
                modifier =
                    Modifier
                        .size(FloatingBarHeight)
                        .then(itemModifier(separateItem.key)),
                shape = CircleShape,
                color = Color.Transparent,
                contentColor = content,
                shadowElevation = if (LiquidGlassDefaults.isBackdropBlurActive()) 0.dp else FloatingBarShadow,
            ) {
                LiquidGlassSurfaceBox(
                    shape = CircleShape,
                    tintColor = container,
                    accentTint = if (selected) MaterialTheme.colorScheme.primary else Color.White,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        Icon(
                            imageVector = if (selected) separateItem.selectedIcon else separateItem.icon,
                            contentDescription = separateItem.label,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun <T> FloatingNavigationItem(
    item: AdaptiveNavigationItem<T>,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val indicator by animateColorAsState(
        if (selected) LiquidGlassDefaults.indicatorContainerColor() else Color.Transparent,
        label = "floatingItemIndicator",
    )
    val contentColor by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        label = "floatingItemContent",
    )
    Row(
        modifier =
            modifier
                .height(FloatingItemHeight)
                .clip(CircleShape)
                .background(indicator)
                .focusOutline(CircleShape)
                .selectable(
                    selected = selected,
                    onClick = onClick,
                    role = Role.Tab,
                    interactionSource = remember { MutableInteractionSource() },
                    indication = ripple(),
                ).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        AnimatedVisibility(
            visible = selected,
            enter = fadeIn() + expandHorizontally(spring(dampingRatio = 0.9f, stiffness = 700f)),
            exit = fadeOut() + shrinkHorizontally(spring(dampingRatio = 0.9f, stiffness = 700f)),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(imageVector = item.selectedIcon, contentDescription = null, tint = contentColor)
                Spacer(Modifier.width(8.dp))
            }
        }
        Text(
            text = item.label,
            color = contentColor,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
