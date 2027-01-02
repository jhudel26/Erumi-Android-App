package com.erumi.nativeapp

import androidx.compose.ui.graphics.Color
import com.erumi.nativeapp.core.common.Constants
import com.erumi.nativeapp.ui.theme.AppThemePreset
import com.erumi.nativeapp.ui.theme.ThemeMode
import com.erumi.nativeapp.ui.theme.resolveIsDark
import com.erumi.nativeapp.ui.theme.resolvePalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

class ThemeSystemTest {

    @Test
    fun `legacy theme names map cleanly to new presets`() {
        assertEquals(AppThemePreset.MIDNIGHT_TEAL, AppThemePreset.fromKey(Constants.THEME_DARK_CINEMA))
        assertEquals(AppThemePreset.MONOCHROME, AppThemePreset.fromKey(Constants.THEME_OLED_BLACK))
        assertEquals(AppThemePreset.MONOCHROME, AppThemePreset.fromKey(Constants.THEME_MONOCHROME))
        assertEquals(AppThemePreset.MIDNIGHT_TEAL, AppThemePreset.fromKey(Constants.THEME_MIDNIGHT_TEAL))
        assertEquals(AppThemePreset.ARCTIC_LIGHT, AppThemePreset.fromKey(Constants.THEME_ARCTIC_LIGHT))
        assertEquals(AppThemePreset.GRAPHITE, AppThemePreset.fromKey(Constants.THEME_GRAPHITE))
        assertEquals(AppThemePreset.EMERALD, AppThemePreset.fromKey(Constants.THEME_EMERALD))
        assertEquals(AppThemePreset.CRIMSON, AppThemePreset.fromKey(Constants.THEME_CRIMSON))
        assertEquals(6, AppThemePreset.entries.size)
        assertEquals(AppThemePreset.MIDNIGHT_TEAL, AppThemePreset.fromKey("unknown-legacy"))
    }

    @Test
    fun `theme mode resolves system, light, and dark correctly`() {
        assertTrue(resolveIsDark(ThemeMode.SYSTEM, systemIsDark = true))
        assertFalse(resolveIsDark(ThemeMode.SYSTEM, systemIsDark = false))
        assertFalse(resolveIsDark(ThemeMode.LIGHT, systemIsDark = true))
        assertTrue(resolveIsDark(ThemeMode.DARK, systemIsDark = false))

        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromKey("system"))
        assertEquals(ThemeMode.LIGHT, ThemeMode.fromKey("light"))
        assertEquals(ThemeMode.DARK, ThemeMode.fromKey("dark"))
        assertEquals(ThemeMode.DARK, ThemeMode.fromKey(null))
    }

    @Test
    fun `all 6 theme presets meet WCAG AA contrast in both light and dark modes`() {
        AppThemePreset.entries.forEach { preset ->
            listOf(false, true).forEach { isDark ->
                val p = resolvePalette(preset, isDark)
                assertEquals(!isDark, p.isLight)

                val bodyContrast = contrastRatio(p.primaryText, p.background)
                assertTrue("$preset (dark=$isDark) primaryText/bg contrast=$bodyContrast < 7.0", bodyContrast >= 7.0)

                val secondaryContrast = contrastRatio(p.secondaryText, p.background)
                assertTrue("$preset (dark=$isDark) secondaryText/bg contrast=$secondaryContrast < 4.5", secondaryContrast >= 4.5)

                val onPrimaryContrast = contrastRatio(p.onPrimary, p.primary)
                assertTrue("$preset (dark=$isDark) onPrimary/primary contrast=$onPrimaryContrast < 4.5", onPrimaryContrast >= 4.5)

                val onErrorContrast = contrastRatio(p.onError, p.error)
                assertTrue("$preset (dark=$isDark) onError/error contrast=$onErrorContrast < 4.5", onErrorContrast >= 4.5)
            }
        }
    }

    private fun contrastRatio(a: Color, b: Color): Double {
        val l1 = relativeLuminance(a)
        val l2 = relativeLuminance(b)
        return (max(l1, l2) + 0.05) / (min(l1, l2) + 0.05)
    }

    private fun relativeLuminance(color: Color): Double {
        fun channel(v: Float): Double {
            val d = v.toDouble()
            return if (d <= 0.03928) d / 12.92 else ((d + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(color.red) + 0.7152 * channel(color.green) + 0.0722 * channel(color.blue)
    }
}
