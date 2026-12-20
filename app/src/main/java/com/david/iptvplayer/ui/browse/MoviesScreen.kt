package com.david.iptvplayer.ui.browse

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.unit.dp
import com.david.iptvplayer.data.MovieDetail
import com.david.iptvplayer.ui.common.PosterGrid
import com.david.iptvplayer.ui.common.formatPosition

/** A rating of "0" or blank means the provider has none; hide it. */
internal fun ratingLabel(rating: String?): String? =
    rating?.takeIf { it.isNotBlank() && it != "0" && it != "0.0" }?.let { "★ $it" }

@Composable
fun MoviesScreen(
    onOpenMovie: (Int) -> Unit,
    vm: MoviesViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val myList by vm.myList.collectAsStateWithLifecycle()
    val progress by vm.progress.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.ensureLoaded() }

    PillBrowse(
        state,
        onSelectCategory = vm::select,
        onUnlock = vm::unlock,
        onQuery = vm::setQuery,
        searchHint = "Search movies",
        onRetry = vm::reload,
    ) { movies ->
        // The banner and Continue watching row only show on the plain "All" view.
        val showHeader = state.selected == ALL && state.query.isBlank()
        val featured = remember(movies.size, showHeader) {
            if (showHeader) pickFeatured(movies) { ratingValue(it.rating) } else null
        }
        val heroDetail by produceState<MovieDetail?>(null, featured?.id) {
            value = featured?.let { vm.heroDetail(it.id) }
        }
        val cards = remember(movies, progress) {
            val byId = movies.associateBy { it.id }
            progress.values.mapNotNull { entry ->
                byId[entry.track.movieId]?.let { m ->
                    m to ContinueCard(m.name, "Resume ${formatPosition(entry.positionMs)}", m.poster, entry.fraction)
                }
            }
        }

        val headerContent: @Composable () -> Unit = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                featured?.let { movie ->
                    HeroBanner(
                        title = movie.name,
                        plot = heroDetail?.plot,
                        meta = listOfNotNull(heroDetail?.year, heroDetail?.genre, ratingLabel(movie.rating)).joinToString("  ·  "),
                        image = heroDetail?.backdrop ?: movie.poster,
                        onOpen = { onOpenMovie(movie.id) },
                    )
                }
                ContinueRow(cards.map { it.second }) { index -> onOpenMovie(cards[index].first.id) }
            }
        }

        PosterGrid(
            data = movies,
            title = { it.name },
            image = { it.poster },
            subtitle = { ratingLabel(it.rating) },
            inList = { it.id in myList },
            progress = { progress[it.id]?.fraction },
            onLongPress = vm::toggleMyList,
            onClick = { onOpenMovie(it.id) },
            header = if (showHeader && (featured != null || cards.isNotEmpty())) headerContent else null,
        )
    }
}
