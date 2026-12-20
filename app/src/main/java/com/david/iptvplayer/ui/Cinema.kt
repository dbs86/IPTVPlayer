package com.david.iptvplayer.ui

import android.graphics.BitmapRegionDecoder
import android.graphics.Rect
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.david.iptvplayer.R
import com.david.iptvplayer.data.model.ResumeEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// Only decode the stadium portion of David's approved 1672 x 941 reference.
private var stadium:ImageBitmap?=null
@Suppress("DEPRECATION")
@Composable
fun StadiumHero(browse:()->Unit) {
    val resources=LocalContext.current.resources
    val art by produceState<ImageBitmap?>(stadium) {
        if(value==null) {
            value=withContext(Dispatchers.IO) {
                resources.openRawResource(R.raw.dashboard).use { input ->
                    val decoder=BitmapRegionDecoder.newInstance(input,false) ?: return@use null
                    try { decoder.decodeRegion(Rect(510,110,1672,440),null)?.asImageBitmap() }
                    finally { decoder.recycle() }
                }
            }
            stadium=value
        }
    }
    val c=MaterialTheme.colorScheme
    Box(Modifier.fillMaxWidth().height(204.dp).background(c.background)) {
        art?.let { Image(it,null,Modifier.align(Alignment.CenterEnd).fillMaxWidth(.75f).fillMaxHeight(),contentScale=ContentScale.FillBounds) }
        Box(Modifier.matchParentSize().background(Brush.horizontalGradient(
            0f to c.background,.25f to c.background,.47f to c.background.copy(alpha=.13f),1f to Color.Transparent
        )).background(Brush.verticalGradient(0f to Color.Transparent,.74f to Color.Transparent,1f to c.background)))
        Column(Modifier.align(Alignment.CenterStart).padding(start=14.dp),verticalArrangement=Arrangement.spacedBy(7.dp)) {
            Text("Live TV",fontWeight=FontWeight.Black,fontSize=42.sp,lineHeight=46.sp,letterSpacing=(-1).sp)
            Text("Your favourite channels, live.",fontSize=16.sp,color=c.onSurfaceVariant)
            Spacer(Modifier.height(5.dp))
            CinemaButton("Browse Channels",browse)
        }
    }
}

@Composable
fun CinemaButton(label:String,action:()->Unit) {
    var focused by remember { mutableStateOf(false) }
    val c=MaterialTheme.colorScheme
    Row(Modifier.onFocusChanged { focused=it.isFocused }.clip(CircleShape)
        .background(Brush.verticalGradient(listOf(lerp(c.primary,Color.White,.10f),lerp(c.primary,Color.Black,.16f))))
        .border(if(focused)3.dp else 1.dp,if(focused)Color.White else c.primary,CircleShape)
        .clickable(onClick=action).padding(horizontal=16.dp,vertical=9.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(7.dp)) {
        Icon(Icons.Default.PlayArrow,null,Modifier.size(20.dp),tint=c.onPrimary)
        Text(label,color=c.onPrimary,fontSize=14.sp,fontWeight=FontWeight.Bold)
    }
}

@Composable
fun CategoryCard(title:String,count:Int,icon:ImageVector,modifier:Modifier,action:()->Unit) {
    val c=MaterialTheme.colorScheme
    TvTile(modifier.heightIn(min=66.dp),onClick=action) { focused ->
        Row(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(c.primary.copy(alpha=if(focused).32f else .12f),Color.Transparent)))
            .padding(10.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            Icon(icon,null,Modifier.size(26.dp),tint=if(title=="Favourites") Color(0xFFFF676E) else c.primary)
            Column { Text(title,fontWeight=FontWeight.Bold,fontSize=13.sp,lineHeight=15.sp)
                Text(count.toString(),color=c.onSurfaceVariant,fontSize=12.sp) }
        }
    }
}

@Composable
fun ContinueCard(r:ResumeEntry,onClick:()->Unit) {
    TvTile(Modifier.width(212.dp).height(112.dp),onClick=onClick) {
        Artwork(r.artwork,r.title,Modifier.fillMaxSize())
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(0f to Color.Transparent,.35f to Color.Transparent,1f to Color(0xFA020609))))
        Column(Modifier.align(Alignment.BottomStart).padding(10.dp),verticalArrangement=Arrangement.spacedBy(3.dp)) {
            Text(r.title,fontSize=14.sp,lineHeight=16.sp,fontWeight=FontWeight.Bold,color=Color.White,maxLines=2,overflow=TextOverflow.Ellipsis)
            if(r.duration>0) {
                Text("${((r.duration-r.position)/60000).coerceAtLeast(1)} min left",color=Color.LightGray,fontSize=11.sp,lineHeight=12.sp)
                LinearProgressIndicator(progress={(r.position.toFloat()/r.duration).coerceIn(0f,1f)},modifier=Modifier.fillMaxWidth().height(3.dp))
            }
        }
    }
}
