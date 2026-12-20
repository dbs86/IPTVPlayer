package com.david.iptvplayer.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.userDataStore by preferencesDataStore(name = "user")

/** Favourite and recently watched live channels, remembered between launches. */
@Singleton
class UserStore @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val favouritesKey = stringPreferencesKey("favourite_channels")
    private val recentsKey = stringPreferencesKey("recent_channels")

    val favourites: Flow<Set<Int>> =
        context.userDataStore.data.map { parse(it[favouritesKey]).toSet() }

    /** Most recent first. */
    val recents: Flow<List<Int>> =
        context.userDataStore.data.map { parse(it[recentsKey]) }

    suspend fun toggleFavourite(id: Int) {
        context.userDataStore.edit { prefs ->
            val current = parse(prefs[favouritesKey]).toMutableList()
            if (!current.remove(id)) current.add(id)
            prefs[favouritesKey] = current.joinToString(",")
        }
    }

    suspend fun addRecent(id: Int) {
        context.userDataStore.edit { prefs ->
            val current = parse(prefs[recentsKey]).toMutableList()
            current.remove(id)
            current.add(0, id)
            prefs[recentsKey] = current.take(MAX_RECENTS).joinToString(",")
        }
    }

    // ---- My List (movies and shows) -------------------------------------------------------

    private val movieListKey = stringPreferencesKey("my_movies")
    private val showListKey = stringPreferencesKey("my_shows")

    val myMovies: Flow<Set<Int>> = context.userDataStore.data.map { parse(it[movieListKey]).toSet() }
    val myShows: Flow<Set<Int>> = context.userDataStore.data.map { parse(it[showListKey]).toSet() }

    suspend fun toggleMyMovie(id: Int) = toggleIn(movieListKey, id)
    suspend fun toggleMyShow(id: Int) = toggleIn(showListKey, id)

    private suspend fun toggleIn(key: androidx.datastore.preferences.core.Preferences.Key<String>, id: Int) {
        context.userDataStore.edit { prefs ->
            val current = parse(prefs[key]).toMutableList()
            if (!current.remove(id)) current.add(0, id)
            prefs[key] = current.joinToString(",")
        }
    }

    // ---- Hidden and PIN-locked categories --------------------------------------------------

    private val hiddenKey = stringPreferencesKey("hidden_categories")
    private val lockedKey = stringPreferencesKey("locked_categories")
    private val pinKey = stringPreferencesKey("pin")

    /** Entries look like "movie:12", "live:7", "series:3". */
    val hiddenCategories: Flow<Set<String>> =
        context.userDataStore.data.map { parseStrings(it[hiddenKey]) }
    val lockedCategories: Flow<Set<String>> =
        context.userDataStore.data.map { parseStrings(it[lockedKey]) }
    val pin: Flow<String?> = context.userDataStore.data.map { it[pinKey]?.takeIf { p -> p.isNotEmpty() } }

    /** Sets how a category behaves: 0 = shown, 1 = hidden, 2 = locked behind the PIN. */
    suspend fun setCategoryMode(key: String, mode: Int) {
        context.userDataStore.edit { prefs ->
            val hidden = parseStrings(prefs[hiddenKey]).toMutableSet()
            val locked = parseStrings(prefs[lockedKey]).toMutableSet()
            hidden.remove(key)
            locked.remove(key)
            if (mode == 1) hidden.add(key)
            if (mode == 2) locked.add(key)
            prefs[hiddenKey] = hidden.joinToString("|")
            prefs[lockedKey] = locked.joinToString("|")
        }
    }

    /** Pass null to remove the PIN (locked categories then simply show). */
    suspend fun setPin(value: String?) {
        context.userDataStore.edit { prefs ->
            if (value.isNullOrEmpty()) {
                prefs.remove(pinKey)
                prefs[lockedKey] = ""
            } else {
                prefs[pinKey] = value
            }
        }
    }

    /** Puts everything back from a backup file in one go. */
    suspend fun restore(
        favourites: List<Int>,
        recents: List<Int>,
        myMovies: List<Int>,
        myShows: List<Int>,
        hidden: Set<String>,
        locked: Set<String>,
        pin: String?,
    ) {
        context.userDataStore.edit { prefs ->
            prefs[favouritesKey] = favourites.joinToString(",")
            prefs[recentsKey] = recents.joinToString(",")
            prefs[movieListKey] = myMovies.joinToString(",")
            prefs[showListKey] = myShows.joinToString(",")
            prefs[hiddenKey] = hidden.joinToString("|")
            prefs[lockedKey] = locked.joinToString("|")
            if (pin.isNullOrEmpty()) prefs.remove(pinKey) else prefs[pinKey] = pin
        }
    }

    private fun parseStrings(raw: String?): Set<String> =
        raw?.split('|')?.map { it.trim() }?.filter { it.isNotEmpty() }?.toSet() ?: emptySet()

    private fun parse(raw: String?): List<Int> =
        raw?.split(',')?.mapNotNull { it.trim().toIntOrNull() } ?: emptyList()

    private companion object {
        const val MAX_RECENTS = 20
    }
}
