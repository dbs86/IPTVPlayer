package com.david.iptvplayer.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.hilt.navigation.compose.hiltViewModel
import com.david.iptvplayer.data.model.*
import com.david.iptvplayer.ui.theme.IptvTheme
import kotlinx.coroutines.CancellationException
import java.text.DateFormat
import java.util.Date

private enum class HomeTab(val label:String) { LIVE("Live TV"),MOVIES("Movies"),SHOWS("TV Shows"),APPEARANCE("Appearance"),ACCOUNT("Account") }

@Composable
fun IptvRoot(vm:IptvViewModel=hiltViewModel()) {
    val state by vm.state.collectAsState()
    if(!state.settingsReady) { Box(Modifier.fillMaxSize().background(Color.Black));return }
    IptvTheme(state.settings.appearance) {
        Surface(Modifier.fillMaxSize(),color=MaterialTheme.colorScheme.background) {
            when {
                state.restoring->Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center){CircularProgressIndicator()}
                state.session==null->LoginScreen(state.connecting,state.error,vm::connect,vm::clearError)
                else->key(state.session!!.credentials.server,state.session!!.credentials.username) { HomeScreen(state,vm) }
            }
        }
    }
}
@Composable
private fun HomeScreen(state:IptvUiState,vm:IptvViewModel) {
    var tab by rememberSaveable { mutableStateOf(HomeTab.LIVE) }
    var playback by remember { mutableStateOf<Playback?>(null) }
    var movie by remember { mutableStateOf<Movie?>(null) }
    var series by remember { mutableStateOf<Series?>(null) }
    var guide by remember { mutableStateOf(false) }
    var browseLive by rememberSaveable { mutableStateOf(false) }
    var resume by remember { mutableStateOf<ResumeEntry?>(null) }
    var resumeError by remember { mutableStateOf<String?>(null) }
    val tabFocus=remember { HomeTab.entries.associateWith { FocusRequester() } }
    val c=state.session!!.credentials
    val play: (Playback)->Unit = { playback=it }
    fun closeDetails() { movie=null;series=null;guide=false }
    fun openResume(entry:ResumeEntry) {
        if(entry.seriesId.isBlank()) state.catalogue.movies.firstOrNull { "movie:${it.id}"==entry.id }?.let { movie=it;playback=Playback(listOf(vm.repository.movie(c,it)),0,false) }
        else { resume=entry;resumeError=null }
    }
    LaunchedEffect(resume) {
        val r=resume ?: return@LaunchedEffect
        val show=state.catalogue.series.firstOrNull { it.id==r.seriesId }
        try {
            if(show==null) throw IllegalStateException()
            val detail=vm.repository.seriesDetail(c,show.id)
            val episode=detail.episodes.firstOrNull { "episode:${it.id}"==r.id } ?: throw IllegalStateException()
            val episodes=detail.episodes.filter { it.season==episode.season }
            series=show;playback=Playback(episodes.map { vm.repository.episode(c,show,it) },episodes.indexOf(episode),false)
        } catch(e:CancellationException) { throw e } catch(_:Exception) { resumeError="Could not resume this episode." }
        resume=null
    }
    val holder=rememberSaveableStateHolder()
    val activePlayback=playback
    if(activePlayback!=null) {
        PlaybackScreen(activePlayback,state,vm,onBack={playback=null})
        return
    }
    BackHandler(enabled=browseLive && tab==HomeTab.LIVE && !guide && movie==null && series==null) { browseLive=false }
    val now=rememberNow()
    val requestTab=movie==null && series==null && !guide
    LaunchedEffect(requestTab) { if(requestTab) runCatching { tabFocus.getValue(tab).requestFocus() } }
    Column(Modifier.fillMaxSize().padding(horizontal=22.dp,vertical=12.dp),verticalArrangement=Arrangement.spacedBy(9.dp)) {
        Row(Modifier.fillMaxWidth().height(49.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(34.dp).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.primary),contentAlignment=Alignment.Center) {
                Text("▶",color=MaterialTheme.colorScheme.onPrimary,fontSize=23.sp,fontWeight=FontWeight.Black)
            }
            Text("IPTV",fontSize=23.sp,fontWeight=FontWeight.Black)
            Spacer(Modifier.width(12.dp))
            HomeTab.entries.forEach { t->
                var focused by remember { mutableStateOf(false) }
                Column(Modifier.weight(1f).focusRequester(tabFocus.getValue(t)).onFocusChanged {
                    focused=it.isFocused
                    if(focused && tab!=t) { tab=t;closeDetails() }
                }.focusable().padding(horizontal=4.dp,vertical=3.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(6.dp)) {
                    Text(t.label,fontSize=13.sp,fontWeight=if(tab==t)FontWeight.Bold else FontWeight.Medium,color=if(tab==t || focused)MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,maxLines=1)
                    Box(Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(3.dp)).background(if(tab==t)MaterialTheme.colorScheme.primary else Color.Transparent))
                }
            }
            Spacer(Modifier.width(9.dp))
            Text(clockTime(now),fontSize=17.sp,fontWeight=FontWeight.Bold)
        }
        if(state.catalogueError!=null) Text(state.catalogueError!!,fontSize=11.sp,color=MaterialTheme.colorScheme.error)
        if(state.loading) LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp))
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                guide->GuideScreen(state,vm,play,{guide=false})
                movie!=null->MovieDetail(movie!!,state,vm,{playback=Playback(listOf(vm.repository.movie(c,movie!!)),0,false)},{movie=null})
                series!=null->SeriesScreen(series!!,state,vm,play,{series=null})
                else->when(tab) {
                    HomeTab.LIVE->if(browseLive) holder.SaveableStateProvider("live") { LiveScreen(state,vm,play,{guide=true}) } else LiveDashboard(state,vm,{browseLive=true},{guide=true},{openResume(it)},{tabFocus.getValue(HomeTab.MOVIES).requestFocus()},{tabFocus.getValue(HomeTab.SHOWS).requestFocus()},play)
                    HomeTab.MOVIES->holder.SaveableStateProvider("movies") { LibraryScreen(state,vm,false,{movie=it},{series=it},{openResume(it)}) }
                    HomeTab.SHOWS->holder.SaveableStateProvider("shows") { LibraryScreen(state,vm,true,{movie=it},{series=it},{openResume(it)}) }
                    HomeTab.APPEARANCE->AppearanceScreen(state.settings.appearance,vm::appearance)
                    HomeTab.ACCOUNT->AccountScreen(state,vm)
                }
            }
        }
    }
    if(resume!=null) AlertDialog(onDismissRequest={resume=null},title={Text("Loading episode…")},confirmButton={Pill("Cancel",onClick={resume=null})})
    if(resumeError!=null) AlertDialog(onDismissRequest={resumeError=null},title={Text(resumeError!!)},confirmButton={Pill("OK",onClick={resumeError=null})})
}
@Composable
private fun LiveDashboard(state:IptvUiState,vm:IptvViewModel,browse:()->Unit,guide:()->Unit,resume:(ResumeEntry)->Unit,movies:()->Unit,shows:()->Unit,play:(Playback)->Unit) {
    val cat=state.catalogue
    val settings=state.settings
    val channels=cat.liveChannels.filter { "live:${it.categoryId}" !in settings.hidden }
    val c=state.session!!.credentials
    val featured=channels.firstOrNull { it.icon.isNotBlank() }
    LazyColumn(Modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(12.dp),contentPadding=PaddingValues(4.dp)) {
        item {
            Hero("Live TV",featured?.icon.orEmpty(),"Your favourite channels, live.  •  ${channels.size} channels","","Browse channels",browse)
        }
        val entries=settings.resume.filter { r->if(r.seriesId.isNotBlank())cat.series.any { it.id==r.seriesId && "series:${it.categoryId}" !in settings.hidden } else cat.movies.any { "movie:${it.id}"==r.id && "movie:${it.categoryId}" !in settings.hidden } }
        if(entries.isNotEmpty()) item {
            Column(verticalArrangement=Arrangement.spacedBy(6.dp)) {
                Text("Continue Watching",fontSize=19.sp,fontWeight=FontWeight.Bold)
                LazyRow(horizontalArrangement=Arrangement.spacedBy(10.dp),contentPadding=PaddingValues(4.dp)) {
                    items(entries,key={it.id}) { r->
                        TvTile(Modifier.width(200.dp).height(100.dp),onClick={resume(r)}) {
                            Column(Modifier.fillMaxSize()) { Artwork(r.artwork,r.title,Modifier.weight(1f).fillMaxWidth());Text(r.title,Modifier.padding(6.dp),maxLines=1,fontSize=12.sp)
                                if(r.duration>0) LinearProgressIndicator(progress={(r.position.toFloat()/r.duration).coerceIn(0f,1f)},modifier=Modifier.fillMaxWidth()) }
                        }
                    }
                }
            }
        }
        item {
            Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                Text("Categories",fontSize=19.sp,fontWeight=FontWeight.Bold)
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    listOf(Triple("▣  Channels",channels.size,browse),Triple("▤  TV Guide",state.guide.size,guide),Triple("▶  Movies",cat.movies.size,movies),Triple("▣  TV Shows",cat.series.size,shows)).forEach { (title,count,action)->
                        TvTile(Modifier.weight(1f).height(68.dp),onClick=action) {
                            Column(Modifier.padding(10.dp)) { Text(title,fontSize=14.sp,fontWeight=FontWeight.Bold);Text("$count",color=MaterialTheme.colorScheme.onSurfaceVariant,fontSize=12.sp) }
                        }
                    }
                }
            }
        }
        val recent=settings.recents.mapNotNull { id->channels.firstOrNull { "live:${it.id}"==id } }
        val favourite=channels.filter { "live:${it.id}" in settings.favourites }
        for((label,list) in listOf("Recently watched" to recent,"Favourites" to favourite)) {
            if(list.isNotEmpty()) item {
                Column(verticalArrangement=Arrangement.spacedBy(5.dp)) {
                    Text(label,fontSize=19.sp,fontWeight=FontWeight.Bold)
                    LazyRow(horizontalArrangement=Arrangement.spacedBy(8.dp),contentPadding=PaddingValues(4.dp)) {
                        items(list,key={it.id}) { ch->TvTile(Modifier.width(165.dp).height(100.dp),onClick={play(Playback(list.map { vm.repository.live(c,it) },list.indexOf(ch),true))}) {
                            Column(Modifier.fillMaxSize()) { Artwork(ch.icon,ch.name,Modifier.weight(1f).fillMaxWidth(),true);Text(ch.name,Modifier.padding(6.dp),maxLines=1,fontSize=12.sp) }
                        } }
                    }
                }
            }
        }
    }
}

@Composable
private fun AccountScreen(state:IptvUiState,vm:IptvViewModel) {
    val session=state.session!!
    var manage by remember { mutableStateOf(false) }
    var logout by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(9.dp)) {
        Text("Provider account",fontSize=24.sp,fontWeight=FontWeight.Bold)
        val account=session.accountInfo
        val expiry=account.expiryDate.toLongOrNull()?.takeIf { it>0 }?.let { DateFormat.getDateInstance().format(Date(it*1000)) } ?: account.expiryDate
        listOf("Status" to account.status,"Expiry" to expiry,"Connections" to "${account.activeConnections} active / ${account.maxConnections} allowed","Server" to account.serverAddress,"Username" to session.credentials.username).forEach { (label,value)->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surface).padding(10.dp),horizontalArrangement=Arrangement.SpaceBetween) {Text(label,color=MaterialTheme.colorScheme.onSurfaceVariant,fontSize=13.sp);Text(value,fontSize=13.sp)}
        }
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            Pill(if(state.loading) "Refreshing…" else "Refresh catalogue",onClick=vm::refresh)
            Pill(if(manage) "Close category settings" else "Manage categories",onClick={manage=!manage})
            Pill("Log out",onClick={logout=true})
        }
        if(manage) {
            for((prefix,categories) in listOf("live:" to state.catalogue.liveCategories,"movie:" to state.catalogue.movieCategories,"series:" to state.catalogue.seriesCategories)) {
                Text(when(prefix){"live:"->"Live TV";"movie:"->"Movies";else->"TV Shows"},fontWeight=FontWeight.Bold)
                categories.forEach { category ->
                    val key=prefix+category.id
                    Pill((if(key in state.settings.hidden) "Hidden  ·  " else "Visible  ·  ")+category.name,onClick={vm.hide(key)})
                }
            }
        }
    }
    if(logout) AlertDialog(onDismissRequest={logout=false},title={Text("Log out?")},text={Text("This clears the saved login, favourites and viewing history.")},confirmButton={Pill("Log out",onClick=vm::logout)},dismissButton={Pill("Cancel",onClick={logout=false})})
}
