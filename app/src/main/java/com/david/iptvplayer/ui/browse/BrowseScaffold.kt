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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.david.iptvplayer.ui.common.CategoryRail
import com.david.iptvplayer.ui.common.CenterMessage
import com.david.iptvplayer.ui.common.PinDialog
import com.david.iptvplayer.ui.common.Pill
import com.david.iptvplayer.ui.common.SearchField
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

/**
 * Wraps category selection so a locked category asks for the PIN first.
 * Returns the function to call when a category is picked.
 */
@Composable
private fun <T> gatedSelect(
    state: BrowseState<T>,
    onSelect: (String) -> Unit,
    onUnlock: (String) -> Unit,
): (String) -> Unit {
    var asking by remember { mutableStateOf<String?>(null) }
    asking?.let { id ->
        PinDialog(
            title = "Enter PIN",
            subtitle = "This category is locked.",
            onEntered = { entered ->
                if (entered == state.pin) {
                    onUnlock(id)
                    onSelect(id)
                    asking = null
                    null
                } else {
                    "Wrong PIN"
                }
            },
            onDismiss = { asking = null },
        )
    }
    return { id ->
        if (state.categories.any { it.id == id && it.locked }) asking = id else onSelect(id)
    }
}

/** Category list on the left, content on the right. Used by Live TV. */
@Composable
fun <T> BrowseScaffold(
    state: BrowseState<T>,
    onSelectCategory: (String) -> Unit,
    onUnlock: (String) -> Unit,
    onRetry: () -> Unit,
    content: @Composable (List<T>) -> Unit,
) {
    val select = gatedSelect(state, onSelectCategory, onUnlock)
    LoadingOrError(state.loading, state.error, onRetry) {
        Row(Modifier.fillMaxSize()) {
            CategoryRail(
                categories = state.categories,
                counts = state.counts,
                selectedId = state.selected,
                onSelect = select,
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
                // Always shown, even when empty: the content owns the search boxes.
                content(state.items)
            }
        }
    }
}

/**
 * Category pills across the top with a search box right after "All", content underneath.
 * Used by Movies and TV Shows. Searching looks through every category.
 */
@Composable
fun <T> PillBrowse(
    state: BrowseState<T>,
    onSelectCategory: (String) -> Unit,
    onUnlock: (String) -> Unit,
    onQuery: (String) -> Unit,
    searchHint: String,
    onRetry: () -> Unit,
    content: @Composable (List<T>) -> Unit,
) {
    val select = gatedSelect(state, onSelectCategory, onUnlock)
    var text by remember { mutableStateOf(state.query) }
    val searching = state.query.isNotBlank()

    LoadingOrError(state.loading, state.error, onRetry) {
        Column(Modifier.fillMaxSize()) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val first = state.categories.firstOrNull()
                if (first != null) {
                    item {
                        Pill(
                            text = first.name,
                            selected = first.id == state.selected && !searching,
                            onClick = {
                                text = ""
                                onQuery("")
                                select(first.id)
                            },
                        )
                    }
                }
                item {
                    SearchField(
                        value = text,
                        onValueChange = {
                            text = it
                            onQuery(it)
                        },
                        hint = searchHint,
                        modifier = Modifier.width(230.dp),
                    )
                }
                items(state.categories.drop(1)) { category ->
                    Pill(
                        text = category.name,
                        selected = category.id == state.selected && !searching,
                        locked = category.locked,
                        onClick = {
                            text = ""
                            onQuery("")
                            select(category.id)
                        },
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Box(Modifier.fillMaxWidth().weight(1f)) {
                if (state.items.isEmpty()) {
                    val message = when {
                        searching -> "No matches for “${state.query.trim()}”."
                        state.selected == MYLIST -> "Your list is empty. Hold OK on a poster (or press Menu) to add it."
                        state.selected == CONTINUE -> "Nothing to continue yet. Anything you stop part-way shows up here."
                        else -> "Nothing in this category."
                    }
                    Text(message, Modifier.align(Alignment.Center), color = Palette.Muted)
                } else {
                    content(state.items)
                }
            }
        }
    }
}
