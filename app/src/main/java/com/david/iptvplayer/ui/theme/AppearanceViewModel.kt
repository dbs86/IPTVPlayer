package com.david.iptvplayer.ui.theme

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.david.iptvplayer.data.Appearance
import com.david.iptvplayer.data.AppearanceStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AppearanceViewModel @Inject constructor(
    private val store: AppearanceStore,
) : ViewModel() {

    /** Null until the saved settings have been read, so the app doesn't flash the default look. */
    val appearance: StateFlow<Appearance?> = store.flow
        .map<Appearance, Appearance?> { it }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun update(change: (Appearance) -> Appearance) {
        viewModelScope.launch { store.update(change) }
    }

    fun reset() {
        viewModelScope.launch { store.update { Appearance() } }
    }
}
