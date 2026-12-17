package com.david.iptvplayer.ui.theme

import android.graphics.Typeface
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontFamily
import com.david.iptvplayer.data.Appearance

data class ThemeColors(
    val ink: Color,
    val surface: Color,
    val raised: Color,
    val selected: Color,
    val line: Color,
    val text: Color,
    val soft: Color,
    val muted: Color,
    val accent: Color,
    val onAccent: Color,
)

data class ThemePreset(val id: String, val name: String, val colors: ThemeColors)

private fun colors(
    ink: Long,
    surface: Long,
    raised: Long,
    selected: Long,
    line: Long,
    text: Long,
    soft: Long,
    muted: Long,
    accent: Long,
    onAccent: Long,
) = ThemeColors(
    Color(ink), Color(surface), Color(raised), Color(selected), Color(line),
    Color(text), Color(soft), Color(muted), Color(accent), Color(onAccent),
)

/** Ready-made looks. The first one is the default and matches the design canvas. */
object Themes {
    val all: List<ThemePreset> = listOf(
        ThemePreset(
            "midnight", "Midnight",
            colors(0xFF0A0D13, 0xFF171D2B, 0xFF243049, 0xFF1C2538, 0xFF2A3347, 0xFFF1F4FA, 0xFFC3CCDB, 0xFF98A3B8, 0xFF5C8DFF, 0xFF07101F),
        ),
        ThemePreset(
            "oled", "OLED black",
            colors(0xFF000000, 0xFF101114, 0xFF22242B, 0xFF16181D, 0xFF25272E, 0xFFFFFFFF, 0xFFD0D3DA, 0xFF8E93A0, 0xFF5C8DFF, 0xFF07101F),
        ),
        ThemePreset(
            "charcoal", "Charcoal",
            colors(0xFF16171A, 0xFF222428, 0xFF33363D, 0xFF2A2C32, 0xFF3A3D45, 0xFFF2F2F4, 0xFFCFCFD6, 0xFF9A9CA6, 0xFFF5A524, 0xFF1A1203),
        ),
        ThemePreset(
            "ocean", "Ocean",
            colors(0xFF06141B, 0xFF0E2530, 0xFF17394A, 0xFF12303D, 0xFF1F4254, 0xFFE8F6FA, 0xFFB5D4DD, 0xFF83A8B4, 0xFF22D3C5, 0xFF03201E),
        ),
        ThemePreset(
            "sunset", "Sunset",
            colors(0xFF140B10, 0xFF24131B, 0xFF3A1F2B, 0xFF2E1823, 0xFF4A2A38, 0xFFFFF1EA, 0xFFE8C9BD, 0xFFB89288, 0xFFFF7A45, 0xFF2A0E02),
        ),
        ThemePreset(
            "forest", "Forest",
            colors(0xFF0A120D, 0xFF142019, 0xFF20362A, 0xFF1A2C22, 0xFF2A4435, 0xFFEEF6F0, 0xFFC0D4C6, 0xFF8CA595, 0xFF4ADE80, 0xFF03180B),
        ),
        ThemePreset(
            "violet", "Violet",
            colors(0xFF0F0B1A, 0xFF1B1530, 0xFF2C2350, 0xFF231C40, 0xFF382E60, 0xFFF3EFFF, 0xFFCFC6EA, 0xFF9F95C2, 0xFFA78BFA, 0xFF120A2B),
        ),
        ThemePreset(
            "daylight", "Daylight",
            colors(0xFFF4F6FA, 0xFFFFFFFF, 0xFFE3E8F2, 0xFFE9EDF5, 0xFFD3D9E6, 0xFF10141C, 0xFF3A4357, 0xFF5B6679, 0xFF2F6BFF, 0xFFFFFFFF),
        ),
    )

    fun byId(id: String): ThemePreset = all.firstOrNull { it.id == id } ?: all.first()
}

/**
 * The colours actually shown: the chosen theme, with any individual colour picks on top.
 * Picking a background or text colour re-derives the panel, line and muted shades from it so the
 * result stays coherent.
 */
fun Appearance.resolveColors(): ThemeColors {
    val base = Themes.byId(themeId).colors
    val bg = background?.let { Color(it) }
    val fg = text?.let { Color(it) }
    val ink = bg ?: base.ink
    val txt = fg ?: base.text

    val derived = if (bg != null || fg != null) {
        base.copy(
            ink = ink,
            text = txt,
            surface = lerp(ink, txt, 0.07f),
            raised = lerp(ink, txt, 0.17f),
            selected = lerp(ink, txt, 0.10f),
            line = lerp(ink, txt, 0.13f),
            soft = lerp(txt, ink, 0.22f),
            muted = lerp(txt, ink, 0.42f),
        )
    } else {
        base
    }

    val accentColor = accent?.let { Color(it) } ?: base.accent
    return derived.copy(
        surface = surface?.let { Color(it) } ?: derived.surface,
        accent = accentColor,
        onAccent = if (accentColor.luminance() > 0.5f) Color(0xFF07101F) else Color.White,
    )
}

data class FontChoice(val id: String, val name: String, val family: FontFamily)

/** Fonts that ship with Android. Custom font files can be added later. */
object Fonts {
    val all: List<FontChoice> = listOf(
        FontChoice("default", "System", FontFamily.Default),
        FontChoice("condensed", "Condensed", FontFamily(Typeface.create("sans-serif-condensed", Typeface.NORMAL))),
        FontChoice("light", "Light", FontFamily(Typeface.create("sans-serif-light", Typeface.NORMAL))),
        FontChoice("medium", "Medium", FontFamily(Typeface.create("sans-serif-medium", Typeface.NORMAL))),
        FontChoice("serif", "Serif", FontFamily.Serif),
        FontChoice("mono", "Monospace", FontFamily.Monospace),
        FontChoice("casual", "Casual", FontFamily(Typeface.create("casual", Typeface.NORMAL))),
    )

    fun byId(id: String): FontChoice = all.firstOrNull { it.id == id } ?: all.first()
}
