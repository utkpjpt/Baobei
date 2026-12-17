/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.metrolist.android.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.captionBar
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import com.metrolist.shared.settings.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.metrolist.shared.ui.components.LiquidGlassDefaults
import com.metrolist.shared.ui.components.LiquidGlassSurfaceBox
import com.metrolist.shared.ui.components.gridMeshOverlay
import com.metrolist.shared.ui.components.liquidGlassBackground
import com.metrolist.shared.ui.components.matrix3dTactileTile
import com.metrolist.shared.ui.components.nothingSolidTileReflection
import com.metrolist.shared.ui.haptics.HapticEvent
import com.metrolist.shared.ui.haptics.rememberMetrolistHaptics

private val FloatingBarElementSize = 48.dp
private val FloatingBarElementShadow = 4.dp

/** Modifier that makes any 48dp action (such as the account button) look like a floating circle. */
@Composable
fun Modifier.floatingBarCircle(): Modifier {
    val nothingUi = Settings.shared.nothingUiEnabled
    val shape = if (nothingUi) RoundedCornerShape(8.dp) else CircleShape
    val glassBlurActive = LiquidGlassDefaults.isBackdropBlurActive()
    return this
        .size(if (nothingUi) 40.dp else FloatingBarElementSize)
        .then(if (nothingUi || glassBlurActive) Modifier else Modifier.shadow(FloatingBarElementShadow, shape))
        .then(
            if (nothingUi) {
                Modifier
                    .matrix3dTactileTile(pressedScale = 0.94f)
                    .background(LiquidGlassDefaults.barContainerColor(), shape)
                    .gridMeshOverlay(shape = shape, baseSpacing = 12.dp)
                    .nothingSolidTileReflection(shape = shape, includeDotMesh = false)
            } else {
                Modifier.liquidGlassBackground(
                    shape = shape,
                    baseColor = LiquidGlassDefaults.barContainerColor(),
                )
            },
        )
}

/**
 * Icon button used by the top bar. Renders as a plain [IconButton] in the classic top bar,
 * and inside the combined bar in Nothing/monochrome mode.
 */
@Composable
fun TopBarIconButton(
    onClick: () -> Unit,
    floating: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val haptics = rememberMetrolistHaptics()
    val nothingUi = Settings.shared.nothingUiEnabled
    if (floating && !nothingUi) {
        val shape = CircleShape
        val glassBlurActive = LiquidGlassDefaults.isBackdropBlurActive()
        Surface(
            onClick = {
                haptics.perform(HapticEvent.PRESS)
                onClick()
            },
            modifier =
                modifier
                    .size(FloatingBarElementSize)
                    .then(if (glassBlurActive) Modifier else Modifier.shadow(FloatingBarElementShadow, shape)),
            shape = shape,
            color = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            shadowElevation = 0.dp,
        ) {
            LiquidGlassSurfaceBox(
                shape = shape,
                tintColor = LiquidGlassDefaults.barContainerColor(),
                modifier = Modifier.fillMaxSize(),
            ) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    content()
                }
            }
        }
    } else {
        IconButton(
            onClick = {
                haptics.perform(HapticEvent.PRESS)
                onClick()
            },
            modifier = if (nothingUi && floating) modifier.size(40.dp) else modifier,
            shapes = IconButtonDefaults.shapes(),
            content = content,
        )
    }
}

/**
 * Top bar: unified single squarish translucent bar in Nothing/monochrome mode,
 * or floating title pill + circular action buttons otherwise.
 */
@Composable
fun FloatingTopAppBar(
    title: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: @Composable () -> Unit = {},
    actions: @Composable RowScope.() -> Unit,
) {
    val nothingUi = Settings.shared.nothingUiEnabled
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .windowInsetsPadding(TopAppBarDefaults.windowInsets.exclude(WindowInsets.captionBar))
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val barShape = if (nothingUi) RoundedCornerShape(8.dp) else CircleShape
        Surface(
            modifier =
                Modifier
                    .weight(1f)
                    .height(if (nothingUi) 52.dp else FloatingBarElementSize)
                    .then(
                        if (nothingUi) {
                            Modifier.matrix3dTactileTile(pressedScale = 0.99f, pressedTiltX = -1.5f)
                        } else {
                            Modifier
                        },
                    ),
            shape = barShape,
            color = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onSurface,
            shadowElevation = if (nothingUi || LiquidGlassDefaults.isBackdropBlurActive()) 0.dp else FloatingBarElementShadow,
        ) {
            LiquidGlassSurfaceBox(
                shape = barShape,
                tintColor = LiquidGlassDefaults.barContainerColor(),
                modifier = Modifier.fillMaxSize(),
            ) {
                Row(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .padding(start = 18.dp, end = if (nothingUi) 8.dp else 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    title()
                    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurfaceVariant) {
                        Row(modifier = Modifier.weight(1f, fill = true).padding(start = 8.dp)) { subtitle() }
                    }
                    if (nothingUi) {
                        actions()
                    }
                }
            }
        }
        if (!nothingUi) {
            actions()
        }
    }
}
