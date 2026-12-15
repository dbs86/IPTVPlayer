package com.david.iptvplayer.ui.theme

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

/** Colours from the design canvas. Change the accent here to re-tint the whole app. */
object Palette {
    val Ink = Color(0xFF0A0D13)
    val Surface = Color(0xFF171D2B)
    val Raised = Color(0xFF243049)
    val Selected = Color(0xFF1C2538)
    val Line = Color(0xFF2A3347)
    val Text = Color(0xFFF1F4FA)
    val Soft = Color(0xFFC3CCDB)
    val Muted = Color(0xFF98A3B8)
    val Accent = Color(0xFF5C8DFF)
    val OnAccent = Color(0xFF07101F)
    val Live = Color(0xFFD7263D)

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
}

private val IptvColors = darkColorScheme(
    primary = Palette.Accent,
    onPrimary = Palette.OnAccent,
    primaryContainer = Palette.Selected,
    onPrimaryContainer = Palette.Text,
    background = Palette.Ink,
    onBackground = Palette.Text,
    surface = Palette.Surface,
    onSurface = Palette.Text,
    surfaceVariant = Palette.Raised,
    onSurfaceVariant = Palette.Muted,
    error = Color(0xFFFF6B6B),
)

@Composable
fun IptvTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = IptvColors) {
        // The Surface also sets the default content colour, so plain Text is readable everywhere.
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            content()
        }
    }
}
