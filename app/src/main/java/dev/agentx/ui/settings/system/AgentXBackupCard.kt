package dev.agentx.ui.settings.system

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.agentx.data.local.AgentXBackupManager
import dev.agentx.data.local.AutoBackupWorker
import dev.agentx.data.local.LegacyMigration
import dev.agentx.theme.AppColors
import dev.agentx.ui.settings.components.SettingsSwitch
import dev.agentx.ui.settings.connections.ConnectionCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun formatBackupSize(bytes: Long): String = when {
    bytes >= 1_073_741_824L -> "%.1f GB".format(bytes / 1_073_741_824.0)
    bytes >= 1_048_576L -> "%.1f MB".format(bytes / 1_048_576.0)
    else -> "${(bytes / 1024L).coerceAtLeast(1L)} KB"
}

private fun formatBackupDate(ms: Long): String =
    SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(ms))

/**
 * Complete standalone AgentX Backup System card (all 6 features):
 * 1. Unified `.agentxbackup` ZIP + manifest.json + SHA-256 checksum
 * 2. Selective checkboxes across 6 sections with live size preview
 * 3. Rotating daily auto-backup with selectable sections & keep count
 * 4. Restore preview dialog + automatic pre-restore undo rollback
 * 5. 1-tap Share / Export + optional AES-256-GCM passphrase lock
 * 6. Uses the user's selected SAF/preset folder (default `Download/AgentX/Backups`)
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AgentXUnifiedBackupCard(
    backupDirPath: String,
    onBackupFinished: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedSections by remember {
        mutableStateOf(AutoBackupWorker.getAutoSections(context))
    }
    var sizes by remember { mutableStateOf<Map<AgentXBackupManager.Section, Long>>(emptyMap()) }
    var backups by remember { mutableStateOf<List<File>>(emptyList()) }
    var hasRollback by remember { mutableStateOf(AgentXBackupManager.rollbackFile(context).isFile) }

    var rotatingEnabled by remember {
        mutableStateOf(
            context.getSharedPreferences(AutoBackupWorker.PREFS, Context.MODE_PRIVATE)
                .getBoolean(AutoBackupWorker.KEY_ENABLED, false)
        )
    }
    var keepCount by remember { mutableIntStateOf(AutoBackupWorker.getKeepCount(context)) }
    var useEncryption by remember { mutableStateOf(false) }
    var passphrase by remember { mutableStateOf("") }
    var showPassphrase by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf<String?>(null) }

    var previewFile by remember { mutableStateOf<File?>(null) }
    var previewPassphrase by remember { mutableStateOf("") }
    var previewManifest by remember { mutableStateOf<AgentXBackupManager.Manifest?>(null) }
    var previewError by remember { mutableStateOf<String?>(null) }
    var restoreSections by remember { mutableStateOf<Set<AgentXBackupManager.Section>>(emptySet()) }

    fun refreshList() {
        scope.launch {
            val dir = File(backupDirPath)
            val (found, rb, est) = withContext(Dispatchers.IO) {
                Triple(
                    AgentXBackupManager.listBackups(dir),
                    AgentXBackupManager.rollbackFile(context).isFile,
                    AgentXBackupManager.estimateSizes(context)
                )
            }
            backups = found
            hasRollback = rb
            sizes = est
        }
    }

    LaunchedEffect(backupDirPath) { refreshList() }

    ConnectionCard {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(Icons.Outlined.Backup, null, tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f)) {
                Text("AgentX Backup (.agentxbackup)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    "Selective archive with manifest, SHA-256 check, encryption & undo rollback",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            AgentXBackupManager.Section.entries.forEach { section ->
                val checked = section in selectedSections
                val sizeBytes = sizes[section] ?: 0L
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = checked,
                        onCheckedChange = { on ->
                            val next = if (on) selectedSections + section else selectedSections - section
                            selectedSections = next
                            if (next.isNotEmpty()) AutoBackupWorker.setAutoSections(context, next)
                        }
                    )
                    Column(Modifier.weight(1f)) {
                        Text(section.label, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        Text(section.description, fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(
                        if (sizes.isEmpty()) "…" else formatBackupSize(sizeBytes),
                        fontSize = 11.5.sp,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        SettingsSwitch(
            "Encrypt with passphrase (AES-256)",
            useEncryption,
            { useEncryption = it },
            hint = "Recommended when including Logins & tokens",
            horizontalPadding = 0.dp
        )
        if (useEncryption) {
            OutlinedTextField(
                value = passphrase,
                onValueChange = { passphrase = it },
                label = { Text("Backup passphrase") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                visualTransformation = if (showPassphrase) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { showPassphrase = !showPassphrase }) {
                        Icon(if (showPassphrase) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility, null)
                    }
                }
            )
        }

        SettingsSwitch(
            "Daily rotating auto-backup",
            rotatingEnabled,
            {
                rotatingEnabled = it
                AutoBackupWorker.setScheduled(context, it)
            },
            hint = "Saves selected sections automatically every 24h and removes older snapshots",
            horizontalPadding = 0.dp
        )
        if (rotatingEnabled) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(3, 5, 7, 10).forEach { count ->
                    FilterChip(
                        selected = keepCount == count,
                        onClick = {
                            keepCount = count
                            AutoBackupWorker.setKeepCount(context, count)
                        },
                        label = { Text("Keep $count", fontSize = 12.sp) }
                    )
                }
            }
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Button(
                enabled = !busy && selectedSections.isNotEmpty() && (!useEncryption || passphrase.length >= 4),
                shape = RoundedCornerShape(10.dp),
                onClick = {
                    busy = true
                    statusText = "Creating backup…"
                    val sec = selectedSections
                    val pw = if (useEncryption) passphrase else null
                    val keep = keepCount
                    val dir = File(backupDirPath)
                    scope.launch {
                        val res = withContext(Dispatchers.IO) {
                            runCatching { AgentXBackupManager.createBackup(context, sec, dir, keep, pw) }
                        }
                        busy = false
                        res.onSuccess { file ->
                            statusText = "Saved ${file.name} (${formatBackupSize(file.length())})"
                            onBackupFinished()
                            refreshList()
                        }.onFailure { err ->
                            statusText = "Failed: ${err.message}"
                        }
                    }
                }
            ) {
                if (busy) {
                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                }
                Text("Create .agentxbackup")
            }

            if (hasRollback) {
                OutlinedButton(
                    enabled = !busy,
                    shape = RoundedCornerShape(10.dp),
                    onClick = {
                        val rb = AgentXBackupManager.rollbackFile(context)
                        previewFile = rb
                        previewPassphrase = ""
                        previewError = null
                        previewManifest = null
                        scope.launch {
                            val res = withContext(Dispatchers.IO) {
                                runCatching { AgentXBackupManager.inspectBackup(context, rb) }
                            }
                            res.onSuccess { m ->
                                previewManifest = m
                                restoreSections = m.sections
                            }.onFailure { previewError = it.message }
                        }
                    }
                ) {
                    Icon(Icons.AutoMirrored.Outlined.Undo, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Undo Last Restore")
                }
            }
        }

        statusText?.let {
            Text(it, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        if (backups.isNotEmpty()) {
            HorizontalDivider(Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Text("Saved Backups", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
            backups.take(8).forEach { file ->
                val isEnc = remember(file.absolutePath, file.lastModified()) { AgentXBackupManager.isEncryptedFile(file) }
                val isAgentXBundle = file.name.endsWith(AgentXBackupManager.EXT)
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        if (isEnc) Icons.Outlined.Lock else Icons.Outlined.Archive,
                        null,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Column(Modifier.weight(1f)) {
                        Text(file.name, fontSize = 12.5.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "${formatBackupDate(file.lastModified())} · ${formatBackupSize(file.length())}",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (isAgentXBundle) {
                        IconButton(onClick = {
                            previewFile = file
                            previewPassphrase = ""
                            previewError = null
                            previewManifest = null
                            if (!isEnc) {
                                scope.launch {
                                    val res = withContext(Dispatchers.IO) {
                                        runCatching { AgentXBackupManager.inspectBackup(context, file) }
                                    }
                                    res.onSuccess { m ->
                                        previewManifest = m
                                        restoreSections = m.sections
                                    }.onFailure { previewError = it.message }
                                }
                            }
                        }) {
                            Icon(Icons.Outlined.History, "Preview & restore", modifier = Modifier.size(19.dp))
                        }
                    }
                    IconButton(onClick = {
                        runCatching {
                            context.startActivity(android.content.Intent.createChooser(
                                AgentXBackupManager.shareBackupIntent(context, file),
                                "Share backup"
                            ))
                        }.onFailure {
                            Toast.makeText(context, "Could not share: ${it.message}", Toast.LENGTH_SHORT).show()
                        }
                    }) {
                        Icon(Icons.Outlined.Share, "Share backup", modifier = Modifier.size(19.dp))
                    }
                    IconButton(onClick = {
                        runCatching { file.delete() }
                        refreshList()
                    }) {
                        Icon(Icons.Outlined.Delete, "Delete backup", tint = AppColors.danger, modifier = Modifier.size(19.dp))
                    }
                }
            }
        }
    }

    previewFile?.let { file ->
        val encrypted = remember(file.absolutePath) { AgentXBackupManager.isEncryptedFile(file) }
        val manifest = previewManifest
        AlertDialog(
            onDismissRequest = { previewFile = null },
            title = { Text("Restore Preview") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(file.name, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                    if (manifest == null && encrypted) {
                        OutlinedTextField(
                            value = previewPassphrase,
                            onValueChange = { previewPassphrase = it },
                            label = { Text("Enter passphrase to unlock") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth()
                        )
                        FilledTonalButton(onClick = {
                            previewError = null
                            val pw = previewPassphrase
                            scope.launch {
                                val res = withContext(Dispatchers.IO) {
                                    runCatching { AgentXBackupManager.inspectBackup(context, file, pw) }
                                }
                                res.onSuccess { m ->
                                    previewManifest = m
                                    restoreSections = m.sections
                                }.onFailure { previewError = it.message }
                            }
                        }) { Text("Unlock & Preview") }
                    }
                    manifest?.let { m ->
                        Text(
                            "AgentX v${m.versionName} · ${formatBackupDate(m.createdAtMs)} · ${m.fileCount} files (${formatBackupSize(m.payloadBytes)}) · Mode: ${m.activeMode}",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            "An automatic undo snapshot will be saved before overwriting.",
                            fontSize = 11.5.sp,
                            color = AppColors.warning
                        )
                        m.sections.forEach { sec ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(
                                    checked = sec in restoreSections,
                                    onCheckedChange = { on ->
                                        restoreSections = if (on) restoreSections + sec else restoreSections - sec
                                    }
                                )
                                Text(sec.label, fontSize = 13.5.sp)
                            }
                        }
                    }
                    previewError?.let {
                        Text(it, fontSize = 12.sp, color = AppColors.danger)
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = manifest != null && restoreSections.isNotEmpty() && !busy,
                    onClick = {
                        busy = true
                        val pw = if (encrypted) previewPassphrase else null
                        val secs = restoreSections
                        scope.launch {
                            val res = withContext(Dispatchers.IO) {
                                runCatching { AgentXBackupManager.restoreBackup(context, file, secs, pw) }
                            }
                            busy = false
                            res.onSuccess { r ->
                                previewFile = null
                                statusText = "Restored ${r.restoredFiles} files" +
                                    (if (r.rollbackFile != null) " (undo snapshot saved)" else "")
                                refreshList()
                            }.onFailure { err ->
                                previewError = err.message
                            }
                        }
                    }
                ) { Text("Restore Selected") }
            },
            dismissButton = {
                TextButton(onClick = { previewFile = null }) { Text("Cancel") }
            }
        )
    }
}

/**
 * Dedicated in-app AntiGem Migration card — keeps all legacy AntiGem migration controls in one place.
 */
@Composable
internal fun AntiGemMigrationCard() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf<LegacyMigration.MigrationStatus?>(null) }
    var resultText by remember { mutableStateOf<String?>(null) }
    var running by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        status = withContext(Dispatchers.IO) { LegacyMigration.inspectStatus(context) }
    }

    ConnectionCard {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(Icons.Outlined.Sync, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Column(Modifier.weight(1f)) {
                Text("AntiGem Migration", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    when {
                        status == null -> "Checking legacy folders…"
                        status?.legacyDirsFound.orEmpty().isNotEmpty() ->
                            "Found legacy folders: ${status!!.legacyDirsFound.joinToString()}"
                        status?.completed == true -> "Migration completed — standalone AgentX ready"
                        else -> "Move old AntiGem folders, chats, and configs into AgentX"
                    },
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilledTonalButton(
                enabled = !running,
                shape = RoundedCornerShape(10.dp),
                onClick = {
                    running = true
                    resultText = "Running migration…"
                    scope.launch {
                        val msg = withContext(Dispatchers.IO) { LegacyMigration.runManualMigration(context) }
                        status = withContext(Dispatchers.IO) { LegacyMigration.inspectStatus(context) }
                        resultText = msg
                        running = false
                    }
                }
            ) {
                Text(if (running) "Migrating…" else "Run AntiGem Migration")
            }
        }
        resultText?.let {
            Text(it, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
