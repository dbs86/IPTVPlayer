package com.david.iptvplayer.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date

private enum class HomeTab(val label:String) { LIVE("Live TV"),MOVIES("Movies"),SHOWS("TV Shows"),APPEARANCE("Appearance"),ACCOUNT("Account") }

@Composable
fun IptvRoot(vm:IptvViewModel=hiltViewModel()) {
    val state by vm.state.collectAsState()
    if(!state.settingsReady) { Box(Modifier.fillMaxSize().background(Color.Black));return }
    var manual by remember { mutableIntStateOf(0) }
    var playing by remember { mutableStateOf(false) }
    IptvTheme(state.settings.appearance) {
        UpdatePrompt(manual,playing)
        Surface(Modifier.fillMaxSize(),color=MaterialTheme.colorScheme.background) {
            when {
                state.restoring->Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center){CircularProgressIndicator()}
                state.session==null->LoginScreen(state.connecting,state.error,vm::connect,vm::clearError)
                else->key(state.session!!.credentials.server,state.session!!.credentials.username) { HomeScreen(state,vm,{ manual++ },{ playing=it }) }
            }
        }
    }
}
@Composable
private fun HomeScreen(state:IptvUiState,vm:IptvViewModel,checkUpdates:()->Unit,setPlaying:(Boolean)->Unit) {
    val handoff=remember { LiveHandoff() }
    DisposableEffect(Unit) { onDispose { handoff.clear();setPlaying(false) } }
    var tab by rememberSaveable { mutableStateOf(HomeTab.LIVE) }
    var playback by remember { mutableStateOf<Playback?>(null) }
    var movie by remember { mutableStateOf<Movie?>(null) }
    var series by remember { mutableStateOf<Series?>(null) }
    var guide by remember { mutableStateOf(false) }
    var browseLive by rememberSaveable { mutableStateOf(false) }
    var liveStart by rememberSaveable { mutableStateOf("all") }
    var resume by remember { mutableStateOf<ResumeEntry?>(null) }
    var resumeError by remember { mutableStateOf<String?>(null) }
    val tabFocus=remember { HomeTab.entries.associateWith { FocusRequester() } }
    val c=state.session!!.credentials
    val play: (Playback)->Unit = { playback=it }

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
    SideEffect { setPlaying(activePlayback!=null) }
    if(activePlayback!=null) {
        PlaybackScreen(activePlayback,state,vm,handoff,onBack={playback=null})
        return
    }
    // Remove the navigation focus targets while a nested route owns the remote.
    val film=movie
    val show=series
    if(film!=null || show!=null || guide) {
        Box(Modifier.fillMaxSize().padding(22.dp)) {
            when {
                film!=null -> MovieDetail(film,state,vm,{
                    playback=Playback(listOf(vm.repository.movie(c,film)),0,false)
                },{movie=null})
                show!=null -> SeriesScreen(show,state,vm,play,{series=null})
                else -> GuideScreen(state,vm,play,{guide=false})
            }
        }
        return
    }
    BackHandler(enabled=browseLive && tab==HomeTab.LIVE) { browseLive=false }
    var navReady by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        tabFocus.getValue(tab).requestFocus()
        navReady=true
    }
    Column(Modifier.fillMaxSize().padding(horizontal=22.dp,vertical=12.dp),verticalArrangement=Arrangement.spacedBy(9.dp)) {
        Row(Modifier.fillMaxWidth().height(49.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            Image(androidx.compose.ui.res.painterResource(com.david.iptvplayer.R.drawable.play_mark),null,Modifier.size(36.dp))
            Text("IPTV",fontSize=23.sp,fontWeight=FontWeight.Black)
            Spacer(Modifier.width(12.dp))
            HomeTab.entries.forEach { t->
                var focused by remember { mutableStateOf(false) }
                Column(Modifier.weight(1f).focusRequester(tabFocus.getValue(t)).onFocusChanged {
                    focused=it.isFocused
                    if(focused && navReady && tab!=t) tab=t
                }.focusable().padding(horizontal=4.dp,vertical=3.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                        if(t==HomeTab.ACCOUNT || t==HomeTab.APPEARANCE)
                            Icon(if(t==HomeTab.ACCOUNT) Icons.Default.Person else Icons.Default.Settings,null,Modifier.size(16.dp))
                        Text(t.label,fontSize=13.sp,fontWeight=if(tab==t)FontWeight.Bold else FontWeight.Medium,color=if(tab==t || focused)MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,maxLines=1)
                    }
                    Box(Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(3.dp)).background(if(tab==t)MaterialTheme.colorScheme.primary else Color.Transparent))
                }
            }
            Spacer(Modifier.width(9.dp))
            DashboardClock()
        }
        if(state.catalogueError!=null) Text(state.catalogueError!!,fontSize=11.sp,color=MaterialTheme.colorScheme.error)
        if(state.loading) LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp))
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when(tab) {
                    HomeTab.LIVE->if(browseLive) holder.SaveableStateProvider("live-$liveStart") { LiveScreen(state,vm,play,{guide=true},liveStart,handoff) } else LiveDashboard(state,vm,{ section -> liveStart=section;browseLive=true },{guide=true},{openResume(it)},{tabFocus.getValue(HomeTab.MOVIES).requestFocus()},{tabFocus.getValue(HomeTab.SHOWS).requestFocus()},play)
                    HomeTab.MOVIES->holder.SaveableStateProvider("movies") { LibraryScreen(state,vm,false,{movie=it},{series=it},{openResume(it)}) }
                    HomeTab.SHOWS->holder.SaveableStateProvider("shows") { LibraryScreen(state,vm,true,{movie=it},{series=it},{openResume(it)}) }
                    HomeTab.APPEARANCE->AppearanceScreen(state.settings.appearance,vm::appearance)
                    HomeTab.ACCOUNT->AccountScreen(state,vm,checkUpdates)
            }
        }
    }
    if(resume!=null) AlertDialog(onDismissRequest={resume=null},title={Text("Loading episode…")},confirmButton={Pill("Cancel",onClick={resume=null})})
    if(resumeError!=null) AlertDialog(onDismissRequest={resumeError=null},title={Text(resumeError!!)},confirmButton={Pill("OK",onClick={resumeError=null})})
}
@Composable
private fun LiveDashboard(state:IptvUiState,vm:IptvViewModel,browse:(String)->Unit,guide:()->Unit,resume:(ResumeEntry)->Unit,movies:()->Unit,shows:()->Unit,play:(Playback)->Unit) {
    val cat=state.catalogue
    val settings=state.settings
    val channels=remember(cat.liveChannels,settings.hidden) { cat.liveChannels.filter { "live:${it.categoryId}" !in settings.hidden } }
    val c=state.session!!.credentials
    val lookup=remember(channels) { channels.associateBy { "live:${it.id}" } }
    val recent=remember(lookup,settings.recents) { settings.recents.mapNotNull(lookup::get) }
    val favourite=remember(lookup,settings.favourites) { settings.favourites.mapNotNull(lookup::get) }
    val entries by produceState<List<ResumeEntry>>(emptyList(),cat,settings.hidden,settings.resume) {
        value=withContext(Dispatchers.Default) {
        val wanted=settings.resume.mapTo(hashSetOf()) { if(it.seriesId.isEmpty()) it.id else "series:"+it.seriesId }
        val available=hashSetOf<String>()
        if(wanted.isNotEmpty()) {
            for(m in cat.movies) if("movie:"+m.id in wanted && "movie:"+m.categoryId !in settings.hidden) available.add("movie:"+m.id)
            for(m in cat.series) if("series:"+m.id in wanted && "series:"+m.categoryId !in settings.hidden) available.add("series:"+m.id)
        }
        settings.resume.filter { (if(it.seriesId.isEmpty()) it.id else "series:"+it.seriesId) in available }
        }
    }
    LazyColumn(Modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(7.dp),contentPadding=PaddingValues(4.dp)) {
        item { StadiumHero { browse("all") } }
        if(entries.isNotEmpty()) item {
            Column {
                Text("Continue Watching",fontSize=19.sp,fontWeight=FontWeight.Bold)
                LazyRow(horizontalArrangement=Arrangement.spacedBy(10.dp),contentPadding=PaddingValues(4.dp)) {
                    items(entries,key={it.id}) { r -> ContinueCard(r) { resume(r) } }
                }
            }
        }
        item {
            Column(verticalArrangement=Arrangement.spacedBy(7.dp)) {
                Text("Categories",fontSize=17.sp,fontWeight=FontWeight.Bold)
                Row(horizontalArrangement=Arrangement.spacedBy(9.dp)) {
                    CategoryCard("All",channels.size,Icons.Default.List,Modifier.weight(1f)) { browse("all") }
                    CategoryCard("Favourites",favourite.size,Icons.Default.Favorite,Modifier.weight(1f)) { browse("fav") }
                    CategoryCard("Recently watched",recent.size,Icons.Default.Refresh,Modifier.weight(1f)) { browse("recent") }
                    CategoryCard("Movies",cat.movies.size,Icons.Default.PlayArrow,Modifier.weight(1f),movies)
                    CategoryCard("TV Shows",cat.series.size,Icons.Default.Star,Modifier.weight(1f),shows)
                }
            }
        }
        item { Pill("TV Guide",onClick=guide) }
        for((label,list) in listOf("Recently watched" to recent,"Favourites" to favourite)) {
            if(list.isNotEmpty()) item {
                Column(verticalArrangement=Arrangement.spacedBy(5.dp)) {
                    Text(label,fontSize=19.sp,fontWeight=FontWeight.Bold)
                    LazyRow(horizontalArrangement=Arrangement.spacedBy(8.dp),contentPadding=PaddingValues(4.dp)) {
                        items(list,key={it.id}) { ch->TvTile(Modifier.width(165.dp).height(100.dp),onClick={play(vm.repository.livePlayback(c,list,list.indexOf(ch)))}) {
                            Column(Modifier.fillMaxSize()) { Artwork(ch.icon,ch.name,Modifier.weight(1f).fillMaxWidth(),true);Text(ch.name,Modifier.padding(6.dp),maxLines=1,fontSize=12.sp) }
                        } }
                    }
                }
            }
        }
    }
}

@Composable
private fun AccountScreen(state:IptvUiState,vm:IptvViewModel,checkUpdates:()->Unit) {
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
        Pill("IPTV "+com.david.iptvplayer.BuildConfig.VERSION_NAME+"   ·   Check for updates",onClick=checkUpdates)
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


@Composable
private fun DashboardClock() {
    Text(clockTime(rememberNow()),fontSize=17.sp,fontWeight=FontWeight.Bold)
}
