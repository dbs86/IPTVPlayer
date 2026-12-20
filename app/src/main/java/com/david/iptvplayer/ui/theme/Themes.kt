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
    /** Gradient painted behind the whole app, top-left to bottom-right. Null = flat [ink]. */
    val backdrop: List<Color>? = null,
    /** A soft coloured glow in the top-right corner of the backdrop. */
    val glow: Color? = null,
    /** Panels are see-through so the backdrop shows through. */
    val glass: Boolean = false,
)

data class ThemePreset(
    val id: String,
    val name: String,
    val colors: ThemeColors,
    val premium: Boolean = false,
)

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

/**
 * Builds a premium theme from four choices; panels, lines and muted text are derived from the
 * background and text colours so every theme stays coherent.
 */
private fun premium(
    id: String,
    name: String,
    ink: Long,
    text: Long,
    accent: Long,
    backdrop: List<Long>,
    glow: Long?,
    glass: Boolean,
    surface: Long? = null,
): ThemePreset {
    val bg = Color(ink)
    val fg = Color(text)
    val acc = Color(accent)
    return ThemePreset(
        id, name,
        ThemeColors(
            ink = bg,
            surface = surface?.let { Color(it) } ?: lerp(bg, fg, 0.07f),
            raised = lerp(bg, fg, 0.17f),
            selected = lerp(bg, fg, 0.10f),
            line = lerp(bg, fg, 0.13f),
            text = fg,
            soft = lerp(fg, bg, 0.22f),
            muted = lerp(fg, bg, 0.42f),
            accent = acc,
            onAccent = if (acc.luminance() > 0.5f) Color(0xFF07101F) else Color.White,
            backdrop = backdrop.map { Color(it) },
            glow = glow?.let { Color(it) },
            glass = glass,
        ),
        premium = true,
    )
}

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

    val premiumList: List<ThemePreset> = listOf(
        premium("obsidian", "Obsidian Gold", 0xFF0B0A08, 0xFFF6EFDC, 0xFFD4AF37, listOf(0xFF0B0A08, 0xFF1A140A), 0xFFD4AF37, false),
        premium("noir_rose", "Noir Rose", 0xFF0D0709, 0xFFF7E9EE, 0xFFE0577B, listOf(0xFF0D0709, 0xFF210B15), 0xFFE0577B, false),
        premium("aurora", "Aurora", 0xFF060B16, 0xFFEAF4FF, 0xFF5EEAD4, listOf(0xFF060B16, 0xFF0E1B3A, 0xFF1A0F3A), 0xFF7C3AED, true),
        premium("nebula", "Nebula", 0xFF0A0614, 0xFFF4ECFF, 0xFFC084FC, listOf(0xFF0A0614, 0xFF1B1040, 0xFF2A0F45), 0xFFEC4899, true),
        premium("emerald", "Emerald Noir", 0xFF050D0A, 0xFFE9F8F1, 0xFF34D399, listOf(0xFF050D0A, 0xFF0A2018), 0xFF10B981, false),
        premium("sapphire", "Royal Sapphire", 0xFF050A1A, 0xFFE8EFFF, 0xFF60A5FA, listOf(0xFF050A1A, 0xFF0B1E4D), 0xFF3B82F6, true),
        premium("carbon", "Carbon Red", 0xFF0A0A0B, 0xFFF4F4F5, 0xFFFF3B30, listOf(0xFF0A0A0B, 0xFF1C0A0C), 0xFFFF3B30, false),
        premium("copper", "Copper", 0xFF0F0A07, 0xFFFBEFE6, 0xFFE08A52, listOf(0xFF0F0A07, 0xFF28130A), 0xFFE08A52, false),
        premium("graphite", "Graphite Mist", 0xFF121316, 0xFFEEF0F6, 0xFFA3B4FF, listOf(0xFF121316, 0xFF1E2128, 0xFF14161A), null, true),
        premium("sunset_glass", "Sunset Glass", 0xFF120912, 0xFFFFEFE8, 0xFFFF8A5C, listOf(0xFF120912, 0xFF3A1230, 0xFF5A1E2B), 0xFFFF6B6B, true),
        premium("deep_ocean", "Deep Ocean", 0xFF031018, 0xFFE6F8FC, 0xFF22D3EE, listOf(0xFF031018, 0xFF06304A, 0xFF0A1E3A), 0xFF06B6D4, true),
        premium("arctic", "Arctic", 0xFFEEF3F9, 0xFF0B1220, 0xFF0EA5E9, listOf(0xFFEEF3F9, 0xFFDCE8F5), 0xFF38BDF8, true, surface = 0xFFFFFFFF),
        premium("champagne", "Champagne", 0xFFF6F0E6, 0xFF1F1A10, 0xFFB8860B, listOf(0xFFF6F0E6, 0xFFEADFCB), 0xFFD4AF37, false, surface = 0xFFFFFBF3),
    )

    fun byId(id: String): ThemePreset =
        all.firstOrNull { it.id == id } ?: premiumList.firstOrNull { it.id == id } ?: all.first()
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
    // Picking your own background gives a flat look; the gradient belongs to the theme's own one.
    val useBackdrop = gradient && bg == null
    val glassOn = when (panelStyle) {
        "glass" -> true
        "solid" -> false
        else -> base.glass
    }
    val panel = surface?.let { Color(it) } ?: derived.surface
    return derived.copy(
        surface = if (glassOn) panel.copy(alpha = 0.58f) else panel,
        selected = if (glassOn) derived.selected.copy(alpha = 0.55f) else derived.selected,
        raised = if (glassOn) derived.raised.copy(alpha = 0.92f) else derived.raised,
        accent = accentColor,
        onAccent = if (accentColor.luminance() > 0.5f) Color(0xFF07101F) else Color.White,
        backdrop = if (useBackdrop) base.backdrop else null,
        glow = if (useBackdrop) base.glow else null,
        glass = glassOn,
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
