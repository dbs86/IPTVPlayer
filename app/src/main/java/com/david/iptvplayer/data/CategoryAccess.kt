package com.david.iptvplayer.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** Locked categories that have been opened with the PIN. Forgotten when the app closes. */
@Singleton
class CategoryAccess @Inject constructor() {
    private val _unlocked = MutableStateFlow<Set<String>>(emptySet())
    val unlocked: StateFlow<Set<String>> = _unlocked.asStateFlow()

    fun unlock(key: String) {
        _unlocked.value = _unlocked.value + key
    }

    private val _refreshTick = MutableStateFlow(0)

    /** Goes up each time the saved channel/film/show lists are thrown away. */
    val refreshTick: StateFlow<Int> = _refreshTick.asStateFlow()

    fun requestRefresh() {
        _refreshTick.value = _refreshTick.value + 1
    }

    fun lockAll() {
        _unlocked.value = emptySet()
    }
}
