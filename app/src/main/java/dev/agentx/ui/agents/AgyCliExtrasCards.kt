package dev.agentx.ui.agents

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.agentx.data.agent.agy.AgyCliExtras
import dev.agentx.i18n.L
import dev.agentx.ui.settings.SettingsSection
import dev.agentx.ui.settings.components.SettingsActions
import dev.agentx.ui.settings.components.settingsCardColor
import dev.agentx.ui.settings.search.searchableSetting
import kotlinx.coroutines.launch

/** Settings → Antigravity → Account & CLI: Remote Control status & Start/Stop controls. */
@Composable
fun AgyRemoteControlCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val subtle = MaterialTheme.colorScheme.onSurfaceVariant
    var loading by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<AgyCliExtras.RemoteControlStatus?>(null) }
    var output by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    fun refresh() {
        if (loading) return
        loading = true
        error = null
        scope.launch {
            AgyCliExtras.getRemoteControlInfo(context)
                .onSuccess { status = it }
                .onFailure { error = it.message }
            loading = false
        }
    }

    LaunchedEffect(Unit) { refresh() }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = settingsCardColor(),
        modifier = modifier
            .searchableSetting(
                SettingsSection.AGY_CLI,
                L.settings.dialog.remoteControl,
                hint = L.settings.dialog.remoteControlHint,
                keywords = "remote control companion web mobile start stop"
            )
            .fillMaxWidth()
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = L.settings.dialog.remoteControl,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    modifier = Modifier.weight(1f).semantics { heading() }
                )
                if (loading) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
            }
            Spacer(Modifier.height(4.dp))
            Text(L.settings.dialog.remoteControlHint, fontSize = 12.sp, color = subtle)
            status?.let { s ->
                Spacer(Modifier.height(6.dp))
                Text(
                    text = if (s.enabled) "Active" else "Stopped",
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (s.enabled) MaterialTheme.colorScheme.primary else subtle
                )
                if (s.companionOrigin.isNotBlank()) {
                    Text(s.companionOrigin, fontSize = 11.5.sp, fontFamily = FontFamily.Monospace, color = subtle)
                }
                if (s.instanceId.isNotBlank()) {
                    Text("ID: ${s.instanceId}", fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = subtle)
                }
            }
            error?.let {
                Spacer(Modifier.height(4.dp))
                Text(it, fontSize = 11.5.sp, color = MaterialTheme.colorScheme.error)
            }
            output?.takeIf { it.isNotBlank() }?.let {
                Spacer(Modifier.height(4.dp))
                Text(it, fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = subtle, maxLines = 4)
            }
            Spacer(Modifier.height(8.dp))
            SettingsActions {
                Button(
                    enabled = !loading,
                    onClick = {
                        loading = true
                        error = null
                        scope.launch {
                            AgyCliExtras.setRemoteControl(context, start = true)
                                .onSuccess { output = it; refresh() }
                                .onFailure { error = it.message; loading = false }
                        }
                    }
                ) { Text("Start") }
                OutlinedButton(
                    enabled = !loading,
                    onClick = {
                        loading = true
                        error = null
                        scope.launch {
                            AgyCliExtras.setRemoteControl(context, start = false)
                                .onSuccess { output = it; refresh() }
                                .onFailure { error = it.message; loading = false }
                        }
                    }
                ) { Text("Stop") }
                TextButton(enabled = !loading, onClick = { refresh() }) { Text(L.common.refresh) }
            }
        }
    }
}

/** Settings → Antigravity → Account & CLI: safe dry-run + cleanup using `agy conversations clean --hidden`. */
@Composable
fun AgyCleanHiddenChatsCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val subtle = MaterialTheme.colorScheme.onSurfaceVariant
    var running by remember { mutableStateOf(false) }
    var confirmClean by remember { mutableStateOf(false) }
    var output by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    fun runClean(dryRun: Boolean) {
        if (running) return
        running = true
        error = null
        scope.launch {
            AgyCliExtras.cleanHiddenConversations(context, olderThan = "10m", dryRun = dryRun)
                .onSuccess { output = it }
                .onFailure { error = it.message }
            running = false
        }
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = settingsCardColor(),
        modifier = modifier
            .searchableSetting(
                SettingsSection.AGY_CLI,
                L.settings.dialog.cleanHiddenChats,
                hint = L.settings.dialog.cleanHiddenChatsHint,
                keywords = "clean hidden workflow conversations prune delete"
            )
            .fillMaxWidth()
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = L.settings.dialog.cleanHiddenChats,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    modifier = Modifier.weight(1f).semantics { heading() }
                )
                if (running) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
            }
            Spacer(Modifier.height(4.dp))
            Text(L.settings.dialog.cleanHiddenChatsHint, fontSize = 12.sp, color = subtle)
            error?.let {
                Spacer(Modifier.height(6.dp))
                Text(it, fontSize = 11.5.sp, color = MaterialTheme.colorScheme.error)
            }
            output?.takeIf { it.isNotBlank() }?.let {
                Spacer(Modifier.height(6.dp))
                Text(it, fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = subtle, maxLines = 6)
            }
            Spacer(Modifier.height(8.dp))
            SettingsActions {
                OutlinedButton(enabled = !running, onClick = { runClean(dryRun = true) }) {
                    Text("Preview")
                }
                Button(enabled = !running, onClick = { confirmClean = true }) {
                    Text("Clean")
                }
            }
        }
    }

    if (confirmClean) {
        AlertDialog(
            onDismissRequest = { confirmClean = false },
            title = { Text(L.settings.dialog.cleanHiddenChats, fontWeight = FontWeight.Bold) },
            text = { Text(L.settings.dialog.cleanHiddenChatsHint) },
            confirmButton = {
                TextButton(onClick = { confirmClean = false; runClean(dryRun = false) }) {
                    Text("Clean", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClean = false }) { Text(L.common.cancel) }
            }
        )
    }
}
