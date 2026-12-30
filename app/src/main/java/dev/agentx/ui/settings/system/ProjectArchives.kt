package dev.agentx.ui.settings

import dev.agentx.i18n.L
import dev.agentx.ui.settings.components.*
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import dev.agentx.BuildConfig
import dev.agentx.data.daemon.IdeDaemonManager
import dev.agentx.data.local.LocalEnvironmentManager
import dev.agentx.data.local.StoragePaths
import dev.agentx.ui.components.rememberFilePickerLauncher
import android.net.Uri
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.agentx.theme.AppColors
import java.io.File
import java.util.zip.ZipFile
import org.json.JSONObject

private data class ProjectArchive(val mode: String, val projects: List<ProjectBackupManifestItem>)
private data class Destination(val source: String, val target: String, val exists: Boolean)

private fun inspectProjects(file: File): ProjectArchive = ZipFile(file).use { zip ->
    val invalid = L.settings.systemPages.archiveInvalid
    val entry = zip.getEntry("agentx_project_manifest.json")
    if (entry == null) {
        // The bundled restorer extracts a plain ZIP as one unit.
        require(zip.size() > 0) { invalid }
        return@use ProjectArchive("raw", emptyList())
    }
    require(entry.size > 0) { invalid }
    val json = JSONObject(zip.getInputStream(entry).bufferedReader().use { it.readText() })
    val items = json.getJSONArray("projects")
    require(items.length() > 0) { invalid }
    val folders = zip.entries().asSequence().map { it.name.trimEnd('/') }.toSet()
    val projects = List(items.length()) { index ->
        val item = items.getJSONObject(index)
        val name = item.optString("name").trim().trimEnd('/').substringAfterLast('/').trimStart('.')
        val folder = item.getString("backup_subpath").trimEnd('/')
        require(name.isNotBlank() && folder.isNotBlank() && !folder.startsWith('/') &&
            ".." !in folder.split('/') && (folder in folders || folders.any { it.startsWith("$folder/") })) { invalid }
        ProjectBackupManifestItem(name, item.optString("original_path"), folder)
    }
    ProjectArchive(json.optString("backup_mode", "git"), projects)
}

private fun destinations(archive: ProjectArchive, home: File, parent: String, zip: String): List<Destination> {
    if (archive.projects.isEmpty()) {
        if (parent.isNotEmpty()) {
            val dir = File(parent).canonicalFile
            // Raw extraction moves the entire target aside. It must not contain the archive or app home.
            require(dir.parentFile != null && dir.parentFile?.parentFile != null &&
                !home.canonicalPath.startsWith(dir.path + "/") && dir != home.canonicalFile &&
                !File(zip).canonicalPath.startsWith(dir.path + "/") && (!dir.exists() || dir.isDirectory)) {
                L.settings.systemPages.unsafeTarget
            }
        }
        return listOf(Destination(zip, parent.ifEmpty { "$home/restored_project_<time>" },
            parent.isNotEmpty() && File(parent).exists()))
    }
    val root = home.canonicalPath
    return archive.projects.map { project ->
        val original = project.originalPath
        val candidate = when {
            parent.isNotEmpty() -> File(parent, project.name)
            original.isEmpty() -> File(home, project.name)
            else -> File(original)
        }
        val path = (if (candidate.isAbsolute) candidate else File(home, candidate.path)).canonicalPath
        val inHome = path.startsWith("$root/") && path.removePrefix("$root/").split('/').none { it.startsWith('.') }
        val target = if (parent.isNotEmpty() || inHome || path.startsWith("/storage/") || path.startsWith("/sdcard/")) path
            else "$root/restored_projects_<time>/${project.name}"
        Destination(original.ifBlank { project.backupSubpath }, target, File(target).exists())
    }
}

private data class ProjectBackupManifestItem(
    val name: String,
    val originalPath: String,
    val backupSubpath: String
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun ProjectsBackupRestoreDialog(
    onDismiss: () -> Unit,
    onRequestStoragePermission: (() -> Unit) -> Unit,
    onExecuteScript: (ScriptExecutionInfo) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Backup, 1 = Restore
    // Projects list from IdeDaemonManager
    val allProjects by IdeDaemonManager.projects.collectAsState()
    val homeDir = remember { LocalEnvironmentManager.getHomeDir(context).absolutePath.trimEnd('/') }

    fun normalizeProjectPath(p: String, home: String): String {
        var clean = p.trim().removePrefix("file://").trim()
        if (clean.startsWith("~/")) {
            clean = home + clean.removePrefix("~")
        } else if (clean == "~") {
            clean = home
        }
        if (clean.startsWith("/data/user/0/")) {
            clean = "/data/data/" + clean.removePrefix("/data/user/0/")
        }
        clean = clean.replace(Regex("/+"), "/")
        return clean.trimEnd('/')
    }

    // Filter out root $HOME, root filesystem paths, and duplicates
    val validProjects = remember(allProjects, homeDir) {
        val normHome = normalizeProjectPath(homeDir, homeDir)
        allProjects.filter { proj ->
            val p = normalizeProjectPath(proj.path, normHome)
            p.isNotBlank() && p != normHome && p != "/" && p != "/data/data/${BuildConfig.APPLICATION_ID}/files" && p != "/data/data/${BuildConfig.APPLICATION_ID}"
        }.distinctBy { normalizeProjectPath(it.path, normHome) }
    }

    LaunchedEffect(Unit) {
        IdeDaemonManager.loadProjects()
    }

    // --- Backup Tab State ---
    val selectedProjectPaths = remember { mutableStateListOf<String>() }
    var hasAutoSelected by remember { mutableStateOf(false) }
    var backupMode by remember { mutableStateOf("git") } // "git" or "full"
    var searchQuery by remember { mutableStateOf("") }

    // Auto-select valid projects by default only once on initial load
    LaunchedEffect(validProjects) {
        if (!hasAutoSelected && validProjects.isNotEmpty()) {
            selectedProjectPaths.clear()
            selectedProjectPaths.addAll(validProjects.map { it.path })
            hasAutoSelected = true
        }
    }

    val filteredProjects = remember(validProjects, searchQuery) {
        if (searchQuery.isBlank()) validProjects
        else validProjects.filter { it.name.contains(searchQuery, ignoreCase = true) || it.path.contains(searchQuery, ignoreCase = true) }
    }

    val selectedCount = remember(selectedProjectPaths.toList(), validProjects) {
        validProjects.count { selectedProjectPaths.contains(it.path) }
    }

    val effectiveBackupPaths = remember(selectedProjectPaths.toList(), validProjects, homeDir) {
        val normHome = normalizeProjectPath(homeDir, homeDir)
        val normMap = validProjects.associateWith { normalizeProjectPath(it.path, normHome) }
        val selected = validProjects.filter { selectedProjectPaths.contains(it.path) }
        selected.filter { item ->
            val itemNorm = normMap[item] ?: ""
            selected.none { other ->
                val otherNorm = normMap[other] ?: ""
                other.path != item.path && otherNorm.isNotBlank() && itemNorm.startsWith("$otherNorm/")
            }
        }.map { it.path }
    }

    // --- Restore Tab State ---
    var restoreZipPath by remember { mutableStateOf("") }
    var conflictStrategy by remember { mutableStateOf("bak") } // "bak" or "overwrite"
    var customRestoreDir by remember { mutableStateOf("") }
    var useCustomRestoreDir by remember { mutableStateOf(false) }
    val t = L.settings.dialog
    val labels = L.settings.systemPages
    val home = remember { File(homeDir) }
    var error by remember { mutableStateOf<String?>(null) }
    var backupError by remember { mutableStateOf<String?>(null) }
    var copying by remember { mutableStateOf(false) }
    var temp by remember { mutableStateOf<File?>(null) }
    var preparing by remember { mutableStateOf(false) }
    val path = restoreZipPath.trim()
    val parent = if (useCustomRestoreDir) customRestoreDir.trim() else ""
    val invalid = useCustomRestoreDir && (!parent.startsWith("/") || parent.trim('/') == "" ||
        ".." in parent.split('/') || parent.any { it == '"' || it == '\\' || it.isISOControl() })
    val inspection = remember(path) { mutableStateOf<ProjectArchive?>(null) }
    val plan = remember(path, parent, useCustomRestoreDir) { mutableStateOf<List<Destination>>(emptyList()) }
    DisposableEffect(Unit) { onDispose { temp?.delete() } }
    val picker = rememberFilePickerLauncher(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) scope.launch {
            copying = true
            error = null
            val dest = runCatching { File.createTempFile("project_restore_", ".zip", context.cacheDir) }.getOrNull()
            try {
                if (dest == null) error = L.settings.chatBackups.couldNotReadThatFile
                else {
                    withContext(Dispatchers.IO) {
                        requireNotNull(context.contentResolver.openInputStream(uri)).use { input ->
                            dest.outputStream().use { output -> input.copyTo(output) }
                        }
                    }
                    temp?.delete()
                    temp = dest
                    restoreZipPath = dest.absolutePath
                }
            } catch (failure: Exception) {
                dest?.delete()
                error = L.settings.chatBackups.couldNotReadThatFile
            } finally { copying = false }
        }
    }
    LaunchedEffect(path) {
        error = null
        conflictStrategy = "bak"
        if (path.isNotBlank()) {
            kotlinx.coroutines.delay(250)
            val file = File(path)
            runCatching {
                withContext(Dispatchers.IO) {
                    require(file.isFile) { t.archiveFileNotFoundAtPath(path) }
                    inspectProjects(file)
                }
            }.onSuccess { inspection.value = it }.onFailure {
                if (it !is kotlinx.coroutines.CancellationException) error = t.errorReadingArchiveMessage(it.message)
            }
        }
    }
    val inspected = inspection.value
    LaunchedEffect(inspected, parent, useCustomRestoreDir, path) {
        if (inspected != null && !invalid) {
            error = null
            runCatching { withContext(Dispatchers.IO) { destinations(inspected, home, parent, path) } }
                .onSuccess { plan.value = it }
                .onFailure { if (it !is kotlinx.coroutines.CancellationException) error = it.message ?: labels.archiveInvalid }
        }
    }
    val targets = plan.value
    val duplicates = targets.distinctBy { it.target }.size != targets.size
    fun shortDisplayPath(p: String): String {
        val normHome = normalizeProjectPath(homeDir, homeDir)
        val norm = normalizeProjectPath(p, normHome)
        return when {
            norm == normHome -> "~"
            norm.startsWith("$normHome/") -> "~/" + norm.removePrefix("$normHome/")
            else -> p
        }
    }

    fun close() { if (!preparing) onDismiss() }
    Dialog(
        onDismissRequest = ::close,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp)
                .heightIn(max = 680.dp),
            shape = RoundedCornerShape(24.dp),
            color = dev.agentx.ui.settings.components.settingsCardColor(),
            tonalElevation = 0.dp
        ) {
            Column(Modifier.fillMaxWidth().imePadding()) {
                // Pinned header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 10.dp, top = 16.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Outlined.FolderZip,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        t.projectsBackupRestore,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = ::close, enabled = !preparing) {
                        Icon(Icons.Outlined.Close, contentDescription = L.common.cancel)
                    }
                }

                // Segmented Backup / Restore tab pill
                if (!preparing) {
                    SegmentedPillToggle(
                        selected = selectedTab,
                        options = listOf(0 to "Backup", 1 to "Restore"),
                        onSelect = { selectedTab = it },
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp)
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))

                LazyColumn(
                    modifier = Modifier.weight(1f, fill = false).fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (selectedTab == 0) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                SegmentedPillToggle(
                                    selected = backupMode,
                                    options = listOf("git" to "Git-Aware", "full" to "Full Archive"),
                                    onSelect = { backupMode = it }
                                )
                                Text(
                                    if (backupMode == "git") labels.gitMode else labels.fullMode,
                                    fontSize = 12.sp,
                                    lineHeight = 16.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                OutlinedTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    modifier = Modifier.fillMaxWidth(),
                                    placeholder = { Text(labels.nameFilter, fontSize = 13.5.sp) },
                                    leadingIcon = { Icon(Icons.Outlined.Search, null, Modifier.size(18.dp)) },
                                    trailingIcon = if (searchQuery.isNotEmpty()) {
                                        { IconButton(onClick = { searchQuery = "" }) { Icon(Icons.Outlined.Close, null, Modifier.size(16.dp)) } }
                                    } else null,
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp)
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        t.selectProjectsSelectedcount(selectedCount, validProjects.size),
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        TextButton(
                                            onClick = {
                                                selectedProjectPaths.clear()
                                                selectedProjectPaths.addAll(validProjects.map { it.path })
                                            },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                        ) { Text(t.selectAll, fontSize = 12.sp) }
                                        TextButton(
                                            onClick = { selectedProjectPaths.clear() },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                        ) { Text("None", fontSize = 12.sp) }
                                    }
                                }
                                if (validProjects.isEmpty()) {
                                    Text(
                                        t.noOpenProjectsOrWorkspacesDetected,
                                        fontSize = 13.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else if (filteredProjects.isEmpty()) {
                                    Text(
                                        L.files.fileExplorer.noMatches,
                                        fontSize = 13.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        items(filteredProjects, key = { it.path }) { project ->
                            val normalized = normalizeProjectPath(project.path, homeDir)
                            val ancestor = effectiveBackupPaths.firstOrNull { normalized.startsWith(normalizeProjectPath(it, homeDir) + "/") }
                            val checked = project.path in selectedProjectPaths || ancestor != null
                            val cardShape = RoundedCornerShape(14.dp)
                            val cardBg = if (checked && ancestor == null) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
                            } else {
                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.04f)
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(cardShape)
                                    .background(cardBg)
                                    .border(
                                        width = if (checked && ancestor == null) 0.75.dp else 0.5.dp,
                                        color = if (checked && ancestor == null) {
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                                        } else {
                                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                                        },
                                        shape = cardShape
                                    )
                                    .toggleable(
                                        value = checked,
                                        enabled = ancestor == null,
                                        role = Role.Checkbox
                                    ) { on ->
                                        if (on) selectedProjectPaths.add(project.path) else selectedProjectPaths.remove(project.path)
                                    }
                                    .padding(horizontal = 10.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Checkbox(checked = checked, onCheckedChange = null, enabled = ancestor == null)
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        project.name,
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        color = if (ancestor != null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        shortDisplayPath(project.path),
                                        fontSize = 11.5.sp,
                                        fontFamily = FontFamily.Monospace,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (ancestor != null) {
                                        Text(
                                            "Included with ${shortDisplayPath(ancestor)}",
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)
                                        )
                                    }
                                }
                            }
                        }
                        item {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.04f))
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(labels.projectOutput, fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    StoragePaths.shortPath(StoragePaths.defaultBackupDir),
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (preparing) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
                        }
                    } else {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedTextField(
                                    value = restoreZipPath,
                                    onValueChange = { restoreZipPath = it },
                                    modifier = Modifier.fillMaxWidth(),
                                    enabled = !copying,
                                    label = { Text(t.projectsArchiveFilePath) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    trailingIcon = {
                                        IconButton(onClick = { picker.launch("*/*") }, enabled = !copying) {
                                            Icon(Icons.Outlined.FolderOpen, t.chooseFile)
                                        }
                                    }
                                )
                                if (copying || (path.isNotEmpty() && inspected == null && error == null)) {
                                    LinearProgressIndicator(Modifier.fillMaxWidth())
                                    Text(
                                        if (copying) L.settings.chatBackups.copyingTheFile else t.inspectingArchiveContentsManifest,
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (inspected != null) {
                                    Text(
                                        if (inspected.projects.isEmpty()) labels.rawArchive else t.modeMode(inspected.mode),
                                        fontSize = 12.5.sp,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Medium
                                    )
                                    SettingsSwitch(
                                        if (inspected.projects.isEmpty()) labels.rawTarget else t.restoreToCustomParentDirectory,
                                        useCustomRestoreDir,
                                        { useCustomRestoreDir = it },
                                        horizontalPadding = 0.dp
                                    )
                                    if (useCustomRestoreDir) {
                                        SettingsField(
                                            if (inspected.projects.isEmpty()) labels.rawTarget else t.customRestoreDirectory,
                                            customRestoreDir,
                                            Modifier.fillMaxWidth(),
                                            error = if (invalid) labels.customInvalid else null
                                        ) { customRestoreDir = it }
                                    }
                                    Text(labels.restoreReview, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    if (targets.any { it.target.contains("restored_projects_<time>") }) {
                                        Text(labels.projectFallback, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                        items(targets) { target ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.04f))
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(shortDisplayPath(target.source), fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "→ ${shortDisplayPath(target.target)}",
                                    fontSize = 11.5.sp,
                                    fontFamily = FontFamily.Monospace,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (target.exists) Text(labels.existing, fontSize = 11.sp, color = AppColors.warning)
                            }
                        }
                        if (targets.isNotEmpty()) item {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (duplicates) Text(labels.duplicateTargets, fontSize = 12.sp, color = AppColors.danger)
                                Text(t.ifTargetProjectFolderAlreadyExists, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                                SegmentedPillToggle(
                                    selected = conflictStrategy,
                                    options = listOf("bak" to "Backup .bak", "overwrite" to "Overwrite"),
                                    onSelect = { conflictStrategy = it }
                                )
                                Text(
                                    if (conflictStrategy == "bak") t.preservesExistingCodeInABackup else labels.projectWarning,
                                    fontSize = 11.5.sp,
                                    color = if (conflictStrategy == "bak") MaterialTheme.colorScheme.onSurfaceVariant else AppColors.danger
                                )
                            }
                        }
                    }

                    val activeErr = if (selectedTab == 0) backupError else error
                    if (activeErr != null) {
                        item { Text(activeErr, fontSize = 12.sp, color = AppColors.danger) }
                    }
                }

                // Pinned footer with Cancel + primary CTA
                HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = ::close, enabled = !preparing) {
                        Text(L.common.cancel)
                    }
                    if (selectedTab == 0) {
                        Button(
                            enabled = effectiveBackupPaths.isNotEmpty() && !preparing,
                            shape = RoundedCornerShape(12.dp),
                            onClick = {
                                onRequestStoragePermission {
                                    preparing = true
                                    backupError = null
                                    scope.launch {
                                        try {
                                            val file = withContext(Dispatchers.IO) {
                                                File.createTempFile("backup_targets_", ".txt", context.cacheDir).apply {
                                                    writeText(effectiveBackupPaths.joinToString("\n"))
                                                }
                                            }
                                            onExecuteScript(ScriptExecutionInfo(t.projectsBackupPackager, "backup_projects",
                                                listOf("", backupMode, "--paths-file", file.absolutePath), listOf(file.absolutePath)))
                                            onDismiss()
                                        } catch (failure: Exception) {
                                            backupError = failure.message ?: labels.backupFailed
                                        } finally { preparing = false }
                                    }
                                }
                            }
                        ) {
                            Text(
                                if (effectiveBackupPaths.size == selectedCount) "Backup $selectedCount"
                                else "Backup ${effectiveBackupPaths.size} roots",
                                maxLines = 1,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    } else if (targets.isNotEmpty()) {
                        Button(
                            enabled = !invalid && !duplicates && !copying && !preparing && error == null,
                            shape = RoundedCornerShape(12.dp),
                            onClick = {
                                val payload = temp?.takeIf { it.absolutePath == path }
                                if (payload != null) temp = null
                                onExecuteScript(ScriptExecutionInfo(t.projectsArchiveRestorer, "restore_projects",
                                    listOf(path, conflictStrategy, parent), listOfNotNull(payload?.absolutePath)))
                                onDismiss()
                            }
                        ) {
                            Text(t.startRestore, maxLines = 1, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun <T> SegmentedPillToggle(
    selected: T,
    options: List<Pair<T, String>>,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    val trackShape = RoundedCornerShape(12.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(trackShape)
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        options.forEach { (value, label) ->
            val active = value == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (active) MaterialTheme.colorScheme.primary else androidx.compose.ui.graphics.Color.Transparent)
                    .clickable { onSelect(value) }
                    .padding(horizontal = 10.dp, vertical = 9.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label,
                    fontSize = 13.sp,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
