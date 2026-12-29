package dev.agentx.ui.apphub

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.agentx.BuildConfig
import dev.agentx.data.apphub.AppHubItem
import dev.agentx.data.apphub.AppHubStore
import dev.agentx.data.apphub.AppHubVar
import dev.agentx.theme.AppColors
import dev.agentx.ui.components.EtaHeaderIconButton
import dev.agentx.ui.components.EtaPageHeader
import dev.agentx.ui.settings.components.*
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.rememberTopAppBarState

@Composable
internal fun AppHubScreen(
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    LaunchedEffect(Unit) { AppHubStore.init(context) }

    val apps by AppHubStore.apps.collectAsState()
    val loading by AppHubStore.loading.collectAsState()
    val message by AppHubStore.message.collectAsState()

    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("all") }
    var showAdd by remember { mutableStateOf(false) }
    var showToken by remember { mutableStateOf(false) }
    var showBackup by remember { mutableStateOf(false) }
    var varsApp by remember { mutableStateOf<AppHubItem?>(null) }

    val filtered = remember(apps, query, filter) {
        apps.filter { a ->
            val matchesQ = query.isBlank() || a.name.contains(query, true) || a.repo.contains(query, true)
            val matchesF = when (filter) {
                "pinned" -> a.pinned
                "updates" -> a.hasUpdate
                "failed" -> a.isFailed
                else -> true
            }
            matchesQ && matchesF
        }
    }

    LaunchedEffect(message) {
        message?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            AppHubStore.clearMessage()
        }
    }

    val topState = rememberTopAppBarState()
    val behavior = MiuixScrollBehavior(topState)

    Scaffold(
        modifier = modifier.fillMaxSize().nestedScroll(behavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            EtaPageHeader(
                title = "App Hub",
                scrollBehavior = behavior,
                isScrolled = topState.contentOffset < -1f,
                onBack = onClose,
                actions = {
                    EtaHeaderIconButton(Icons.Outlined.Save, "Backup / Restore") { showBackup = true }
                    EtaHeaderIconButton(Icons.Outlined.Key, "GitHub Token") { showToken = true }
                    EtaHeaderIconButton(Icons.Outlined.Refresh, "Refresh", enabled = !loading) {
                        scope.launch { AppHubStore.refreshAll(context) }
                    }
                    EtaHeaderIconButton(Icons.Outlined.Add, "Add App") { showAdd = true }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = padding.calculateTopPadding() + 4.dp,
                bottom = padding.calculateBottomPadding() + 28.dp
            ),
            verticalArrangement = Arrangement.spacedBy(SettingsGap)
        ) {
            // Compact summary card
            item {
                SettingsCardRow {
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SettingsDetailRow("Tracked apps", apps.size.toString(), monospace = false)
                        SettingsDetailRow(
                            "Running / Failed",
                            "${apps.count { it.isRunning }} / ${apps.count { it.isFailed }}",
                            valueColor = if (apps.any { it.isFailed }) AppColors.danger else MaterialTheme.colorScheme.onSurface,
                            monospace = false
                        )
                        SettingsDetailRow(
                            "Updates available",
                            apps.count { it.hasUpdate }.toString(),
                            valueColor = if (apps.any { it.hasUpdate }) AppColors.success else MaterialTheme.colorScheme.onSurface,
                            monospace = false
                        )
                    }
                }
            }

            // Filter + search + import grouped card
            item {
                SettingsCardRow(index = 0, count = 2) {
                    SettingsChoice(
                        title = "Filter",
                        value = filter,
                        options = listOf("all" to "All", "pinned" to "Pinned", "failed" to "Failed", "updates" to "Updates"),
                        onChoose = { filter = it }
                    )
                }
                SettingsCardRow(index = 1, count = 2) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            placeholder = { Text("Search repos…", fontSize = 13.sp) },
                            leadingIcon = { Icon(Icons.Outlined.Search, null, Modifier.size(18.dp)) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { scope.launch { AppHubStore.importRepos(context, "krishna000627-pixel") } }) {
                            Icon(Icons.Outlined.CloudDownload, "Import repos", Modifier.size(22.dp))
                        }
                    }
                }
            }

            if (loading) {
                item {
                    LinearProgressIndicator(
                        Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
                    )
                }
            }

            if (filtered.isNotEmpty()) {
                item { SettingsGroupLabel("Repositories (${filtered.size})") }
                itemsIndexed(filtered, key = { _, it -> it.id }) { idx, app ->
                    SettingsCardRow(index = idx, count = filtered.size) {
                        EtaAppHubRow(
                            app = app,
                            onPin = { AppHubStore.togglePin(context, app.id) },
                            onBuild = {
                                scope.launch {
                                    AppHubStore.triggerBuild(context, app).fold(
                                        onSuccess = { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() },
                                        onFailure = { Toast.makeText(context, it.message ?: "Failed", Toast.LENGTH_SHORT).show() }
                                    )
                                }
                            },
                            onOpenApk = {
                                if (app.latestApkUrl.isNotBlank()) {
                                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(app.latestApkUrl))) }
                                    AppHubStore.markInstalled(context, app.id, app.latestTag)
                                }
                            },
                            onOpenRun = {
                                val url = app.latestRunUrl.ifBlank { "https://github.com/${app.repo}/actions" }
                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                            },
                            onCopyFixPrompt = {
                                clipboard.setText(AnnotatedString(AppHubStore.buildFixErrorPrompt(app)))
                                Toast.makeText(context, "Fix-Error prompt copied — paste into Chat", Toast.LENGTH_SHORT).show()
                            },
                            onVars = { varsApp = app },
                            onDelete = { AppHubStore.removeApp(context, app.id) }
                        )
                    }
                }
            }
        }
    }

    if (showAdd) {
        AddAppDialog(
            onDismiss = { showAdd = false },
            onAdd = { name, repo, wf ->
                AppHubStore.addApp(context, name, repo, workflow = wf)
                showAdd = false
            }
        )
    }
    if (showToken) {
        TokenDialog(
            initial = AppHubStore.getToken(context),
            onDismiss = { showToken = false },
            onSave = { tok ->
                AppHubStore.setToken(context, tok)
                showToken = false
                Toast.makeText(context, "GitHub PAT saved", Toast.LENGTH_SHORT).show()
            }
        )
    }
    varsApp?.let { target -> VarsDialog(app = target, onDismiss = { varsApp = null }) }
    if (showBackup) { BackupRestoreDialog(onDismiss = { showBackup = false }) }
}

@Composable
private fun EtaAppHubRow(
    app: AppHubItem,
    onPin: () -> Unit,
    onBuild: () -> Unit,
    onOpenApk: () -> Unit,
    onOpenRun: () -> Unit,
    onCopyFixPrompt: () -> Unit,
    onVars: () -> Unit,
    onDelete: () -> Unit
) {
    val dotColor = when {
        app.isRunning -> AppColors.info
        app.isFailed -> AppColors.danger
        app.latestRunConclusion == "success" -> AppColors.success
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    var expanded by remember { mutableStateOf(app.isFailed) }

    Column(
        Modifier.fillMaxWidth()
            .clickable { expanded = !expanded }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(dotColor))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(app.name, fontWeight = FontWeight.Medium, fontSize = 15.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(app.repo, fontFamily = FontFamily.Monospace, fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = onPin, modifier = Modifier.size(32.dp)) {
                Icon(
                    if (app.pinned) Icons.Outlined.PushPin else Icons.Outlined.BookmarkBorder,
                    "Pin",
                    Modifier.size(18.dp),
                    tint = if (app.pinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (app.latestTag.isNotBlank() || app.latestRunConclusion.isNotBlank() || app.latestRunStatus.isNotBlank()) {
            Text(
                buildString {
                    if (app.latestRunConclusion.isNotBlank()) append("CI: ${app.latestRunConclusion}")
                    else if (app.latestRunStatus.isNotBlank()) append("CI: ${app.latestRunStatus}")
                    if (app.latestTag.isNotBlank()) {
                        if (isNotEmpty()) append(" · ")
                        append(app.latestTag)
                    }
                    if (app.installedTag.isNotBlank()) append(" (installed ${app.installedTag})")
                },
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (app.isFailed && app.failedErrorExcerpt.isNotBlank()) {
            Text(
                app.failedErrorExcerpt,
                fontSize = 11.5.sp,
                fontFamily = FontFamily.Monospace,
                color = AppColors.danger,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(AppColors.codeBg).padding(10.dp)
            )
        }
        if (expanded) {
            SettingsActions(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onBuild) { Text("Build") }
                if (app.latestApkUrl.isNotBlank()) TextButton(onClick = onOpenApk) { Text("APK") }
                if (app.isFailed) TextButton(onClick = onCopyFixPrompt) { Text("Fix Prompt", color = AppColors.danger) }
                TextButton(onClick = onOpenRun) { Text("Run") }
                TextButton(onClick = onVars) { Text("Vars") }
                TextButton(onClick = onDelete) { Text("Remove", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
    }
}

@Composable
private fun AddAppDialog(onDismiss: () -> Unit, onAdd: (String, String, String) -> Unit) {
    var name by remember { mutableStateOf("") }
    var repo by remember { mutableStateOf("") }
    var wf by remember { mutableStateOf("release.yml") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add App / Repo") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = repo, onValueChange = { repo = it }, label = { Text("owner/repo") }, singleLine = true)
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name (optional)") }, singleLine = true)
                OutlinedTextField(value = wf, onValueChange = { wf = it }, label = { Text("Workflow file") }, singleLine = true)
            }
        },
        confirmButton = { Button(enabled = repo.contains("/"), onClick = { onAdd(name, repo, wf) }) { Text("Add") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun TokenDialog(initial: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var token by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("GitHub PAT") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Shared with About → AgentX CI Builds. Needs Actions & Variables scopes.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(value = token, onValueChange = { token = it }, label = { Text("ghp_… / github_pat_…") }, singleLine = true)
            }
        },
        confirmButton = { Button(onClick = { onSave(token) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun BackupRestoreDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    var includeToken by remember { mutableStateOf(false) }
    var pasteJson by remember { mutableStateOf("") }
    var status by remember { mutableStateOf<String?>(null) }
    var files by remember { mutableStateOf(AppHubStore.listBackupFiles()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("App Hub Backup") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Saves tracked apps, mode, and ports (${BuildConfig.BRIDGE_PORT}/${BuildConfig.HUB_PORT}/${BuildConfig.BROWSER_MCP_PORT}) to Download/AgentX/Backups/.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                SettingsCheckbox("Include GitHub PAT", includeToken, { includeToken = it }, horizontalPadding = 0.dp)
                TextButton(onClick = {
                    runCatching {
                        val f = AppHubStore.exportBackup(context, includeToken)
                        files = AppHubStore.listBackupFiles()
                        status = "Exported ${f.name}"
                    }.onFailure { status = "Export failed: ${it.message}" }
                }) { Text("Export Backup") }
                if (files.isNotEmpty()) {
                    files.take(4).forEach { f ->
                        TextButton(onClick = {
                            AppHubStore.importBackupJson(context, f.readText()).fold(
                                onSuccess = { status = "Restored $it app(s) from ${f.name}" },
                                onFailure = { status = "Failed: ${it.message}" }
                            )
                        }) { Text(f.name, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    }
                }
                OutlinedTextField(
                    value = pasteJson,
                    onValueChange = { pasteJson = it },
                    label = { Text("Or paste backup JSON") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
                status?.let { Text(it, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary) }
            }
        },
        confirmButton = {
            Button(
                enabled = pasteJson.isNotBlank(),
                onClick = {
                    AppHubStore.importBackupJson(context, pasteJson).fold(
                        onSuccess = {
                            status = "Restored $it app(s)"
                            pasteJson = ""
                        },
                        onFailure = { status = "Invalid JSON: ${it.message}" }
                    )
                }
            ) { Text("Restore JSON") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@Composable
private fun VarsDialog(app: AppHubItem, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var vars by remember { mutableStateOf<List<AppHubVar>>(emptyList()) }
    var name by remember { mutableStateOf("") }
    var value by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Loading…") }
    LaunchedEffect(app.repo) {
        vars = AppHubStore.listVariables(context, app.repo)
        status = if (vars.isEmpty()) "No variables (or PAT missing)" else "${vars.size} variable(s)"
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Variables · ${app.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(status, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                vars.take(8).forEach { v ->
                    Text("${v.name} = ${v.value}", fontFamily = FontFamily.Monospace, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("New VAR_NAME") }, singleLine = true)
                OutlinedTextField(value = value, onValueChange = { value = it }, label = { Text("Value") }, singleLine = true)
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank(),
                onClick = {
                    scope.launch {
                        val ok = AppHubStore.setVariable(context, app.repo, name, value)
                        status = if (ok) "Saved $name" else "Failed to save $name"
                        if (ok) {
                            vars = AppHubStore.listVariables(context, app.repo)
                            name = ""
                            value = ""
                        }
                    }
                }
            ) { Text("Set Var") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}
