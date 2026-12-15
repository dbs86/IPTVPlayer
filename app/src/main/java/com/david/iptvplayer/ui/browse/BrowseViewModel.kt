package com.david.iptvplayer.ui.browse

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.david.iptvplayer.data.Category
import com.david.iptvplayer.data.LiveChannel
import com.david.iptvplayer.data.Movie
import com.david.iptvplayer.data.Series
import com.david.iptvplayer.data.XtreamRepository
import com.david.iptvplayer.data.userMessage
import com.david.iptvplayer.player.PlaybackSession
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

const val ALL = "all"

data class BrowseState<T>(
    val loading: Boolean = true,
    val error: String? = null,
    val categories: List<Category> = emptyList(),
    val counts: Map<String, Int> = emptyMap(),
    val selected: String = ALL,
    /** Items in the selected category. */
    val items: List<T> = emptyList(),
)

/** Shared category + item browsing logic for Live TV, Movies and TV Shows. */
abstract class BrowseViewModel<T> : ViewModel() {
    protected abstract suspend fun fetchCategories(): List<Category>
    protected abstract suspend fun fetchItems(): List<T>
    protected abstract fun categoryOf(item: T): String

    private var all: List<T> = emptyList()
    private var started = false

    private val _state = MutableStateFlow(BrowseState<T>())
    val state: StateFlow<BrowseState<T>> = _state.asStateFlow()

    /** Called from the UI (not init) so subclasses are fully constructed first. */
    fun ensureLoaded() {
        if (!started) reload()
    }

    fun reload() {
        started = true
        _state.value = BrowseState(loading = true)
        viewModelScope.launch {
            try {
                val (categories, items) = coroutineScope {
                    val c = async { fetchCategories() }
                    val i = async { fetchItems() }
                    c.await() to i.await()
                }
                all = items
                val counts = items.groupingBy { categoryOf(it) }.eachCount()
                val shown = buildList {
                    add(Category(ALL, "All"))
                    addAll(categories.filter { (counts[it.id] ?: 0) > 0 })
                }
                _state.value = BrowseState(
                    loading = false,
                    categories = shown,
                    counts = counts + (ALL to items.size),
                    selected = ALL,
                    items = items,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                started = false
                _state.value = BrowseState(loading = false, error = e.userMessage())
            }
        }
    }

    fun select(categoryId: String) {
        _state.update {
            it.copy(
                selected = categoryId,
                items = if (categoryId == ALL) all else all.filter { item -> categoryOf(item) == categoryId },
            )
        }
    }
}

@HiltViewModel
class LiveViewModel @Inject constructor(
    private val repo: XtreamRepository,
    private val playback: PlaybackSession,
) : BrowseViewModel<LiveChannel>() {
    override suspend fun fetchCategories() = repo.liveCategories()
    override suspend fun fetchItems() = repo.liveChannels()
    override fun categoryOf(item: LiveChannel) = item.categoryId

    fun play(channels: List<LiveChannel>, index: Int) {
        playback.start(channels.map(repo::livePlayItem), index, live = true)
    }
}

@HiltViewModel
class MoviesViewModel @Inject constructor(
    private val repo: XtreamRepository,
    private val playback: PlaybackSession,
) : BrowseViewModel<Movie>() {
    override suspend fun fetchCategories() = repo.movieCategories()
    override suspend fun fetchItems() = repo.movies()
    override fun categoryOf(item: Movie) = item.categoryId

    fun play(movie: Movie) {
        playback.start(listOf(repo.moviePlayItem(movie)), 0, live = false)
    }
}

@HiltViewModel
class SeriesViewModel @Inject constructor(
    private val repo: XtreamRepository,
) : BrowseViewModel<Series>() {
    override suspend fun fetchCategories() = repo.seriesCategories()
    override suspend fun fetchItems() = repo.seriesList()
    override fun categoryOf(item: Series) = item.categoryId
}
