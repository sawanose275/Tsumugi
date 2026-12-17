package com.tsumugi.app.ui.screens

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.tsumugi.app.data.model.AppThemePreset
import com.tsumugi.app.ui.theme.tsumugiPaletteFor
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeContrastTest {
    @Test fun foregroundsStayReadableAcrossThemes() {
        for (theme in AppThemePreset.entries) for (dark in listOf(false, true)) {
            val p = tsumugiPaletteFor(theme, dark)
            fun checkPair(a: Color, b: Color, minimum: Float = 4.5f) {
                val ratio = (a.luminance() + .05f) / (b.luminance() + .05f)
                assertTrue("$theme dark=$dark $a / $b", maxOf(ratio, 1f / ratio) >= minimum)
            }
            for (base in listOf(p.bg, p.surface, p.surfaceElevated)) {
                checkPair(p.label, base)
                checkPair(p.labelSecondary, base)
                checkPair(p.labelTertiary, base, 3f)
                checkPair(p.accent, base)
            }
            checkPair(p.accentText, p.accent)
        }
    }
}
