package com.david.iptvplayer.data

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.pm.PackageInfoCompat
import com.david.iptvplayer.BuildConfig
import kotlinx.coroutines.*
import kotlinx.serialization.json.*
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

data class Release(val tag:String,val notes:String,val url:String,val size:Long,val digest:String)
internal fun newer(tag:String,installed:String):Boolean {
    fun parts(s:String)=s.removePrefix("v").split(".").mapNotNull { it.toIntOrNull() }
    val pattern=Regex("v?[0-9]+[.][0-9]+[.][0-9]+")
    if(!pattern.matches(tag) || !pattern.matches(installed)) return false
    val a=parts(tag)
    val b=parts(installed)
    if(a.size!=3 || b.size!=3) return false
    for(i in 0..2) if(a[i]!=b[i]) return a[i]>b[i]
    return false
}

object Updates {
    private const val repo="dbs86/IPTVPlayer"
    private const val limit=200L*1024*1024
    private val client=OkHttpClient.Builder().followSslRedirects(false)
        .connectTimeout(12,TimeUnit.SECONDS).readTimeout(30,TimeUnit.SECONDS).build()
    private fun request(url:String)=Request.Builder().url(url).header("User-Agent",USER_AGENT).build()

    suspend fun latest():Release?=withContext(Dispatchers.IO) {
        val api="https://api.github.com/repos/$repo/releases/latest"
        client.newCall(request(api)).execute().use { response ->
            check(response.isSuccessful)
            val root=Json.parseToJsonElement(response.body!!.string()).jsonObject
            val tag=root.getValue("tag_name").jsonPrimitive.content
            if(!newer(tag,BuildConfig.VERSION_NAME)) return@withContext null
            val asset=root.getValue("assets").jsonArray.map { it.jsonObject }.single {
                it["name"]?.jsonPrimitive?.content=="app-debug.apk"
            }
            val url=asset.getValue("browser_download_url").jsonPrimitive.content
            check(url.equals("https://github.com/$repo/releases/download/$tag/app-debug.apk",ignoreCase=true))
            val size=asset.getValue("size").jsonPrimitive.long
            check(size in 1L..limit)
            Release(tag,root["body"]?.jsonPrimitive?.contentOrNull.orEmpty().take(250),url,size,
                asset["digest"]?.jsonPrimitive?.contentOrNull.orEmpty())
        }
    }

    @Suppress("DEPRECATION")
    private fun validate(context:Context,file:File,release:Release) {
        val pm=context.packageManager
        val flags=if(Build.VERSION.SDK_INT>=28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        fun signers(info:PackageInfo)=if(Build.VERSION.SDK_INT>=28)
            info.signingInfo?.apkContentsSigners?.toSet().orEmpty() else info.signatures?.toSet().orEmpty()
        val installed=pm.getPackageInfo(context.packageName,flags)
        val next=checkNotNull(pm.getPackageArchiveInfo(file.absolutePath,flags))
        check(next.packageName==context.packageName && next.versionName==release.tag.removePrefix("v"))
        check(PackageInfoCompat.getLongVersionCode(next)>PackageInfoCompat.getLongVersionCode(installed))
        val expected=signers(installed)
        check(expected.isNotEmpty() && expected==signers(next))
    }

    suspend fun download(context:Context,release:Release,progress:(Int)->Unit):File=withContext(Dispatchers.IO) {
        val folder=File(context.cacheDir,"updates").apply { mkdirs() }
        val file=File(folder,"player.apk")
        val tmp=File.createTempFile("download",".apk",folder)
        try {
            val sha=MessageDigest.getInstance("SHA-256")
            client.newCall(request(release.url)).execute().use { response ->
                check(response.code==200 && response.request.url.isHttps)
                response.body!!.byteStream().use { input ->
                    tmp.outputStream().buffered().use { output ->
                        var total=0L
                        val buf=ByteArray(65536)
                        while(true) {
                            currentCoroutineContext().ensureActive()
                            val count=input.read(buf)
                            if(count<0) break
                            total+=count
                            check(total<=release.size)
                            sha.update(buf,0,count)
                            output.write(buf,0,count)
                            progress((total*100/release.size).toInt())
                        }
                        check(total==release.size)
                    }
                }
            }
            if(release.digest.isNotEmpty()) check(release.digest=="sha256:"+sha.digest().joinToString("") { "%02x".format(it) })
            validate(context,tmp,release)
            currentCoroutineContext().ensureActive()
            check(tmp.renameTo(file))
            file
        } finally { tmp.delete() }
    }
}
