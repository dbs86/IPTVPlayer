package com.david.iptvplayer.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import com.david.iptvplayer.data.Appearance
import com.david.iptvplayer.ui.theme.*
import androidx.compose.ui.graphics.Brush

@Composable
fun AppearanceScreen(a:Appearance,change:(Appearance)->Unit) {
    Row(Modifier.fillMaxSize(),horizontalArrangement=Arrangement.spacedBy(18.dp)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)) {
            Text("Appearance",fontSize=24.sp,fontWeight=FontWeight.Bold)
            LazyRow(horizontalArrangement=Arrangement.spacedBy(9.dp),contentPadding=PaddingValues(5.dp)) {
                items(finishes,key={it}) { name ->
                    val swatch=palette(name)
                    val active=(a.theme.takeIf { it in finishes } ?: "Midnight")==name
                    TvTile(Modifier.width(130.dp).height(74.dp),active,onClick={
                        change(a.copy(theme=name,accent="",background="",panel="",text=""))
                    }) {
                        Column(Modifier.fillMaxSize().padding(3.dp).clip(RoundedCornerShape(7.dp))
                            .background(Brush.linearGradient(listOf(swatch.panel,swatch.bg))).padding(9.dp),
                            verticalArrangement=Arrangement.SpaceBetween) {
                            Box(Modifier.width(34.dp).height(4.dp).background(swatch.accent,CircleShape))
                            Text((if(active)"✓ " else "")+name,color=swatch.text,fontSize=12.sp,fontWeight=FontWeight.Bold)
                        }
                    }
                }
            }
            ColourChoices("Accent",a.accent){change(a.copy(accent=it))}
            ColourChoices("Background",a.background){change(a.copy(background=it))}
            ColourChoices("Panels and boxes",a.panel){change(a.copy(panel=it))}
            ColourChoices("Text colour",a.text){change(a.copy(text=it))}
            Choices("Font",listOf("System","Condensed","Light","Medium","Serif","Monospace","Casual"),a.font){change(a.copy(font=it))}
            val sizes=listOf("Small","Normal","Large","Larger","Huge")
            val values=listOf(85,100,115,130,150)
            Choices("Text size",sizes,sizes[values.indexOf(a.scale).coerceAtLeast(0)]) { change(a.copy(scale=values[sizes.indexOf(it)])) }
            Choices("Name lines",listOf("1","2","3"),a.lines.toString()) { change(a.copy(lines=it.toInt())) }
            val widths=listOf("Narrow","Normal","Wide","Widest");val numbers=listOf(300,340,380,420)
            Choices("Channel list width",widths,widths[numbers.indexOf(a.width).coerceAtLeast(0)]){change(a.copy(width=numbers[widths.indexOf(it)]))}
            Choices("Live preview (uses one provider connection)",listOf("On","Off"),if(a.preview)"On" else "Off"){change(a.copy(preview=it=="On"))}
            Choices("Corner style",listOf("Sharp","Rounded","Soft"),when(a.corners){0->"Sharp";18->"Soft";else->"Rounded"}){change(a.copy(corners=when(it){"Sharp"->0;"Soft"->18;else->10}))}
            Pill("Reset to default",onClick={change(Appearance())})
            Spacer(Modifier.height(16.dp))
        }
        Column(Modifier.weight(.55f).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)) {
            Text("Preview",fontSize=19.sp,fontWeight=FontWeight.Bold)
            repeat(3) { index ->
                TvTile(Modifier.fillMaxWidth(),selected=index==0,onClick={}) {
                    Row(Modifier.padding(10.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(9.dp)) {
                        Artwork("",listOf("News","Cinema","Sport")[index],Modifier.size(44.dp).clip(RoundedCornerShape(a.corners.dp)))
                        Column { Text(listOf("News HD","Cinema One","Live Sport")[index],fontWeight=FontWeight.SemiBold);Text("Channel ${index+1}",fontSize=11.sp,color=MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                }
            }
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(a.corners.dp)).background(MaterialTheme.colorScheme.surface).padding(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                Text("ON NOW",color=MaterialTheme.colorScheme.primary,fontSize=11.sp,fontWeight=FontWeight.Bold)
                Text("Evening programme",fontWeight=FontWeight.Bold)
                Text("19:00 – 20:00",color=MaterialTheme.colorScheme.onSurfaceVariant,fontSize=12.sp)
                LinearProgressIndicator(progress={.65f},modifier=Modifier.fillMaxWidth())
            }
            Row(horizontalArrangement=Arrangement.spacedBy(7.dp)) { Pill("All",true,onClick={});Pill("Favourites",onClick={}) }
        }
    }
}
@Composable
private fun Choices(title:String,values:List<String>,selected:String,choose:(String)->Unit) {
    Column(verticalArrangement=Arrangement.spacedBy(4.dp)) {
        Text(title,fontSize=14.sp,fontWeight=FontWeight.SemiBold)
        LazyRow(horizontalArrangement=Arrangement.spacedBy(6.dp),contentPadding=PaddingValues(4.dp)) { items(values) { v->Pill(v,selected==v,onClick={choose(v)}) } }
    }
}
@Composable
private fun ColourChoices(title:String,selected:String,choose:(String)->Unit) {
    val colors=listOf("#5C8DFF","#00C8CA","#68D6A0","#E7BD67","#FF9966","#ED668B","#B99AFF","#FFFFFF","#C3CCDB","#242A38","#0A0D13","#000000")
    Column(verticalArrangement=Arrangement.spacedBy(4.dp)) {
        Text(title,fontSize=14.sp,fontWeight=FontWeight.SemiBold)
        LazyRow(horizontalArrangement=Arrangement.spacedBy(7.dp),contentPadding=PaddingValues(4.dp),verticalAlignment=Alignment.CenterVertically) {
            item { Pill("Theme",selected.isEmpty(),onClick={choose("")}) }
            items(colors) { value ->
                TvTile(Modifier.size(32.dp),selected==value,onClick={choose(value)}) {
                    Box(Modifier.fillMaxSize().padding(6.dp).clip(CircleShape).background(Color(android.graphics.Color.parseColor(value))))
                }
            }
        }
    }
}
