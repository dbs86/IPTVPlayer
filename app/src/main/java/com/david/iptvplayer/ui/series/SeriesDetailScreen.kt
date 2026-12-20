package com.david.iptvplayer.ui.series

import com.david.iptvplayer.ui.theme.rounded
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import com.david.iptvplayer.ui.common.openTrailer
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import kotlinx.coroutines.delay
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.david.iptvplayer.data.SeriesDetail
import com.david.iptvplayer.ui.common.CenterMessage
import com.david.iptvplayer.ui.common.FocusableSurface
import com.david.iptvplayer.ui.common.Pill
import com.david.iptvplayer.ui.common.tileColor
import com.david.iptvplayer.ui.theme.Palette

@Composable
fun SeriesDetailScreen(
    onPlay: () -> Unit,
    vm: SeriesDetailViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val detail = state.detail

    when {
        state.loading -> CenterMessage {
            CircularProgressIndicator(color = Palette.Accent)
            Text("Loading…", color = Palette.Muted)
        }

        state.error != null -> CenterMessage {
            Text(state.error.orEmpty(), color = MaterialTheme.colorScheme.error)
            Button(onClick = vm::load) { Text("Retry") }
        }

        detail != null -> DetailContent(
            detail = detail,
            season = state.season,
            progress = state.progress,
            resumeEpisodeId = state.resumeEpisodeId,
            inList = state.inList,
            onToggleList = vm::toggleMyList,
            onSeason = vm::selectSeason,
            onEpisode = { index ->
                vm.play(index)
                onPlay()
            },
        )
    }
}

@Composable
private fun DetailContent(
    detail: SeriesDetail,
    season: Int,
    progress: Map<String, Float>,
    resumeEpisodeId: String?,
    inList: Boolean,
    onToggleList: () -> Unit,
    onSeason: (Int) -> Unit,
    onEpisode: (Int) -> Unit,
) {
    val episodes = detail.seasons[season].orEmpty()
    val listState = rememberLazyListState()
    val resumeFocus = remember { FocusRequester() }
    var focusedResume by remember { mutableStateOf(false) }

    // Put the cursor on the episode you were last watching, once.
    LaunchedEffect(episodes, resumeEpisodeId) {
        val at = episodes.indexOfFirst { it.id == resumeEpisodeId }
        if (!focusedResume && at >= 0) {
            listState.scrollToItem(at)
            delay(150)
            try {
                resumeFocus.requestFocus()
                focusedResume = true
            } catch (e: IllegalStateException) {
                // Row not on screen yet; try again next time the list changes.
            }
        }
    }

    val context = LocalContext.current
    Box(Modifier.fillMaxSize()) {
        val backdrop = detail.backdrop
        if (backdrop != null) {
            AsyncImage(
                model = backdrop,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alpha = 0.4f,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            listOf(Palette.Ink.copy(alpha = 0.95f), Palette.Ink.copy(alpha = 0.7f), Color.Transparent),
                        ),
                    ),
            )
        }
    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 42.dp, vertical = 28.dp),
        horizontalArrangement = Arrangement.spacedBy(32.dp),
    ) {
        Box(
            modifier = Modifier
                .width(190.dp)
                .aspectRatio(2f / 3f)
                .clip(rounded(12.dp))
                .background(tileColor(detail.name)),
        ) {
            AsyncImage(
                model = detail.cover,
                contentDescription = detail.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }

        Column(Modifier.weight(1f)) {
            Text(
                text = detail.name,
                fontSize = 32.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val seasonCount = detail.seasons.keys.count { it > 0 }
            val meta = listOfNotNull(
                detail.year,
                detail.genre,
                if (seasonCount > 0) "$seasonCount season${if (seasonCount == 1) "" else "s"}" else null,
                detail.rating?.takeIf { it != "0" && it != "0.0" }?.let { "★ $it" },
            ).joinToString("  ·  ")
            if (meta.isNotBlank()) {
                Text(meta, fontSize = 13.sp, color = Palette.Soft)
            }
            detail.plot?.let {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = it,
                    fontSize = 13.sp,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    color = Palette.Muted,
                )
            }
            detail.cast?.let {
                Text(
                    text = "Cast: $it",
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = Palette.Muted,
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill(
                    text = if (inList) "★ In My List (remove)" else "☆ Add to My List",
                    selected = inList,
                    onClick = onToggleList,
                )
                detail.trailer?.let { key ->
                    Pill(text = "Trailer", selected = false, onClick = { openTrailer(context, key) })
                }
            }
            Spacer(Modifier.height(12.dp))

            if (detail.seasons.isEmpty()) {
                Text("No episodes available.", color = Palette.Muted)
            } else {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(detail.seasons.keys.toList()) { n ->
                        Pill(
                            text = if (n == 0) "Specials" else "Season $n",
                            selected = n == season,
                            onClick = { onSeason(n) },
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    itemsIndexed(episodes) { index, episode ->
                        FocusableSurface(
                            onClick = { onEpisode(index) },
                            focusScale = 1.015f,
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(if (episode.id == resumeEpisodeId) Modifier.focusRequester(resumeFocus) else Modifier),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                Text(
                                    text = episode.number.toString(),
                                    modifier = Modifier.width(26.dp),
                                    textAlign = TextAlign.End,
                                    fontSize = 14.sp,
                                    color = Palette.Muted,
                                )
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = episode.title,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val done = progress[episode.id]
                                    if (done != null && done > 0f) {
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
                                                    .fillMaxWidth(done.coerceIn(0f, 1f))
                                                    .height(4.dp)
                                                    .background(Palette.Accent),
                                            )
                                        }
                                    }
                                    episode.plot?.let {
                                        Text(
                                            text = it,
                                            fontSize = 12.sp,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            color = Palette.Muted,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    }
}
