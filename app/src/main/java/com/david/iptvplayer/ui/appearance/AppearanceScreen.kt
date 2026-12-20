package com.david.iptvplayer.ui.appearance

import com.david.iptvplayer.ui.theme.rounded
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.david.iptvplayer.data.Appearance
import com.david.iptvplayer.ui.common.FocusableSurface
import com.david.iptvplayer.ui.common.LiveBadge
import com.david.iptvplayer.ui.common.LogoTile
import com.david.iptvplayer.ui.common.Pill
import com.david.iptvplayer.ui.theme.AppearanceViewModel
import com.david.iptvplayer.ui.theme.Fonts
import com.david.iptvplayer.ui.theme.LocalAppearance
import com.david.iptvplayer.ui.theme.Palette
import com.david.iptvplayer.ui.theme.Themes
import kotlin.math.abs

private val Gold = Color(0xFFFFC857)

private val AccentSwatches = listOf(
    0xFF5C8DFF, 0xFF22D3C5, 0xFF4ADE80, 0xFFA3E635, 0xFFF5A524,
    0xFFFF7A45, 0xFFF43F5E, 0xFFF472B6, 0xFFA78BFA, 0xFFF1F4FA,
)
private val BackgroundSwatches = listOf(
    0xFF000000, 0xFF0A0D13, 0xFF0F0B1A, 0xFF06141B, 0xFF0A120D,
    0xFF140B10, 0xFF16171A, 0xFF1F2430, 0xFFF4F6FA,
)
private val PanelSwatches = listOf(
    0xFF101114, 0xFF171D2B, 0xFF222428, 0xFF0E2530,
    0xFF142019, 0xFF1B1530, 0xFF24131B, 0xFFFFFFFF,
)
private val TextSwatches = listOf(
    0xFFFFFFFF, 0xFFF1F4FA, 0xFFFFF1EA, 0xFFE8F6FA, 0xFFEEF6F0, 0xFFC3CCDB, 0xFF10141C,
)

private val PanelStyles = listOf<Pair<String, String?>>("Theme's own" to null, "Solid" to "solid", "Glass" to "glass")
private val CornerStyles = listOf("Sharp" to 0, "Rounded" to 1, "Soft" to 2)
private val TextSizes = listOf("Small" to 0.85f, "Normal" to 1f, "Large" to 1.15f, "Larger" to 1.3f, "Huge" to 1.5f)
private val NameLines = listOf("1 line" to 1, "2 lines" to 2, "3 lines" to 3)
private val ListWidths = listOf("Narrow" to 300, "Normal" to 340, "Wide" to 380, "Widest" to 420)

/**
 * Appearance tab. Everything changes the whole app instantly, so you can flick through options
 * and watch the tab bar, the preview on the right and the other tabs follow.
 */
@Composable
fun AppearanceScreen(vm: AppearanceViewModel = hiltViewModel()) {
    val saved by vm.appearance.collectAsStateWithLifecycle()
    val current = saved ?: Appearance()

    Row(Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .width(560.dp)
                .fillMaxHeight(),
            contentPadding = PaddingValues(top = 4.dp, bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Section("Premium looks", "Gradients, glow and glass. Picking a theme clears your individual colour choices.") {
                    ThemeCards(Themes.premiumList, current.themeId) { preset ->
                        vm.update {
                            it.copy(themeId = preset.id, accent = null, background = null, surface = null, text = null)
                        }
                    }
                }
            }
            item {
                Section("Classic themes") {
                    ThemeCards(Themes.all, current.themeId) { preset ->
                        vm.update {
                            it.copy(themeId = preset.id, accent = null, background = null, surface = null, text = null)
                        }
                    }
                }
            }
            item {
                Section("Panel style", "Glass lets the background show through the panels.") {
                    OptionRow(
                        options = PanelStyles,
                        label = { it.first },
                        isSelected = { current.panelStyle == it.second },
                    ) { style -> vm.update { it.copy(panelStyle = style.second) } }
                }
            }
            item {
                Section("Corners") {
                    OptionRow(
                        options = CornerStyles,
                        label = { it.first },
                        isSelected = { current.corners == it.second },
                    ) { style -> vm.update { it.copy(corners = style.second) } }
                }
            }
            item {
                Section("Gradient background", "Turn off for a plain flat background. Picking your own background colour also does this.") {
                    OptionRow(
                        options = listOf("On" to true, "Off" to false),
                        label = { it.first },
                        isSelected = { current.gradient == it.second },
                    ) { choice -> vm.update { it.copy(gradient = choice.second) } }
                }
            }
            item {
                Section("Accent colour", "Buttons, highlights, the progress bar.") {
                    SwatchRow(AccentSwatches, current.accent) { picked -> vm.update { it.copy(accent = picked) } }
                }
            }
            item {
                Section("Background", "Panels and lines follow it.") {
                    SwatchRow(BackgroundSwatches, current.background) { picked -> vm.update { it.copy(background = picked) } }
                }
            }
            item {
                Section("Panels and boxes") {
                    SwatchRow(PanelSwatches, current.surface) { picked -> vm.update { it.copy(surface = picked) } }
                }
            }
            item {
                Section("Text colour") {
                    SwatchRow(TextSwatches, current.text) { picked -> vm.update { it.copy(text = picked) } }
                }
            }
            item {
                Section("Font") {
                    OptionRow(
                        options = Fonts.all,
                        label = { it.name },
                        isSelected = { current.fontId == it.id },
                    ) { font -> vm.update { it.copy(fontId = font.id) } }
                }
            }
            item {
                Section("Text size", "Applies to the whole app.") {
                    OptionRow(
                        options = TextSizes,
                        label = { it.first },
                        isSelected = { abs(current.textScale - it.second) < 0.01f },
                    ) { size -> vm.update { it.copy(textScale = size.second) } }
                }
            }
            item {
                Section("Live TV preview", "The small moving picture in the Live TV pane. Turn it off if another device on your line gets kicked off.") {
                    OptionRow(
                        options = listOf("On" to true, "Off" to false),
                        label = { it.first },
                        isSelected = { current.livePreview == it.second },
                    ) { choice -> vm.update { it.copy(livePreview = choice.second) } }
                }
            }
            item {
                Section("Names in Live TV", "How much of a channel or programme name shows before it is cut off.") {
                    OptionRow(
                        options = NameLines,
                        label = { it.first },
                        isSelected = { current.nameLines == it.second },
                    ) { lines -> vm.update { it.copy(nameLines = lines.second) } }
                }
            }
            item {
                Section("Channel list width", "Wider shows more of each name; the preview gets smaller.") {
                    OptionRow(
                        options = ListWidths,
                        label = { it.first },
                        isSelected = { current.listWidth == it.second },
                    ) { width -> vm.update { it.copy(listWidth = width.second) } }
                }
            }
            item {
                Section("Start again") {
                    OptionRow(
                        options = listOf("Reset everything to default"),
                        label = { it },
                        isSelected = { false },
                    ) { vm.reset() }
                }
            }
        }

        SamplePanel(
            modifier = Modifier
                .weight(1f)
                .padding(start = 18.dp, top = 4.dp),
        )
    }
}

@Composable
private fun Section(title: String, note: String? = null, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = title,
            modifier = Modifier.padding(start = 10.dp),
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = Palette.Soft,
        )
        if (note != null) {
            Text(
                text = note,
                modifier = Modifier.padding(start = 10.dp),
                fontSize = 11.sp,
                color = Palette.Muted,
            )
        }
        content()
    }
}

@Composable
private fun <T> OptionRow(
    options: List<T>,
    label: (T) -> String,
    isSelected: (T) -> Boolean,
    onPick: (T) -> Unit,
) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
    ) {
        items(options) { option ->
            Pill(text = label(option), selected = isSelected(option), onClick = { onPick(option) })
        }
    }
}

/** A row of theme previews: a mini screen showing the backdrop, a panel and the accent colour. */
@Composable
private fun ThemeCards(presets: List<com.david.iptvplayer.ui.theme.ThemePreset>, selectedId: String, onPick: (com.david.iptvplayer.ui.theme.ThemePreset) -> Unit) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
    ) {
        items(presets) { preset ->
            val c = preset.colors
            val selected = preset.id == selectedId
            FocusableSurface(
                onClick = { onPick(preset) },
                shape = rounded(14.dp),
                focusScale = 1.06f,
            ) {
                Column(Modifier.padding(6.dp).width(138.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(78.dp)
                            .clip(rounded(10.dp))
                            .background(
                                if (c.backdrop != null && c.backdrop.size >= 2) {
                                    androidx.compose.ui.graphics.Brush.linearGradient(c.backdrop)
                                } else {
                                    androidx.compose.ui.graphics.SolidColor(c.ink)
                                },
                            )
                            .border(
                                width = if (selected) 3.dp else 1.dp,
                                color = if (selected) c.accent else Palette.Line,
                                shape = rounded(10.dp),
                            ),
                    ) {
                        if (c.glow != null) {
                            Box(
                                Modifier
                                    .align(Alignment.TopEnd)
                                    .size(46.dp)
                                    .background(
                                        androidx.compose.ui.graphics.Brush.radialGradient(
                                            listOf(c.glow.copy(alpha = 0.45f), Color.Transparent),
                                        ),
                                    ),
                            )
                        }
                        Box(
                            Modifier
                                .align(Alignment.CenterStart)
                                .padding(start = 8.dp)
                                .width(52.dp)
                                .height(52.dp)
                                .clip(rounded(8.dp))
                                .background(if (c.glass) c.surface.copy(alpha = 0.55f) else c.surface),
                        )
                        Box(
                            Modifier
                                .align(Alignment.CenterEnd)
                                .padding(end = 10.dp)
                                .width(46.dp)
                                .height(8.dp)
                                .clip(rounded(50))
                                .background(c.accent),
                        )
                        Box(
                            Modifier
                                .align(Alignment.BottomEnd)
                                .padding(end = 10.dp, bottom = 12.dp)
                                .width(30.dp)
                                .height(5.dp)
                                .clip(rounded(50))
                                .background(c.muted),
                        )
                    }
                    Text(
                        text = (if (selected) "✓ " else "") + preset.name,
                        modifier = Modifier.padding(horizontal = 4.dp),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** "Theme" clears the override; each circle sets one. */
@Composable
private fun SwatchRow(colors: List<Long>, current: Int?, onPick: (Int?) -> Unit) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
    ) {
        item {
            Pill(text = "Theme", selected = current == null, onClick = { onPick(null) })
        }
        items(colors) { value ->
            val color = Color(value)
            Swatch(color = color, selected = current == color.toArgb(), onClick = { onPick(color.toArgb()) })
        }
    }
}

@Composable
private fun Swatch(color: Color, selected: Boolean, onClick: () -> Unit) {
    FocusableSurface(onClick = onClick, shape = CircleShape, focusScale = 1.12f) {
        Box(
            Modifier
                .padding(5.dp)
                .size(26.dp)
                .clip(CircleShape)
                .background(color)
                .border(
                    width = if (selected) 3.dp else 1.dp,
                    color = if (selected) Palette.Text else Palette.Line,
                    shape = CircleShape,
                ),
        )
    }
}

/** A mock-up of the Live TV list and On Now panel, so name length and colours are easy to judge. */
@Composable
private fun SamplePanel(modifier: Modifier = Modifier) {
    val lines = LocalAppearance.current.nameLines
    Column(
        modifier = modifier
            .clip(rounded(16.dp))
            .background(Palette.Surface)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("PREVIEW", fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, color = Palette.Muted)
        SampleChannel("101", "BBC One Scotland HD (Falkirk regional feed)", favourite = true, highlighted = true, lines = lines)
        SampleChannel("102", "Sky Sports Premier League Main Event UHD", favourite = false, highlighted = false, lines = lines)
        SampleChannel("103", "ITV1 STV HD", favourite = false, highlighted = false, lines = lines)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(rounded(12.dp))
                .background(Palette.Selected)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text("ON NOW", fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, color = Palette.Accent)
            Text(
                text = "The Chase: Celebrity Special, Series 12 Episode 4",
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = lines,
                overflow = TextOverflow.Ellipsis,
            )
            Text("19:00 – 20:00", fontSize = 12.sp, color = Palette.Muted)
            Box(
                Modifier
                    .padding(vertical = 3.dp)
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(rounded(2.dp))
                    .background(Palette.Line),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(0.4f)
                        .fillMaxHeight()
                        .background(Palette.Accent),
                )
            }
            Text("NEXT", fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, color = Palette.Muted)
            Text(
                text = "20:00  Gogglebox Scotland Special",
                fontSize = 13.sp,
                maxLines = lines,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            LiveBadge()
            StaticPill("Selected", selected = true)
            StaticPill("Not selected", selected = false)
        }
    }
}

@Composable
private fun SampleChannel(number: String, name: String, favourite: Boolean, highlighted: Boolean, lines: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(rounded(10.dp))
            .background(if (highlighted) Palette.Raised else Color.Transparent)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(number, fontSize = 12.sp, color = Palette.Muted)
        LogoTile(name = name, iconUrl = null, size = 36.dp)
        Text(
            text = name,
            modifier = Modifier.weight(1f),
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = lines,
            overflow = TextOverflow.Ellipsis,
        )
        if (favourite) Text("★", color = Gold, fontSize = 14.sp)
    }
}

/** Looks like a Pill but can't take focus, for the preview. */
@Composable
private fun StaticPill(text: String, selected: Boolean) {
    Text(
        text = text,
        modifier = Modifier
            .clip(rounded(50))
            .background(if (selected) Palette.Text else Palette.Raised)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        color = if (selected) Palette.Ink else Palette.Text,
        maxLines = 1,
    )
}
