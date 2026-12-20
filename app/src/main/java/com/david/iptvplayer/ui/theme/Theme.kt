package com.david.iptvplayer.ui.theme

import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Density
import com.david.iptvplayer.data.Appearance

val LocalAppearance=staticCompositionLocalOf { Appearance() }
internal val finishes=listOf("Midnight","OLED black","Gold","Platinum","Sapphire","Champagne","Bordeaux","Jade","Copper")
internal data class Palette(val bg:Color,val panel:Color,val accent:Color,val text:Color)
private fun hex(s:String):Color?=runCatching { Color(android.graphics.Color.parseColor(s)) }.getOrNull()
internal fun palette(theme:String):Palette=when(theme) {
    "OLED black" -> Palette(Color.Black,Color(0xFF151515),Color(0xFF61A0FF),TextPrimary)
    "Platinum" -> Palette(Color(0xFF0D1015),Color(0xFF202632),Color(0xFFD4E2F5),Color(0xFFF9FAFD))
    "Sapphire" -> Palette(Color(0xFF030B1D),Color(0xFF0C2141),Color(0xFF489EFF),Color(0xFFEEF6FF))
    "Champagne" -> Palette(Color(0xFF181410),Color(0xFF322A24),Color(0xFFF1D8AE),Color(0xFFFFF9EF))
    "Bordeaux" -> Palette(Color(0xFF11090F),Color(0xFF301722),Color(0xFFF694A9),Color(0xFFFFF1F1))
    "Jade" -> Palette(Color(0xFF031411),Color(0xFF0F2B27),Color(0xFF63D9B5),Color(0xFFE9FFF6))
    "Copper" -> Palette(Color(0xFF100F10),Color(0xFF2A2020),Color(0xFFECAB81),Color(0xFFFFF4EC))
    "Gold" -> Palette(Color(0xFF10100E),Color(0xFF25231D),Color(0xFFE7BD67),Color(0xFFFFF6E4))
    else -> Palette(Ink,Surface,Accent,TextPrimary)
}
@Composable
fun IptvTheme(appearance:Appearance=Appearance(),content:@Composable ()->Unit) {
    val p=palette(appearance.theme)
    val bg=hex(appearance.background) ?: p.bg
    val text=hex(appearance.text) ?: if(appearance.background.isNotBlank()) if(bg.luminance()>0.45f) Color(0xFF101520) else TextPrimary else p.text
    val panel=hex(appearance.panel) ?: if(appearance.background.isNotBlank() || appearance.text.isNotBlank()) lerp(bg,text,0.09f) else p.panel
    val accent=hex(appearance.accent) ?: p.accent
    val soft=lerp(text,bg,0.23f)
    val isDefault=appearance.theme=="Midnight" && listOf(appearance.accent,appearance.background,appearance.panel,appearance.text).all { it.isBlank() }
    val colors=darkColorScheme(primary=accent,onPrimary=if(accent.luminance()>0.18f) OnAccent else Color.White,
        background=bg,onBackground=text,surface=panel,onSurface=text,surfaceVariant=if(isDefault) Raised else lerp(panel,text,0.10f),
        onSurfaceVariant=if(isDefault) TextSoft else soft,outline=if(isDefault) Line else lerp(panel,text,0.20f),error=Color(0xFFFF6877))
    val family=when(appearance.font) {
        "Condensed"->FontFamily(android.graphics.Typeface.create("sans-serif-condensed",0))
        "Light"->FontFamily(android.graphics.Typeface.create("sans-serif-light",0))
        "Medium"->FontFamily(android.graphics.Typeface.create("sans-serif-medium",0))
        "Serif"->FontFamily.Serif
        "Monospace"->FontFamily.Monospace
        "Casual"->FontFamily(android.graphics.Typeface.create("casual",0))
        else->FontFamily.Default
    }
    val base=Typography()
    val typography=base.copy(
        displayLarge=base.displayLarge.copy(fontFamily=family),displayMedium=base.displayMedium.copy(fontFamily=family),displaySmall=base.displaySmall.copy(fontFamily=family),
        headlineLarge=base.headlineLarge.copy(fontFamily=family),headlineMedium=base.headlineMedium.copy(fontFamily=family),headlineSmall=base.headlineSmall.copy(fontFamily=family),
        titleLarge=base.titleLarge.copy(fontFamily=family),titleMedium=base.titleMedium.copy(fontFamily=family),titleSmall=base.titleSmall.copy(fontFamily=family),
        bodyLarge=base.bodyLarge.copy(fontFamily=family),bodyMedium=base.bodyMedium.copy(fontFamily=family),bodySmall=base.bodySmall.copy(fontFamily=family),
        labelLarge=base.labelLarge.copy(fontFamily=family),labelMedium=base.labelMedium.copy(fontFamily=family),labelSmall=base.labelSmall.copy(fontFamily=family))
    val density=LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density,density.fontScale*appearance.scale/100f),LocalAppearance provides appearance) {
        MaterialTheme(colorScheme=colors,typography=typography,content=content)
    }
}
