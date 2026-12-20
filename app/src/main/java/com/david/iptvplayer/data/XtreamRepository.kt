package com.david.iptvplayer.data

import android.net.Uri
import android.util.Base64
import com.david.iptvplayer.player.PlayItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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
private const val DETAIL_MAX_AGE_MS = 7 * 24 * 60 * 60 * 1000L

/** Channel and film lists are reused from the device for this long before downloading again. */
private const val CATALOGUE_MAX_AGE_MS = 12 * 60 * 60 * 1000L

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

    /** What to show as the server: the host only for M3U, whose address may contain a password. */
    val server: String?
        get() = session?.let { if (it.username == M3U_USER) Uri.parse(it.server).host ?: "M3U playlist" else it.server }
    val username: String? get() = session?.username?.takeIf { it != M3U_USER }

    private fun isM3u(): Boolean = session?.username == M3U_USER

    @Volatile
    private var m3u: M3uPlaylist? = null

    private suspend fun playlist(force: Boolean = false): M3uPlaylist {
        m3u?.let { if (!force) return it }
        val address = creds().server
        val parsed = withContext(Dispatchers.IO) {
            val file = api.playlistFile(address, CATALOGUE_MAX_AGE_MS, force)
            file.bufferedReader().useLines { parseM3u(it) }
        }
        m3u = parsed
        return parsed
    }

    /** Signs in with an M3U playlist address instead of an Xtream account. */
    suspend fun loginM3u(rawUrl: String) {
        var address = rawUrl.trim()
        if (!address.startsWith("http://", true) && !address.startsWith("https://", true)) address = "http://$address"
        val creds = XtreamCredentials(address, M3U_USER, "")
        val parsed = withContext(Dispatchers.IO) {
            val file = api.playlistFile(address, CATALOGUE_MAX_AGE_MS, force = true)
            file.bufferedReader().useLines { parseM3u(it) }
        }
        if (parsed.live.isEmpty() && parsed.movies.isEmpty() && parsed.series.isEmpty()) {
            throw IOException("That playlist has no channels in it.")
        }
        session = creds
        m3u = parsed
        cache.clear()
        resetGuide()
        _account.value = AccountInfo(
            status = "M3U playlist (${parsed.live.size} channels, ${parsed.movies.size} movies, ${parsed.series.size} shows)",
            expiresAt = null,
            activeConnections = null,
            maxConnections = null,
        )
        store.save(creds)
    }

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
        api.clearCache()
        resetGuide()
        _account.value = info
        store.save(creds)
    }

    suspend fun logout() {
        session = null
        m3u = null
        cache.clear()
        api.clearCache()
        resetGuide()
        _account.value = null
        store.clear()
    }

    /** Forgets the saved channel, film and show lists so the next visit downloads them again. */
    fun refreshCatalogue() {
        m3u = null
        cache.clear()
        api.clearCache()
        resetGuide()
    }

    suspend fun refreshAccount() {
        if (isM3u()) {
            if (_account.value == null) {
                val p = try { playlist() } catch (e: Exception) { null }
                _account.value = AccountInfo(
                    status = if (p != null) "M3U playlist (${p.live.size} channels, ${p.movies.size} movies, ${p.series.size} shows)" else "M3U playlist",
                    expiresAt = null, activeConnections = null, maxConnections = null,
                )
            }
            return
        }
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
        if (isM3u()) return@cached playlist().liveCategories
        api.cachedList(creds(), "get_live_categories", CATALOGUE_MAX_AGE_MS).map(::toCategory)
    }

    suspend fun liveChannels(): List<LiveChannel> = cached("liveChannels") {
        if (isM3u()) return@cached playlist().live
        api.cachedList(creds(), "get_live_streams", CATALOGUE_MAX_AGE_MS).mapIndexedNotNull { index, o ->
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
                val index = if (isM3u()) {
                    val address = playlist().epgUrl ?: throw IOException("This playlist has no guide address")
                    api.xmltvFrom(address, byEpg.keys)
                } else {
                    api.xmltv(creds, byEpg.keys)
                }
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

    /** Programmes in the downloaded guide for one channel (empty until the guide is ready). */
    fun guideProgrammes(channel: LiveChannel): List<Programme> =
        channel.epgId?.lowercase()?.let { guide[it] }.orEmpty()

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
        if (isM3u()) return emptyList()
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
        if (isM3u()) return@cached playlist().movieCategories
        api.cachedList(creds(), "get_vod_categories", CATALOGUE_MAX_AGE_MS).map(::toCategory)
    }

    suspend fun movies(): List<Movie> = cached("movies") {
        if (isM3u()) return@cached playlist().movies
        api.cachedList(creds(), "get_vod_streams", CATALOGUE_MAX_AGE_MS).mapNotNull { o ->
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

    /** Backdrop, plot, cast and trailer for one film. Empty if the provider has nothing. */
    suspend fun movieDetail(id: Int): MovieDetail = cached("movieDetail:$id") {
        if (isM3u()) return@cached MovieDetail()
        val root = api.cachedRequest(creds(), "get_vod_info", DETAIL_MAX_AGE_MS, mapOf("vod_id" to id.toString())) as? JsonObject
        val info = root?.get("info") as? JsonObject ?: return@cached MovieDetail()
        MovieDetail(
            backdrop = firstUrl(info["backdrop_path"]),
            plot = (info.str("plot") ?: info.str("description"))?.takeIf { it.isNotBlank() },
            cast = (info.str("cast") ?: info.str("actors"))?.takeIf { it.isNotBlank() },
            director = info.str("director")?.takeIf { it.isNotBlank() },
            genre = info.str("genre")?.takeIf { it.isNotBlank() },
            year = (info.str("releasedate") ?: info.str("releaseDate") ?: info.str("year"))?.take(4)?.takeIf { it.isNotBlank() },
            duration = info.str("duration")?.takeIf { it.isNotBlank() && it != "00:00:00" },
            rating = info.str("rating")?.takeIf { it.isNotBlank() && it != "0" },
            trailer = info.str("youtube_trailer")?.takeIf { it.isNotBlank() },
        )
    }

    private fun firstUrl(e: JsonElement?): String? = when (e) {
        is JsonArray -> e.firstNotNullOfOrNull { (it as? kotlinx.serialization.json.JsonPrimitive)?.content?.takeIf { c -> c.startsWith("http") } }
        is kotlinx.serialization.json.JsonPrimitive -> e.content.takeIf { it.startsWith("http") }
        else -> null
    }

    // ---- TV shows ------------------------------------------------------------------------

    suspend fun seriesCategories(): List<Category> = cached("seriesCategories") {
        if (isM3u()) return@cached playlist().seriesCategories
        api.cachedList(creds(), "get_series_categories", CATALOGUE_MAX_AGE_MS).map(::toCategory)
    }

    suspend fun seriesList(): List<Series> = cached("series") {
        if (isM3u()) return@cached playlist().series
        api.cachedList(creds(), "get_series", CATALOGUE_MAX_AGE_MS).mapNotNull { o ->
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
        if (isM3u()) {
            val p = playlist()
            val show = p.series.firstOrNull { it.id == seriesId } ?: throw IOException("Series not found")
            val seasons = p.episodes[seriesId].orEmpty()
                .groupBy { it.season }.toSortedMap()
                .mapValues { (_, list) -> list.sortedBy { it.number } }
            return@cached SeriesDetail(name = show.name, cover = show.cover, plot = null, rating = null, seasons = seasons)
        }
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
            backdrop = firstUrl(info?.get("backdrop_path")),
            cast = info?.str("cast")?.takeIf { it.isNotBlank() },
            genre = info?.str("genre")?.takeIf { it.isNotBlank() },
            year = (info?.str("releaseDate") ?: info?.str("releasedate"))?.take(4)?.takeIf { it.isNotBlank() },
            trailer = info?.str("youtube_trailer")?.takeIf { it.isNotBlank() },
        )
    }

    // ---- Stream URLs ---------------------------------------------------------------------

    fun livePlayItem(channel: LiveChannel): PlayItem {
        val direct = channel.url
        val base = if (direct == null) "${streamBase("live")}/${channel.id}" else ""
        return PlayItem(
            title = channel.name,
            url = direct ?: "$base.m3u8",
            fallbackUrl = if (direct == null) "$base.ts" else null,
            subtitle = "Channel ${channel.number}",
            iconUrl = channel.icon,
            liveId = channel.id,
            number = channel.number,
        )
    }

    fun moviePlayItem(movie: Movie) = PlayItem(
        title = movie.name,
        url = movie.url ?: "${streamBase("movie")}/${movie.id}.${movie.extension}",
        track = WatchTrack(
            key = "m:${movie.id}",
            title = movie.name,
            image = movie.poster,
            movieId = movie.id,
        ),
    )

    fun episodePlayItem(seriesId: Int, seriesName: String, cover: String?, episode: Episode) = PlayItem(
        title = "S${episode.season} E${episode.number} · ${episode.title}",
        url = episode.url ?: "${streamBase("series")}/${episode.id}.${episode.extension}",
        subtitle = seriesName,
        track = WatchTrack(
            key = "e:${episode.id}",
            title = seriesName,
            subtitle = "S${episode.season} E${episode.number} · ${episode.title}",
            image = cover,
            seriesId = seriesId,
            season = episode.season,
            episode = episode.number,
        ),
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
