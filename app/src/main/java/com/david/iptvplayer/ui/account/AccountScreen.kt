package com.david.iptvplayer.ui.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import android.content.ActivityNotFoundException
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.david.iptvplayer.data.BackupManager
import com.david.iptvplayer.data.CategoryAccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.david.iptvplayer.data.XtreamRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

@HiltViewModel
class AccountViewModel @Inject constructor(
    private val repo: XtreamRepository,
    private val access: CategoryAccess,
    private val backup: BackupManager,
) : ViewModel() {
    /** Writes a backup file to [uri]; [onDone] gets a message to show. */
    fun exportTo(resolver: android.content.ContentResolver, uri: android.net.Uri, onDone: (String) -> Unit) {
        viewModelScope.launch {
            val message = try {
                val text = backup.export()
                withContext(Dispatchers.IO) {
                    resolver.openOutputStream(uri)?.use { it.write(text.toByteArray(Charsets.UTF_8)) }
                        ?: throw java.io.IOException("Couldn't open the file")
                }
                "Backup saved."
            } catch (e: Exception) {
                "Couldn't save the backup."
            }
            onDone(message)
        }
    }

    /** Reads a backup file from [uri] and restores it. */
    fun importFrom(resolver: android.content.ContentResolver, uri: android.net.Uri, onDone: (String) -> Unit) {
        viewModelScope.launch {
            val message = try {
                val text = withContext(Dispatchers.IO) {
                    resolver.openInputStream(uri)?.use { String(it.readBytes(), Charsets.UTF_8) }
                        ?: throw java.io.IOException("Couldn't open the file")
                }
                backup.import(text) ?: "Restored. Reopen the tabs to see your lists."
            } catch (e: Exception) {
                "Couldn't read that file."
            }
            onDone(message)
        }
    }

    val account = repo.account
    val server: String? get() = repo.server
    val username: String? get() = repo.username

    fun refresh() {
        viewModelScope.launch { repo.refreshAccount() }
    }

    /** Throws away the saved lists and re-downloads them for every open tab. */
    fun refreshLists() {
        repo.refreshCatalogue()
        access.requestRefresh()
    }

    fun lockAgain() = access.lockAll()
}

@Composable
fun AccountScreen(
    onLogout: () -> Unit,
    onOpenCategories: () -> Unit,
    vm: AccountViewModel = hiltViewModel(),
) {
    val info by vm.account.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.refresh() }

    val context = LocalContext.current
    val toast = { message: String -> Toast.makeText(context, message, Toast.LENGTH_LONG).show() }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) vm.exportTo(context.contentResolver, uri, toast)
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importFrom(context.contentResolver, uri, toast)
    }
    // Some TV boxes have no file picker; say so instead of crashing.
    val withPicker = { action: () -> Unit ->
        try {
            action()
        } catch (e: ActivityNotFoundException) {
            toast("This TV has no file picker, so backup isn't available here.")
        }
    }

    Column(
        modifier = Modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("Account", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(4.dp))
        InfoRow("Server", vm.server ?: "—")
        InfoRow("Username", vm.username ?: "—")
        InfoRow("Status", info?.status ?: "—")
        InfoRow("Expires", info?.let { formatExpiry(it.expiresAt) } ?: "—")
        InfoRow(
            "Connections",
            info?.let { "${it.activeConnections ?: 0} of ${it.maxConnections ?: "?"} in use" } ?: "—",
        )
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onClick = onOpenCategories) { Text("Manage categories") }
            Button(onClick = vm::refreshLists) { Text("Refresh lists") }
            Button(onClick = vm::lockAgain) { Text("Lock categories again") }
            Button(onClick = onLogout) { Text("Log out") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onClick = { withPicker { exportLauncher.launch("iptv-player-backup.json") } }) { Text("Back up settings") }
            Button(onClick = { withPicker { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) } }) { Text("Restore settings") }
        }
        Text(
            "Channel, film and show lists are kept on this device and refresh themselves every 12 hours.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row {
        Text(
            text = label,
            modifier = Modifier.width(140.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(value)
    }
}

private fun formatExpiry(epochSeconds: Long?): String =
    if (epochSeconds == null) {
        "No expiry"
    } else {
        SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(Date(epochSeconds * 1000))
    }
