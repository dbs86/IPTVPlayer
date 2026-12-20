package com.david.iptvplayer.ui.browse

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.david.iptvplayer.data.Category
import com.david.iptvplayer.data.CategoryAccess
import com.david.iptvplayer.data.WatchEntry
import com.david.iptvplayer.data.WatchStore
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
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

const val ALL = "all"
const val FAVOURITES = "__favourites"
const val RECENT = "__recent"
const val CONTINUE = "__continue"
const val MYLIST = "__mylist"

data class BrowseState<T>(
    val loading: Boolean = true,
    val error: String? = null,
    val categories: List<Category> = emptyList(),
    val counts: Map<String, Int> = emptyMap(),
    val selected: String = ALL,
    /** What to show: the selected category, or every match when [query] is set. */
    val items: List<T> = emptyList(),
    val query: String = "",
    /** The parental PIN, if one is set. */
    val pin: String? = null,
)

/** Shared category, item and search logic for Live TV, Movies and TV Shows. */
abstract class BrowseViewModel<T>(
    private val userStore: UserStore,
    private val access: CategoryAccess,
    /** "live", "movie" or "series": which set of category choices applies. */
    private val section: String,
) : ViewModel() {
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
    private var prefsStarted = false
    private var hiddenIds: Set<String> = emptySet()
    private var lockedIds: Set<String> = emptySet()
    private var unlockedIds: Set<String> = emptySet()
    private var pinValue: String? = null

    protected val allItems: List<T> get() = all

    private val _state = MutableStateFlow(BrowseState<T>())
    val state: StateFlow<BrowseState<T>> = _state.asStateFlow()

    /** Called from the UI (not init) so subclasses are fully constructed first. */
    fun ensureLoaded() {
        if (!prefsStarted) {
            prefsStarted = true
            // Hidden / locked categories and the PIN, kept live so changes in Account show here.
            viewModelScope.launch {
                combine(
                    userStore.hiddenCategories,
                    userStore.lockedCategories,
                    access.unlocked,
                    userStore.pin,
                ) { hidden, locked, unlocked, pin ->
                    hiddenIds = hidden.prefixed()
                    lockedIds = if (pin == null) emptySet() else locked.prefixed()
                    unlockedIds = unlocked.prefixed()
                    pinValue = pin
                }.collect { publish() }
            }
            // Account > Refresh lists: download everything again.
            viewModelScope.launch {
                var first = true
                access.refreshTick.collect {
                    if (first) first = false else if (started) reload()
                }
            }
        }
        if (!started) reload()
    }

    private fun Set<String>.prefixed(): Set<String> =
        filter { it.startsWith("$section:") }.map { it.removePrefix("$section:") }.toSet()

    /** Opens a locked category for this session (after the right PIN has been entered). */
    fun unlock(categoryId: String) {
        access.unlock("$section:$categoryId")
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
            // Hidden categories and still-locked ones stay out of every list, search included.
            val closed = lockedIds - unlockedIds
            val blocked = hiddenIds + closed
            val visible = if (blocked.isEmpty()) all else all.filter { categoryOf(it) !in blocked }
            val selected = if (cur.selected in hiddenIds) ALL else cur.selected
            val counts = realCounts + (ALL to visible.size) +
                virtual.associate { it.id to (virtualItems(it.id, visible)?.size ?: 0) }
            val base = virtualItems(selected, visible)
                ?: if (selected == ALL) visible else if (selected in closed) emptyList() else visible.filter { categoryOf(it) == selected }
            val q = cur.query.trim()
            // Searching looks through everything, not just the selected category.
            val shown = if (q.isEmpty()) base else visible.filter { nameOf(it).contains(q, ignoreCase = true) }
            val real = realCategories
                .filter { it.id !in hiddenIds }
                .map { if (it.id in closed) it.copy(locked = true) else it }
            cur.copy(
                categories = listOf(Category(ALL, "All")) + virtual + real,
                counts = counts,
                items = shown,
                selected = selected,
                pin = pinValue,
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
    access: CategoryAccess,
) : BrowseViewModel<LiveChannel>(userStore, access, "live") {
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
    private val userStore: UserStore,
    private val watchStore: WatchStore,
    access: CategoryAccess,
) : BrowseViewModel<Movie>(userStore, access, "movie") {
    private var listIds: Set<Int> = emptySet()
    private var entries: List<WatchEntry> = emptyList()

    private val _myList = MutableStateFlow<Set<Int>>(emptySet())
    val myList: StateFlow<Set<Int>> = _myList.asStateFlow()

    /** Movie id -> saved progress, for the bar on its poster and the Resume choice. */
    private val _progress = MutableStateFlow<Map<Int, WatchEntry>>(emptyMap())
    val progress: StateFlow<Map<Int, WatchEntry>> = _progress.asStateFlow()

    init {
        viewModelScope.launch {
            userStore.myMovies.collect {
                listIds = it
                _myList.value = it
                publish()
            }
        }
        viewModelScope.launch {
            watchStore.entries.collect { list ->
                entries = list.filter { it.track.movieId != null }
                _progress.value = entries.associateBy { it.track.movieId!! }
                publish()
            }
        }
    }

    /** Extra info (backdrop, plot) for the banner; null if the provider has none. */
    suspend fun heroDetail(id: Int): com.david.iptvplayer.data.MovieDetail? =
        try { repo.movieDetail(id) } catch (e: CancellationException) { throw e } catch (e: Exception) { null }

    override suspend fun fetchCategories() = repo.movieCategories()
    override suspend fun fetchItems() = repo.movies()
    override fun categoryOf(item: Movie) = item.categoryId
    override fun nameOf(item: Movie) = item.name

    override fun virtualCategories() = listOf(
        Category(CONTINUE, "Continue watching"),
        Category(MYLIST, "My List"),
    )

    override fun virtualItems(categoryId: String, all: List<Movie>): List<Movie>? =
        when (categoryId) {
            CONTINUE -> {
                val byId = all.associateBy { it.id }
                entries.mapNotNull { byId[it.track.movieId] }
            }

            MYLIST -> all.filter { it.id in listIds }
            else -> null
        }

    /** Starts the movie (resuming where it stopped unless [fromStart]) and then calls [onStarted]. */
    fun play(movie: Movie, fromStart: Boolean, onStarted: () -> Unit) {
        viewModelScope.launch {
            if (fromStart) watchStore.remove("m:${movie.id}")
            playback.start(listOf(repo.moviePlayItem(movie)), 0, live = false)
            onStarted()
        }
    }

    fun toggleMyList(movie: Movie) {
        viewModelScope.launch { userStore.toggleMyMovie(movie.id) }
    }
}

@HiltViewModel
class SeriesViewModel @Inject constructor(
    private val repo: XtreamRepository,
    private val userStore: UserStore,
    private val watchStore: WatchStore,
    access: CategoryAccess,
) : BrowseViewModel<Series>(userStore, access, "series") {
    private var listIds: Set<Int> = emptySet()
    private var entries: List<WatchEntry> = emptyList()

    private val _myList = MutableStateFlow<Set<Int>>(emptySet())
    val myList: StateFlow<Set<Int>> = _myList.asStateFlow()

    /** One entry per show, newest first: where you got to. */
    private val _continue = MutableStateFlow<List<WatchEntry>>(emptyList())
    val continueEntries: StateFlow<List<WatchEntry>> = _continue.asStateFlow()

    suspend fun heroDetail(id: Int): com.david.iptvplayer.data.SeriesDetail? =
        try { repo.seriesDetail(id) } catch (e: CancellationException) { throw e } catch (e: Exception) { null }

    init {
        viewModelScope.launch {
            userStore.myShows.collect {
                listIds = it
                _myList.value = it
                publish()
            }
        }
        viewModelScope.launch {
            watchStore.entries.collect { list ->
                // Newest first already; keep one entry per show.
                entries = list.filter { it.track.seriesId != null }.distinctBy { it.track.seriesId }
                _continue.value = entries
                publish()
            }
        }
    }

    override suspend fun fetchCategories() = repo.seriesCategories()
    override suspend fun fetchItems() = repo.seriesList()
    override fun categoryOf(item: Series) = item.categoryId
    override fun nameOf(item: Series) = item.name

    override fun virtualCategories() = listOf(
        Category(CONTINUE, "Continue watching"),
        Category(MYLIST, "My List"),
    )

    override fun virtualItems(categoryId: String, all: List<Series>): List<Series>? =
        when (categoryId) {
            CONTINUE -> {
                val byId = all.associateBy { it.id }
                entries.mapNotNull { byId[it.track.seriesId] }
            }

            MYLIST -> all.filter { it.id in listIds }
            else -> null
        }

    fun toggleMyList(series: Series) {
        viewModelScope.launch { userStore.toggleMyShow(series.id) }
    }
}
