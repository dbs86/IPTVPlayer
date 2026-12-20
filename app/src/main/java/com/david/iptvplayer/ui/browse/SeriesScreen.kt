package com.david.iptvplayer.ui.browse

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.david.iptvplayer.data.SeriesDetail
import com.david.iptvplayer.ui.common.PosterGrid

@Composable
fun SeriesScreen(
    onOpenSeries: (Int) -> Unit,
    vm: SeriesViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val myList by vm.myList.collectAsStateWithLifecycle()
    val continueEntries by vm.continueEntries.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.ensureLoaded() }

    PillBrowse(
        state,
        onSelectCategory = vm::select,
        onUnlock = vm::unlock,
        onQuery = vm::setQuery,
        searchHint = "Search TV shows",
        onRetry = vm::reload,
    ) { series ->
        val showHeader = state.selected == ALL && state.query.isBlank()
        val featured = remember(series.size, showHeader) {
            if (showHeader) pickFeatured(series) { ratingValue(it.rating) } else null
        }
        val heroDetail by produceState<SeriesDetail?>(null, featured?.id) {
            value = featured?.let { vm.heroDetail(it.id) }
        }
        val cards = remember(series, continueEntries) {
            val byId = series.associateBy { it.id }
            continueEntries.mapNotNull { entry ->
                byId[entry.track.seriesId]?.let { s ->
                    s to ContinueCard(s.name, entry.track.subtitle, s.cover, entry.fraction)
                }
            }
        }

        val headerContent: @Composable () -> Unit = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                featured?.let { show ->
                    HeroBanner(
                        title = show.name,
                        plot = heroDetail?.plot,
                        meta = listOfNotNull(heroDetail?.year, heroDetail?.genre, ratingLabel(show.rating)).joinToString("  ·  "),
                        image = heroDetail?.backdrop ?: show.cover,
                        onOpen = { onOpenSeries(show.id) },
                    )
                }
                ContinueRow(cards.map { it.second }) { index -> onOpenSeries(cards[index].first.id) }
            }
        }

        PosterGrid(
            data = series,
            title = { it.name },
            image = { it.cover },
            subtitle = { ratingLabel(it.rating) },
            inList = { it.id in myList },
            onLongPress = vm::toggleMyList,
            onClick = { onOpenSeries(it.id) },
            header = if (showHeader && (featured != null || cards.isNotEmpty())) headerContent else null,
        )
    }
}
