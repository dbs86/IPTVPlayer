package com.david.iptvplayer.data

import android.content.Context
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Everything the Appearance tab can change. Colours are ARGB ints; null means "use the theme's".
 */
data class Appearance(
    val themeId: String = "midnight",
    val accent: Int? = null,
    val background: Int? = null,
    val surface: Int? = null,
    val text: Int? = null,
    val fontId: String = "default",
    /** Multiplies every piece of text in the app. */
    val textScale: Float = 1f,
    /** How many lines channel and programme names may use before being cut off. */
    val nameLines: Int = 1,
    /** Width in dp of the Live TV channel list. */
    val listWidth: Int = 340,
    /** "glass" or "solid" to override the theme's panel style; null follows the theme. */
    val panelStyle: String? = null,
    /** 0 = sharp, 1 = rounded, 2 = soft. */
    val corners: Int = 1,
    /** Show the theme's gradient backdrop. Off gives a flat background. */
    val gradient: Boolean = true,
    /** Play a small muted preview in the Live TV pane. Off frees your provider connection. */
    val livePreview: Boolean = true,
)

private val Context.appearanceDataStore by preferencesDataStore(name = "appearance")

@Singleton
class AppearanceStore @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val themeKey = stringPreferencesKey("theme")
    private val accentKey = intPreferencesKey("accent")
    private val backgroundKey = intPreferencesKey("background")
    private val surfaceKey = intPreferencesKey("surface")
    private val textKey = intPreferencesKey("text")
    private val fontKey = stringPreferencesKey("font")
    private val scaleKey = floatPreferencesKey("text_scale")
    private val linesKey = intPreferencesKey("name_lines")
    private val widthKey = intPreferencesKey("list_width")
    private val panelKey = stringPreferencesKey("panel_style")
    private val cornersKey = intPreferencesKey("corners")
    private val gradientKey = booleanPreferencesKey("gradient")
    private val previewKey = booleanPreferencesKey("live_preview")

    val flow: Flow<Appearance> = context.appearanceDataStore.data.map { read(it) }

    /** Reads the saved settings, applies [change], and saves the result. */
    suspend fun update(change: (Appearance) -> Appearance) {
        context.appearanceDataStore.edit { prefs ->
            val next = change(read(prefs))
            prefs[themeKey] = next.themeId
            prefs.putOrRemove(accentKey, next.accent)
            prefs.putOrRemove(backgroundKey, next.background)
            prefs.putOrRemove(surfaceKey, next.surface)
            prefs.putOrRemove(textKey, next.text)
            prefs[fontKey] = next.fontId
            prefs[scaleKey] = next.textScale
            prefs[linesKey] = next.nameLines
            prefs[widthKey] = next.listWidth
            if (next.panelStyle != null) prefs[panelKey] = next.panelStyle else prefs.remove(panelKey)
            prefs[cornersKey] = next.corners
            prefs[gradientKey] = next.gradient
            prefs[previewKey] = next.livePreview
        }
    }

    private fun read(p: Preferences): Appearance {
        val d = Appearance()
        return Appearance(
            themeId = p[themeKey] ?: d.themeId,
            accent = p[accentKey],
            background = p[backgroundKey],
            surface = p[surfaceKey],
            text = p[textKey],
            fontId = p[fontKey] ?: d.fontId,
            textScale = p[scaleKey] ?: d.textScale,
            nameLines = p[linesKey] ?: d.nameLines,
            listWidth = p[widthKey] ?: d.listWidth,
            panelStyle = p[panelKey],
            corners = p[cornersKey] ?: d.corners,
            gradient = p[gradientKey] ?: d.gradient,
            livePreview = p[previewKey] ?: d.livePreview,
        )
    }

    private fun MutablePreferences.putOrRemove(key: Preferences.Key<Int>, value: Int?) {
        if (value != null) this[key] = value else remove(key)
    }
}
