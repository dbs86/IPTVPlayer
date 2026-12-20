package com.david.iptvplayer.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import javax.inject.Inject
import javax.inject.Singleton

private val Context.watchDataStore by preferencesDataStore(name = "watch")

/** What a movie or episode is, so playback progress can be filed and shown in Continue Watching. */
data class WatchTrack(
    /** "m:<movie id>" or "e:<episode id>". */
    val key: String,
    val title: String,
    val subtitle: String? = null,
    val image: String? = null,
    /** Set for episodes: the show they belong to. */
    val seriesId: Int? = null,
    /** Set for movies. */
    val movieId: Int? = null,
    /** Season and episode number, for episodes. */
    val season: Int? = null,
    val episode: Int? = null,
)

data class WatchEntry(
    val track: WatchTrack,
    val positionMs: Long,
    val durationMs: Long,
    val updatedAt: Long,
) {
    val fraction: Float
        get() = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
}

/** Remembers how far you got in movies and episodes. */
@Singleton
class WatchStore @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val dataKey = stringPreferencesKey("entries")
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /** Unfinished items, most recently watched first. */
    val entries: Flow<List<WatchEntry>> = context.watchDataStore.data.map { parse(it[dataKey]) }

    suspend fun get(key: String): WatchEntry? = entries.first().firstOrNull { it.track.key == key }

    suspend fun save(track: WatchTrack, positionMs: Long, durationMs: Long) {
        if (durationMs <= 0 || positionMs < 0) return
        context.watchDataStore.edit { prefs ->
            val list = parse(prefs[dataKey]).filter { it.track.key != track.key }.toMutableList()
            val finished = positionMs >= durationMs * 95 / 100 || durationMs - positionMs < 45_000
            // Very first seconds aren't worth remembering either.
            if (!finished && positionMs > 20_000) {
                list.add(0, WatchEntry(track, positionMs, durationMs, System.currentTimeMillis()))
            }
            prefs[dataKey] = serialize(list.take(MAX_ENTRIES))
        }
    }

    /** Replaces everything with [list] (used when restoring a backup). */
    suspend fun restore(list: List<WatchEntry>) {
        context.watchDataStore.edit { it[dataKey] = serialize(list.take(MAX_ENTRIES)) }
    }

    suspend fun remove(key: String) {
        context.watchDataStore.edit { prefs ->
            prefs[dataKey] = serialize(parse(prefs[dataKey]).filter { it.track.key != key })
        }
    }

    internal fun serialize(list: List<WatchEntry>): String =
        JsonArray(
            list.map { e ->
                val t = e.track
                JsonObject(
                    buildMap {
                        put("key", JsonPrimitive(t.key))
                        put("title", JsonPrimitive(t.title))
                        t.subtitle?.let { put("subtitle", JsonPrimitive(it)) }
                        t.image?.let { put("image", JsonPrimitive(it)) }
                        t.seriesId?.let { put("seriesId", JsonPrimitive(it)) }
                        t.movieId?.let { put("movieId", JsonPrimitive(it)) }
                        t.season?.let { put("season", JsonPrimitive(it)) }
                        t.episode?.let { put("episode", JsonPrimitive(it)) }
                        put("pos", JsonPrimitive(e.positionMs))
                        put("dur", JsonPrimitive(e.durationMs))
                        put("at", JsonPrimitive(e.updatedAt))
                    },
                )
            },
        ).toString()

    internal fun parse(raw: String?): List<WatchEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        val array = try {
            json.parseToJsonElement(raw) as? JsonArray
        } catch (e: Exception) {
            null
        } ?: return emptyList()
        return array.mapNotNull { element ->
            val o = element as? JsonObject ?: return@mapNotNull null
            val key = o.str("key") ?: return@mapNotNull null
            WatchEntry(
                track = WatchTrack(
                    key = key,
                    title = o.str("title").orEmpty(),
                    subtitle = o.str("subtitle"),
                    image = o.str("image"),
                    seriesId = o.int("seriesId"),
                    movieId = o.int("movieId"),
                    season = o.int("season"),
                    episode = o.int("episode"),
                ),
                positionMs = o.str("pos")?.toLongOrNull() ?: 0L,
                durationMs = o.str("dur")?.toLongOrNull() ?: 0L,
                updatedAt = o.str("at")?.toLongOrNull() ?: 0L,
            )
        }
    }

    private companion object {
        const val MAX_ENTRIES = 40
    }
}
