package com.david.iptvplayer.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

private val Context.sessionDataStore by preferencesDataStore(name = "session")

/**
 * Remembers the Xtream login between launches.
 * NOTE: the password is stored in app-private storage but not encrypted (v1).
 */
@Singleton
class SessionStore @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val serverKey = stringPreferencesKey("server")
    private val userKey = stringPreferencesKey("username")
    private val passKey = stringPreferencesKey("password")

    suspend fun load(): XtreamCredentials? {
        val prefs = context.sessionDataStore.data.first()
        val server = prefs[serverKey] ?: return null
        val user = prefs[userKey] ?: return null
        val pass = prefs[passKey] ?: return null
        return XtreamCredentials(server, user, pass)
    }

    suspend fun save(creds: XtreamCredentials) {
        context.sessionDataStore.edit {
            it[serverKey] = creds.server
            it[userKey] = creds.username
            it[passKey] = creds.password
        }
    }

    suspend fun clear() {
        context.sessionDataStore.edit { it.clear() }
    }
}
