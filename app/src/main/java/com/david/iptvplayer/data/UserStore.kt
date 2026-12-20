package com.david.iptvplayer.data

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import com.david.iptvplayer.data.model.ResumeEntry
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.*
import javax.inject.Inject
import javax.inject.Singleton

private val Context.userData by preferencesDataStore("iptv_prefs")
data class Appearance(
    val theme:String="Midnight",val accent:String="",val background:String="",val panel:String="",val text:String="",
    val font:String="System",val scale:Int=100,val lines:Int=2,val width:Int=340,val preview:Boolean=true,val corners:Int=10
)
data class UserSettings(val appearance:Appearance=Appearance(),val favourites:Set<String> = emptySet(),
    val recents:List<String> = emptyList(),val resume:List<ResumeEntry> = emptyList(),val hidden:Set<String> = emptySet())
@Singleton
class UserStore @Inject constructor(@ApplicationContext private val context:Context) {
    private val fav=stringSetPreferencesKey("favourites")
    private val rec=stringPreferencesKey("recent")
    private val resumes=stringPreferencesKey("resume")
    private val hidden=stringSetPreferencesKey("hidden")
    private val appearance=stringPreferencesKey("appearance")
    private fun parseAppearance(raw:String?):Appearance {
        val o=runCatching { Json.parseToJsonElement(raw.orEmpty()) as JsonObject }.getOrNull() ?: return Appearance()
        fun str(k:String,d:String="")=(o[k] as? JsonPrimitive)?.contentOrNull ?: d
        fun num(k:String,d:Int)=str(k).toIntOrNull() ?: d
        return Appearance(str("theme","Midnight"),str("accent"),str("background"),str("panel"),str("text"),str("font","System"),num("scale",100),num("lines",2),num("width",340),str("preview","true")=="true",num("corners",10))
    }
    private fun parseResume(raw:String?):List<ResumeEntry> = runCatching {
        (Json.parseToJsonElement(raw.orEmpty()) as JsonArray).mapNotNull { item ->
            val o=item as? JsonObject ?: return@mapNotNull null
            fun s(k:String)=(o[k] as? JsonPrimitive)?.contentOrNull.orEmpty()
            ResumeEntry(s("id"),s("title"),s("artwork"),s("position").toLongOrNull() ?: 0,s("duration").toLongOrNull() ?: 0,s("seriesId"))
        }
    }.getOrDefault(emptyList())
    private fun encodeResume(list:List<ResumeEntry>)=JsonArray(list.map { r -> buildJsonObject {
        put("id",r.id);put("title",r.title);put("artwork",r.artwork);put("position",r.position);put("duration",r.duration);put("seriesId",r.seriesId)
    }}).toString()
    val settings=context.userData.data.map { p ->
        UserSettings(parseAppearance(p[appearance]),p[fav].orEmpty(),p[rec].orEmpty().split("|").filter { it.isNotBlank() },parseResume(p[resumes]),p[hidden].orEmpty())
    }
    suspend fun toggle(id:String) { context.userData.edit { p -> val f=p[fav].orEmpty(); p[fav]=if(id in f) f-id else f+id } }
    suspend fun toggleHidden(id:String) { context.userData.edit { p -> val f=p[hidden].orEmpty(); p[hidden]=if(id in f) f-id else f+id } }
    suspend fun watched(id:String) { context.userData.edit { p -> p[rec]=(listOf(id)+p[rec].orEmpty().split("|").filter { it.isNotBlank() && it!=id }).take(20).joinToString("|") } }
    suspend fun progress(r:ResumeEntry) { context.userData.edit { p ->
        val old=parseResume(p[resumes]).filter { it.id!=r.id }
        p[resumes]=encodeResume((if(r.position>=10000 && (r.duration<=0 || r.position<r.duration-30000)) listOf(r)+old else old).take(100))
    } }
    suspend fun setAppearance(a:Appearance) { context.userData.edit { p -> p[appearance]=buildJsonObject {
        put("theme",a.theme);put("accent",a.accent);put("background",a.background);put("panel",a.panel);put("text",a.text)
        put("font",a.font);put("scale",a.scale);put("lines",a.lines);put("width",a.width);put("preview",a.preview);put("corners",a.corners)
    }.toString() } }
    suspend fun clearAccount() { context.userData.edit { p -> p.remove(fav);p.remove(rec);p.remove(resumes);p.remove(hidden) } }
}
