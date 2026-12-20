package com.david.iptvplayer.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.david.iptvplayer.data.Appearance

/**
 * The app's colours. Every value is read through one piece of Compose state, so when the
 * Appearance tab changes the theme, everything that uses these recolours straight away.
 */
object Palette {
    private var current by mutableStateOf(Themes.byId("midnight").colors)

    val Ink: Color get() = current.ink
    val Surface: Color get() = current.surface
    val Raised: Color get() = current.raised
    val Selected: Color get() = current.selected
    val Line: Color get() = current.line
    val Text: Color get() = current.text
    val Soft: Color get() = current.soft
    val Muted: Color get() = current.muted
    val Accent: Color get() = current.accent
    val OnAccent: Color get() = current.onAccent
    val Live = Color(0xFFD7263D)

    /** Panel colour with no see-through, for pop-up dialogs. */
    val SolidSurface: Color get() = current.surface.copy(alpha = 1f)

    private var corner by mutableFloatStateOf(1f)

    /** Scales every rounded corner in the app (sharp / rounded / soft). */
    val CornerScale: Float get() = corner

    fun applyCorners(scale: Float) {
        if (corner != scale) corner = scale
    }

    /** Used for channel logos and posters that have no image. */
    val Tiles = listOf(
        Color(0xFF2F4E7A),
        Color(0xFFB34772),
        Color(0xFF5B4B9A),
        Color(0xFFC94437),
        Color(0xFF2E6B4F),
        Color(0xFF8A5A1F),
        Color(0xFF1F6F78),
        Color(0xFF3D5A9E),
    )

    fun apply(colors: ThemeColors) {
        if (current != colors) current = colors
    }
}

/** A rounded shape whose corners follow the Corners choice in Appearance. */
fun rounded(radius: Dp): RoundedCornerShape = RoundedCornerShape(radius * Palette.CornerScale)

/** Fully rounded ends (pills): the percentage is kept as is. */
fun rounded(percent: Int): RoundedCornerShape = RoundedCornerShape(percent)

/** The current Appearance settings, for things like how many lines a name may use. */
val LocalAppearance = staticCompositionLocalOf { Appearance() }

private fun Typography.withFont(f: FontFamily) = Typography(
    displayLarge = displayLarge.copy(fontFamily = f),
    displayMedium = displayMedium.copy(fontFamily = f),
    displaySmall = displaySmall.copy(fontFamily = f),
    headlineLarge = headlineLarge.copy(fontFamily = f),
    headlineMedium = headlineMedium.copy(fontFamily = f),
    headlineSmall = headlineSmall.copy(fontFamily = f),
    titleLarge = titleLarge.copy(fontFamily = f),
    titleMedium = titleMedium.copy(fontFamily = f),
    titleSmall = titleSmall.copy(fontFamily = f),
    bodyLarge = bodyLarge.copy(fontFamily = f),
    bodyMedium = bodyMedium.copy(fontFamily = f),
    bodySmall = bodySmall.copy(fontFamily = f),
    labelLarge = labelLarge.copy(fontFamily = f),
    labelMedium = labelMedium.copy(fontFamily = f),
    labelSmall = labelSmall.copy(fontFamily = f),
)

@Composable
fun IptvTheme(content: @Composable () -> Unit) {
    val vm: AppearanceViewModel = hiltViewModel()
    val saved by vm.appearance.collectAsStateWithLifecycle()
    val appearance = saved
    if (appearance == null) {
        // Saved settings are still being read (a fraction of a second).
        Box(Modifier.fillMaxSize().background(Color.Black))
        return
    }

    // Set the palette before anything below reads it.
    val colors = remember(appearance) {
        appearance.resolveColors().also {
            Palette.apply(it)
            Palette.applyCorners(
                when (appearance.corners) {
                    0 -> 0.35f
                    2 -> 1.8f
                    else -> 1f
                },
            )
        }
    }
    val font = Fonts.byId(appearance.fontId).family
    val density = LocalDensity.current
    val scaledDensity = remember(density, appearance.textScale) {
        Density(density.density, density.fontScale * appearance.textScale)
    }

    val light = colors.ink.luminance() > 0.5f
    val scheme = if (light) {
        lightColorScheme(
            primary = colors.accent,
            onPrimary = colors.onAccent,
            primaryContainer = colors.selected,
            onPrimaryContainer = colors.text,
            background = colors.ink,
            onBackground = colors.text,
            surface = colors.surface,
            onSurface = colors.text,
            surfaceVariant = colors.raised,
            onSurfaceVariant = colors.muted,
            error = Color(0xFFD93025),
        )
    } else {
        darkColorScheme(
            primary = colors.accent,
            onPrimary = colors.onAccent,
            primaryContainer = colors.selected,
            onPrimaryContainer = colors.text,
            background = colors.ink,
            onBackground = colors.text,
            surface = colors.surface,
            onSurface = colors.text,
            surfaceVariant = colors.raised,
            onSurfaceVariant = colors.muted,
            error = Color(0xFFFF6B6B),
        )
    }

    CompositionLocalProvider(
        LocalAppearance provides appearance,
        LocalDensity provides scaledDensity,
    ) {
        MaterialTheme(colorScheme = scheme, typography = Typography().withFont(font)) {
            // The Surface also sets the default content colour, so plain Text is readable everywhere.
            Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                // The theme's gradient (and corner glow) is painted once behind every screen.
                val stops = colors.backdrop
                val glow = colors.glow
                Box(
                    Modifier
                        .fillMaxSize()
                        .then(
                            if (stops != null && stops.size >= 2) {
                                Modifier.drawBehind {
                                    drawRect(Brush.linearGradient(stops))
                                    if (glow != null) {
                                        drawRect(
                                            Brush.radialGradient(
                                                colors = listOf(glow.copy(alpha = 0.22f), Color.Transparent),
                                                center = Offset(size.width * 0.92f, size.height * 0.05f),
                                                radius = size.width * 0.65f,
                                            ),
                                        )
                                    }
                                }
                            } else {
                                Modifier
                            },
                        ),
                ) {
                    ProvideTextStyle(TextStyle(fontFamily = font)) {
                        content()
                    }
                }
            }
        }
    }
}
