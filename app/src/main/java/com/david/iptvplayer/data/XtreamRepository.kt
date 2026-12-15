package com.david.iptvplayer.data

import android.net.Uri
import android.util.Base64
import com.david.iptvplayer.player.PlayItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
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

enum class GuideStatus { Idle, Loading, Ready, Failed }

private const val GUIDE_MAX_AGE_MS = 3 * 60 * 60 * 1000L
private const val SHORT_EPG_MAX_AGE_S = 5 * 60L

@Singleton
class XtreamRepository @Inject constructor(
    private val api: XtreamApi,
    private val store: SessionStore,
) {
    @Volatile
    private var session: XtreamCredentials? = null

    // In-memory only for v1: big catalogues are re-downloaded on each app launch.
    private val cache = ConcurrentHashMap<String, Any>()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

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
        resetGuide()
        _account.value = info
        store.save(creds)
    }

    suspend fun logout() {
        session = null
        cache.clear()
        resetGuide()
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
                epgId = o.str("epg_channel_id")?.trim()?.takeIf { it.isNotEmpty() },
            )
        }
    }

    // ---- TV guide ------------------------------------------------------------------------

    private val _guideStatus = MutableStateFlow(GuideStatus.Idle)
    val guideStatus: StateFlow<GuideStatus> = _guideStatus.asStateFlow()

    // XMLTV channel id (lower case) -> upcoming programmes, and the channels that use that id.
    @Volatile
    private var guide: Map<String, List<Programme>> = emptyMap()

    @Volatile
    private var guideChannels: Map<String, List<LiveChannel>> = emptyMap()

    @Volatile
    private var guideLoadedAt = 0L

    private val shortEpgCache = ConcurrentHashMap<Int, Pair<Long, List<Programme>>>()

    private fun resetGuide() {
        guide = emptyMap()
        guideChannels = emptyMap()
        guideLoadedAt = 0L
        shortEpgCache.clear()
        _guideStatus.value = GuideStatus.Idle
    }

    /** Starts downloading the full guide in the background (used for programme search). */
    fun ensureGuide() {
        val fresh = System.currentTimeMillis() - guideLoadedAt < GUIDE_MAX_AGE_MS
        when (_guideStatus.value) {
            GuideStatus.Loading -> return
            GuideStatus.Ready -> if (fresh) return
            else -> Unit
        }
        val creds = session ?: return
        _guideStatus.value = GuideStatus.Loading
        scope.launch {
            try {
                val byEpg = liveChannels()
                    .mapNotNull { channel -> channel.epgId?.lowercase()?.let { it to channel } }
                    .groupBy({ it.first }, { it.second })
                val index = api.xmltv(creds, byEpg.keys)
                guide = index
                guideChannels = byEpg
                guideLoadedAt = System.currentTimeMillis()
                _guideStatus.value = GuideStatus.Ready
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Keep serving an older guide if we have one.
                _guideStatus.value = if (guide.isEmpty()) GuideStatus.Failed else GuideStatus.Ready
            }
        }
    }

    /** Programmes on now or later whose title contains [query], soonest first. */
    fun searchProgrammes(query: String, limit: Int = 120): List<ProgrammeHit> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        val now = System.currentTimeMillis() / 1000
        val hits = ArrayList<ProgrammeHit>()
        for ((epgId, programmes) in guide) {
            val channels = guideChannels[epgId] ?: continue
            for (p in programmes) {
                if (p.stop > now && p.title.contains(q, ignoreCase = true)) {
                    for (c in channels) hits.add(ProgrammeHit(p, c))
                }
            }
        }
        hits.sortWith(compareBy<ProgrammeHit>({ it.programme.start }, { it.channel.number }))
        return hits.take(limit)
    }

    /** What's on now and next for one channel. Empty if the provider has no guide for it. */
    suspend fun nowAndNext(channel: LiveChannel): List<Programme> {
        val now = System.currentTimeMillis() / 1000
        val cached = shortEpgCache[channel.id]
        val listings = if (cached != null && now - cached.first < SHORT_EPG_MAX_AGE_S) {
            cached.second
        } else {
            val fetched = try {
                fetchShortEpg(channel)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                emptyList()
            }
            shortEpgCache[channel.id] = now to fetched
            fetched
        }
        val source = if (listings.isNotEmpty()) {
            listings
        } else {
            val key = channel.epgId?.lowercase()
            if (key != null) guide[key].orEmpty() else emptyList()
        }
        return source.filter { it.stop > now }.sortedBy { it.start }.take(2)
    }

    private suspend fun fetchShortEpg(channel: LiveChannel): List<Programme> {
        val root = api.request(
            creds(),
            "get_short_epg",
            mapOf("stream_id" to channel.id.toString(), "limit" to "4"),
        ) as? JsonObject ?: return emptyList()
        val listings = root["epg_listings"] as? JsonArray ?: return emptyList()
        return listings.mapNotNull { element ->
            val o = element as? JsonObject ?: return@mapNotNull null
            val start = o.str("start_timestamp")?.toLongOrNull() ?: return@mapNotNull null
            val stop = o.str("stop_timestamp")?.toLongOrNull() ?: return@mapNotNull null
            val title = decodeEpgText(o.str("title")) ?: return@mapNotNull null
            Programme(title, decodeEpgText(o.str("description")), start, stop)
        }
    }

    /** Xtream panels base64-encode EPG text; a few send it plain, so fall back to the raw value. */
    private fun decodeEpgText(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val decoded = try {
            String(Base64.decode(raw, Base64.DEFAULT), Charsets.UTF_8)
        } catch (e: IllegalArgumentException) {
            raw
        }
        val text = if (decoded.contains('\uFFFD')) raw else decoded
        return text.trim().takeIf { it.isNotEmpty() }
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
            liveId = channel.id,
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
