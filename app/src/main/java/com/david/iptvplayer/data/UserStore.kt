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

    private fun parse(raw: String?): List<Int> =
        raw?.split(',')?.mapNotNull { it.trim().toIntOrNull() } ?: emptyList()

    private companion object {
        const val MAX_RECENTS = 20
    }
}
