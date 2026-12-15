package com.david.iptvplayer.ui.browse

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.david.iptvplayer.data.Category
import com.david.iptvplayer.data.GuideStatus
import com.david.iptvplayer.data.LiveChannel
import com.david.iptvplayer.data.Movie
import com.david.iptvplayer.data.Programme
import com.david.iptvplayer.data.ProgrammeHit
import com.david.iptvplayer.data.Series
import com.david.iptvplayer.data.UserStore
import com.david.iptvplayer.data.XtreamRepository
import com.david.iptvplayer.data.userMessage
import com.david.iptvplayer.player.PlayItem
import com.david.iptvplayer.player.PlaybackSession
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

const val ALL = "all"
const val FAVOURITES = "__favourites"
const val RECENT = "__recent"

data class BrowseState<T>(
    val loading: Boolean = true,
    val error: String? = null,
    val categories: List<Category> = emptyList(),
    val counts: Map<String, Int> = emptyMap(),
    val selected: String = ALL,
    /** What to show: the selected category, or every match when [query] is set. */
    val items: List<T> = emptyList(),
    val query: String = "",
)

/** Shared category, item and search logic for Live TV, Movies and TV Shows. */
abstract class BrowseViewModel<T> : ViewModel() {
    protected abstract suspend fun fetchCategories(): List<Category>
    protected abstract suspend fun fetchItems(): List<T>
    protected abstract fun categoryOf(item: T): String
    protected abstract fun nameOf(item: T): String

    /** Extra categories placed straight after "All" (Favourites, Recently watched). */
    protected open fun virtualCategories(): List<Category> = emptyList()

    /** Items for one of the [virtualCategories], or null if [categoryId] isn't one of them. */
    protected open fun virtualItems(categoryId: String, all: List<T>): List<T>? = null

    private var all: List<T> = emptyList()
    private var realCategories: List<Category> = emptyList()
    private var realCounts: Map<String, Int> = emptyMap()
    private var started = false

    protected val allItems: List<T> get() = all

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
                realCounts = items.groupingBy { categoryOf(it) }.eachCount()
                realCategories = categories.filter { (realCounts[it.id] ?: 0) > 0 }
                _state.value = BrowseState(loading = false)
                publish()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                started = false
                _state.value = BrowseState(loading = false, error = e.userMessage())
            }
        }
    }

    fun select(categoryId: String) {
        _state.update { it.copy(selected = categoryId) }
        publish()
    }

    fun setQuery(query: String) {
        _state.update { it.copy(query = query) }
        publish()
    }

    /** Rebuilds what's on screen from the data, the selected category and the search text. */
    protected fun publish() {
        _state.update { cur ->
            if (cur.loading || cur.error != null) return@update cur
            val virtual = virtualCategories()
            val counts = realCounts + (ALL to all.size) +
                virtual.associate { it.id to (virtualItems(it.id, all)?.size ?: 0) }
            val base = virtualItems(cur.selected, all)
                ?: if (cur.selected == ALL) all else all.filter { categoryOf(it) == cur.selected }
            val q = cur.query.trim()
            // Searching looks through everything, not just the selected category.
            val shown = if (q.isEmpty()) base else all.filter { nameOf(it).contains(q, ignoreCase = true) }
            cur.copy(
                categories = listOf(Category(ALL, "All")) + virtual + realCategories,
                counts = counts,
                items = shown,
            )
        }
    }
}

data class ProgrammeSearchState(
    val query: String = "",
    val hits: List<ProgrammeHit> = emptyList(),
)

@HiltViewModel
class LiveViewModel @Inject constructor(
    private val repo: XtreamRepository,
    private val playback: PlaybackSession,
    private val userStore: UserStore,
) : BrowseViewModel<LiveChannel>() {
    private var favouriteIds: Set<Int> = emptySet()
    private var recentIds: List<Int> = emptyList()

    private val _favourites = MutableStateFlow<Set<Int>>(emptySet())
    val favourites: StateFlow<Set<Int>> = _favourites.asStateFlow()

    private val _programmes = MutableStateFlow(ProgrammeSearchState())
    val programmes: StateFlow<ProgrammeSearchState> = _programmes.asStateFlow()

    val guideStatus: StateFlow<GuideStatus> = repo.guideStatus

    private var searchJob: Job? = null

    init {
        viewModelScope.launch {
            userStore.favourites.collect {
                favouriteIds = it
                _favourites.value = it
                publish()
            }
        }
        viewModelScope.launch {
            userStore.recents.collect {
                recentIds = it
                publish()
            }
        }
        // The guide arrives in the background; redo any search that was waiting on it.
        viewModelScope.launch {
            repo.guideStatus.collect {
                if (it == GuideStatus.Ready) runProgrammeSearch()
            }
        }
    }

    override suspend fun fetchCategories() = repo.liveCategories()
    override suspend fun fetchItems() = repo.liveChannels()
    override fun categoryOf(item: LiveChannel) = item.categoryId
    override fun nameOf(item: LiveChannel) = item.name

    override fun virtualCategories() = listOf(
        Category(FAVOURITES, "Favourites"),
        Category(RECENT, "Recently watched"),
    )

    override fun virtualItems(categoryId: String, all: List<LiveChannel>): List<LiveChannel>? =
        when (categoryId) {
            FAVOURITES -> all.filter { it.id in favouriteIds }
            RECENT -> {
                val byId = all.associateBy { it.id }
                recentIds.mapNotNull { byId[it] }
            }

            else -> null
        }

    fun play(channels: List<LiveChannel>, index: Int) {
        playback.start(channels.map(repo::livePlayItem), index, live = true)
    }

    /** Plays a channel picked from programme search, with every channel available to zap through. */
    fun playChannel(channel: LiveChannel) {
        val list = allItems
        val index = list.indexOfFirst { it.id == channel.id }.coerceAtLeast(0)
        playback.start(list.map(repo::livePlayItem), index, live = true)
    }

    fun previewItem(channel: LiveChannel): PlayItem = repo.livePlayItem(channel)

    fun toggleFavourite(channel: LiveChannel) {
        viewModelScope.launch { userStore.toggleFavourite(channel.id) }
    }

    fun ensureGuide() = repo.ensureGuide()

    suspend fun nowAndNext(channel: LiveChannel): List<Programme> = repo.nowAndNext(channel)

    fun searchProgrammes(query: String) {
        _programmes.update { it.copy(query = query) }
        runProgrammeSearch()
    }

    private fun runProgrammeSearch() {
        searchJob?.cancel()
        val query = _programmes.value.query
        if (query.trim().length < 2) {
            _programmes.update { it.copy(hits = emptyList()) }
            return
        }
        searchJob = viewModelScope.launch {
            delay(250)
            val hits = withContext(Dispatchers.Default) { repo.searchProgrammes(query) }
            _programmes.update { it.copy(hits = hits) }
        }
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
    override fun nameOf(item: Movie) = item.name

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
    override fun nameOf(item: Series) = item.name
}
