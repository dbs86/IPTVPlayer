package com.david.iptvplayer.ui.movie

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.david.iptvplayer.data.Movie
import com.david.iptvplayer.data.MovieDetail
import com.david.iptvplayer.data.UserStore
import com.david.iptvplayer.data.WatchEntry
import com.david.iptvplayer.data.WatchStore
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

data class MovieDetailState(
    val loading: Boolean = true,
    val error: String? = null,
    val movie: Movie? = null,
    val detail: MovieDetail = MovieDetail(),
    val progress: WatchEntry? = null,
    val inList: Boolean = false,
)

@HiltViewModel
class MovieDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repo: XtreamRepository,
    private val playback: PlaybackSession,
    private val watchStore: WatchStore,
    private val userStore: UserStore,
) : ViewModel() {

    private val movieId: Int = savedStateHandle.get<Int>("id") ?: 0

    private val _state = MutableStateFlow(MovieDetailState())
    val state: StateFlow<MovieDetailState> = _state.asStateFlow()

    init {
        load()
        viewModelScope.launch {
            watchStore.entries.collect { list ->
                val mine = list.firstOrNull { it.track.movieId == movieId }
                _state.update { it.copy(progress = mine) }
            }
        }
        viewModelScope.launch {
            userStore.myMovies.collect { ids -> _state.update { it.copy(inList = movieId in ids) } }
        }
    }

    fun load() {
        _state.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            try {
                val movie = repo.movies().firstOrNull { it.id == movieId }
                    ?: throw IllegalStateException("Movie not found")
                // Show the page straight away, then fill in the extra details.
                _state.update { it.copy(loading = false, movie = movie) }
                val detail = try {
                    repo.movieDetail(movieId)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    MovieDetail()
                }
                _state.update { it.copy(detail = detail) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, error = e.userMessage()) }
            }
        }
    }

    /** Plays the film, resuming where you stopped unless [fromStart]. */
    fun play(fromStart: Boolean, onStarted: () -> Unit) {
        val movie = _state.value.movie ?: return
        viewModelScope.launch {
            if (fromStart) watchStore.remove("m:${movie.id}")
            playback.start(listOf(repo.moviePlayItem(movie)), 0, live = false)
            onStarted()
        }
    }

    fun toggleList() {
        viewModelScope.launch { userStore.toggleMyMovie(movieId) }
    }
}
