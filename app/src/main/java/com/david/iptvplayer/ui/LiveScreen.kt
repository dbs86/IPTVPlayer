package com.david.iptvplayer.ui

import androidx.annotation.OptIn
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.*
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.ui.PlayerView
import com.david.iptvplayer.R
import com.david.iptvplayer.data.USER_AGENT
import com.david.iptvplayer.data.model.*
import com.david.iptvplayer.ui.theme.LocalAppearance
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

@Composable
fun LiveScreen(state:IptvUiState,vm:IptvViewModel,onPlay:(Playback)->Unit,onGuide:()->Unit,initialCategory:String,handoff:LiveHandoff) {
    val c=state.session!!.credentials
    val cat=state.catalogue
    val settings=state.settings
    val appearance=LocalAppearance.current
    val now=rememberNow()
    val all=remember(cat.liveChannels,settings.hidden) { cat.liveChannels.filter { "live:${it.categoryId}" !in settings.hidden } }
    var category by rememberSaveable(initialCategory) { mutableStateOf(initialCategory) }
    var query by rememberSaveable { mutableStateOf("") }
    var programmeQuery by rememberSaveable { mutableStateOf("") }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    val fav=remember { FocusRequester() }
    val firstResult=remember { FocusRequester() }
    val groups=remember(all) { all.groupBy { it.categoryId } }
    val byId=remember(all) { all.associateBy { "live:${it.id}" } }
    val favourites=remember(byId,settings.favourites) { settings.favourites.mapNotNull(byId::get).sortedBy { it.number } }
    val recent=remember(byId,settings.recents) { settings.recents.mapNotNull(byId::get) }
    val filtered=remember(all,category,query,favourites,recent) {
        val base=when(category) {
            "all"->all
            "fav"->favourites
            "recent"->recent
            else->groups[category].orEmpty()
        }
        if(query.isBlank())base else base.filter { it.name.contains(query,true) || it.number.toString()==query }
    }
    val searching=programmeQuery.isNotBlank()
    val term=programmeQuery.trim()
    val hits by produceState<List<ProgrammeHit>>(emptyList(),all,state.guide,programmeQuery,now/60) {
        val searchText=term
        if(searchText.isEmpty()) { value=emptyList();return@produceState }
        delay(180)
        value=withContext(Dispatchers.Default) {
            all.flatMap { ch ->
                state.guide[ch.epgId.lowercase(Locale.ROOT)].orEmpty()
                    .filter { it.end>now && it.title.contains(searchText,true) }.map { ProgrammeHit(ch,it) }
            }.sortedBy { it.programme.start }.take(1500)
        }
    }
    val selection=remember(filtered) { if(filtered===all) byId else filtered.associateBy { "live:"+it.id } }
    val selected=remember(searching,hits,filtered,selectedId) {
        if(searching) hits.firstOrNull { it.channel.id==selectedId }?.channel ?: hits.firstOrNull()?.channel
        else selection["live:"+selectedId] ?: filtered.firstOrNull()
    }
    var short by remember(selected?.id) { mutableStateOf<List<Programme>>(emptyList()) }
    LaunchedEffect(selected?.id) {
        delay(450)
        selected?.let { ch -> short=try { vm.repository.shortEpg(c,ch.id) } catch(e:CancellationException) { throw e } catch(_:Exception) { emptyList() } }
    }
    LaunchedEffect(cat.liveChannels.size) { vm.startGuide() }
    fun play(ch:LiveChannel,playlist:List<LiveChannel>,index:Int=playlist.indexOfFirst { it.id==ch.id }.coerceAtLeast(0)) {
        if(playlist.isNotEmpty()) {
            handoff.select(vm.repository.live(c,ch))
            onPlay(vm.repository.livePlayback(c,playlist,index))
        }
    }
    Row(Modifier.fillMaxSize(),horizontalArrangement=Arrangement.spacedBy(12.dp)) {
        LazyColumn(Modifier.width(142.dp).fillMaxHeight(),verticalArrangement=Arrangement.spacedBy(5.dp),contentPadding=PaddingValues(3.dp)) {
            item { Pill("TV Guide",modifier=Modifier.fillMaxWidth(),onClick=onGuide) }
            val categories=listOf(Category("all","All"),Category("fav","Favourites"),Category("recent","Recently watched"))+cat.liveCategories.filter { (groups[it.id]?.size ?:0)>0 }
            items(categories.distinctBy { it.id },key={it.id}) { entry ->
                val count=when(entry.id) {"all"->all.size;"fav"->favourites.size;"recent"->recent.size;else->groups[entry.id]?.size ?:0}
                TvTile(Modifier.fillMaxWidth(),category==entry.id,onFocus={category=entry.id;query="";programmeQuery=""},onClick={category=entry.id;query="";programmeQuery=""}) {
                    Column(Modifier.padding(9.dp)) { Text(entry.name,maxLines=2,fontSize=13.sp,fontWeight=FontWeight.Medium);Text("$count",fontSize=10.sp,color=MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            }
        }
        Column(Modifier.width(appearance.width.dp.coerceAtMost(420.dp)).fillMaxHeight(),verticalArrangement=Arrangement.spacedBy(5.dp)) {
            SearchBox("Search channels",query,{query=it;programmeQuery=""},Modifier.fillMaxWidth(),{runCatching { firstResult.requestFocus() }})
            SearchBox("Search programmes",programmeQuery,{programmeQuery=it;query=""},Modifier.fillMaxWidth(),{runCatching { firstResult.requestFocus() }})
            if(searching && hits.isEmpty()) EmptyPanel(if(state.guideLoading || !state.guideReady) "Loading the TV guide…" else if(state.guide.isEmpty()) "Provider has no TV guide." else "No matching programmes.")
            else if(!searching && filtered.isEmpty()) EmptyPanel(if(state.loading) "Loading channels…" else "No channels in this list.")
            else LazyColumn(Modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(5.dp),contentPadding=PaddingValues(4.dp)) {
                if(searching) itemsIndexed(hits,key={i,h->"${h.channel.id}:${h.programme.start}:$i"}) { i,hit ->
                    TvTile(Modifier.fillMaxWidth().then(if(i==0) Modifier.focusRequester(firstResult) else Modifier).focusProperties { right=fav },
                        selected?.id==hit.channel.id,onFocus={selectedId=hit.channel.id},onClick={play(hit.channel,all)}) {
                        Column(Modifier.padding(10.dp)) { Text(hit.programme.title,maxLines=appearance.lines,overflow=TextOverflow.Ellipsis,fontWeight=FontWeight.SemiBold,fontSize=14.sp)
                            Text("${clockTime(hit.programme.start)} · ${hit.channel.name}",color=MaterialTheme.colorScheme.onSurfaceVariant,fontSize=12.sp,maxLines=appearance.lines,overflow=TextOverflow.Ellipsis) }
                    }
                } else itemsIndexed(filtered,key={_,ch->ch.id}) { i,ch ->
                    TvTile(Modifier.fillMaxWidth().then(if(i==0) Modifier.focusRequester(firstResult) else Modifier).focusProperties { right=fav },
                        selected?.id==ch.id,onFocus={selectedId=ch.id},onClick={play(ch,filtered,i)}) {
                        Row(Modifier.padding(8.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                            Text(if(ch.number>0) ch.number.toString() else "–",Modifier.width(32.dp),fontSize=11.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)
                            Artwork(ch.icon,ch.name,Modifier.size(43.dp).clip(RoundedCornerShape(7.dp)),true)
                            Text(ch.name,Modifier.weight(1f),fontSize=13.sp,maxLines=appearance.lines,overflow=TextOverflow.Ellipsis)
                            if("live:${ch.id}" in settings.favourites) Text("★",color=Color(0xFFE7BC65))
                        }
                    }
                }
            }
        }
        Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(9.dp)) {
            if(selected!=null) {
                val ch=selected
                val item=remember(c,ch) { vm.repository.live(c,ch) }
                if(appearance.preview) Preview(item,handoff,Modifier.fillMaxWidth().aspectRatio(16f/9f)) else Artwork(ch.icon,ch.name,Modifier.fillMaxWidth().aspectRatio(16f/9f).clip(RoundedCornerShape(10.dp)),true)
                Text(ch.name,fontSize=21.sp,fontWeight=FontWeight.Bold)
                Text(if(ch.number>0) "Channel ${ch.number}" else "Live TV",color=MaterialTheme.colorScheme.onSurfaceVariant,fontSize=12.sp)
                Pill(if("live:${ch.id}" in settings.favourites) "★  Remove favourite" else "☆  Add to favourites",modifier=Modifier.focusRequester(fav),onClick={vm.favourite("live:${ch.id}")})
                val programmes=short.ifEmpty { state.guide[ch.epgId.lowercase(Locale.ROOT)].orEmpty() }
                val current=programmes.firstOrNull { it.start<=now && it.end>now }
                val next=programmes.firstOrNull { it.start>now }
                ProgrammeCard("ON NOW",current,now)
                ProgrammeCard("NEXT",next,now)
            } else EmptyPanel("Select a channel")
        }
    }
}
@Composable
private fun ProgrammeCard(label:String,p:Programme?,now:Long) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surface).padding(11.dp),verticalArrangement=Arrangement.spacedBy(5.dp)) {
        Text(label,color=MaterialTheme.colorScheme.primary,fontWeight=FontWeight.Bold,fontSize=11.sp)
        Text(p?.title ?: "No programme information",fontSize=14.sp,fontWeight=FontWeight.SemiBold)
        if(p!=null) {
            Text("${clockTime(p.start)} – ${clockTime(p.end)}",fontSize=11.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)
            if(p.start<=now && now<p.end) LinearProgressIndicator(progress={((now-p.start).toFloat()/(p.end-p.start)).coerceIn(0f,1f)},modifier=Modifier.fillMaxWidth())
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun Preview(item:PlayItem,handoff:LiveHandoff,modifier:Modifier) {
    val context=LocalContext.current
    var player by remember(item.id) { mutableStateOf<ExoPlayer?>(null) }
    var frame by remember(item.id) { mutableStateOf(false) }
    LaunchedEffect(item.id) {
        delay(900)
        val engine=Engine(context,true)
        handoff.preview=engine
        engine.previewId=item.id
        val p=engine.player
        player=p
        p.volume=0f
        p.trackSelectionParameters=p.trackSelectionParameters.buildUpon()
            .setMaxVideoSize(640,360).setMaxVideoBitrate(800000).build()
        val listener=object:Player.Listener {
            override fun onRenderedFirstFrame() { frame=true }
            override fun onPlayerError(error:PlaybackException) {
                if(!engine.ts && item.fallback!=null) {
                    engine.ts=true
                    p.setMediaItem(MediaItem.fromUri(item.fallback))
                    p.prepare()
                    p.play()
                } else { frame=false;p.stop() }
            }
        }
        engine.previewListener=listener
        p.addListener(listener)
        p.setMediaItem(MediaItem.fromUri(item.url))
        p.prepare()
        p.play()
        try { kotlinx.coroutines.awaitCancellation() } finally {
            if(handoff.preview===engine) {
                handoff.preview=null
                engine.detachPreview()
                p.release()
            }
            player=null
        }
    }
    DisposableEffect(player) {
        val owner=context as? LifecycleOwner
        val p=player
        val watcher=LifecycleEventObserver { _,event->
            if(event==Lifecycle.Event.ON_STOP) { p?.stop();frame=false }
            if(event==Lifecycle.Event.ON_START && p!=null && p.playbackState==Player.STATE_IDLE && p.playerError==null) { p.prepare();p.play() }
        }
        owner?.lifecycle?.addObserver(watcher)
        onDispose { owner?.lifecycle?.removeObserver(watcher) }
    }
    Box(modifier.clip(RoundedCornerShape(10.dp)).background(Color.Black)) {
        val p=player
        if(p!=null) AndroidView(factory={ctx-> (android.view.LayoutInflater.from(ctx).inflate(R.layout.preview_player,null) as PlayerView).apply { useController=false;this.player=p;isFocusable=false;descendantFocusability=android.view.ViewGroup.FOCUS_BLOCK_DESCENDANTS } },update={it.player=p},onReset=null,onRelease={it.player=null},modifier=Modifier.fillMaxSize())
        if(!frame) Artwork(item.artwork,item.title,Modifier.fillMaxSize(),true)
    }
}
