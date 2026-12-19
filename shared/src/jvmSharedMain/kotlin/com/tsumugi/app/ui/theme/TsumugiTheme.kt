package com.tsumugi.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tsumugi.app.data.model.AppLanguage
import com.tsumugi.app.data.model.AppThemePreset
import com.tsumugi.app.data.model.ThemeMode

/**
 * Concentric Organic Radius Scale (Forma 3):
 * Strict 4-step scale + CircleShape pills.
 * Outer container lg (24dp) - 8dp/10dp padding = inner media md (16dp).
 */
object TsumugiRadius {
    val xs = 8.dp
    val sm = 12.dp
    val md = 16.dp
    val lg = 24.dp
}

@Immutable
data class TsumugiPalette(
    val isDark: Boolean,
    val bg: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val surfaceHighest: Color,
    val surfaceHover: Color,
    val fill: Color,
    val fillElevated: Color,
    val border: Color,
    val borderStrong: Color,
    val separator: Color,
    val label: Color,
    val labelSecondary: Color,
    val labelTertiary: Color,
    val accent: Color,
    val accentOnDark: Color = accent,
    val accentText: Color,
    val accentSoft: Color,
    val tint: Color,
    val tintText: Color,
    val destructive: Color,
    val tabBar: Color,
    val resumeBarBg: Color,
    val resumeBarLabel: Color,
    val resumeBarMuted: Color,
    val scrimSoft: Color,
    val scrimStrong: Color,
    val onMedia: Color,
    val onMediaMuted: Color,
    val badgeBg: Color
) {
    val isAmoled get() = isDark && bg == Color.Black
    val success get() = accent
    val completed get() = labelTertiary.legibleOn(surface)
    val activeRow get() = accentSoft
    val shelfHeading get() = accent.legibleOn(shelfGradient.first())
    val shelfGradient: List<Color> get() {
        val (top, middle) = when {
            isAmoled -> .10f to .04f
            isDark -> .16f to .08f
            else -> .22f to .10f
        }
        return listOf(lerp(bg, accent, top), lerp(bg, accent, middle), bg)
    }
}

// Keep the chosen hue when possible, moving toward neutral ink only for contrast.
internal fun Color.legibleOn(background: Color, minimum: Float = 4.5f): Color {
    val base = background.luminance()
    fun contrast(c: Color): Float {
        val ink = c.luminance()
        return (maxOf(ink, base) + .05f) / (minOf(ink, base) + .05f)
    }
    if (contrast(this) >= minimum) return this
    val end = if (base > .179f) Color.Black else Color.White
    for (step in 1..20) {
        val color = lerp(this, end, step / 20f)
        if (contrast(color) >= minimum) return color
    }
    return end
}

private fun buildPalette(
    isDark: Boolean,
    bg: Color,
    surface: Color,
    surfaceElevated: Color,
    label: Color,
    labelSecondary: Color,
    labelTertiary: Color,
    accent: Color,
    accentText: Color,
    resumeBarBg: Color,
    resumeBarLabel: Color,
    resumeBarMuted: Color,
    destructive: Color = if (isDark) Color(0xFFF38BA8) else Color(0xFFD20F39)
): TsumugiPalette {
    val nestedFill = lerp(surface, surfaceElevated, 0.65f)
    val highest = if (isDark) lerp(surfaceElevated, label, 0.08f) else lerp(surfaceElevated, surface, 0.28f)
    val shade = lerp(Color.Black, accent, .09f)
    return TsumugiPalette(
        isDark = isDark,
        bg = bg,
        surface = surface,
        surfaceElevated = surfaceElevated,
        surfaceHighest = highest,
        surfaceHover = highest,
        fill = nestedFill,
        fillElevated = surfaceElevated,
        border = label.copy(alpha = if (isDark) 0.08f else 0.07f),
        borderStrong = label.copy(alpha = if (isDark) 0.14f else 0.12f),
        separator = label.copy(alpha = if (isDark) 0.08f else 0.07f),
        label = label,
        labelSecondary = labelSecondary.legibleOn(surface),
        labelTertiary = labelTertiary.legibleOn(surface, 3f),
        accent = accent,
        accentText = accentText.legibleOn(accent),
        accentSoft = accent.copy(alpha = if (isDark) 0.18f else 0.13f),
        tint = label,
        tintText = bg,
        destructive = destructive,
        tabBar = surface,
        resumeBarBg = resumeBarBg,
        resumeBarLabel = resumeBarLabel,
        resumeBarMuted = resumeBarMuted,
        scrimSoft = shade.copy(.25f),
        scrimStrong = shade.copy(.85f),
        onMedia = Color.White,
        onMediaMuted = Color.White.copy(.85f),
        badgeBg = shade.copy(.72f)
    )
}

/**
 * HyDE-inspired Theme Collection calibrated for Forma 2's borderless tonal hierarchy.
 */
fun tsumugiPaletteFor(preset: AppThemePreset, dark: Boolean, amoled: Boolean = false): TsumugiPalette {
    val base = rawPaletteFor(preset, dark)
    return when {
        !dark -> base.copy(accentOnDark = rawPaletteFor(preset, true).accent)
        amoled -> base.copy(bg = Color.Black, tabBar = Color.Black)
        else -> base
    }
}

private fun rawPaletteFor(preset: AppThemePreset, dark: Boolean): TsumugiPalette = when (preset) {
    AppThemePreset.TSUMUGI_BOTANICAL -> if (dark) {
        buildPalette(
            isDark = true,
            bg = Color(0xFF111211),
            surface = Color(0xFF1B1E1B),
            surfaceElevated = Color(0xFF262A26),
            label = Color(0xFFECEEEB),
            labelSecondary = Color(0xFF8C948B),
            labelTertiary = Color(0xFF747B73),
            accent = Color(0xFF7EB88A),
            accentText = Color(0xFF0D1710),
            resumeBarBg = Color(0xFF202420),
            resumeBarLabel = Color(0xFFECEEEB),
            resumeBarMuted = Color(0xFF929B91),
            destructive = Color(0xFFE56B6F)
        )
    } else {
        buildPalette(
            isDark = false,
            bg = Color(0xFFF6F6F3),
            surface = Color(0xFFEBECE7),
            surfaceElevated = Color(0xFFFFFFFF),
            label = Color(0xFF161816),
            labelSecondary = Color(0xFF656A65),
            labelTertiary = Color(0xFF7C827C),
            accent = Color(0xFF2E6F40),
            accentText = Color(0xFFFFFFFF),
            resumeBarBg = Color(0xFF161816),
            resumeBarLabel = Color(0xFFF6F6F3),
            resumeBarMuted = Color(0xFF9EA59E),
            destructive = Color(0xFFBF3B3B)
        )
    }

    // HyDE: Catppuccin Mocha (Dark) / Catppuccin Latte (Light)
    AppThemePreset.CATPPUCCIN -> if (dark) {
        buildPalette(
            isDark = true,
            bg = Color(0xFF1E1E2E),
            surface = Color(0xFF2A2B3D),
            surfaceElevated = Color(0xFF36384F),
            label = Color(0xFFCDD6F4),
            labelSecondary = Color(0xFFA6ADC8),
            labelTertiary = Color(0xFF8489A0),
            accent = Color(0xFFCBA6F7),
            accentText = Color(0xFF11111B),
            resumeBarBg = Color(0xFF181825),
            resumeBarLabel = Color(0xFFCDD6F4),
            resumeBarMuted = Color(0xFF9399B2),
            destructive = Color(0xFFF38BA8)
        )
    } else {
        buildPalette(
            isDark = false,
            bg = Color(0xFFEFF1F5),
            surface = Color(0xFFE3E6EE),
            surfaceElevated = Color(0xFFFFFFFF),
            label = Color(0xFF4C4F69),
            labelSecondary = Color(0xFF616478),
            labelTertiary = Color(0xFF7A7C8C),
            accent = Color(0xFF8437E8),
            accentText = Color(0xFFFFFFFF),
            resumeBarBg = Color(0xFF1E1E2E),
            resumeBarLabel = Color(0xFFCDD6F4),
            resumeBarMuted = Color(0xFFA6ADC8),
            destructive = Color(0xFFCD0F38)
        )
    }

    // HyDE: Tokyo Night (Night / Day)
    AppThemePreset.TOKYO_NIGHT -> if (dark) {
        buildPalette(
            isDark = true,
            bg = Color(0xFF1A1B26),
            surface = Color(0xFF24283B),
            surfaceElevated = Color(0xFF303650),
            label = Color(0xFFC0CAF5),
            labelSecondary = Color(0xFF97A1CA),
            labelTertiary = Color(0xFF7E86A9),
            accent = Color(0xFF7AA2F7),
            accentText = Color(0xFF10131F),
            resumeBarBg = Color(0xFF16161E),
            resumeBarLabel = Color(0xFFC0CAF5),
            resumeBarMuted = Color(0xFF7AA2F7).copy(alpha = 0.72f),
            destructive = Color(0xFFF7778E)
        )
    } else {
        buildPalette(
            isDark = false,
            bg = Color(0xFFE9EBF2),
            surface = Color(0xFFDBDFF0),
            surfaceElevated = Color(0xFFF8F9FC),
            label = Color(0xFF2F354F),
            labelSecondary = Color(0xFF58607E),
            labelTertiary = Color(0xFF707791),
            accent = Color(0xFF34548A),
            accentText = Color(0xFFFFFFFF),
            resumeBarBg = Color(0xFF1A1B26),
            resumeBarLabel = Color(0xFFC0CAF5),
            resumeBarMuted = Color(0xFF8A95C4),
            destructive = Color(0xFF8C4351)
        )
    }

    // HyDE: Rosé Pine (Main / Dawn)
    AppThemePreset.ROSE_PINE -> if (dark) {
        buildPalette(
            isDark = true,
            bg = Color(0xFF191724),
            surface = Color(0xFF26233A),
            surfaceElevated = Color(0xFF332F4D),
            label = Color(0xFFE0DEF4),
            labelSecondary = Color(0xFF9D9AB4),
            labelTertiary = Color(0xFF838098),
            accent = Color(0xFFEBBCBA),
            accentText = Color(0xFF191724),
            resumeBarBg = Color(0xFF1F1D2E),
            resumeBarLabel = Color(0xFFE0DEF4),
            resumeBarMuted = Color(0xFF908CAA),
            destructive = Color(0xFFEC7495)
        )
    } else {
        buildPalette(
            isDark = false,
            bg = Color(0xFFFAF4ED),
            surface = Color(0xFFF0E7DE),
            surfaceElevated = Color(0xFFFFFDFB),
            label = Color(0xFF575279),
            labelSecondary = Color(0xFF67647D),
            labelTertiary = Color(0xFF807C8B),
            accent = Color(0xFF935956),
            accentText = Color(0xFFFFFFFF),
            resumeBarBg = Color(0xFF26233A),
            resumeBarLabel = Color(0xFFE0DEF4),
            resumeBarMuted = Color(0xFF908CAA),
            destructive = Color(0xFF985467)
        )
    }

    // HyDE: Gruvbox Retro
    AppThemePreset.GRUVBOX_RETRO -> if (dark) {
        buildPalette(
            isDark = true,
            bg = Color(0xFF1D2021),
            surface = Color(0xFF282828),
            surfaceElevated = Color(0xFF3C3836),
            label = Color(0xFFEBDBB2),
            labelSecondary = Color(0xFFB0A390),
            labelTertiary = Color(0xFF92877E),
            accent = Color(0xFFFE8019),
            accentText = Color(0xFF1D2021),
            resumeBarBg = Color(0xFF242424),
            resumeBarLabel = Color(0xFFEBDBB2),
            resumeBarMuted = Color(0xFFA89984),
            destructive = Color(0xFFFC7B6C)
        )
    } else {
        buildPalette(
            isDark = false,
            bg = Color(0xFFFBF1C7),
            surface = Color(0xFFEBDBB2),
            surfaceElevated = Color(0xFFFFF8DC),
            label = Color(0xFF3C3836),
            labelSecondary = Color(0xFF665C54),
            labelTertiary = Color(0xFF817467),
            accent = Color(0xFFA0460A),
            accentText = Color(0xFFFFFFFF),
            resumeBarBg = Color(0xFF282828),
            resumeBarLabel = Color(0xFFEBDBB2),
            resumeBarMuted = Color(0xFFA89984),
            destructive = Color(0xFFBC211B)
        )
    }

    // HyDE: Decay Green
    AppThemePreset.DECAY_GREEN -> if (dark) {
        buildPalette(
            isDark = true,
            bg = Color(0xFF0D0F18),
            surface = Color(0xFF151926),
            surfaceElevated = Color(0xFF20263A),
            label = Color(0xFFD0D8E4),
            labelSecondary = Color(0xFF8690A8),
            labelTertiary = Color(0xFF6E768B),
            accent = Color(0xFF78DBA9),
            accentText = Color(0xFF0A1410),
            resumeBarBg = Color(0xFF121622),
            resumeBarLabel = Color(0xFFD0D8E4),
            resumeBarMuted = Color(0xFF7E89A3),
            destructive = Color(0xFFE1666C)
        )
    } else {
        buildPalette(
            isDark = false,
            bg = Color(0xFFEEF5F2),
            surface = Color(0xFFDFEBE6),
            surfaceElevated = Color(0xFFFFFFFF),
            label = Color(0xFF14211D),
            labelSecondary = Color(0xFF526A63),
            labelTertiary = Color(0xFF6E827D),
            accent = Color(0xFF197753),
            accentText = Color(0xFFFFFFFF),
            resumeBarBg = Color(0xFF0D0F18),
            resumeBarLabel = Color(0xFFD0D8E4),
            resumeBarMuted = Color(0xFF7E89A3),
            destructive = Color(0xFFBD383E)
        )
    }

    // HyDE: Material Sakura
    AppThemePreset.MATERIAL_SAKURA -> if (dark) {
        buildPalette(
            isDark = true,
            bg = Color(0xFF1A1419),
            surface = Color(0xFF261E25),
            surfaceElevated = Color(0xFF352A34),
            label = Color(0xFFF6EAF1),
            labelSecondary = Color(0xFFA994A1),
            labelTertiary = Color(0xFF897883),
            accent = Color(0xFFF4A6C1),
            accentText = Color(0xFF240F17),
            resumeBarBg = Color(0xFF221A21),
            resumeBarLabel = Color(0xFFF6EAF1),
            resumeBarMuted = Color(0xFFA994A1),
            destructive = Color(0xFFF2708A)
        )
    } else {
        buildPalette(
            isDark = false,
            bg = Color(0xFFFDF4F7),
            surface = Color(0xFFF5E3EB),
            surfaceElevated = Color(0xFFFFFFFF),
            label = Color(0xFF3B242E),
            labelSecondary = Color(0xFF7C5D6B),
            labelTertiary = Color(0xFF937683),
            accent = Color(0xFFA7476C),
            accentText = Color(0xFFFFFFFF),
            resumeBarBg = Color(0xFF261E25),
            resumeBarLabel = Color(0xFFF6EAF1),
            resumeBarMuted = Color(0xFFA994A1),
            destructive = Color(0xFFBE2D4E)
        )
    }

    // HyDE: Nordic Blue (Nord Polar Night / Snow Storm)
    AppThemePreset.NORDIC_BLUE -> if (dark) {
        buildPalette(
            isDark = true,
            bg = Color(0xFF242933),
            surface = Color(0xFF2E3440),
            surfaceElevated = Color(0xFF3B4252),
            label = Color(0xFFECEFF4),
            labelSecondary = Color(0xFFA6B1C5),
            labelTertiary = Color(0xFF8A95A7),
            accent = Color(0xFF88C0D0),
            accentText = Color(0xFF172026),
            resumeBarBg = Color(0xFF1E222B),
            resumeBarLabel = Color(0xFFECEFF4),
            resumeBarMuted = Color(0xFF9AA7BD),
            destructive = Color(0xFFD89FA4)
        )
    } else {
        buildPalette(
            isDark = false,
            bg = Color(0xFFECEFF4),
            surface = Color(0xFFDFE5EF),
            surfaceElevated = Color(0xFFF9FBFD),
            label = Color(0xFF2E3440),
            labelSecondary = Color(0xFF59657A),
            labelTertiary = Color(0xFF717C8D),
            accent = Color(0xFF4C688B),
            accentText = Color(0xFFFFFFFF),
            resumeBarBg = Color(0xFF2E3440),
            resumeBarLabel = Color(0xFFECEFF4),
            resumeBarMuted = Color(0xFF9AA7BD),
            destructive = Color(0xFF9C4F56)
        )
    }

    // HyDE: Graphite Mono
    AppThemePreset.GRAPHITE_MONO -> if (dark) {
        buildPalette(
            isDark = true,
            bg = Color(0xFF101012),
            surface = Color(0xFF1C1C1F),
            surfaceElevated = Color(0xFF2A2A2E),
            label = Color(0xFFF4F4F6),
            labelSecondary = Color(0xFF94949C),
            labelTertiary = Color(0xFF797980),
            accent = Color(0xFFF4F4F6),
            accentText = Color(0xFF101012),
            resumeBarBg = Color(0xFF222226),
            resumeBarLabel = Color(0xFFF4F4F6),
            resumeBarMuted = Color(0xFF9A9AA2),
            destructive = Color(0xFFE57373)
        )
    } else {
        buildPalette(
            isDark = false,
            bg = Color(0xFFF5F5F6),
            surface = Color(0xFFE7E7EA),
            surfaceElevated = Color(0xFFFFFFFF),
            label = Color(0xFF141416),
            labelSecondary = Color(0xFF65656C),
            labelTertiary = Color(0xFF7D7D84),
            accent = Color(0xFF18181B),
            accentText = Color(0xFFFFFFFF),
            resumeBarBg = Color(0xFF141416),
            resumeBarLabel = Color(0xFFF5F5F6),
            resumeBarMuted = Color(0xFF9A9AA2),
            destructive = Color(0xFFC62828)
        )
    }

    // HyDE: Synth Wave
    AppThemePreset.SYNTH_WAVE -> if (dark) {
        buildPalette(
            isDark = true,
            bg = Color(0xFF161124),
            surface = Color(0xFF221A36),
            surfaceElevated = Color(0xFF30244D),
            label = Color(0xFFF4ECFF),
            labelSecondary = Color(0xFF9E8FC2),
            labelTertiary = Color(0xFF8074A1),
            accent = Color(0xFFFF6AC1),
            accentText = Color(0xFF1F0A18),
            resumeBarBg = Color(0xFF1C152E),
            resumeBarLabel = Color(0xFFF4ECFF),
            resumeBarMuted = Color(0xFFA798CC),
            destructive = Color(0xFFFF5C8A)
        )
    } else {
        buildPalette(
            isDark = false,
            bg = Color(0xFFF6F2FC),
            surface = Color(0xFFEAE1F7),
            surfaceElevated = Color(0xFFFFFFFF),
            label = Color(0xFF231838),
            labelSecondary = Color(0xFF6B598C),
            labelTertiary = Color(0xFF8374A0),
            accent = Color(0xFFB4317D),
            accentText = Color(0xFFFFFFFF),
            resumeBarBg = Color(0xFF221A36),
            resumeBarLabel = Color(0xFFF4ECFF),
            resumeBarMuted = Color(0xFFA798CC),
            destructive = Color(0xFFC41C60)
        )
    }

    // HyDE: Bad Blood
    AppThemePreset.BAD_BLOOD -> if (dark) {
        buildPalette(
            isDark = true,
            bg = Color(0xFF110D0E),
            surface = Color(0xFF1C1517),
            surfaceElevated = Color(0xFF2A2023),
            label = Color(0xFFF4EAEB),
            labelSecondary = Color(0xFF9E868B),
            labelTertiary = Color(0xFF806F72),
            accent = Color(0xFFF05869),
            accentText = Color(0xFF21090E),
            resumeBarBg = Color(0xFF22191C),
            resumeBarLabel = Color(0xFFF4EAEB),
            resumeBarMuted = Color(0xFFA88F94),
            destructive = Color(0xFFFF4D63)
        )
    } else {
        buildPalette(
            isDark = false,
            bg = Color(0xFFFAF2F3),
            surface = Color(0xFFF0E1E3),
            surfaceElevated = Color(0xFFFFFFFF),
            label = Color(0xFF241215),
            labelSecondary = Color(0xFF78585E),
            labelTertiary = Color(0xFF92747A),
            accent = Color(0xFFB91C32),
            accentText = Color(0xFFFFFFFF),
            resumeBarBg = Color(0xFF1C1517),
            resumeBarLabel = Color(0xFFF4EAEB),
            resumeBarMuted = Color(0xFFA88F94),
            destructive = Color(0xFFB91C32)
        )
    }

    // HyDE / Unix: Tidal & Amber (corrected light tonal hierarchy: surface < surfaceElevated)
    AppThemePreset.TIDAL -> if (dark) {
        buildPalette(true, Color(0xFF071921), Color(0xFF0E2834), Color(0xFF193B48), Color(0xFFE3FAFF), Color(0xFFB4D6DF), Color(0xFF87B4C2), Color(0xFF5EEAD4), Color(0xFF003830), Color(0xFF052831), Color(0xFFDBFFF8), Color(0xFF9CCECE))
    } else {
        buildPalette(false, Color(0xFFF0FCFD), Color(0xFFDCF3F6), Color(0xFFFAFFFF), Color(0xFF092832), Color(0xFF315565), Color(0xFF527583), Color(0xFF006C66), Color(0xFFFFFFFF), Color(0xFFD1F4EF), Color(0xFF063737), Color(0xFF346864))
    }
    AppThemePreset.AMBER -> if (dark) {
        buildPalette(true, Color(0xFF181310), Color(0xFF261F1B), Color(0xFF382C23), Color(0xFFFFF2DD), Color(0xFFE1CBB2), Color(0xFFBDA487), Color(0xFFFFC067), Color(0xFF301B00), Color(0xFF291E13), Color(0xFFFFEED8), Color(0xFFDDC2A2))
    } else {
        buildPalette(false, Color(0xFFFFF8EF), Color(0xFFF5E9DB), Color(0xFFFFFDF9), Color(0xFF302014), Color(0xFF684E39), Color(0xFF876751), Color(0xFF914A0A), Color(0xFFFFFFFF), Color(0xFFFAE4CB), Color(0xFF36210F), Color(0xFF78583A))
    }
    AppThemePreset.EVERFOREST -> if (dark) {
        buildPalette(
            isDark = true,
            bg = Color(0xFF232A2E),
            surface = Color(0xFF2D353B),
            surfaceElevated = Color(0xFF3A454B),
            label = Color(0xFFD3C6AA),
            labelSecondary = Color(0xFFAAB5AD),
            labelTertiary = Color(0xFF8F988E),
            accent = Color(0xFFA7C080),
            accentText = Color(0xFF1A2218),
            resumeBarBg = Color(0xFF1E2428),
            resumeBarLabel = Color(0xFFD3C6AA),
            resumeBarMuted = Color(0xFF9DA9A0),
            destructive = Color(0xFFEB9A9B)
        )
    } else {
        buildPalette(
            isDark = false,
            bg = Color(0xFFFDF6E3),
            surface = Color(0xFFEFE7D1),
            surfaceElevated = Color(0xFFFFFBF0),
            label = Color(0xFF4B565C),
            labelSecondary = Color(0xFF60685F),
            labelTertiary = Color(0xFF788076),
            accent = Color(0xFF5C6F12),
            accentText = Color(0xFFFFFFFF),
            resumeBarBg = Color(0xFF2D353B),
            resumeBarLabel = Color(0xFFD3C6AA),
            resumeBarMuted = Color(0xFF9DA9A0),
            destructive = Color(0xFFB63E3C)
        )
    }
}

val LocalTsumugiPalette = staticCompositionLocalOf {
    tsumugiPaletteFor(AppThemePreset.TSUMUGI_BOTANICAL, dark = true)
}

object TsumugiSpacing {
    val screen = 16.dp
    val sheet = 20.dp
    val gap = 12.dp
    val small = 8.dp
    val iconButton = 40.dp
    val icon = 20.dp
    val field = 48.dp
}

@Composable
fun tsumugiSwitchColors(): androidx.compose.material3.SwitchColors {
    val p = LocalTsumugiPalette.current
    return androidx.compose.material3.SwitchDefaults.colors(
        checkedThumbColor = p.accentText, checkedTrackColor = p.accent,
        uncheckedThumbColor = p.labelSecondary, uncheckedTrackColor = p.surfaceElevated,
        uncheckedBorderColor = p.borderStrong
    )
}

internal expect val dmSans: FontFamily
internal expect val newsreader: FontFamily

object TsumugiType {

    val largeTitle = TextStyle(
        fontFamily = newsreader,
        fontSize = 30.sp,
        lineHeight = 36.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.65).sp
    )
    val display = largeTitle.copy(fontSize = 32.sp, lineHeight = 39.sp, letterSpacing = (-1).sp)
    val section = largeTitle.copy(fontSize = 22.sp, lineHeight = 28.sp, letterSpacing = 0.sp)
    val headline = TextStyle(
        fontFamily = dmSans,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.3).sp
    )
    val body = TextStyle(
        fontFamily = dmSans,
        fontSize = 15.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.Normal
    )
    val bodyMedium = TextStyle(
        fontFamily = dmSans,
        fontSize = 15.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.Medium
    )
    val coverTitle = bodyMedium.copy(fontSize = 14.sp, lineHeight = 18.sp)
    val subhead = TextStyle(
        fontFamily = dmSans,
        fontSize = 14.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.Normal
    )
    val subheadMedium = TextStyle(
        fontFamily = dmSans,
        fontSize = 14.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.SemiBold
    )
    val caption = TextStyle(
        fontFamily = dmSans,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.Medium
    )
    val micro = TextStyle(
        fontFamily = dmSans,
        fontSize = 12.sp,
        lineHeight = 15.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.7.sp
    )
    val overline = TextStyle(
        fontFamily = dmSans,
        fontSize = 12.sp,
        lineHeight = 15.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.9.sp
    )
}

@Composable
fun TsumugiTheme(
    mode: ThemeMode = ThemeMode.DARK,
    preset: AppThemePreset = AppThemePreset.TSUMUGI_BOTANICAL,
    language: AppLanguage = AppLanguage.SYSTEM,
    content: @Composable () -> Unit
) {
    val dark = when (mode) {
        ThemeMode.DARK, ThemeMode.AMOLED -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val palette = androidx.compose.runtime.remember(preset, dark, mode) {
        tsumugiPaletteFor(preset, dark, amoled = mode == ThemeMode.AMOLED)
    }
    val strings = TsumugiI18n.forLanguage(language)

    val defaults = if (dark) darkColorScheme() else lightColorScheme()
    val m3Scheme = defaults.copy(
        primary = palette.accent, onPrimary = palette.accentText,
        secondary = palette.accent, onSecondary = palette.accentText,
        tertiary = palette.accent, onTertiary = palette.accentText,
        primaryContainer = palette.surfaceElevated, onPrimaryContainer = palette.label,
        secondaryContainer = palette.surfaceElevated, onSecondaryContainer = palette.label,
        tertiaryContainer = palette.surfaceElevated, onTertiaryContainer = palette.label,
        background = palette.bg, onBackground = palette.label,
        surface = palette.surface, onSurface = palette.label,
        surfaceContainerLowest = palette.bg, surfaceContainerLow = palette.surface,
        surfaceContainer = palette.surface, surfaceContainerHigh = palette.surfaceElevated,
        surfaceContainerHighest = palette.surfaceElevated,
        surfaceVariant = palette.fill, onSurfaceVariant = palette.labelSecondary,
        surfaceTint = Color.Transparent,
        outline = palette.borderStrong, outlineVariant = palette.separator,
        inverseSurface = palette.label, inverseOnSurface = palette.bg,
        inversePrimary = palette.accent.legibleOn(palette.label),
        scrim = palette.scrimStrong.copy(alpha = 1f),
        error = palette.destructive, onError = palette.bg.legibleOn(palette.destructive),
        errorContainer = lerp(palette.surface, palette.destructive, .15f),
        onErrorContainer = palette.label
    )

    CompositionLocalProvider(
        LocalTsumugiPalette provides palette,
        LocalTsumugiStrings provides strings
    ) {
        MaterialTheme(
            colorScheme = m3Scheme,
            shapes = androidx.compose.material3.Shapes(
                extraSmall = androidx.compose.foundation.shape.RoundedCornerShape(TsumugiRadius.xs),
                small = androidx.compose.foundation.shape.RoundedCornerShape(TsumugiRadius.md),
                medium = androidx.compose.foundation.shape.RoundedCornerShape(TsumugiRadius.md),
                large = androidx.compose.foundation.shape.RoundedCornerShape(TsumugiRadius.lg),
                extraLarge = androidx.compose.foundation.shape.RoundedCornerShape(TsumugiRadius.lg)
            ),
            typography = Typography(
                displayLarge = TsumugiType.display,
                displayMedium = TsumugiType.display,
                displaySmall = TsumugiType.display,
                headlineLarge = TsumugiType.largeTitle,
                headlineMedium = TsumugiType.largeTitle,
                headlineSmall = TsumugiType.headline,
                titleLarge = TsumugiType.headline,
                titleSmall = TsumugiType.bodyMedium,
                titleMedium = TsumugiType.headline,
                bodyLarge = TsumugiType.body,
                bodyMedium = TsumugiType.subhead,
                bodySmall = TsumugiType.caption,
                labelLarge = TsumugiType.subheadMedium,
                labelMedium = TsumugiType.caption,
                labelSmall = TsumugiType.caption
            ),
            content = content
        )
    }
}
