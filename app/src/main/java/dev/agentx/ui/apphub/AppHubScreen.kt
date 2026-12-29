package dev.agentx.ui.apphub

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.agentx.data.apphub.AppHubItem
import dev.agentx.data.apphub.AppHubStore
import dev.agentx.data.apphub.AppHubVar
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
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

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("App Hub", fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
                        Text(
                            "${apps.size} apps · ${apps.count { it.isFailed }} failed · ${apps.count { it.hasUpdate }} updates",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { showBackup = true }) {
                        Icon(Icons.Outlined.Save, "Backup / Restore")
                    }
                    IconButton(onClick = { showToken = true }) {
                        Icon(Icons.Outlined.Key, "GitHub Token")
                    }
                    IconButton(enabled = !loading, onClick = { scope.launch { AppHubStore.refreshAll(context) } }) {
                        Icon(Icons.Outlined.Refresh, "Refresh")
                    }
                    IconButton(onClick = { showAdd = true }) {
                        Icon(Icons.Outlined.Add, "Add App")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Stat strip
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatTile("Apps", apps.size.toString(), MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                    StatTile("Running", apps.count { it.isRunning }.toString(), Color(0xFF38BDF8), Modifier.weight(1f))
                    StatTile("Failed", apps.count { it.isFailed }.toString(), MaterialTheme.colorScheme.error, Modifier.weight(1f))
                    StatTile("Updates", apps.count { it.hasUpdate }.toString(), Color(0xFF22C55E), Modifier.weight(1f))
                }
            }

            // Search + Import + Filter chips
            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search repos…") },
                    leadingIcon = { Icon(Icons.Outlined.Search, null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            item {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf("all" to "All", "pinned" to "Pinned", "failed" to "Failed", "updates" to "Updates").forEach { (k, label) ->
                        FilterChip(selected = filter == k, onClick = { filter = k }, label = { Text(label, fontSize = 12.sp) })
                    }
                    AssistChip(
                        onClick = { scope.launch { AppHubStore.importRepos(context, "krishna000627-pixel") } },
                        label = { Text("Import Repos", fontSize = 12.sp) },
                        leadingIcon = { Icon(Icons.Outlined.CloudDownload, null, Modifier.size(16.dp)) }
                    )
                }
            }

            if (loading) {
                item { LinearProgressIndicator(Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp))) }
            }

            items(filtered, key = { it.id }) { app ->
                AppHubCard(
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
                        Toast.makeText(context, "Fix-Error prompt copied — paste into Chat!", Toast.LENGTH_SHORT).show()
                    },
                    onVars = { varsApp = app },
                    onDelete = { AppHubStore.removeApp(context, app.id) }
                )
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
    varsApp?.let { target ->
        VarsDialog(app = target, onDismiss = { varsApp = null })
    }
    if (showBackup) {
        BackupRestoreDialog(onDismiss = { showBackup = false })
    }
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
                    "Saves tracked apps, mode, and AgentX ports (${dev.agentx.BuildConfig.BRIDGE_PORT}/${dev.agentx.BuildConfig.HUB_PORT}/${dev.agentx.BuildConfig.BROWSER_MCP_PORT}) to Download/AgentX/Backups/.",
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = includeToken, onCheckedChange = { includeToken = it })
                    Text("Include GitHub PAT", fontSize = 12.5.sp)
                }
                FilledTonalButton(onClick = {
                    runCatching {
                        val f = AppHubStore.exportBackup(context, includeToken)
                        files = AppHubStore.listBackupFiles()
                        status = "Exported ${f.name}"
                    }.onFailure { status = "Export failed: ${it.message}" }
                }) {
                    Text("Export Backup")
                }
                if (files.isNotEmpty()) {
                    Text("Saved backups (tap to restore):", fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                    files.take(4).forEach { f ->
                        TextButton(onClick = {
                            AppHubStore.importBackupJson(context, f.readText()).fold(
                                onSuccess = { status = "Restored $it app(s) from ${f.name}" },
                                onFailure = { status = "Failed: ${it.message}" }
                            )
                        }) { Text(f.name, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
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
                status?.let {
                    Text(it, fontSize = 11.5.sp, color = MaterialTheme.colorScheme.primary)
                }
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
private fun StatTile(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier
    ) {
        Column(Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = color)
            Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun AppHubCard(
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
        app.isRunning -> Color(0xFF38BDF8)
        app.isFailed -> MaterialTheme.colorScheme.error
        app.latestRunConclusion == "success" -> Color(0xFF22C55E)
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(dotColor))
                Column(Modifier.weight(1f)) {
                    Text(app.name, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(app.repo, fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
            if (app.latestTag.isNotBlank() || app.latestRunConclusion.isNotBlank()) {
                Text(
                    buildString {
                        if (app.latestRunConclusion.isNotBlank()) append("CI: ${app.latestRunConclusion}")
                        else if (app.latestRunStatus.isNotBlank()) append("CI: ${app.latestRunStatus}")
                        if (app.latestTag.isNotBlank()) {
                            if (isNotEmpty()) append(" · ")
                            append("Latest: ${app.latestTag}")
                        }
                        if (app.installedTag.isNotBlank()) append(" (installed ${app.installedTag})")
                    },
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (app.isFailed && app.failedErrorExcerpt.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        app.failedErrorExcerpt,
                        fontSize = 11.5.sp,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilledTonalButton(onClick = onBuild) { Text("Build", fontSize = 12.sp) }
                if (app.latestApkUrl.isNotBlank()) {
                    OutlinedButton(onClick = onOpenApk) { Text("APK", fontSize = 12.sp) }
                }
                if (app.isFailed) {
                    FilledTonalButton(
                        onClick = onCopyFixPrompt,
                        colors = ButtonDefaults.filledTonalButtonColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                    ) { Text("Fix Prompt", fontSize = 12.sp) }
                }
                TextButton(onClick = onOpenRun) { Text("Run", fontSize = 12.sp) }
                TextButton(onClick = onVars) { Text("Vars", fontSize = 12.sp) }
                TextButton(onClick = onDelete) { Text("Remove", fontSize = 12.sp, color = MaterialTheme.colorScheme.error) }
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
        confirmButton = {
            Button(enabled = repo.contains("/"), onClick = { onAdd(name, repo, wf) }) { Text("Add") }
        },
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
