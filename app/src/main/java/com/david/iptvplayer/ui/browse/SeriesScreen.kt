package com.david.iptvplayer.ui.browse

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.david.iptvplayer.ui.common.PosterGrid

@Composable
fun SeriesScreen(
    onOpenSeries: (Int) -> Unit,
    vm: SeriesViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.ensureLoaded() }

    PillBrowse(
        state,
        onSelectCategory = vm::select,
        onQuery = vm::setQuery,
        searchHint = "Search TV shows",
        onRetry = vm::reload,
    ) { series ->
        PosterGrid(
            data = series,
            title = { it.name },
            image = { it.cover },
            subtitle = { ratingLabel(it.rating) },
            onClick = { onOpenSeries(it.id) },
        )
    }
}
