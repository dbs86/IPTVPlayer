package com.david.iptvplayer.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.david.iptvplayer.data.Release
import com.david.iptvplayer.data.Updates
import kotlinx.coroutines.*
import java.io.File

@Composable
internal fun UpdatePrompt(manual:Int,playing:Boolean) {
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var release by remember { mutableStateOf<Release?>(null) }
    var notice by remember { mutableStateOf("") }
    var file by remember { mutableStateOf<File?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }
    var percent by remember { mutableIntStateOf(0) }
    var checking by remember { mutableStateOf(false) }
    val prefs=remember { context.getSharedPreferences("updates",0) }
    var starts by remember { mutableIntStateOf(0) }
    var seen by remember { mutableIntStateOf(0) }
    DisposableEffect(context) {
        val owner=context as? androidx.lifecycle.LifecycleOwner
        val observer=androidx.lifecycle.LifecycleEventObserver { _,event ->
            if(event==androidx.lifecycle.Lifecycle.Event.ON_START) starts++
        }
        owner?.lifecycle?.addObserver(observer)
        onDispose { owner?.lifecycle?.removeObserver(observer) }
    }
    LaunchedEffect(manual,starts) {
        if(release!=null || job!=null || notice.isNotBlank()) return@LaunchedEffect
        val automatic=manual==seen
        seen=manual
        if(automatic && System.currentTimeMillis()-prefs.getLong("last",0)<900000L) return@LaunchedEffect
        if(automatic && prefs.getLong("later",0)>System.currentTimeMillis()) return@LaunchedEffect
        if(automatic) delay(2500)
        checking=true
        try {
            release=Updates.latest()
            if(release==null) prefs.edit().putLong("last",System.currentTimeMillis()).apply()
            if(release==null && !automatic) notice="You have the latest version."
        } catch(e:CancellationException) { throw e }
        catch(_:Exception) { if(!automatic) notice="Could not check GitHub. Try again later." }
        finally { checking=false }
    }
    fun allowed()=Build.VERSION.SDK_INT<26 || context.packageManager.canRequestPackageInstalls()
    fun install() {
        val apk=file ?: return
        try {
            val uri=FileProvider.getUriForFile(context,context.packageName+".updates",apk)
            context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri,"application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
            notice="Confirm the update in Android. If you cancelled, you can try again."
        } catch(_:Exception) { notice="Installer unavailable. Check your TV’s app installation settings." }
    }
    val permission=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if(allowed()) install() else notice="Allow IPTV to install apps in TV settings, then select Install."
    }
    fun launchInstall() {
        if(allowed()) install()
        else try {
            permission.launch(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+context.packageName)))
        } catch(_:Exception) { notice="Allow IPTV under Install unknown apps in TV settings." }
    }
    fun close() {
        if(release!=null) prefs.edit().putLong("later",System.currentTimeMillis()+86400000L).apply()
        job?.cancel()
        job=null
        release=null
        file=null
        notice=""
    }
    val update=release
    if(playing || (update==null && notice.isBlank() && !(manual>0 && checking))) return
    val focus=remember { FocusRequester() }
    LaunchedEffect(update,job,checking) { withFrameNanos { };runCatching { focus.requestFocus() } }
    AlertDialog(onDismissRequest={if(!checking) close()},title={Text(update?.let { "IPTV ${it.tag} available" } ?: "App updates")},
        text={
            Column(verticalArrangement=Arrangement.spacedBy(9.dp)) {
                if(job!=null) {
                    Text("Downloading and checking update · $percent%")
                    LinearProgressIndicator(progress={percent/100f},modifier=Modifier.fillMaxWidth())
                } else if(checking) Text("Checking GitHub…")
                else if(notice.isNotBlank()) Text(notice)
                else if(update!=null) Text(update.notes.ifBlank { "Android will ask you to confirm installation." },maxLines=5)
            }
        },confirmButton={
            if(update!=null && job==null) Pill(if(file==null)"Update now" else "Install",true,Modifier.focusRequester(focus),onClick={
                if(file!=null) launchInstall()
                else {
                    percent=0
                    notice=""
                    job=scope.launch {
                        try {
                            file=Updates.download(context,update) { percent=it }
                            launchInstall()
                        } catch(e:CancellationException) { throw e }
                        catch(_:Exception) { notice="Download or verification failed. Check the network, free space and release signing key." }
                        finally { if(isActive) job=null }
                    }
                }
            })
            else if(!checking) Pill(if(job!=null)"Cancel" else "OK",modifier=Modifier.focusRequester(focus),onClick=::close)
        },dismissButton={
            if(update!=null && job==null) Pill("Remind me tomorrow",onClick=::close)
        })
}
