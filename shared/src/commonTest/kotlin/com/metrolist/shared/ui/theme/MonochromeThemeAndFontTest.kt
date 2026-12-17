package com.metrolist.shared.ui.theme

import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.metrolist.shared.settings.FontOption
import com.metrolist.shared.settings.Settings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class MonochromeThemeAndFontTest {
    @Test
    fun defaultFontOptionIsSfPro() {
        assertEquals(FontOption.SF_PRO, Settings.shared.defaultValue(Settings.shared::appFont))
        assertTrue(FontOption.SF_PRO in FontOption.entries)
    }

    @Test
    fun lightMonochromePaletteUsesLightGreyInsteadOfWhite() {
        val lightScheme = lightColorScheme().withNothingMonochromePalette(isDark = false)
        assertNotEquals(Color.White, lightScheme.background)
        assertNotEquals(Color.White, lightScheme.surface)
        assertNotEquals(Color.White, lightScheme.surfaceContainerLowest)
        assertTrue(lightScheme.background.luminance() in 0.65f..0.85f)
        assertTrue(lightScheme.surface.luminance() in 0.65f..0.85f)
        assertTrue(lightScheme.surfaceContainer.luminance() in 0.60f..0.85f)
    }

    @Test
    fun darkMonochromePaletteKeepsPureMonochromeBase() {
        val darkScheme = lightColorScheme().withNothingMonochromePalette(isDark = true)
        assertEquals(Color(0xFF000000), darkScheme.background)
        assertEquals(Color(0xFF000000), darkScheme.surface)
        assertEquals(Color(0xFFEA1537), darkScheme.secondary)
    }
}
