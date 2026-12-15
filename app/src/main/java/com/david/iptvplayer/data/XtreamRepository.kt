package com.david.iptvplayer.data

import android.net.Uri
import com.david.iptvplayer.player.PlayItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class XtreamRepository @Inject constructor(
    private val api: XtreamApi,
    private val store: SessionStore,
) {
    @Volatile
    private var session: XtreamCredentials? = null

    // In-memory only for v1: big catalogues are re-downloaded on each app launch.
    private val cache = ConcurrentHashMap<String, Any>()

    private val _account = MutableStateFlow<AccountInfo?>(null)
    val account: StateFlow<AccountInfo?> = _account.asStateFlow()

    val server: String? get() = session?.server
    val username: String? get() = session?.username

    private fun creds(): XtreamCredentials = session ?: error("Not signed in")

    @Suppress("UNCHECKED_CAST")
    private suspend fun <T : Any> cached(key: String, load: suspend () -> T): T =
        (cache[key] as? T) ?: load().also { cache[key] = it }

    // ---- Session -------------------------------------------------------------------------

    /** Loads saved credentials. Returns true if there were any. */
    suspend fun restoreSession(): Boolean {
        val saved = store.load() ?: return false
        session = saved
        return true
    }

    suspend fun login(rawServer: String, username: String, password: String) {
        val creds = XtreamCredentials(normalizeServer(rawServer), username.trim(), password)
        val info = api.authenticate(creds)
        session = creds
        cache.clear()
        _account.value = info
        store.save(creds)
    }

    suspend fun logout() {
        session = null
        cache.clear()
        _account.value = null
        store.clear()
    }

    suspend fun refreshAccount() {
        try {
            _account.value = api.authenticate(creds())
        } catch (e: IOException) {
            // Leave whatever we had; the account tab is informational.
        }
    }

    private fun normalizeServer(raw: String): String {
        var s = raw.trim()
        if (!s.startsWith("http://", ignoreCase = true) && !s.startsWith("https://", ignoreCase = true)) {
            s = "http://$s"
        }
        return s.substringBefore("/player_api.php").substringBefore("/get.php").trimEnd('/')
    }

    // ---- Live TV -------------------------------------------------------------------------

    suspend fun liveCategories(): List<Category> = cached("liveCategories") {
        api.list(creds(), "get_live_categories").map(::toCategory)
    }

    suspend fun liveChannels(): List<LiveChannel> = cached("liveChannels") {
        api.list(creds(), "get_live_streams").mapIndexedNotNull { index, o ->
            val id = o.int("stream_id") ?: return@mapIndexedNotNull null
            LiveChannel(
                id = id,
                name = o.str("name")?.trim().orEmpty().ifBlank { "Channel $id" },
                icon = o.str("stream_icon")?.takeIf { it.isNotBlank() },
                categoryId = o.str("category_id").orEmpty(),
                number = o.int("num") ?: (index + 1),
            )
        }
    }

    // ---- Movies --------------------------------------------------------------------------

    suspend fun movieCategories(): List<Category> = cached("movieCategories") {
        api.list(creds(), "get_vod_categories").map(::toCategory)
    }

    suspend fun movies(): List<Movie> = cached("movies") {
        api.list(creds(), "get_vod_streams").mapNotNull { o ->
            val id = o.int("stream_id") ?: return@mapNotNull null
            Movie(
                id = id,
                name = o.str("name")?.trim().orEmpty().ifBlank { "Movie $id" },
                poster = o.str("stream_icon")?.takeIf { it.isNotBlank() },
                categoryId = o.str("category_id").orEmpty(),
                rating = o.str("rating")?.takeIf { it.isNotBlank() },
                extension = o.str("container_extension")?.takeIf { it.isNotBlank() } ?: "mp4",
            )
        }
    }

    // ---- TV shows ------------------------------------------------------------------------

    suspend fun seriesCategories(): List<Category> = cached("seriesCategories") {
        api.list(creds(), "get_series_categories").map(::toCategory)
    }

    suspend fun seriesList(): List<Series> = cached("series") {
        api.list(creds(), "get_series").mapNotNull { o ->
            val id = o.int("series_id") ?: return@mapNotNull null
            Series(
                id = id,
                name = o.str("name")?.trim().orEmpty().ifBlank { "Series $id" },
                cover = o.str("cover")?.takeIf { it.isNotBlank() },
                categoryId = o.str("category_id").orEmpty(),
                rating = o.str("rating")?.takeIf { it.isNotBlank() },
            )
        }
    }

    suspend fun seriesDetail(seriesId: Int): SeriesDetail = cached("seriesDetail:$seriesId") {
        val root = api.request(creds(), "get_series_info", mapOf("series_id" to seriesId.toString())) as? JsonObject
            ?: throw IOException("Series not found")
        val info = root["info"] as? JsonObject

        // `episodes` is normally {"1":[...], "2":[...]} but some panels send an array of arrays.
        // Walk it generically and rely on each episode's own "season" field.
        val episodeObjects = mutableListOf<JsonObject>()
        fun collect(e: JsonElement?) {
            when (e) {
                is JsonArray -> e.forEach { collect(it) }
                is JsonObject -> if (e.containsKey("id")) episodeObjects.add(e) else e.values.forEach { collect(it) }
                else -> Unit
            }
        }
        collect(root["episodes"])

        val episodes = episodeObjects.mapNotNull { o ->
            val id = o.str("id") ?: return@mapNotNull null
            val number = o.int("episode_num") ?: 0
            Episode(
                id = id,
                season = o.int("season") ?: 1,
                number = number,
                title = o.str("title")?.trim().orEmpty().ifBlank { "Episode $number" },
                extension = o.str("container_extension")?.takeIf { it.isNotBlank() } ?: "mp4",
                plot = (o["info"] as? JsonObject)?.str("plot")?.takeIf { it.isNotBlank() },
            )
        }
        val seasons = episodes
            .groupBy { it.season }
            .toSortedMap()
            .mapValues { (_, list) -> list.sortedBy { it.number } }

        SeriesDetail(
            name = info?.str("name") ?: "",
            cover = info?.str("cover")?.takeIf { it.isNotBlank() },
            plot = info?.str("plot")?.takeIf { it.isNotBlank() },
            rating = info?.str("rating")?.takeIf { it.isNotBlank() },
            seasons = seasons,
        )
    }

    // ---- Stream URLs ---------------------------------------------------------------------

    fun livePlayItem(channel: LiveChannel): PlayItem {
        val base = "${streamBase("live")}/${channel.id}"
        return PlayItem(
            title = channel.name,
            url = "$base.m3u8",
            fallbackUrl = "$base.ts",
            subtitle = "Channel ${channel.number}",
            iconUrl = channel.icon,
        )
    }

    fun moviePlayItem(movie: Movie) = PlayItem(
        title = movie.name,
        url = "${streamBase("movie")}/${movie.id}.${movie.extension}",
    )

    fun episodePlayItem(seriesName: String, episode: Episode) = PlayItem(
        title = "S${episode.season} E${episode.number} · ${episode.title}",
        url = "${streamBase("series")}/${episode.id}.${episode.extension}",
        subtitle = seriesName,
    )

    private fun streamBase(kind: String): String {
        val c = creds()
        return "${c.server}/$kind/${Uri.encode(c.username)}/${Uri.encode(c.password)}"
    }

    private fun toCategory(o: JsonObject) = Category(
        id = o.str("category_id").orEmpty(),
        name = o.str("category_name")?.trim().orEmpty().ifBlank { "Unnamed" },
    )
}
