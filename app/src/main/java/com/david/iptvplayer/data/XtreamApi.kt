package com.david.iptvplayer.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

const val USER_AGENT = "Mozilla/5.0 (Linux; Android 11; TV) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Safari/537.36"

/** Thin wrapper around the Xtream Codes `player_api.php` endpoint. */
@Singleton
class XtreamApi @Inject constructor(
    private val client: OkHttpClient,
    private val diskCache: DiskCache,
) {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val refreshScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO)

    /** Throws the saved copies away so the next load downloads fresh data. */
    fun clearCache() = diskCache.clear()

    /**
     * Like [request] but remembers the answer on disk. A copy younger than [maxAgeMs] is used
     * as is; if the download fails and an older copy exists, that is used instead.
     */
    suspend fun cachedRequest(
        creds: XtreamCredentials,
        action: String,
        maxAgeMs: Long,
        params: Map<String, String> = emptyMap(),
    ): JsonElement = withContext(Dispatchers.IO) {
        val key = "${creds.server}|${creds.username}|$action|${params.entries.sortedBy { it.key }}"
        val saved = diskCache.read(key)
        if (saved != null && saved.second < maxAgeMs * 14) {
            try {
                val parsed = json.parseToJsonElement(saved.first)
                if (saved.second >= maxAgeMs) {
                    // Out of date but usable: show it now and fetch a fresh copy quietly for next time.
                    refreshScope.launch {
                        try {
                            diskCache.write(key, fetchText(creds, action, params))
                        } catch (e: Exception) {
                            // Offline or busy; the old copy keeps working.
                        }
                    }
                }
                return@withContext parsed
            } catch (e: Exception) {
                // Corrupt copy: fall through and download again.
            }
        }
        try {
            val text = fetchText(creds, action, params)
            val parsed = json.parseToJsonElement(text)
            diskCache.write(key, text)
            parsed
        } catch (e: Exception) {
            if (saved != null) {
                try {
                    return@withContext json.parseToJsonElement(saved.first)
                } catch (ignored: Exception) {
                }
            }
            throw e
        }
    }

    suspend fun cachedList(
        creds: XtreamCredentials,
        action: String,
        maxAgeMs: Long,
        params: Map<String, String> = emptyMap(),
    ): List<JsonObject> {
        val element = cachedRequest(creds, action, maxAgeMs, params)
        return (element as? JsonArray)?.mapNotNull { it as? JsonObject } ?: emptyList()
    }

    private fun fetchText(creds: XtreamCredentials, action: String?, params: Map<String, String>): String {
        val url = "${creds.server}/player_api.php".toHttpUrl().newBuilder()
            .addQueryParameter("username", creds.username)
            .addQueryParameter("password", creds.password)
            .apply {
                if (action != null) addQueryParameter("action", action)
                params.forEach { (k, v) -> addQueryParameter(k, v) }
            }
            .build()
        val request = Request.Builder().url(url).header("User-Agent", USER_AGENT).build()
        return client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("Server returned HTTP ${response.code}")
            val body = response.body?.string().orEmpty()
            if (body.isBlank()) throw IOException("Empty response from server")
            body
        }
    }

    suspend fun request(
        creds: XtreamCredentials,
        action: String? = null,
        params: Map<String, String> = emptyMap(),
    ): JsonElement = withContext(Dispatchers.IO) {
        val url = "${creds.server}/player_api.php".toHttpUrl().newBuilder()
            .addQueryParameter("username", creds.username)
            .addQueryParameter("password", creds.password)
            .apply {
                if (action != null) addQueryParameter("action", action)
                params.forEach { (k, v) -> addQueryParameter(k, v) }
            }
            .build()

        val request = Request.Builder().url(url).header("User-Agent", USER_AGENT).build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("Server returned HTTP ${response.code}")
            val body = response.body?.string().orEmpty()
            if (body.isBlank()) throw IOException("Empty response from server")
            json.parseToJsonElement(body)
        }
    }

    /** For endpoints that return a JSON array of objects. */
    suspend fun list(
        creds: XtreamCredentials,
        action: String,
        params: Map<String, String> = emptyMap(),
    ): List<JsonObject> {
        val element = request(creds, action, params)
        return (element as? JsonArray)?.mapNotNull { it as? JsonObject } ?: emptyList()
    }

    /**
     * Downloads and streams the provider's XMLTV guide, keeping only what [parseXmltv] wants.
     * Big panels serve tens of MB here, so it is parsed as it arrives rather than loaded whole.
     */
    suspend fun xmltv(creds: XtreamCredentials, wanted: Set<String>): Map<String, List<Programme>> {
        val url = "${creds.server}/xmltv.php".toHttpUrl().newBuilder()
            .addQueryParameter("username", creds.username)
            .addQueryParameter("password", creds.password)
            .build()
        return xmltvFrom(url.toString(), wanted)
    }

    /** Guide from any XMLTV address (also handles .gz files), e.g. the one in an M3U header. */
    suspend fun xmltvFrom(address: String, wanted: Set<String>): Map<String, List<Programme>> =
        withContext(Dispatchers.IO) {
            val request = Request.Builder().url(address.toHttpUrl()).header("User-Agent", USER_AGENT).build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw IOException("Guide returned HTTP ${response.code}")
                val body = response.body ?: throw IOException("Empty guide")
                val now = System.currentTimeMillis() / 1000
                val raw = body.byteStream()
                val stream = if (address.substringBefore('?').endsWith(".gz")) java.util.zip.GZIPInputStream(raw) else raw
                parseXmltv(stream, wanted, now - 30 * 60, now + 36 * 3600)
            }
        }

    /**
     * Downloads an M3U playlist to a file on the device (so huge ones aren't held in memory) and
     * reuses it for [maxAgeMs]. If the download fails, an older copy is used when there is one.
     */
    suspend fun playlistFile(address: String, maxAgeMs: Long, force: Boolean = false): java.io.File =
        withContext(Dispatchers.IO) {
            val key = "m3u|$address"
            val file = diskCache.fileFor(key)
            val fresh = file.exists() && System.currentTimeMillis() - file.lastModified() < maxAgeMs
            if (fresh && !force) return@withContext file
            try {
                val request = Request.Builder().url(address.toHttpUrl()).header("User-Agent", USER_AGENT).build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) throw IOException("Playlist returned HTTP ${response.code}")
                    val body = response.body ?: throw IOException("Empty playlist")
                    val tmp = java.io.File(file.parentFile, file.name + ".tmp")
                    tmp.outputStream().use { out -> body.byteStream().copyTo(out) }
                    if (!tmp.renameTo(file)) {
                        file.delete()
                        tmp.renameTo(file)
                    }
                }
                file
            } catch (e: Exception) {
                if (file.exists()) file else throw e
            }
        }

    suspend fun authenticate(creds: XtreamCredentials): AccountInfo {
        val root = request(creds) as? JsonObject
            ?: throw IOException("Unexpected response from server")
        val user = root["user_info"] as? JsonObject
            ?: throw IOException("That doesn't look like an Xtream server")
        if (user.int("auth") != 1) {
            throw IOException("Login failed. Check your username and password.")
        }
        return AccountInfo(
            status = user.str("status") ?: "Unknown",
            expiresAt = user.str("exp_date")?.toLongOrNull(),
            activeConnections = user.int("active_cons"),
            maxConnections = user.int("max_connections"),
        )
    }
}
