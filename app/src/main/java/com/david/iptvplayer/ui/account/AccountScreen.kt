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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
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
) : ViewModel() {
    val account = repo.account
    val server: String? get() = repo.server
    val username: String? get() = repo.username

    fun refresh() {
        viewModelScope.launch { repo.refreshAccount() }
    }
}

@Composable
fun AccountScreen(
    onLogout: () -> Unit,
    vm: AccountViewModel = hiltViewModel(),
) {
    val info by vm.account.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.refresh() }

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
        Button(onClick = onLogout) { Text("Log out") }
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
