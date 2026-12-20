package com.david.iptvplayer.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import com.david.iptvplayer.data.model.*
import java.util.Locale

@Composable
fun GuideScreen(state:IptvUiState,vm:IptvViewModel,onPlay:(Playback)->Unit,onBack:()->Unit) {
    BackHandler(onBack=onBack)
    val now=rememberNow()
    var offset by remember { mutableIntStateOf(0) }
    val start=(now/1800)*1800+offset*3600
    val end=start+3*3600
    val channels=remember(state.catalogue.liveChannels,state.settings.hidden) { state.catalogue.liveChannels.filter { "live:${it.categoryId}" !in state.settings.hidden } }
    val c=state.session!!.credentials
    Column(Modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            Pill("‹ Back",onClick=onBack);Text("TV Guide",fontSize=22.sp,fontWeight=FontWeight.Bold)
            Spacer(Modifier.weight(1f));Pill("‹ Earlier",onClick={offset=(offset-1).coerceAtLeast(0)});Pill("Later ›",onClick={offset=(offset+1).coerceAtMost(33)})
        }
        if(state.guideLoading && state.guide.isEmpty()) EmptyPanel("Loading the TV guide…")
        else if(state.guide.isEmpty()) EmptyPanel("No XMLTV programme information available.")
        else {
            Row(Modifier.fillMaxWidth()) {
                Spacer(Modifier.width(155.dp))
                repeat(6) { i->Text(clockTime(start+i*1800),Modifier.weight(1f),fontSize=12.sp,color=MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            LazyColumn(verticalArrangement=Arrangement.spacedBy(4.dp),contentPadding=PaddingValues(3.dp)) {
                itemsIndexed(channels,key={_,ch->ch.id}) { index,ch ->
                    val programs=state.guide[ch.epgId.lowercase(Locale.ROOT)].orEmpty().filter { it.end>start && it.start<end }.sortedBy { it.start }
                    Row(Modifier.fillMaxWidth().height(58.dp),horizontalArrangement=Arrangement.spacedBy(3.dp)) {
                        TvTile(Modifier.width(152.dp).fillMaxHeight(),onClick={onPlay(vm.repository.livePlayback(c,channels,index))}) {
                            Text(ch.name,Modifier.padding(8.dp),fontSize=12.sp,maxLines=3)
                        }
                        BoxWithConstraints(Modifier.weight(1f).fillMaxHeight()) {
                            val span=maxWidth
                            programs.forEach { p->
                                val x=((p.start.coerceAtLeast(start)-start).toFloat()/(end-start)).coerceIn(0f,1f)
                                val w=((p.end.coerceAtMost(end)-p.start.coerceAtLeast(start)).toFloat()/(end-start)).coerceIn(0f,1f)
                                if(w>0) TvTile(Modifier.offset(x=span*x).width(span*w).fillMaxHeight(),selected=p.start<=now && p.end>now,onClick={onPlay(vm.repository.livePlayback(c,channels,index))}) {
                                    Text(p.title,Modifier.padding(5.dp),fontSize=11.sp,maxLines=3)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
