package com.david.iptvplayer.ui.browse

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.david.iptvplayer.ui.common.CategoryRail
import com.david.iptvplayer.ui.common.CenterMessage
import com.david.iptvplayer.ui.common.Pill
import com.david.iptvplayer.ui.theme.Palette

@Composable
private fun LoadingOrError(
    loading: Boolean,
    error: String?,
    onRetry: () -> Unit,
    ready: @Composable () -> Unit,
) {
    when {
        loading -> CenterMessage {
            CircularProgressIndicator(color = Palette.Accent)
            Text("Loading…", color = Palette.Muted)
        }

        error != null -> CenterMessage {
            Text(error, color = MaterialTheme.colorScheme.error)
            Button(onClick = onRetry) { Text("Retry") }
        }

        else -> ready()
    }
}

/** Category list on the left, content on the right. Used by Live TV. */
@Composable
fun <T> BrowseScaffold(
    state: BrowseState<T>,
    onSelectCategory: (String) -> Unit,
    onRetry: () -> Unit,
    content: @Composable (List<T>) -> Unit,
) {
    LoadingOrError(state.loading, state.error, onRetry) {
        Row(Modifier.fillMaxSize()) {
            CategoryRail(
                categories = state.categories,
                counts = state.counts,
                selectedId = state.selected,
                onSelect = onSelectCategory,
                modifier = Modifier
                    .width(190.dp)
                    .fillMaxHeight(),
            )
            Spacer(Modifier.width(16.dp))
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                contentAlignment = Alignment.TopStart,
            ) {
                if (state.items.isEmpty()) {
                    Text("Nothing in this category.", Modifier.align(Alignment.Center), color = Palette.Muted)
                } else {
                    content(state.items)
                }
            }
        }
    }
}

/** Category pills across the top, content underneath. Used by Movies and TV Shows. */
@Composable
fun <T> PillBrowse(
    state: BrowseState<T>,
    onSelectCategory: (String) -> Unit,
    onRetry: () -> Unit,
    content: @Composable (List<T>) -> Unit,
) {
    LoadingOrError(state.loading, state.error, onRetry) {
        Column(Modifier.fillMaxSize()) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
            ) {
                items(state.categories) { category ->
                    Pill(
                        text = category.name,
                        selected = category.id == state.selected,
                        onClick = { onSelectCategory(category.id) },
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Box(Modifier.fillMaxWidth().weight(1f)) {
                if (state.items.isEmpty()) {
                    Text("Nothing in this category.", Modifier.align(Alignment.Center), color = Palette.Muted)
                } else {
                    content(state.items)
                }
            }
        }
    }
}
