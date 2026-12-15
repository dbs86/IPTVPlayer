package com.david.iptvplayer.ui.browse

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.david.iptvplayer.ui.common.PosterGrid

/** A rating of "0" or blank means the provider has none; hide it. */
internal fun ratingLabel(rating: String?): String? =
    rating?.takeIf { it.isNotBlank() && it != "0" && it != "0.0" }?.let { "★ $it" }

@Composable
fun MoviesScreen(
    onPlay: () -> Unit,
    vm: MoviesViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.ensureLoaded() }

    PillBrowse(
        state,
        onSelectCategory = vm::select,
        onQuery = vm::setQuery,
        searchHint = "Search movies",
        onRetry = vm::reload,
    ) { movies ->
        PosterGrid(
            data = movies,
            title = { it.name },
            image = { it.poster },
            subtitle = { ratingLabel(it.rating) },
            onClick = {
                vm.play(it)
                onPlay()
            },
        )
    }
}
