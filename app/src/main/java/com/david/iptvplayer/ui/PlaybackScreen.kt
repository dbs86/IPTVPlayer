package com.david.iptvplayer.ui

import android.view.KeyEvent as NativeKey
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.compose.foundation.background
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.*
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import androidx.media3.ui.AspectRatioFrameLayout
import com.david.iptvplayer.data.USER_AGENT
import com.david.iptvplayer.data.model.*
import kotlinx.coroutines.delay

@OptIn(UnstableApi::class)
@Composable
fun PlaybackScreen(playback:Playback,state:IptvUiState,vm:IptvViewModel,handoff:LiveHandoff,onBack:()->Unit) {
    val context=LocalContext.current
    val items=playback.items
    var index by remember { mutableIntStateOf(playback.index.coerceIn(items.indices)) }
    var previous by remember { mutableIntStateOf(index) }
    var overlay by remember { mutableStateOf(true) }
    var overlayTick by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }
    var retry by remember { mutableIntStateOf(0) }
    val engine=remember { handoff.take() ?: Engine(context,playback.live) }
    val player=engine.player
    val prefs=remember { context.getSharedPreferences("playback",0) }
    var maximum by remember { mutableStateOf(prefs.getBoolean("maximum",true)) }
    var buffering by remember { mutableStateOf(false) }
    var format by remember(index) { mutableStateOf("") }
    LaunchedEffect(maximum) { engine.fullQuality(maximum) }
    var zoom by remember { mutableStateOf(false) }
    var sleep by remember { mutableIntStateOf(0) }
    var controlsVisible by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var digits by remember { mutableStateOf("") }
    var trackMode by remember { mutableStateOf<Int?>(null) }
    val item=remember(items,index) { items[index] }
    val timing=engine.timing
    val syncKey="sync/"+state.session!!.credentials.server.hashCode()+"/"+item.id
    var offset by remember(index) { mutableIntStateOf(if(playback.live) prefs.getInt(syncKey,0) else 0) }
    fun setDelay(ms:Int) {
        offset=ms.coerceIn(-500,500)
        if(playback.live) prefs.edit().putInt(syncKey,offset).apply()
    }
    var restartAt by remember(index) { mutableStateOf<Long?>(null) }
    SideEffect { timing.delayMs=offset }
    val initialResumes=remember { state.settings.resume.associateBy { it.id } }
    fun save(p:ExoPlayer?,i:Int) {
        if(!playback.live && p!=null && p.duration>0 && p.currentPosition>=0) {
            val v=items[i]
            vm.progress(ResumeEntry(v.id,v.title,v.artwork,p.currentPosition,p.duration,v.seriesId))
        }
    }
    fun zap(i:Int) {
        if(items.size<2) return
        save(player,index)
        previous=index;index=(i%items.size+items.size)%items.size;error=null;overlay=true;overlayTick++
    }
    fun handle(key:Int):Boolean {
        if(!playback.live) {
            if(key==NativeKey.KEYCODE_MENU || (key==NativeKey.KEYCODE_DPAD_UP && !controlsVisible)) { menu=!menu;return true }
            return false
        }
        if(menu) return false
        when(key) {
            NativeKey.KEYCODE_DPAD_UP,NativeKey.KEYCODE_CHANNEL_UP->zap(index+1)
            NativeKey.KEYCODE_DPAD_DOWN,NativeKey.KEYCODE_CHANNEL_DOWN->zap(index-1)
            NativeKey.KEYCODE_DPAD_CENTER,NativeKey.KEYCODE_ENTER-> { overlay=!overlay;overlayTick++ }
            NativeKey.KEYCODE_MENU,NativeKey.KEYCODE_DPAD_RIGHT -> { menu=true;overlay=true }
            NativeKey.KEYCODE_DPAD_LEFT -> zap(previous)
            in NativeKey.KEYCODE_0..NativeKey.KEYCODE_9-> {digits=(digits+(key-NativeKey.KEYCODE_0)).takeLast(5);overlay=true;overlayTick++}
            else -> return false
        }
        return true
    }
    BackHandler {
        if(trackMode!=null) trackMode=null else if(menu) menu=false else { save(player,index);onBack() }
    }
    DisposableEffect(player) {
        val p=player
        val owner=context as? LifecycleOwner
        val watcher=LifecycleEventObserver { _,event->
            if(event==Lifecycle.Event.ON_STOP) { save(p,index);if(playback.live) p?.stop() else p?.pause() }
            if(event==Lifecycle.Event.ON_START && playback.live && p.playbackState==Player.STATE_IDLE && p.mediaItemCount>0) { p.prepare();p.play() }
        }
        owner?.lifecycle?.addObserver(watcher)
        onDispose { owner?.lifecycle?.removeObserver(watcher);p?.release() }
    }
    LaunchedEffect(player,index,retry) {
        val p=player
        error=null
        val warm=engine.promoted && engine.previewId==item.id && p.playerError==null
        engine.promoted=false
        buffering=!warm || p.playbackState==Player.STATE_BUFFERING
        if(!warm) { p.stop();p.clearMediaItems() }
        var fallback=warm && engine.ts
        val listener=object:Player.Listener {
            override fun onPlayerError(e:PlaybackException) {
                if(!fallback && item.fallback!=null) { fallback=true;p.setMediaItem(MediaItem.fromUri(item.fallback));p.prepare();p.play() }
                else { buffering=false;error="Stream unavailable. Open options to resync.";overlay=true }
            }
            override fun onPlaybackStateChanged(playbackState:Int) {
                buffering=playbackState==Player.STATE_BUFFERING
                if(playbackState==Player.STATE_ENDED && !playback.live) {
                    vm.progress(ResumeEntry(item.id,item.title,item.artwork,p.duration,p.duration,item.seriesId))
                    if(index<items.lastIndex) { previous=index;index++ } else onBack()
                }
            }
        }
        p.addListener(listener)
        if(!warm) p.setMediaItem(MediaItem.fromUri(item.url))
        if(!playback.live) (restartAt ?: initialResumes[item.id]?.position)?.takeIf { it>0 }?.let { p.seekTo(it) }
        restartAt=null
        if(!warm) p.prepare()
        p.play()
        try {
            if(playback.live) {
                var watched=false
                var playedMs=0L
                while(true) { delay(1000);if(p.isPlaying) playedMs+=1000;if(!watched && playedMs>=3000) { vm.watched(item.id);watched=true } }
            } else while(true) { delay(10000);save(p,index) }
        } finally { p.removeListener(listener) }
    }
    LaunchedEffect(menu,overlay,index) {
        while(menu || overlay) {
            val f=player.videoFormat
            format=if(f!=null && f.height>0) "${f.width} × ${f.height}" else ""
            delay(1500)
        }
    }
    LaunchedEffect(overlayTick,index,menu,error) { if(!menu && error==null) { delay(5500);overlay=false } }
    LaunchedEffect(digits) {
        if(digits.isNotEmpty()) { delay(1000);val number=digits.toIntOrNull();val target=playback.channels.indexOfFirst { it.number==number };digits="";if(target>=0) zap(target) }
    }
    LaunchedEffect(sleep) { if(sleep>0) { delay(sleep*60000L);save(player,index);onBack() } }
    val p=player
    Box(Modifier.fillMaxSize().background(Color.Black).onPreviewKeyEvent { e->
        val native=e.nativeKeyEvent
        if(e.type==KeyEventType.KeyDown && native.repeatCount==0) handle(native.keyCode) else if(e.type==KeyEventType.KeyUp && playback.live && !menu && native.keyCode in listOf(NativeKey.KEYCODE_DPAD_UP,NativeKey.KEYCODE_DPAD_DOWN,NativeKey.KEYCODE_DPAD_CENTER,NativeKey.KEYCODE_ENTER,NativeKey.KEYCODE_CHANNEL_UP,NativeKey.KEYCODE_CHANNEL_DOWN,NativeKey.KEYCODE_DPAD_LEFT,NativeKey.KEYCODE_DPAD_RIGHT)) true else false
    }) {
        AndroidView(factory={ctx->
            object:PlayerView(ctx) {
                override fun dispatchKeyEvent(event:NativeKey):Boolean {
                    if(!playback.live && event.action==NativeKey.ACTION_DOWN && event.repeatCount==1 &&
                        (event.keyCode==NativeKey.KEYCODE_DPAD_CENTER || event.keyCode==NativeKey.KEYCODE_ENTER)) { menu=true;return true }
                    if(event.action==NativeKey.ACTION_DOWN && event.repeatCount==0 && handle(event.keyCode)) return true
                    return super.dispatchKeyEvent(event)
                }
            }.apply {
                setControllerVisibilityListener(PlayerView.ControllerVisibilityListener { visibility -> controlsVisible=visibility==android.view.View.VISIBLE })
                this.player=p;useController=!playback.live;controllerAutoShow=true;isFocusable=true;requestFocus()
            }
        },update={view->view.player=p;view.resizeMode=if(zoom) AspectRatioFrameLayout.RESIZE_MODE_ZOOM else AspectRatioFrameLayout.RESIZE_MODE_FIT},modifier=Modifier.fillMaxSize())
        if(playback.live && (overlay || error!=null)) {
            Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent,Color(0xEE05080D)))).padding(26.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(15.dp)) {
                Artwork(item.artwork,item.title,Modifier.size(74.dp).clip(RoundedCornerShape(10.dp)),true)
                Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                    Text("LIVE  •  ${index+1} of ${items.size}    $format",color=Color(0xFFFA6475),fontSize=12.sp,fontWeight=FontWeight.Bold)
                    Text(item.title,color=Color.White,fontSize=24.sp,fontWeight=FontWeight.Bold)
                    Text(error ?: "↑ ↓  Channel     ←  Last channel     →  Options     OK  Info",fontSize=12.sp,color=Color.LightGray)
                }
            }
        } else if(!playback.live) {
            if(overlay || controlsVisible) Text(item.title+"  ·  ↑ Options",Modifier.align(Alignment.TopStart).background(Color.Black.copy(alpha=.65f)).padding(13.dp),color=Color.White,fontSize=16.sp)
            if(error!=null) Text(error!!,Modifier.align(Alignment.Center).background(Color.Black).padding(15.dp),color=Color.White)
        }
        if(buffering && error==null) CircularProgressIndicator(Modifier.align(Alignment.Center))
        if(digits.isNotBlank()) Text(digits,Modifier.align(Alignment.TopEnd).padding(25.dp).background(Color.Black).padding(15.dp),color=Color.White,fontSize=30.sp)
        if(menu) AlertDialog(onDismissRequest={menu=false},title={Text("Playback options")},text={
            Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(7.dp)) {
                Pill("Resync audio and video",onClick={
                    if(!playback.live) restartAt=p?.currentPosition
                    retry++;menu=false
                })
                Pill(if(maximum) "Highest supported quality  $format" else "Adaptive quality  $format",onClick={
                    maximum=!maximum
                    prefs.edit().putBoolean("maximum",maximum).apply()
                })
                Text("Picture delay  $offset ms",fontWeight=FontWeight.Bold)
                Text("Sound late? Delay the picture. Sound early? Advance it.",fontSize=12.sp)
                Row(horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                    Pill("−25 ms",onClick={setDelay(offset-25)})
                    Pill("Reset",onClick={setDelay(0)})
                    Pill("+25 ms",onClick={setDelay(offset+25)})
                }
                Pill(if(zoom) "Picture: Zoom" else "Picture: Fit",onClick={zoom=!zoom})
                Pill("Audio tracks",onClick={trackMode=C.TRACK_TYPE_AUDIO})
                Pill("Subtitle tracks",onClick={trackMode=C.TRACK_TYPE_TEXT})
                Pill(if(sleep==0) "Sleep timer: Off" else "Sleep timer: $sleep min",onClick={sleep=when(sleep){0->30;30->60;60->90;else->0}})

                if(playback.live) Pill("Last channel",onClick={zap(previous);menu=false})
            }
        },confirmButton={Pill("Close",onClick={menu=false})})
        if(trackMode!=null) {
            val type=trackMode!!
            val groups=p.currentTracks.groups.filter { it.type==type }
            AlertDialog(onDismissRequest={trackMode=null},title={Text(if(type==C.TRACK_TYPE_AUDIO)"Audio" else "Subtitles")},text={
                Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(5.dp)) {
                    if(type==C.TRACK_TYPE_TEXT) Pill("Off",onClick={p.trackSelectionParameters=p.trackSelectionParameters.buildUpon().setTrackTypeDisabled(type,true).build();trackMode=null})
                    groups.forEach { group -> for(i in 0 until group.length) {
                        val format=group.getTrackFormat(i)
                        if(group.isTrackSupported(i)) Pill(format.label ?: format.language ?: "Track ${i+1}",group.isTrackSelected(i),onClick={
                            p.trackSelectionParameters=p.trackSelectionParameters.buildUpon().setTrackTypeDisabled(type,false).clearOverridesOfType(type).addOverride(TrackSelectionOverride(group.mediaTrackGroup,i)).build();trackMode=null
                        })
                    } }
                    if(groups.isEmpty()) Text("No tracks available")
                }
            },confirmButton={Pill("Close",onClick={trackMode=null})})
        }
    }
}
