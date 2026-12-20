package com.david.iptvplayer.data

import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Saves your settings (look, favourites, My List, hidden categories, PIN, watch progress) to one
 * text file, and puts them back from it. The login is never included.
 */
@Singleton
class BackupManager @Inject constructor(
    private val appearanceStore: AppearanceStore,
    private val userStore: UserStore,
    private val watchStore: WatchStore,
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    suspend fun export(): String {
        val a = appearanceStore.flow.first()
        val appearance = buildMap<String, kotlinx.serialization.json.JsonElement> {
            put("themeId", JsonPrimitive(a.themeId))
            a.accent?.let { put("accent", JsonPrimitive(it)) }
            a.background?.let { put("background", JsonPrimitive(it)) }
            a.surface?.let { put("surface", JsonPrimitive(it)) }
            a.text?.let { put("text", JsonPrimitive(it)) }
            put("fontId", JsonPrimitive(a.fontId))
            put("textScale", JsonPrimitive(a.textScale))
            put("nameLines", JsonPrimitive(a.nameLines))
            put("listWidth", JsonPrimitive(a.listWidth))
            a.panelStyle?.let { put("panelStyle", JsonPrimitive(it)) }
            put("corners", JsonPrimitive(a.corners))
            put("gradient", JsonPrimitive(a.gradient))
            put("livePreview", JsonPrimitive(a.livePreview))
        }
        fun ints(list: Collection<Int>) = JsonArray(list.map { JsonPrimitive(it) })
        fun strings(list: Collection<String>) = JsonArray(list.map { JsonPrimitive(it) })
        val root = JsonObject(
            buildMap {
                put("app", JsonPrimitive("iptvplayer"))
                put("version", JsonPrimitive(1))
                put("appearance", JsonObject(appearance))
                put("favourites", ints(userStore.favourites.first()))
                put("recents", ints(userStore.recents.first()))
                put("myMovies", ints(userStore.myMovies.first()))
                put("myShows", ints(userStore.myShows.first()))
                put("hidden", strings(userStore.hiddenCategories.first()))
                put("locked", strings(userStore.lockedCategories.first()))
                userStore.pin.first()?.let { put("pin", JsonPrimitive(it)) }
                put("watch", JsonPrimitive(watchStore.serialize(watchStore.entries.first())))
            },
        )
        return root.toString()
    }

    /** Returns null on success, or a message saying why the file couldn't be used. */
    suspend fun import(text: String): String? {
        val root = try {
            json.parseToJsonElement(text) as? JsonObject
        } catch (e: Exception) {
            null
        } ?: return "That file isn't a backup."
        if ((root["app"] as? JsonPrimitive)?.content != "iptvplayer") return "That file isn't a backup from this app."

        fun ints(key: String) = (root[key] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.content?.toIntOrNull() } ?: emptyList()
        fun strings(key: String) = (root[key] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.content } ?: emptyList()

        (root["appearance"] as? JsonObject)?.let { o ->
            val d = Appearance()
            fun s(k: String) = (o[k] as? JsonPrimitive)?.content
            appearanceStore.update {
                Appearance(
                    themeId = s("themeId") ?: d.themeId,
                    accent = s("accent")?.toIntOrNull(),
                    background = s("background")?.toIntOrNull(),
                    surface = s("surface")?.toIntOrNull(),
                    text = s("text")?.toIntOrNull(),
                    fontId = s("fontId") ?: d.fontId,
                    textScale = s("textScale")?.toFloatOrNull() ?: d.textScale,
                    nameLines = s("nameLines")?.toIntOrNull() ?: d.nameLines,
                    listWidth = s("listWidth")?.toIntOrNull() ?: d.listWidth,
                    panelStyle = s("panelStyle"),
                    corners = s("corners")?.toIntOrNull() ?: d.corners,
                    gradient = s("gradient")?.toBooleanStrictOrNull() ?: d.gradient,
                    livePreview = s("livePreview")?.toBooleanStrictOrNull() ?: d.livePreview,
                )
            }
        }
        userStore.restore(
            favourites = ints("favourites"),
            recents = ints("recents"),
            myMovies = ints("myMovies"),
            myShows = ints("myShows"),
            hidden = strings("hidden").toSet(),
            locked = strings("locked").toSet(),
            pin = (root["pin"] as? JsonPrimitive)?.content,
        )
        (root["watch"] as? JsonPrimitive)?.content?.let { watchStore.restore(watchStore.parse(it)) }
        return null
    }
}
