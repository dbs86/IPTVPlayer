package com.david.iptvplayer.ui.guide

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.david.iptvplayer.data.Category
import com.david.iptvplayer.data.CategoryAccess
import com.david.iptvplayer.data.GuideStatus
import com.david.iptvplayer.data.LiveChannel
import com.david.iptvplayer.data.Programme
import com.david.iptvplayer.data.UserStore
import com.david.iptvplayer.data.XtreamRepository
import com.david.iptvplayer.data.userMessage
import com.david.iptvplayer.player.PlaybackSession
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val FAV = "__favourites"
private const val EVERY = "all"

data class GuideState(
    val loading: Boolean = true,
    val error: String? = null,
    val status: GuideStatus = GuideStatus.Idle,
    val categories: List<Category> = emptyList(),
    val selected: String = EVERY,
    /** Channels to show: they have guide data and aren't hidden or locked. */
    val channels: List<LiveChannel> = emptyList(),
)

private data class Prefs(
    val hidden: Set<String>,
    val locked: Set<String>,
    val unlocked: Set<String>,
    val favourites: Set<Int>,
    val pin: String?,
)

@HiltViewModel
class GuideViewModel @Inject constructor(
    private val repo: XtreamRepository,
    private val playback: PlaybackSession,
    userStore: UserStore,
    access: CategoryAccess,
) : ViewModel() {

    private class Loaded(val categories: List<Category>, val channels: List<LiveChannel>)

    private val loaded = MutableStateFlow<Loaded?>(null)
    private val loadError = MutableStateFlow<String?>(null)
    private val selected = MutableStateFlow(EVERY)
    private var started = false

    private val prefs = combine(
        userStore.hiddenCategories,
        userStore.lockedCategories,
        access.unlocked,
        userStore.favourites,
        userStore.pin,
    ) { hidden, locked, unlocked, favourites, pin -> Prefs(hidden, locked, unlocked, favourites, pin) }

    val state: StateFlow<GuideState> = combine(loaded, loadError, selected, repo.guideStatus, prefs) { data, error, sel, status, p ->
        if (error != null) return@combine GuideState(loading = false, error = error)
        if (data == null) return@combine GuideState(loading = true, status = status)

        fun ids(set: Set<String>) = set.filter { it.startsWith("live:") }.map { it.removePrefix("live:") }.toSet()
        val hidden = ids(p.hidden)
        val closed = (if (p.pin == null) emptySet() else ids(p.locked)) - ids(p.unlocked)
        val blocked = hidden + closed

        val allowed = data.channels.filter { it.categoryId !in blocked }
        // Only channels the provider has guide data for can appear on the grid.
        val withGuide = if (status == GuideStatus.Ready) allowed.filter { repo.guideProgrammes(it).isNotEmpty() } else emptyList()
        val usedCategories = withGuide.map { it.categoryId }.toSet()
        val categories = listOf(Category(EVERY, "All"), Category(FAV, "Favourites")) +
            data.categories.filter { it.id in usedCategories }
        val current = if (categories.any { it.id == sel }) sel else EVERY
        val shown = when (current) {
            EVERY -> withGuide
            FAV -> withGuide.filter { it.id in p.favourites }
            else -> withGuide.filter { it.categoryId == current }
        }
        GuideState(loading = false, status = status, categories = categories, selected = current, channels = shown)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), GuideState())

    fun ensureLoaded() {
        repo.ensureGuide()
        if (started) return
        reload()
    }

    fun reload() {
        started = true
        loadError.value = null
        viewModelScope.launch {
            try {
                loaded.value = Loaded(repo.liveCategories(), repo.liveChannels())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                started = false
                loadError.value = e.userMessage()
            }
        }
    }

    fun retryGuide() = repo.ensureGuide()

    fun select(id: String) {
        selected.value = id
    }

    fun programmes(channel: LiveChannel): List<Programme> = repo.guideProgrammes(channel)

    /** Plays [channels][index], with the rest of the grid's channels to zap through. */
    fun play(channels: List<LiveChannel>, index: Int) {
        playback.start(channels.map(repo::livePlayItem), index, live = true)
    }
}
