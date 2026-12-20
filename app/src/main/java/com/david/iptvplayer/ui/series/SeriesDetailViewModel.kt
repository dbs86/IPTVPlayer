package com.david.iptvplayer.ui.series

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.david.iptvplayer.data.SeriesDetail
import com.david.iptvplayer.data.UserStore
import com.david.iptvplayer.data.WatchStore
import com.david.iptvplayer.data.XtreamRepository
import com.david.iptvplayer.data.userMessage
import com.david.iptvplayer.player.PlaybackSession
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SeriesDetailState(
    val loading: Boolean = true,
    val error: String? = null,
    val detail: SeriesDetail? = null,
    val season: Int = 1,
    /** Episode id -> how far through it you got (0..1). */
    val progress: Map<String, Float> = emptyMap(),
    /** Episode to put the cursor on when the page opens (the one you were last watching). */
    val resumeEpisodeId: String? = null,
    val inList: Boolean = false,
)

@HiltViewModel
class SeriesDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repo: XtreamRepository,
    private val playback: PlaybackSession,
    private val watchStore: WatchStore,
    private val userStore: UserStore,
) : ViewModel() {

    private val seriesId: Int = savedStateHandle.get<Int>("id") ?: 0

    private val _state = MutableStateFlow(SeriesDetailState())
    val state: StateFlow<SeriesDetailState> = _state.asStateFlow()

    init {
        load()
        viewModelScope.launch {
            watchStore.entries.collect { list ->
                val mine = list.filter { it.track.seriesId == seriesId }
                _state.update { cur ->
                    cur.copy(
                        progress = mine.associate { it.track.key.removePrefix("e:") to it.fraction },
                        resumeEpisodeId = mine.firstOrNull()?.track?.key?.removePrefix("e:"),
                    )
                }
            }
        }
        viewModelScope.launch {
            userStore.myShows.collect { ids -> _state.update { it.copy(inList = seriesId in ids) } }
        }
    }

    fun toggleMyList() {
        viewModelScope.launch { userStore.toggleMyShow(seriesId) }
    }

    fun load() {
        _state.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            try {
                val detail = repo.seriesDetail(seriesId)
                val lastSeason = watchStore.entries.first()
                    .firstOrNull { it.track.seriesId == seriesId }?.track?.season
                val first = detail.seasons.keys.firstOrNull { it > 0 } ?: detail.seasons.keys.firstOrNull() ?: 1
                _state.update {
                    it.copy(
                        loading = false,
                        detail = detail,
                        season = if (lastSeason != null && detail.seasons.containsKey(lastSeason)) lastSeason else first,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, error = e.userMessage()) }
            }
        }
    }

    fun selectSeason(season: Int) {
        _state.update { if (it.season == season) it else it.copy(season = season) }
    }

    /** Plays the current season starting at [index]; later episodes follow automatically. */
    fun play(index: Int) {
        val s = _state.value
        val detail = s.detail ?: return
        val episodes = detail.seasons[s.season].orEmpty()
        playback.start(
            items = episodes.map { repo.episodePlayItem(seriesId, detail.name, detail.cover, it) },
            index = index,
            live = false,
        )
    }
}
