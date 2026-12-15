package com.david.iptvplayer.data

import kotlinx.coroutines.Dispatchers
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
class XtreamApi @Inject constructor(private val client: OkHttpClient) {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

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
    suspend fun xmltv(creds: XtreamCredentials, wanted: Set<String>): Map<String, List<Programme>> =
        withContext(Dispatchers.IO) {
            val url = "${creds.server}/xmltv.php".toHttpUrl().newBuilder()
                .addQueryParameter("username", creds.username)
                .addQueryParameter("password", creds.password)
                .build()
            val request = Request.Builder().url(url).header("User-Agent", USER_AGENT).build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw IOException("Guide returned HTTP ${response.code}")
                val body = response.body ?: throw IOException("Empty guide")
                val now = System.currentTimeMillis() / 1000
                parseXmltv(body.byteStream(), wanted, now - 30 * 60, now + 36 * 3600)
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
