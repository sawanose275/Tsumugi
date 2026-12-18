package com.tsumugi.app.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import com.tsumugi.app.data.model.AppThemePreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PaletteTest {
    @Test fun shelfFollowsEveryPreset() {
        for (preset in AppThemePreset.entries) {
            val light = tsumugiPaletteFor(preset, false)
            val dark = tsumugiPaletteFor(preset, true)
            val black = tsumugiPaletteFor(preset, true, amoled = true)
            assertEquals(Color.Black, black.bg)
            assertEquals(dark.accent, black.accent)
            for ((p, top, middle) in listOf(Triple(light, .22f, .10f), Triple(dark, .16f, .08f), Triple(black, .10f, .04f))) {
                assertEquals(preset.name, listOf(lerp(p.bg, p.accent, top), lerp(p.bg, p.accent, middle), p.bg), p.shelfGradient)
                assertEquals(p.accentSoft, p.activeRow)
            }
        }
    }

    @Test fun controlsRemainReadable() {
        for (preset in AppThemePreset.entries) {
            for (p in listOf(tsumugiPaletteFor(preset, false), tsumugiPaletteFor(preset, true),
                tsumugiPaletteFor(preset, true, amoled = true))) {
                for ((text, background) in listOf(p.accentText to p.accent, p.label to p.bg,
                    p.labelSecondary to p.surface, p.completed to p.surface, p.label to p.shelfGradient.first(),
                    p.shelfHeading to p.shelfGradient.first())) {
                    val a = text.luminance()
                    val b = background.luminance()
                    assertTrue("$preset $text on $background", (maxOf(a, b) + .05f) / (minOf(a, b) + .05f) >= 4.5f)
                }
            }
        }
    }
}
