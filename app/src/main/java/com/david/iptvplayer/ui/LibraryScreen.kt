package com.david.iptvplayer.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.david.iptvplayer.data.model.*
import kotlinx.coroutines.CancellationException

data class PosterItem(val id:String,val title:String,val image:String,val rating:String,val categoryId:String,val added:Long,val plot:String)
@Composable
fun LibraryScreen(state:IptvUiState,vm:IptvViewModel,shows:Boolean,onMovie:(Movie)->Unit,onSeries:(Series)->Unit,onResume:(ResumeEntry)->Unit) {
    val catalog=state.catalogue
    val prefix=if(shows) "series:" else "movie:"
    val categories=if(shows) catalog.seriesCategories else catalog.movieCategories
    val visible=remember(catalog,shows,state.settings.hidden) {
        if(shows) catalog.series.filter { "series:${it.categoryId}" !in state.settings.hidden }.map { PosterItem(it.id,it.name,it.poster,it.rating,it.categoryId,it.added,it.plot) }
        else catalog.movies.filter { "movie:${it.categoryId}" !in state.settings.hidden }.map { PosterItem(it.id,it.name,it.poster,it.rating,it.categoryId,it.added,it.plot) }
    }
    var category by rememberSaveable(shows) { mutableStateOf("all") }
    var search by rememberSaveable(shows) { mutableStateOf("") }
    val results=remember(visible,category,search,state.settings.favourites) {
        if(search.isNotBlank()) visible.filter { it.title.contains(search,true) }
        else when(category) {
            "all"->visible
            "recent"->visible.sortedByDescending { it.added }.take(250)
            "my"->visible.filter { prefix+it.id in state.settings.favourites }
            else->visible.filter { it.categoryId==category }
        }
    }
    val resume=state.settings.resume.filter { r -> if(shows) r.seriesId.isNotBlank() && visible.any { it.id==r.seriesId } else r.id.startsWith("movie:") && visible.any { prefix+it.id==r.id } }
    val focusResult=remember { FocusRequester() }
    fun detail(item:PosterItem) {
        if(shows) catalog.series.firstOrNull { it.id==item.id }?.let(onSeries)
        else catalog.movies.firstOrNull { it.id==item.id }?.let(onMovie)
    }
    Column(Modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(8.dp)) {
        LazyRow(horizontalArrangement=Arrangement.spacedBy(7.dp),contentPadding=PaddingValues(4.dp),verticalAlignment=Alignment.CenterVertically) {
            item { Pill("All",category=="all" && search.isBlank(),onClick={category="all";search=""}) }
            item { SearchBox(if(shows) "Search shows" else "Search movies",search,{search=it;category="all"},Modifier.width(172.dp),{runCatching { focusResult.requestFocus() }}) }
            item { Pill("My List",category=="my",onClick={category="my";search=""}) }
            item { Pill("Recently added",category=="recent",onClick={category="recent";search=""}) }
            val ids=visible.map { it.categoryId }.toSet()
            items(categories.filter { it.id in ids }.distinctBy { it.id },key={it.id}) { entry -> Pill(entry.name,category==entry.id,onClick={category=entry.id;search=""}) }
        }
        var hero by remember(shows) { mutableStateOf<PosterItem?>(null) }
        val featured=hero?.takeIf { it in results } ?: results.firstOrNull()
        if(results.isEmpty()) EmptyPanel(if(state.loading) "Loading library…" else "No matching content.")
        else LazyVerticalGrid(columns=GridCells.Adaptive(140.dp),modifier=Modifier.fillMaxSize(),horizontalArrangement=Arrangement.spacedBy(10.dp),verticalArrangement=Arrangement.spacedBy(9.dp),contentPadding=PaddingValues(5.dp)) {
            if(category=="all" && search.isBlank()) {
                featured?.let { f ->
                    item(span={GridItemSpan(maxLineSpan)}) {
                        Hero(f.title,f.image,f.plot.ifBlank { if(shows) "Explore seasons and episodes" else "Explore your movie library" },f.rating,"View details",{detail(f)})
                    }
                }
                if(resume.isNotEmpty()) item(span={GridItemSpan(maxLineSpan)}) {
                    Column(verticalArrangement=Arrangement.spacedBy(5.dp)) {
                        Text("Continue Watching",fontSize=19.sp,fontWeight=FontWeight.Bold)
                        LazyRow(horizontalArrangement=Arrangement.spacedBy(9.dp),contentPadding=PaddingValues(4.dp)) {
                            items(resume,key={it.id}) { r ->
                                TvTile(Modifier.width(205.dp).height(112.dp),onClick={onResume(r)}) {
                                    Box(Modifier.fillMaxSize()) {
                                        Artwork(r.artwork,r.title,Modifier.fillMaxSize())
                                        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent,Color.Black.copy(alpha=.92f)))))
                                        Column(Modifier.align(Alignment.BottomStart).padding(9.dp)) {
                                            Text(r.title,color=Color.White,maxLines=2,overflow=TextOverflow.Ellipsis,fontSize=12.sp,fontWeight=FontWeight.Bold)
                                            if(r.duration>0) LinearProgressIndicator(progress={(r.position.toFloat()/r.duration).coerceIn(0f,1f)},modifier=Modifier.fillMaxWidth())
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            itemsIndexed(results,key={_,p->p.id}) { index,p ->
                TvTile(Modifier.fillMaxWidth().then(if(index==0) Modifier.focusRequester(focusResult) else Modifier),onFocus={hero=p},onClick={detail(p)}) {
                    Column(Modifier.padding(4.dp),verticalArrangement=Arrangement.spacedBy(5.dp)) {
                        Artwork(p.image,p.title,Modifier.fillMaxWidth().aspectRatio(2f/3f).clip(RoundedCornerShape(7.dp)))
                        Text(p.title,Modifier.padding(horizontal=4.dp),maxLines=2,overflow=TextOverflow.Ellipsis,fontSize=13.sp,fontWeight=FontWeight.SemiBold)
                        Text((if(prefix+p.id in state.settings.favourites) "♥  " else "")+(if(p.rating.isNotBlank()) "★ ${p.rating}" else ""),Modifier.padding(horizontal=4.dp),fontSize=11.sp,color=MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}
@Composable
fun Hero(title:String,image:String,detail:String,rating:String,action:String,onClick:()->Unit) {
    Box(Modifier.fillMaxWidth().height(184.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surface)) {
        Artwork(image,title,Modifier.align(Alignment.CenterEnd).fillMaxHeight().fillMaxWidth(.65f))
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(MaterialTheme.colorScheme.background,MaterialTheme.colorScheme.background.copy(alpha=.95f),MaterialTheme.colorScheme.background.copy(alpha=.25f),Color.Transparent))))
        Column(Modifier.align(Alignment.CenterStart).fillMaxWidth(.64f).padding(17.dp),verticalArrangement=Arrangement.spacedBy(7.dp)) {
            Text(title,fontSize=27.sp,fontWeight=FontWeight.Bold,maxLines=2,overflow=TextOverflow.Ellipsis)
            if(rating.isNotBlank()) Text("★ $rating",color=MaterialTheme.colorScheme.primary,fontSize=12.sp)
            Text(detail,fontSize=13.sp,maxLines=2,overflow=TextOverflow.Ellipsis,color=MaterialTheme.colorScheme.onSurfaceVariant)
            Pill("▶  $action",selected=true,onClick=onClick)
        }
    }
}
@Composable
fun MovieDetail(movie:Movie,state:IptvUiState,vm:IptvViewModel,onPlay:()->Unit,onBack:()->Unit) {
    BackHandler(onBack=onBack)
    val key="movie:${movie.id}"
    var info by remember(movie.id) { mutableStateOf<MovieDetailData?>(null) }
    LaunchedEffect(movie.id) { info=try { vm.repository.movieDetail(state.session!!.credentials,movie.id) } catch(e:CancellationException) { throw e } catch(_:Exception) { null } }
    val requester=remember { FocusRequester() }
    LaunchedEffect(Unit) { requester.requestFocus() }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(15.dp)) {
        Pill("‹ Back",modifier=Modifier.focusRequester(requester),onClick=onBack)
        info?.backdrop?.takeIf { it.isNotBlank() }?.let { Artwork(it,movie.name,Modifier.fillMaxWidth().height(135.dp).clip(RoundedCornerShape(12.dp))) }
        Row(horizontalArrangement=Arrangement.spacedBy(20.dp)) {
            Artwork(movie.poster,movie.name,Modifier.width(175.dp).aspectRatio(2f/3f).clip(RoundedCornerShape(12.dp)))
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                Text(movie.name,fontSize=30.sp,fontWeight=FontWeight.Bold)
                if(movie.rating.isNotBlank()) Text("★ ${movie.rating}",color=MaterialTheme.colorScheme.primary)
                val plot=info?.plot?.ifBlank { movie.plot } ?: movie.plot
                if(plot.isNotBlank()) Text(plot,fontSize=15.sp)
                info?.cast?.takeIf { it.isNotBlank() }?.let { Text("Cast: $it",fontSize=12.sp,color=MaterialTheme.colorScheme.onSurfaceVariant) }
                info?.director?.takeIf { it.isNotBlank() }?.let { Text("Director: $it",fontSize=12.sp,color=MaterialTheme.colorScheme.onSurfaceVariant) }
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    Pill(if(state.settings.resume.any { it.id==key }) "▶ Resume" else "▶ Play",true,onClick=onPlay)
                    Pill(if(key in state.settings.favourites) "♥ Remove from My List" else "♡ My List",onClick={vm.favourite(key)})
                }
            }
        }
    }
}
@Composable
fun SeriesScreen(series:Series,state:IptvUiState,vm:IptvViewModel,onPlay:(Playback)->Unit,onBack:()->Unit) {
    val c=state.session!!.credentials
    var detail by remember(series.id) { mutableStateOf<SeriesDetail?>(null) }
    var error by remember(series.id) { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    var season by remember(series.id) { mutableIntStateOf(1) }
    val back=remember { FocusRequester() }
    BackHandler(onBack=onBack)
    LaunchedEffect(series.id,retry) {
        error=false
        try { detail=vm.repository.seriesDetail(c,series.id);season=detail?.episodes?.firstOrNull()?.season ?:1 }
        catch(e:CancellationException) { throw e } catch(_:Exception) { error=true }
    }
    LaunchedEffect(Unit) { back.requestFocus() }
    Row(Modifier.fillMaxSize(),horizontalArrangement=Arrangement.spacedBy(18.dp)) {
        Column(Modifier.width(195.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(9.dp)) {
            Pill("‹ Back",modifier=Modifier.focusRequester(back),onClick=onBack)
            Artwork(series.poster,series.name,Modifier.width(140.dp).aspectRatio(2f/3f).clip(RoundedCornerShape(10.dp)))
            Text(series.name,fontSize=18.sp,fontWeight=FontWeight.Bold)
            Text("★ ${series.rating}",color=MaterialTheme.colorScheme.primary)
            Pill(if("series:${series.id}" in state.settings.favourites) "♥ My List" else "♡ My List",onClick={vm.favourite("series:${series.id}")})
            Text(detail?.plot?.ifBlank { series.plot } ?: series.plot,fontSize=12.sp)
            detail?.cast?.takeIf { it.isNotBlank() }?.let { Text("Cast: $it",fontSize=12.sp,color=MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Text(series.name,fontSize=22.sp,fontWeight=FontWeight.Bold)
            if(error) { Text("Could not load episodes.");Pill("Retry",onClick={retry++}) }
            else if(detail==null) EmptyPanel("Loading episodes…")
            else {
                val seasons=detail!!.episodes.map { it.season }.distinct()
                LazyRow(horizontalArrangement=Arrangement.spacedBy(7.dp),contentPadding=PaddingValues(4.dp)) { items(seasons) { s->Pill("Season $s",season==s,onClick={season=s}) } }
                val episodes=detail!!.episodes.filter { it.season==season }
                if(episodes.isEmpty()) EmptyPanel("No episodes available.")
                else LazyColumn(verticalArrangement=Arrangement.spacedBy(6.dp),contentPadding=PaddingValues(4.dp)) {
                    itemsIndexed(episodes,key={_,e->e.id}) { i,e ->
                        TvTile(Modifier.fillMaxWidth(),onClick={onPlay(Playback(episodes.map { vm.repository.episode(c,series,it) },i,false))}) {
                            Row(Modifier.padding(12.dp),horizontalArrangement=Arrangement.spacedBy(12.dp),verticalAlignment=Alignment.CenterVertically) {
                                Text("▶  ${e.number}",color=MaterialTheme.colorScheme.primary,fontWeight=FontWeight.Bold)
                                Column(Modifier.weight(1f)) { Text(e.title,fontSize=15.sp,fontWeight=FontWeight.SemiBold);Text(e.plot,fontSize=12.sp,maxLines=2,overflow=TextOverflow.Ellipsis,color=MaterialTheme.colorScheme.onSurfaceVariant) }
                                if(state.settings.resume.any { it.id=="episode:${e.id}" }) Text("Resume",color=MaterialTheme.colorScheme.primary,fontSize=12.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}
