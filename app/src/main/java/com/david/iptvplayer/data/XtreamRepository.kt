package com.david.iptvplayer.data

import android.content.Context
import android.util.Base64
import android.util.Xml
import com.david.iptvplayer.data.model.*
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

const val USER_AGENT = "IPTVPlayer/0.4.0 (Android TV)"
private fun JsonElement?.obj() = this as? JsonObject
private fun JsonElement?.text(): String = (this as? JsonPrimitive)?.contentOrNull.orEmpty()
private fun JsonElement?.int(): Int = text().toDoubleOrNull()?.toInt() ?: 0
private fun JsonElement?.long(): Long = text().toLongOrNull() ?: 0
private fun JsonElement?.rows(): List<JsonObject> = when (this) {
    is JsonArray -> mapNotNull { it.obj() }
    is JsonObject -> values.mapNotNull { it.obj() }
    else -> emptyList()
}

fun normaliseXtreamServer(raw: String): String {
        var s = raw.trim()
        require(s.isNotBlank()) { "Enter your server address." }
        if (!s.startsWith("http://", true) && !s.startsWith("https://", true)) {
            require(!s.contains("://")) { "Use an HTTP or HTTPS provider address." }; s = "http://$s"
        }
        val url = try { s.toHttpUrl() } catch (_: Exception) { throw IllegalArgumentException("Enter a valid server address.") }
        require(url.username.isEmpty() && url.password.isEmpty()) { "Enter login details separately." }
        val path = url.encodedPath.substringBeforeLast("/player_api.php").trimEnd('/')
        return url.newBuilder().encodedPath(if (path.isEmpty()) "/" else path).query(null).fragment(null).build().toString().trimEnd('/')
    }

internal fun parseCatalogue(get: (String) -> JsonElement?): Catalogue {
        fun cats(action: String) = get(action).rows().mapNotNull {
            val id = it["category_id"].text(); val n = it["category_name"].text()
            if (id.isBlank() || n.isBlank()) null else Category(id, n)
        }.distinctBy { it.id }
        val channels = get("get_live_streams").rows().mapNotNull {
            val id = it["stream_id"].text(); val n = it["name"].text()
            if (id.isBlank() || n.isBlank()) null else LiveChannel(id,n,it["stream_icon"].text(),it["category_id"].text(),it["num"].int(),it["epg_channel_id"].text())
        }.distinctBy { it.id }
        val movies = get("get_vod_streams").rows().mapNotNull {
            val id=it["stream_id"].text(); val n=it["name"].text()
            if (id.isBlank() || n.isBlank()) null else Movie(id,n,it["stream_icon"].text(),it["category_id"].text(),it["rating"].text(),it["container_extension"].text().ifBlank { "mp4" },it["added"].long(),it["plot"].text())
        }.distinctBy { it.id }
        val series = get("get_series").rows().mapNotNull {
            val id=it["series_id"].text(); val n=it["name"].text()
            if (id.isBlank() || n.isBlank()) null else Series(id,n,it["cover"].text(),it["category_id"].text(),it["rating"].text(),it["plot"].text(),it["last_modified"].long())
        }.distinctBy { it.id }
        return Catalogue(cats("get_live_categories"),channels,cats("get_vod_categories"),movies,cats("get_series_categories"),series)
    }

@Singleton
class XtreamRepository @Inject constructor(@ApplicationContext private val context: Context) {
    private val json = Json { isLenient = true; ignoreUnknownKeys = true; coerceInputValues = true }
    private val client = OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS).build()
    private fun cacheDir(c: XtreamCredentials): File {
        val hash = MessageDigest.getInstance("SHA-256").digest(
            (c.server + "\n" + c.username + "\n" + c.password).toByteArray()
        ).joinToString("") { "%02x".format(it) }
        return File(context.filesDir, "catalogue/$hash").apply { mkdirs() }
    }
    fun normaliseServer(raw: String): String = normaliseXtreamServer(raw)
    private fun api(c: XtreamCredentials, action: String?, vararg params: Pair<String, String>): String {
        val b = c.server.toHttpUrl().newBuilder().addPathSegment("player_api.php")
            .addQueryParameter("username", c.username).addQueryParameter("password", c.password)
        action?.let { b.addQueryParameter("action", it) }
        params.forEach { b.addQueryParameter(it.first, it.second) }
        return b.build().toString()
    }
    private fun request(url: String) = Request.Builder().url(url).header("User-Agent", USER_AGENT).build()
    private fun fetch(url: String): JsonElement {
        client.newCall(request(url)).execute().use { r ->
            if (!r.isSuccessful) throw IOException("Provider returned HTTP ${r.code}.")
            try { return json.parseToJsonElement(r.body?.string().orEmpty()) }
            catch (_: Exception) { throw IOException("Provider returned invalid data.") }
        }
    }
    suspend fun authenticate(input: XtreamCredentials): AccountInfo = withContext(Dispatchers.IO) {
        require(input.username.isNotBlank() && input.password.isNotBlank()) { "Enter username and password." }
        val user = fetch(api(input, null)).obj()?.get("user_info").obj()
            ?: throw IOException("No Xtream account information returned.")
        val auth = user["auth"].text()
        val status = user["status"].text()
        if (auth == "0" || auth.equals("false", true) || status.equals("Disabled", true) || status.equals("Expired", true) || status.equals("Banned", true))
            throw IOException("Provider rejected the login or the account is inactive.")
        if (auth.isBlank() && status.isBlank()) throw IOException("Provider did not confirm login.")
        AccountInfo(status.ifBlank { "Active" }, user["exp_date"].text().ifBlank { "Unknown" },
            user["max_connections"].int(), user["active_cons"].int(), input.server)
    }
    suspend fun cachedCatalogue(c: XtreamCredentials): Catalogue? = withContext(Dispatchers.IO) {
        val dir = cacheDir(c)
        if (!File(dir,"get_live_streams.json").exists() && !File(dir,"get_vod_streams.json").exists() && !File(dir,"get_series.json").exists()) return@withContext null
        parseCatalogue { action -> runCatching { json.parseToJsonElement(File(dir,"$action.json").readText()) }.getOrNull() }
    }
    suspend fun refreshCatalogue(c: XtreamCredentials, initial: Catalogue, onUpdate: suspend (Catalogue) -> Unit): String? = withContext(Dispatchers.IO) {
        val dir=cacheDir(c)
        var current=initial
        var failures=0
        val groups=listOf(listOf("get_live_categories","get_live_streams"),listOf("get_vod_categories","get_vod_streams"),listOf("get_series_categories","get_series"))
        for (group in groups) {
            val data=mutableMapOf<String,JsonElement>()
            for (action in group) {
                try {
                    val item=fetch(api(c,action))
                    if (item !is JsonArray && item !is JsonObject) throw IOException("Invalid catalogue")
                    if (item is JsonObject && (item.containsKey("error") || item.containsKey("user_info"))) throw IOException("Provider rejected catalogue")
                    data[action]=item
                    val tmp=File(dir,"$action.tmp"); tmp.writeText(item.toString())
                    if (!tmp.renameTo(File(dir,"$action.json"))) tmp.delete()
                } catch (e: CancellationException) { throw e } catch (_: Exception) { failures++ }
                currentCoroutineContext().ensureActive()
            }
            val part=parseCatalogue { data[it] }
            current=current.copy(
                liveCategories=if("get_live_categories" in data) part.liveCategories else current.liveCategories,
                liveChannels=if("get_live_streams" in data) part.liveChannels else current.liveChannels,
                movieCategories=if("get_vod_categories" in data) part.movieCategories else current.movieCategories,
                movies=if("get_vod_streams" in data) part.movies else current.movies,
                seriesCategories=if("get_series_categories" in data) part.seriesCategories else current.seriesCategories,
                series=if("get_series" in data) part.series else current.series
            )
            onUpdate(current)
        }
        if (failures > 0) "Some provider lists could not refresh. Saved content is shown where available." else null
    }
    private fun JsonElement?.firstImage(): String = when(this) {
        is JsonArray -> firstOrNull().text()
        else -> text()
    }
    suspend fun movieDetail(c: XtreamCredentials,id:String):MovieDetailData = withContext(Dispatchers.IO) {
        val o=fetch(api(c,"get_vod_info","vod_id" to id)).obj()?.get("info").obj() ?: throw IOException("No movie details.")
        MovieDetailData(o["plot"].text().ifBlank { o["description"].text() },o["cast"].text().ifBlank { o["actors"].text() },o["director"].text(),o["backdrop_path"].firstImage(),o["duration"].text())
    }
    suspend fun seriesDetail(c: XtreamCredentials,id: String): SeriesDetail = withContext(Dispatchers.IO) {
        val root=fetch(api(c,"get_series_info","series_id" to id)).obj() ?: throw IOException("Unable to load episodes.")
        val raw=root["episodes"]
        val entries = when(raw) {
            is JsonObject -> raw.entries.flatMap { (season,items) -> items.rows().map { season.toIntOrNull().orZero() to it } }
            is JsonArray -> raw.flatMapIndexed { index, element -> if (element is JsonObject && element.containsKey("id")) listOf(element["season"].int() to element) else element.rows().map { (index+1) to it } }
            else -> emptyList()
        }
        val episodes=entries.mapNotNull { (season,e) ->
            val eid=e["id"].text(); if(eid.isBlank()) null else Episode(eid,e["season"].int().takeIf { it>0 } ?: season.coerceAtLeast(1),e["episode_num"].int(),e["title"].text().ifBlank { "Episode ${e["episode_num"].text()}" },e["info"].obj()?.get("plot").text(),e["container_extension"].text().ifBlank { "mp4" })
        }.distinctBy { it.id }.sortedWith(compareBy({it.season},{it.number}))
        val info=root["info"].obj()
        SeriesDetail(episodes,info?.get("plot").text(),info?.get("cast").text(),info?.get("backdrop_path").firstImage())
    }
    private fun Int?.orZero() = this ?: 0
    private fun stream(c:XtreamCredentials,kind:String,id:String,ext:String): String =
        c.server.toHttpUrl().newBuilder().addPathSegment(kind).addPathSegment(c.username).addPathSegment(c.password)
            .addPathSegment("$id.${ext.trimStart('.')}").build().toString()
    // Resolve only the channel being played. Numeric tuning also avoids URL construction.
    fun livePlayback(c:XtreamCredentials,channels:List<LiveChannel>,index:Int):Playback {
        val lazyItems=ChannelQueue(channels) { live(c,it) }
        return Playback(lazyItems,index,true,channels)
    }
    fun live(c:XtreamCredentials,ch:LiveChannel)=PlayItem("live:${ch.id}",ch.name,stream(c,"live",ch.id,"m3u8"),ch.icon,stream(c,"live",ch.id,"ts"),ch.number)
    fun movie(c:XtreamCredentials,m:Movie)=PlayItem("movie:${m.id}",m.name,stream(c,"movie",m.id,m.extension),m.poster)
    fun episode(c:XtreamCredentials,s:Series,e:Episode)=PlayItem("episode:${e.id}","${s.name} · S${e.season} E${e.number} · ${e.title}",stream(c,"series",e.id,e.extension),s.poster,seriesId=s.id)
    private fun decode(raw:String):String {
        if(raw.isBlank()) return ""
        return try {
            val decoded=String(Base64.decode(raw,Base64.DEFAULT),Charsets.UTF_8)
            if(decoded.isBlank() || decoded.any { it=='\uFFFD' || (it.isISOControl() && it!='\n' && it!='\t') }) raw else decoded
        } catch (_: Exception) { raw }
    }
    private val shortCache=mutableMapOf<String,Pair<Long,List<Programme>>>()
    suspend fun shortEpg(c:XtreamCredentials,id:String):List<Programme> = withContext(Dispatchers.IO) {
        val key=c.server+"|"+c.username+"|"+id
        synchronized(shortCache) { shortCache[key] }?.takeIf { System.currentTimeMillis()-it.first<300000 }?.let { return@withContext it.second }
        val root=fetch(api(c,"get_short_epg","stream_id" to id,"limit" to "8")).obj()
        val items=root?.get("epg_listings").rows().mapNotNull {
            val start=it["start_timestamp"].long(); val end=it["stop_timestamp"].long()
            if(end<=start) null else Programme(decode(it["title"].text()),start,end,decode(it["description"].text()))
        }.sortedBy { it.start }
        synchronized(shortCache) { if(shortCache.size>500) shortCache.clear(); shortCache[key]=System.currentTimeMillis() to items }
        items
    }
    suspend fun guide(c:XtreamCredentials,channels:List<LiveChannel>):Map<String,List<Programme>> = withContext(Dispatchers.IO) {
        val ids=channels.map { it.epgId.lowercase(Locale.ROOT) }.filter { it.isNotBlank() }.toHashSet()
        if(ids.isEmpty()) return@withContext emptyMap()
        val url=c.server.toHttpUrl().newBuilder().addPathSegment("xmltv.php")
            .addQueryParameter("username",c.username).addQueryParameter("password",c.password).build().toString()
        val now=System.currentTimeMillis()/1000
        val result=mutableMapOf<String,MutableList<Programme>>()
        val fmt=SimpleDateFormat("yyyyMMddHHmmss Z",Locale.US).apply { timeZone=TimeZone.getTimeZone("UTC"); isLenient=false }
        fun time(raw:String?):Long = try {
            val v=raw.orEmpty().trim(); fmt.parse(if(v.length==14) "$v +0000" else v)?.time?.div(1000) ?: 0
        } catch (_: Exception) { 0 }
        client.newCall(request(url)).execute().use { r ->
            if(!r.isSuccessful) throw IOException("Guide unavailable.")
            val input=r.body?.byteStream() ?: throw IOException("Empty guide.")
            val parser=Xml.newPullParser()
            parser.setInput(input,null)
            var channel=""; var start=0L; var end=0L; var title=""
            while(parser.eventType!=XmlPullParser.END_DOCUMENT) {
                when(parser.eventType) {
                    XmlPullParser.START_TAG -> when(parser.name) {
                        "programme" -> { channel=parser.getAttributeValue(null,"channel").orEmpty().lowercase(Locale.ROOT); start=time(parser.getAttributeValue(null,"start")); end=time(parser.getAttributeValue(null,"stop")); title="" }
                        "title" -> if(channel in ids && title.isBlank()) title=parser.nextText()
                    }
                    XmlPullParser.END_TAG -> if(parser.name=="programme") {
                        if(channel in ids && end>now-1800 && start<=now+129600 && end>start && title.isNotBlank()) {
                            val list=result.getOrPut(channel){mutableListOf()}; if(list.size<60) list.add(Programme(title,start,end))
                        }
                        channel=""
                    }
                }
                parser.next()
                currentCoroutineContext().ensureActive()
            }
        }
        result.mapValues { it.value.sortedBy { p -> p.start } }
    }
}
