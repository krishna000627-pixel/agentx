package dev.agentx.ui.settings

import dev.agentx.i18n.L
import dev.agentx.ui.settings.components.*
import dev.agentx.ui.settings.connections.ConnectionCard
import dev.agentx.ui.settings.connections.ConnectionColumn
import dev.agentx.ui.settings.search.searchableSetting
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import dev.agentx.data.local.*
import dev.agentx.ui.components.rememberFilePickerLauncher
import dev.agentx.ui.settings.home.DirectoryLinks
import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun UbuntuBackupLink(open: () -> Unit) {
    ConnectionColumn {
        ConnectionCard { Text(L.settings.systemPages.ubuntu) }
        DirectoryLinks(SettingsSection.UBUNTU_BACKUP to Icons.Outlined.Storage) { open() }
    }
}

@Composable
internal fun BackupUnavailable(open: () -> Unit) {
    ConnectionColumn {
        ConnectionCard { Text(L.settings.systemPages.localOnly) }
        DirectoryLinks(SettingsSection.SERVERS to Icons.Outlined.Dns) { open() }
    }
}

private const val BACKUP_PREFS = "backups"
private const val KEY_ENV_BACKUP_DIR = "env_backup_dir"
private const val KEY_AUTO_FOLDER = "auto_folder_fallback"
private const val KEY_AUTO_REMINDER = "auto_backup_reminder"
private const val KEY_LAST_BACKUP_MS = "last_backup_ms"

private fun formatBytesShort(bytes: Long): String = when {
    bytes >= 1_073_741_824L -> "%.1f GB".format(bytes / 1_073_741_824.0)
    bytes >= 1_048_576L -> "%.0f MB".format(bytes / 1_048_576.0)
    else -> "${(bytes / 1024L).coerceAtLeast(0L)} KB"
}

private fun availableBytesAt(path: String): Long? = runCatching {
    var cur = File(path)
    while (!cur.exists() && cur.parentFile != null) cur = cur.parentFile!!
    StatFs(cur.absolutePath).availableBytes
}.getOrNull()

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun BackupsSubScreen(openSetup: () -> Unit, onStopServer: () -> Unit) {
    val context = LocalContext.current
    val systemConnectionState by dev.agentx.data.remote.AgyBridgeService.instance.systemConnectionState.collectAsState()
    val isAnyServerRunning = systemConnectionState !is dev.agentx.data.remote.SystemConnectionState.Offline

    var activeScriptExecution by remember { mutableStateOf<ScriptExecutionInfo?>(null) }
    var showServerRunningAlert by remember { mutableStateOf<String?>(null) }

    var showChatsBackupDialog by remember { mutableStateOf(false) }
    var showEnvBackupDialog by remember { mutableStateOf(false) }
    var envBackupIncludeSecrets by remember { mutableStateOf(true) }

    val backupPrefs = remember { context.getSharedPreferences(BACKUP_PREFS, Context.MODE_PRIVATE) }
    var envBackupDir by remember {
        mutableStateOf(backupPrefs.getString(KEY_ENV_BACKUP_DIR, null) ?: StoragePaths.defaultBackupDir)
    }
    var autoFolderFallback by remember {
        mutableStateOf(backupPrefs.getBoolean(KEY_AUTO_FOLDER, true))
    }
    var autoReminder by remember {
        mutableStateOf(backupPrefs.getBoolean(KEY_AUTO_REMINDER, true))
    }
    var lastBackupMs by remember {
        mutableLongStateOf(backupPrefs.getLong(KEY_LAST_BACKUP_MS, 0L))
    }
    var envBackupDirError by remember { mutableStateOf<String?>(null) }

    fun setBackupDir(path: String) {
        val clean = path.trimEnd('/')
        if (autoFolderFallback) runCatching { File(clean).mkdirs() }
        envBackupDir = clean
        envBackupDirError = null
        backupPrefs.edit().putString(KEY_ENV_BACKUP_DIR, clean).apply()
    }

    fun markBackupStarted() {
        val now = System.currentTimeMillis()
        lastBackupMs = now
        backupPrefs.edit().putLong(KEY_LAST_BACKUP_MS, now).apply()
    }

    val envBackupDirPicker = rememberFilePickerLauncher(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        if (uri == null) return@rememberFilePickerLauncher
        val path = StoragePaths.treeUriToPath(uri)
        if (path == null) {
            envBackupDirError = L.settings.dialog.pickAFolderOnThisPhones
        } else {
            setBackupDir(path)
        }
    }

    var showRestoreChatsDialog by remember { mutableStateOf(false) }
    var showProjectsBackupRestoreDialog by remember { mutableStateOf(false) }

    var pendingStorageAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    val legacyStoragePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val action = pendingStorageAction
        pendingStorageAction = null
        if (granted) action?.invoke()
        else Toast.makeText(context, L.settings.dialog.storagePermissionNeededToSaveTo, Toast.LENGTH_SHORT).show()
    }

    val requestStoragePermission: (() -> Unit) -> Unit = { onGranted: () -> Unit ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (!Environment.isExternalStorageManager()) {
                Toast.makeText(context, L.settings.dialog.allowAllFilesAccessFor, Toast.LENGTH_LONG).show()
                try {
                    val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                        data = Uri.parse("package:${context.packageName}")
                    }
                    context.startActivity(intent)
                } catch (_: Exception) {
                    val intent = Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
                    runCatching { context.startActivity(intent) }.onFailure {
                        Toast.makeText(context, L.settings.dialog.couldNotOpenSettingsMessage(it.message), Toast.LENGTH_LONG).show()
                    }
                }
            } else {
                onGranted()
            }
        } else if (ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED) {
            onGranted()
        } else {
            pendingStorageAction = onGranted
            legacyStoragePermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
    }

    val t = L.settings.dialog
    fun stopped(action: String, proceed: () -> Unit) {
        if (dev.agentx.data.remote.AgyBridgeService.instance.systemConnectionState.value !is dev.agentx.data.remote.SystemConnectionState.Offline) {
            showServerRunningAlert = action
        } else proceed()
    }

    val freeSpace = remember(envBackupDir) { availableBytesAt(envBackupDir) }
    val lastBackupLabel = remember(lastBackupMs) {
        if (lastBackupMs <= 0L) "Never backed up"
        else "Last: " + SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(lastBackupMs))
    }
    val presets = remember {
        listOf(
            "AgentX" to StoragePaths.defaultBackupDir,
            "Documents" to StoragePaths.documentsBackupDir,
            "Legacy AntiGem" to StoragePaths.legacyBackupDir
        )
    }

    ConnectionColumn {
        if (isAnyServerRunning) ConnectionCard {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Outlined.PauseCircle, null, tint = dev.agentx.theme.AppColors.warning)
                Column(Modifier.weight(1f)) {
                    Text(t.serverIsRunning, style = MaterialTheme.typography.titleMedium)
                    Text(t.stopItBeforeBackingUpOr, fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            TextButton(
                onClick = onStopServer,
                modifier = Modifier.searchableSetting(SettingsSection.BACKUPS, L.settings.dialog.stopServer)
            ) { Text(t.stopServer) }
        }

        // Restyled Backup Vault / Folder Card with auto-change & quick presets
        ConnectionCard {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Outlined.FolderSpecial, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                }
                Column(Modifier.weight(1f)) {
                    Text("Backup Folder", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        lastBackupLabel + (freeSpace?.let { " · ${formatBytesShort(it)} free" } ?: ""),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(onClick = { envBackupDirPicker.launch(StoragePaths.initialUri(envBackupDir)) }) {
                    Text(L.common.change)
                }
            }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Outlined.Folder, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                    Text(
                        StoragePaths.shortPath(envBackupDir),
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                presets.forEach { (label, path) ->
                    val selected = envBackupDir.trimEnd('/') == path.trimEnd('/')
                    FilterChip(
                        selected = selected,
                        onClick = { setBackupDir(path) },
                        label = { Text(label, fontSize = 12.sp) }
                    )
                }
            }
            SettingsSwitch(
                "Auto-create & fallback folder",
                autoFolderFallback,
                {
                    autoFolderFallback = it
                    backupPrefs.edit().putBoolean(KEY_AUTO_FOLDER, it).apply()
                },
                hint = "Automatically create the folder or switch to AgentX default if missing",
                horizontalPadding = 0.dp
            )
            SettingsSwitch(
                "Auto-backup reminder",
                autoReminder,
                {
                    autoReminder = it
                    backupPrefs.edit().putBoolean(KEY_AUTO_REMINDER, it).apply()
                },
                hint = "Track last backup date so you remember before updates",
                horizontalPadding = 0.dp
            )
            var rotatingEnabled by remember {
                mutableStateOf(
                    context.getSharedPreferences(AutoBackupWorker.PREFS, Context.MODE_PRIVATE)
                        .getBoolean(AutoBackupWorker.KEY_ENABLED, false)
                )
            }
            var loginsStatus by remember { mutableStateOf<String?>(null) }
            SettingsSwitch(
                "Daily rotating logins backup",
                rotatingEnabled,
                {
                    rotatingEnabled = it
                    AutoBackupWorker.setScheduled(context, it)
                },
                hint = "Keeps the last 5 login/token snapshots in Download/AgentX/Backups",
                horizontalPadding = 0.dp
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(onClick = {
                    runCatching {
                        val zip = AutoBackupWorker.createLoginsBackup(context)
                        markBackupStarted()
                        loginsStatus = "Saved ${zip.name}"
                    }.onFailure { loginsStatus = "Failed: ${it.message}" }
                }) {
                    Text("Backup Logins Only")
                }
                loginsStatus?.let {
                    Text(it, fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            envBackupDirError?.let { Text(it, fontSize = 12.sp, color = dev.agentx.theme.AppColors.danger) }
        }

        // Environment Backup Card
        ConnectionCard {
            BackupSectionHeader(
                icon = Icons.Outlined.Storage,
                tint = Color(0xFF38BDF8),
                title = t.linuxEnvironment,
                subtitle = t.aFullPortableCopyOfThe,
                modifier = Modifier.searchableSetting(SettingsSection.BACKUPS, L.settings.dialog.linuxEnvironment)
            )
            TextButton(
                onClick = {
                    stopped(t.backupRootfs) {
                        envBackupDirError = null
                        envBackupIncludeSecrets = true
                        showEnvBackupDialog = true
                    }
                },
                modifier = Modifier.searchableSetting(
                    SettingsSection.BACKUPS, L.settings.dialog.backUpEnvironment,
                    hint = L.settings.dialog.installedPackagesBinariesAndYourHome, keywords = "linux rootfs packages zip save"
                )
            ) {
                Text(t.backUpEnvironment)
            }
        }

        // Agent Chats (Google & CLI logins) Card
        ConnectionCard {
            BackupSectionHeader(
                icon = Icons.Outlined.Forum,
                tint = Color(0xFFA78BFA),
                title = t.agentChats,
                subtitle = "Includes chats, settings, skills, Google & agent logins",
                modifier = Modifier.searchableSetting(SettingsSection.BACKUPS, L.settings.dialog.agentChats)
            )
            Text(
                dev.agentx.data.local.ChatBackups.Agent.entries.joinToString { it.label },
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(
                    onClick = { stopped(t.backupChats) { showChatsBackupDialog = true } },
                    modifier = Modifier.searchableSetting(
                        SettingsSection.BACKUPS, L.settings.dialog.backUpChats,
                        hint = L.settings.dialog.antigravityClaudeCodeCodexAndOpencode, keywords = "agent history export save zip"
                    )
                ) { Text(t.backUpChats) }
                TextButton(
                    onClick = { stopped(t.restoreChats2) { showRestoreChatsDialog = true } },
                    modifier = Modifier.searchableSetting(
                        SettingsSection.BACKUPS, L.settings.dialog.restoreChats,
                        hint = L.settings.dialog.fromAChatsBackupZip, keywords = "agent history import zip"
                    )
                ) { Text(t.restoreChats) }
            }
        }

        // Projects Card
        ConnectionCard {
            BackupSectionHeader(
                icon = Icons.Outlined.Code,
                tint = Color(0xFF34D399),
                title = L.common.projects,
                subtitle = t.pickProjectsFromTheIdeAnd,
                modifier = Modifier.searchableSetting(SettingsSection.BACKUPS, L.common.projects)
            )
            TextButton(
                onClick = { showProjectsBackupRestoreDialog = true },
                modifier = Modifier.searchableSetting(
                    SettingsSection.BACKUPS, L.settings.dialog.manageProjects,
                    hint = L.settings.dialog.backUpOrRestoreSelectedProjects, keywords = "ide agy workspace backup restore"
                )
            ) { Text(t.manageProjects) }
        }

        ConnectionCard { Text(t.backupsHoldTheLinuxEnvironment, fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        DirectoryLinks(SettingsSection.SERVERS to Icons.Outlined.Dns) { openSetup() }
    }

    showServerRunningAlert?.let { actionName ->
        AlertDialog(
            onDismissRequest = { showServerRunningAlert = null },
            icon = { Icon(Icons.Outlined.Info, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
            title = { Text(L.settings.dialog.stopTheServerFirst, fontWeight = FontWeight.SemiBold) },
            text = { SettingsDialogText(L.settings.dialog.theAgyIdeBridgeAndHub(actionName), fontSize = 13.sp) },
            confirmButton = {
                Button(
                    onClick = {
                        onStopServer()
                        showServerRunningAlert = null
                        Toast.makeText(context, L.settings.dialog.stoppingServerPleaseReRunActionname(actionName), Toast.LENGTH_SHORT).show()
                    },
                    shape = RoundedCornerShape(10.dp)
                ) { Text(L.settings.dialog.stopServer, fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = { TextButton(onClick = { showServerRunningAlert = null }) { Text(L.common.cancel) } }
        )
    }

    if (showChatsBackupDialog) {
        ChatsBackupDialog(
            onDismiss = { showChatsBackupDialog = false },
            onStart = { executionInfo ->
                requestStoragePermission {
                    stopped(t.backupChats) {
                        showChatsBackupDialog = false
                        markBackupStarted()
                        activeScriptExecution = executionInfo
                    }
                }
            }
        )
    }

    if (showEnvBackupDialog) {
        AlertDialog(
            onDismissRequest = { showEnvBackupDialog = false },
            icon = { Icon(Icons.Outlined.Archive, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
            title = { Text(L.settings.dialog.backUpEnvironment, fontWeight = FontWeight.SemiBold) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = L.settings.dialog.savesTheLinuxSystemAndYour2,
                        fontSize = 12.5.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
                    )
                    BackupNote(L.settings.dialog.thisSavesOnlyTheLinuxSide, icon = Icons.Outlined.Info)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
                            .padding(start = 12.dp, top = 6.dp, bottom = 6.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Outlined.Folder, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f))
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(L.settings.dialog.saveTo, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                            Text(
                                StoragePaths.shortPath(envBackupDir),
                                fontSize = 12.5.sp,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        TextButton(onClick = { envBackupDirPicker.launch(StoragePaths.initialUri(envBackupDir)) }) {
                            Text(L.common.change, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                    envBackupDirError?.let { Text(it, fontSize = 12.sp, color = dev.agentx.theme.AppColors.danger) }
                    SettingsCheckbox(
                        L.settings.dialog.includeSshKeysAndSignIns, envBackupIncludeSecrets,
                        { envBackupIncludeSecrets = it }, hint = L.settings.dialog.sshKeysAgentAndGithubLogins,
                        horizontalPadding = 0.dp
                    )
                    if (envBackupIncludeSecrets) {
                        BackupNote(L.settings.dialog.neverShareThisBackupWithAnyone)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val includeSecrets = envBackupIncludeSecrets
                        val targetDir = envBackupDir.trimEnd('/')
                        val resolved = if (autoFolderFallback && !File(targetDir).exists() && !File(targetDir).mkdirs()) {
                            StoragePaths.defaultBackupDir.also { runCatching { File(it).mkdirs() } }
                        } else targetDir
                        val folder = resolved.trimEnd('/') + "/"
                        requestStoragePermission {
                            stopped(t.backupRootfs) {
                                showEnvBackupDialog = false
                                envBackupDirError = null
                                markBackupStarted()
                                activeScriptExecution = ScriptExecutionInfo(
                                    title = L.settings.dialog.rootfsSystemPackager,
                                    scriptName = "backup_bootstrap",
                                    args = (if (includeSecrets) listOf("--include-secrets") else emptyList()) + folder
                                )
                            }
                        }
                    },
                    enabled = envBackupDirError == null,
                    shape = RoundedCornerShape(10.dp)
                ) { Text(L.settings.dialog.startBackup, fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = { TextButton(onClick = { showEnvBackupDialog = false }) { Text(L.common.cancel) } }
        )
    }

    if (showRestoreChatsDialog) {
        ChatsRestoreDialog(
            onDismiss = { showRestoreChatsDialog = false },
            canStart = { !isAnyServerRunning },
            onBlocked = { showServerRunningAlert = t.restoreChats2 },
            onStart = { executionInfo ->
                showRestoreChatsDialog = false
                activeScriptExecution = executionInfo
            }
        )
    }

    activeScriptExecution?.let { executionInfo ->
        ScriptExecutionDialog(info = executionInfo, onDismiss = { activeScriptExecution = null })
    }

    if (showProjectsBackupRestoreDialog) {
        ProjectsBackupRestoreDialog(
            onDismiss = { showProjectsBackupRestoreDialog = false },
            onRequestStoragePermission = requestStoragePermission,
            onExecuteScript = { executionInfo ->
                markBackupStarted()
                activeScriptExecution = executionInfo
            }
        )
    }
}

@Composable
private fun BackupSectionHeader(
    icon: ImageVector,
    tint: Color,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = tint.copy(alpha = 0.14f),
            modifier = Modifier.size(36.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp))
            }
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(subtitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
internal fun BackupNote(text: String, icon: ImageVector = Icons.Outlined.Lock) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = dev.agentx.theme.AppColors.warning,
            modifier = Modifier.size(15.dp).padding(top = 1.dp)
        )
        Text(
            text = text,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
        )
    }
}
