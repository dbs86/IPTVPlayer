package com.david.iptvplayer.ui.series

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.david.iptvplayer.data.SeriesDetail
import com.david.iptvplayer.data.XtreamRepository
import com.david.iptvplayer.data.userMessage
import com.david.iptvplayer.player.PlaybackSession
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SeriesDetailState(
    val loading: Boolean = true,
    val error: String? = null,
    val detail: SeriesDetail? = null,
    val season: Int = 1,
)

@HiltViewModel
class SeriesDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repo: XtreamRepository,
    private val playback: PlaybackSession,
) : ViewModel() {

    private val seriesId: Int = savedStateHandle.get<Int>("id") ?: 0

    private val _state = MutableStateFlow(SeriesDetailState())
    val state: StateFlow<SeriesDetailState> = _state.asStateFlow()

    init {
        load()
    }

    fun load() {
        _state.value = SeriesDetailState(loading = true)
        viewModelScope.launch {
            try {
                val detail = repo.seriesDetail(seriesId)
                _state.value = SeriesDetailState(
                    loading = false,
                    detail = detail,
                    season = detail.seasons.keys.firstOrNull { it > 0 } ?: detail.seasons.keys.firstOrNull() ?: 1,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = SeriesDetailState(loading = false, error = e.userMessage())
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
            items = episodes.map { repo.episodePlayItem(detail.name, it) },
            index = index,
            live = false,
        )
    }
}
