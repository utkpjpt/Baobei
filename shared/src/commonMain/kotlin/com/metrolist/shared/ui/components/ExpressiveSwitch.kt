/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.shared.ui.components

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.metrolist.shared.ui.haptics.HapticEvent
import com.metrolist.shared.ui.haptics.rememberMetrolistHaptics
import com.metrolist.shared.ui.icons.MetrolistIcons

@Composable
fun ExpressiveSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val haptics = rememberMetrolistHaptics()
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val colors =
        if (isDark) {
            SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = NothingRedAccent,
                checkedBorderColor = NothingRedAccent,
                checkedIconColor = NothingRedAccent,
                uncheckedThumbColor = Color(0xFFE8EAEE),
                uncheckedTrackColor = Color(0xFF3A3D45),
                uncheckedBorderColor = Color(0xFF727782),
                uncheckedIconColor = Color(0xFF1A1C20),
                disabledCheckedThumbColor = Color.White.copy(alpha = 0.6f),
                disabledCheckedTrackColor = NothingRedAccent.copy(alpha = 0.4f),
                disabledUncheckedThumbColor = Color(0xFF9EA2AC),
                disabledUncheckedTrackColor = Color(0xFF282B31),
            )
        } else {
            SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = NothingRedAccent,
                checkedBorderColor = NothingRedAccent,
                checkedIconColor = NothingRedAccent,
                uncheckedThumbColor = Color(0xFF2C2F36),
                uncheckedTrackColor = Color(0xFFC8CCD6),
                uncheckedBorderColor = Color(0xFF6B707C),
                uncheckedIconColor = Color.White,
                disabledCheckedThumbColor = Color.White.copy(alpha = 0.7f),
                disabledCheckedTrackColor = NothingRedAccent.copy(alpha = 0.45f),
                disabledUncheckedThumbColor = Color(0xFF8C909B),
                disabledUncheckedTrackColor = Color(0xFFDCDFE6),
            )
        }
    Switch(
        checked = checked,
        onCheckedChange =
            onCheckedChange?.let { onChange ->
                { value ->
                    haptics.toggle(value)
                    onChange(value)
                }
            },
        modifier = modifier,
        enabled = enabled,
        colors = colors,
        thumbContent = {
            if (checked) {
                Icon(
                    imageVector = MetrolistIcons.Filled.Check,
                    contentDescription = null,
                    modifier = Modifier.size(SwitchDefaults.IconSize),
                )
            } else {
                Icon(
                    imageVector = MetrolistIcons.Filled.Close,
                    contentDescription = null,
                    modifier = Modifier.size(SwitchDefaults.IconSize),
                )
            }
        },
    )
}
