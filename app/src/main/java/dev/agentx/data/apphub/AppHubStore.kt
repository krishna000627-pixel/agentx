package dev.agentx.data.apphub

import android.content.Context
import dev.agentx.data.local.LocalEnvironmentManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

enum class AppProjectType(val key: String) {
    APP("APP"),
    WEBSITE("WEBSITE"),
    SERVER("SERVER");

    companion object {
        fun fromKey(k: String?): AppProjectType = entries.firstOrNull { it.key.equals(k, ignoreCase = true) } ?: APP
    }
}

data class AppHubItem(
    val id: String,
    val name: String,
    val repo: String,
    val branch: String = "main",
    val workflow: String = "release.yml",
    val type: AppProjectType = AppProjectType.APP,
    val pinned: Boolean = false,
    val installedTag: String = "",
    val latestTag: String = "",
    val latestApkUrl: String = "",
    val latestApkName: String = "",
    val latestApkSize: Long = 0L,
    val latestRunId: Long = 0L,
    val latestRunStatus: String = "",
    val latestRunConclusion: String = "",
    val latestRunTitle: String = "",
    val latestRunUrl: String = "",
    val failedErrorExcerpt: String = "",
    val updatedAtMs: Long = 0L
) {
    val hasUpdate: Boolean
        get() = latestTag.isNotBlank() && installedTag.isNotBlank() && latestTag != installedTag
    val isFailed: Boolean
        get() = latestRunConclusion.equals("failure", ignoreCase = true)
    val isRunning: Boolean
        get() = latestRunStatus.equals("in_progress", ignoreCase = true) || latestRunStatus.equals("queued", ignoreCase = true)
}

data class AppHubVar(val name: String, val value: String)

/**
 * Native AppHub store merged from `krishna000627-pixel/apphub`.
 * Manages phone-only build loops: tracked repos, CI status, error excerpts, one-tap dispatch,
 * latest APK downloads, GitHub Actions variables, and structured Fix-Error prompts.
 */
object AppHubStore {
    private const val TOKEN_PREFS = "agentx_ci"
    private const val TOKEN_KEY = "gh_token"

    private val _apps = MutableStateFlow<List<AppHubItem>>(emptyList())
    val apps: StateFlow<List<AppHubItem>> = _apps.asStateFlow()

    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    @Volatile
    private var initialized = false

    private fun storeFile(context: Context): File =
        File(LocalEnvironmentManager.getHomeDir(context), ".agentx/apphub/apps.json").apply {
            parentFile?.mkdirs()
        }

    fun getToken(context: Context): String =
        context.getSharedPreferences(TOKEN_PREFS, Context.MODE_PRIVATE)
            .getString(TOKEN_KEY, "").orEmpty().trim()

    fun setToken(context: Context, token: String) {
        context.getSharedPreferences(TOKEN_PREFS, Context.MODE_PRIVATE)
            .edit().putString(TOKEN_KEY, token.trim()).apply()
    }

    @Synchronized
    fun init(context: Context) {
        if (initialized) return
        initialized = true
        val f = storeFile(context)
        if (!f.isFile) {
            val seed = listOf(
                AppHubItem(
                    id = "agentx",
                    name = "AgentX",
                    repo = "krishna000627-pixel/agentx",
                    branch = "main",
                    workflow = "release.yml",
                    type = AppProjectType.APP,
                    pinned = true
                ),
                AppHubItem(
                    id = "apphub",
                    name = "App Hub",
                    repo = "krishna000627-pixel/apphub",
                    branch = "main",
                    workflow = "build.yml",
                    type = AppProjectType.APP,
                    pinned = true
                )
            )
            persist(context, seed)
            return
        }
        runCatching {
            val arr = JSONArray(f.readText())
            val list = (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                AppHubItem(
                    id = o.optString("id").ifBlank { UUID.randomUUID().toString().take(8) },
                    name = o.optString("name"),
                    repo = o.optString("repo"),
                    branch = o.optString("branch", "main").ifBlank { "main" },
                    workflow = o.optString("workflow", "release.yml").ifBlank { "release.yml" },
                    type = AppProjectType.fromKey(o.optString("type", "APP")),
                    pinned = o.optBoolean("pinned", false),
                    installedTag = o.optString("installedTag"),
                    latestTag = o.optString("latestTag"),
                    latestApkUrl = o.optString("latestApkUrl"),
                    latestApkName = o.optString("latestApkName"),
                    latestApkSize = o.optLong("latestApkSize"),
                    latestRunId = o.optLong("latestRunId"),
                    latestRunStatus = o.optString("latestRunStatus"),
                    latestRunConclusion = o.optString("latestRunConclusion"),
                    latestRunTitle = o.optString("latestRunTitle"),
                    latestRunUrl = o.optString("latestRunUrl"),
                    failedErrorExcerpt = o.optString("failedErrorExcerpt"),
                    updatedAtMs = o.optLong("updatedAtMs")
                )
            }
            _apps.value = sort(list)
        }
    }

    private fun sort(list: List<AppHubItem>): List<AppHubItem> =
        list.sortedWith(compareByDescending<AppHubItem> { it.pinned }.thenByDescending { it.isFailed }.thenBy { it.name.lowercase() })

    @Synchronized
    private fun persist(context: Context, list: List<AppHubItem>) {
        val sorted = sort(list)
        _apps.value = sorted
        val arr = JSONArray()
        for (a in sorted) {
            arr.put(
                JSONObject()
                    .put("id", a.id)
                    .put("name", a.name)
                    .put("repo", a.repo)
                    .put("branch", a.branch)
                    .put("workflow", a.workflow)
                    .put("type", a.type.key)
                    .put("pinned", a.pinned)
                    .put("installedTag", a.installedTag)
                    .put("latestTag", a.latestTag)
                    .put("latestApkUrl", a.latestApkUrl)
                    .put("latestApkName", a.latestApkName)
                    .put("latestApkSize", a.latestApkSize)
                    .put("latestRunId", a.latestRunId)
                    .put("latestRunStatus", a.latestRunStatus)
                    .put("latestRunConclusion", a.latestRunConclusion)
                    .put("latestRunTitle", a.latestRunTitle)
                    .put("latestRunUrl", a.latestRunUrl)
                    .put("failedErrorExcerpt", a.failedErrorExcerpt)
                    .put("updatedAtMs", a.updatedAtMs)
            )
        }
        storeFile(context).writeText(arr.toString(2))
    }

    fun addApp(
        context: Context,
        name: String,
        repo: String,
        branch: String = "main",
        workflow: String = "release.yml",
        type: AppProjectType = AppProjectType.APP
    ): AppHubItem {
        init(context)
        val cleanRepo = repo.trim().removePrefix("https://github.com/").removeSuffix(".git").trim('/')
        val existing = _apps.value.firstOrNull { it.repo.equals(cleanRepo, ignoreCase = true) }
        if (existing != null) return existing
        val item = AppHubItem(
            id = UUID.randomUUID().toString().take(8),
            name = name.trim().ifBlank { cleanRepo.substringAfter('/') },
            repo = cleanRepo,
            branch = branch.trim().ifBlank { "main" },
            workflow = workflow.trim().ifBlank { "release.yml" },
            type = type
        )
        persist(context, _apps.value + item)
        return item
    }

    fun togglePin(context: Context, id: String) {
        init(context)
        persist(context, _apps.value.map { if (it.id == id) it.copy(pinned = !it.pinned) else it })
    }

    fun removeApp(context: Context, id: String) {
        init(context)
        persist(context, _apps.value.filterNot { it.id == id })
    }

    fun markInstalled(context: Context, id: String, tag: String) {
        init(context)
        persist(context, _apps.value.map { if (it.id == id) it.copy(installedTag = tag) else it })
    }

    fun clearMessage() {
        _message.value = null
    }

    private fun httpGet(url: String, token: String): Pair<Int, String> {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.requestMethod = "GET"
        conn.setRequestProperty("Accept", "application/vnd.github+json")
        if (token.isNotBlank()) conn.setRequestProperty("Authorization", "Bearer $token")
        conn.connectTimeout = 10_000
        conn.readTimeout = 15_000
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
        conn.disconnect()
        return code to body
    }

    private fun httpWrite(url: String, method: String, token: String, jsonBody: String): Pair<Int, String> {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.requestMethod = method
        conn.doOutput = true
        conn.setRequestProperty("Accept", "application/vnd.github+json")
        conn.setRequestProperty("Content-Type", "application/json")
        if (token.isNotBlank()) conn.setRequestProperty("Authorization", "Bearer $token")
        conn.connectTimeout = 10_000
        conn.readTimeout = 15_000
        conn.outputStream.use { it.write(jsonBody.toByteArray(Charsets.UTF_8)) }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
        conn.disconnect()
        return code to body
    }

    suspend fun refreshAll(context: Context) = withContext(Dispatchers.IO) {
        init(context)
        _loading.value = true
        try {
            val token = getToken(context)
            val updated = _apps.value.map { refreshOneInternal(it, token) }
            persist(context, updated)
            _message.value = "Refreshed ${updated.size} app(s)"
        } catch (e: Throwable) {
            _message.value = "Refresh failed: ${e.message}"
        } finally {
            _loading.value = false
        }
    }

    suspend fun refreshApp(context: Context, id: String): AppHubItem? = withContext(Dispatchers.IO) {
        init(context)
        val cur = _apps.value.firstOrNull { it.id == id } ?: return@withContext null
        val updated = refreshOneInternal(cur, getToken(context))
        persist(context, _apps.value.map { if (it.id == id) updated else it })
        updated
    }

    private fun refreshOneInternal(app: AppHubItem, token: String): AppHubItem {
        var next = app.copy(updatedAtMs = System.currentTimeMillis())
        runCatching {
            val (code, body) = httpGet("https://api.github.com/repos/${app.repo}/actions/runs?per_page=1", token)
            if (code in 200..299) {
                val run = JSONObject(body).optJSONArray("workflow_runs")?.optJSONObject(0)
                if (run != null) {
                    val runId = run.optLong("id")
                    val conclusion = run.optString("conclusion")
                    next = next.copy(
                        latestRunId = runId,
                        latestRunStatus = run.optString("status"),
                        latestRunConclusion = conclusion,
                        latestRunTitle = run.optString("display_title"),
                        latestRunUrl = run.optString("html_url"),
                        failedErrorExcerpt = if (conclusion == "failure") next.failedErrorExcerpt else ""
                    )
                    if (conclusion == "failure" && runId > 0L) {
                        val excerpt = fetchErrorExcerptInternal(app.repo, runId, token)
                        if (excerpt.isNotBlank()) next = next.copy(failedErrorExcerpt = excerpt)
                    }
                }
            }
        }
        runCatching {
            val (code, body) = httpGet("https://api.github.com/repos/${app.repo}/releases?per_page=1", token)
            if (code in 200..299) {
                val rel = JSONArray(body).optJSONObject(0)
                if (rel != null) {
                    val tag = rel.optString("tag_name")
                    val assets = rel.optJSONArray("assets") ?: JSONArray()
                    var apkUrl = ""
                    var apkName = ""
                    var apkSize = 0L
                    for (i in 0 until assets.length()) {
                        val a = assets.optJSONObject(i) ?: continue
                        val nm = a.optString("name")
                        if (nm.endsWith(".apk", ignoreCase = true)) {
                            apkUrl = a.optString("browser_download_url")
                            apkName = nm
                            apkSize = a.optLong("size")
                            break
                        }
                    }
                    next = next.copy(
                        latestTag = tag,
                        latestApkUrl = apkUrl,
                        latestApkName = apkName,
                        latestApkSize = apkSize
                    )
                }
            }
        }
        return next
    }

    private fun fetchErrorExcerptInternal(repo: String, runId: Long, token: String): String = runCatching {
        val (code, body) = httpGet("https://api.github.com/repos/$repo/actions/runs/$runId/jobs", token)
        if (code !in 200..299) return ""
        val jobs = JSONObject(body).optJSONArray("jobs") ?: return ""
        for (i in 0 until jobs.length()) {
            val j = jobs.optJSONObject(i) ?: continue
            if (j.optString("conclusion") == "failure") {
                val steps = j.optJSONArray("steps") ?: JSONArray()
                val failedSteps = (0 until steps.length())
                    .mapNotNull { steps.optJSONObject(it) }
                    .filter { it.optString("conclusion") == "failure" }
                    .joinToString(", ") { it.optString("name") }
                return "Job '${j.optString("name")}' failed at: ${failedSteps.ifBlank { "unknown step" }}"
            }
        }
        ""
    }.getOrDefault("")

    suspend fun importRepos(context: Context, owner: String): Int = withContext(Dispatchers.IO) {
        init(context)
        val token = getToken(context)
        val url = if (token.isNotBlank()) "https://api.github.com/user/repos?per_page=50&sort=updated"
        else "https://api.github.com/users/$owner/repos?per_page=50&sort=updated"
        val (code, body) = httpGet(url, token)
        if (code !in 200..299) return@withContext 0
        val arr = JSONArray(body)
        var added = 0
        val cur = _apps.value.toMutableList()
        val seen = cur.map { it.repo.lowercase() }.toMutableSet()
        for (i in 0 until arr.length()) {
            val r = arr.optJSONObject(i) ?: continue
            val full = r.optString("full_name")
            if (full.isBlank() || !seen.add(full.lowercase())) continue
            cur += AppHubItem(
                id = UUID.randomUUID().toString().take(8),
                name = r.optString("name"),
                repo = full,
                branch = r.optString("default_branch", "main").ifBlank { "main" },
                workflow = if (r.optString("name").equals("agentx", true)) "release.yml" else "build.yml"
            )
            added++
        }
        if (added > 0) persist(context, cur)
        _message.value = "Imported $added repo(s)"
        added
    }

    suspend fun triggerBuild(context: Context, app: AppHubItem): Result<String> = withContext(Dispatchers.IO) {
        val token = getToken(context)
        if (token.isBlank()) return@withContext Result.failure(IllegalStateException("Add a GitHub PAT (actions:write) first"))
        val workflows = listOf(app.workflow, "release.yml", "build.yml").distinct()
        var lastCode = 0
        for (wf in workflows) {
            val (code, _) = httpWrite(
                "https://api.github.com/repos/${app.repo}/actions/workflows/$wf/dispatches",
                "POST",
                token,
                JSONObject().put("ref", app.branch).toString()
            )
            lastCode = code
            if (code in 200..299) return@withContext Result.success("Dispatched $wf on ${app.branch}")
        }
        Result.failure(IllegalStateException("Dispatch failed (HTTP $lastCode)"))
    }

    suspend fun listVariables(context: Context, repo: String): List<AppHubVar> = withContext(Dispatchers.IO) {
        val token = getToken(context)
        if (token.isBlank()) return@withContext emptyList()
        val (code, body) = httpGet("https://api.github.com/repos/$repo/actions/variables", token)
        if (code !in 200..299) return@withContext emptyList()
        val arr = JSONObject(body).optJSONArray("variables") ?: return@withContext emptyList()
        (0 until arr.length()).mapNotNull { i ->
            val v = arr.optJSONObject(i) ?: return@mapNotNull null
            AppHubVar(v.optString("name"), v.optString("value"))
        }
    }

    suspend fun setVariable(context: Context, repo: String, name: String, value: String): Boolean = withContext(Dispatchers.IO) {
        val token = getToken(context)
        if (token.isBlank() || name.isBlank()) return@withContext false
        val body = JSONObject().put("name", name.trim()).put("value", value).toString()
        val (patchCode, _) = httpWrite("https://api.github.com/repos/$repo/actions/variables/${name.trim()}", "PATCH", token, body)
        if (patchCode in 200..299) return@withContext true
        val (postCode, _) = httpWrite("https://api.github.com/repos/$repo/actions/variables", "POST", token, body)
        postCode in 200..299
    }

    /** Exports a portable backup of AppHub apps, active AgentX mode, server ports, and optional GitHub PAT. */
    fun exportBackup(context: Context, includeToken: Boolean = false): File {
        init(context)
        val dir = dev.agentx.data.local.AutoBackupWorker.backupDir()
        val ts = java.text.SimpleDateFormat("yyyyMMdd-HHmmss", java.util.Locale.US).format(java.util.Date())
        val out = File(dir, "agentx-apphub-backup-$ts.json")
        val appsArr = JSONArray()
        for (a in _apps.value) {
            appsArr.put(
                JSONObject()
                    .put("id", a.id)
                    .put("name", a.name)
                    .put("repo", a.repo)
                    .put("branch", a.branch)
                    .put("workflow", a.workflow)
                    .put("type", a.type.key)
                    .put("pinned", a.pinned)
                    .put("installedTag", a.installedTag)
            )
        }
        val payload = JSONObject()
            .put("format", "agentx-apphub-backup")
            .put("version", 1)
            .put("exportedAt", ts)
            .put("activeMode", dev.agentx.data.modes.AgentXModes.active.value.id)
            .put("ports", JSONObject()
                .put("bridgePort", dev.agentx.BuildConfig.BRIDGE_PORT)
                .put("hubPort", dev.agentx.BuildConfig.HUB_PORT)
                .put("browserMcpPort", dev.agentx.BuildConfig.BROWSER_MCP_PORT))
            .put("apps", appsArr)
        if (includeToken) {
            val tok = getToken(context)
            if (tok.isNotBlank()) payload.put("githubToken", tok)
        }
        out.writeText(payload.toString(2))
        return out
    }

    fun listBackupFiles(): List<File> =
        dev.agentx.data.local.AutoBackupWorker.backupDir()
            .listFiles { f -> f.isFile && f.name.startsWith("agentx-apphub-backup-") && f.name.endsWith(".json") }
            ?.sortedByDescending { it.lastModified() }
            .orEmpty()

    /** Imports an AppHub backup JSON (merges apps by repo, restores mode & optional token). */
    fun importBackupJson(context: Context, rawJson: String): Result<Int> = runCatching {
        init(context)
        val obj = JSONObject(rawJson.trim())
        val arr = obj.optJSONArray("apps") ?: obj.optJSONArray("projects") ?: JSONArray()
        val cur = _apps.value.toMutableList()
        val indexByRepo = cur.mapIndexed { idx, it -> it.repo.lowercase() to idx }.toMap().toMutableMap()
        var count = 0
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val repo = o.optString("repo").trim()
            if (repo.isBlank() || !repo.contains("/")) continue
            val item = AppHubItem(
                id = o.optString("id").ifBlank { UUID.randomUUID().toString().take(8) },
                name = o.optString("name").ifBlank { repo.substringAfter('/') },
                repo = repo,
                branch = o.optString("branch", "main").ifBlank { "main" },
                workflow = o.optString("workflow", "release.yml").ifBlank { "release.yml" },
                type = AppProjectType.fromKey(o.optString("type", "APP")),
                pinned = o.optBoolean("pinned", false),
                installedTag = o.optString("installedTag")
            )
            val key = repo.lowercase()
            val existingIdx = indexByRepo[key]
            if (existingIdx != null) {
                cur[existingIdx] = cur[existingIdx].copy(
                    name = item.name,
                    branch = item.branch,
                    workflow = item.workflow,
                    type = item.type,
                    pinned = item.pinned || cur[existingIdx].pinned,
                    installedTag = item.installedTag.ifBlank { cur[existingIdx].installedTag }
                )
            } else {
                indexByRepo[key] = cur.size
                cur += item
            }
            count++
        }
        persist(context, cur)
        obj.optString("activeMode").takeIf { it.isNotBlank() }?.let {
            dev.agentx.data.modes.AgentXModes.select(context, dev.agentx.data.modes.AgentXMode.fromId(it))
        }
        obj.optString("githubToken").takeIf { it.isNotBlank() }?.let { setToken(context, it) }
        _message.value = "Restored $count app(s) from backup"
        count
    }

    fun buildFixErrorPrompt(app: AppHubItem): String = buildString {
        appendLine("Fix the failed GitHub Actions build for **${app.name}** (`${app.repo}`).")
        if (app.latestRunId > 0L) appendLine("- Failed run ID: `${app.latestRunId}` (${app.latestRunUrl})")
        if (app.failedErrorExcerpt.isNotBlank()) appendLine("- Error summary: ${app.failedErrorExcerpt}")
        appendLine()
        appendLine("Checklist:")
        appendLine("1. Inspect the full failed log (`gh run view ${app.latestRunId} --repo ${app.repo} --log-failed`).")
        appendLine("2. Identify the exact root cause and fix all related errors in one clean pass.")
        appendLine("3. Push to `${app.branch}`, trigger/watch the rebuild with a resilient background watcher, and report the APK URL once green.")
    }
}
