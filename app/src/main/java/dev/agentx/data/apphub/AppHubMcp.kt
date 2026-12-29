package dev.agentx.data.apphub

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * `apphub_mcp`: native AppHub MCP tools served at `/apphub` on AndroidLocalBridgeServer.
 */
object AppHubMcp {
    const val INSTRUCTIONS =
        "Native AgentX AppHub tools (merged from krishna000627-pixel/apphub). " +
        "List tracked apps, inspect CI build status and error excerpts, trigger GitHub Actions builds, " +
        "check installed-vs-latest release tags, manage Actions variables, and generate Fix-Error prompts."

    private fun prop(type: String, description: String) = JSONObject().apply {
        put("type", type)
        put("description", description)
    }

    private fun tool(
        name: String,
        description: String,
        required: List<String> = emptyList(),
        vararg props: Pair<String, JSONObject>
    ) = JSONObject().apply {
        put("name", name)
        put("description", description)
        put("inputSchema", JSONObject().apply {
            put("type", "object")
            put("properties", JSONObject().apply { props.forEach { (k, v) -> put(k, v) } })
            if (required.isNotEmpty()) put("required", JSONArray(required))
        })
    }

    fun tools(): JSONArray = JSONArray().apply {
        put(tool("apphub_list_apps", "List tracked apps with latest CI run status, release tag, update state, and error excerpt."))
        put(tool("apphub_add_app", "Add a GitHub repo to AppHub.",
            listOf("repo"),
            "repo" to prop("string", "owner/name GitHub repo"),
            "name" to prop("string", "Display name"),
            "branch" to prop("string", "Branch name (default main)"),
            "workflow" to prop("string", "Workflow filename (default release.yml)")))
        put(tool("apphub_check_builds", "Refresh live CI status and latest release tags for all apps (or one app id).",
            emptyList(),
            "id" to prop("string", "Optional AppHub item id")))
        put(tool("apphub_trigger_build", "Dispatch a GitHub Actions workflow build for a tracked app.",
            listOf("id"),
            "id" to prop("string", "AppHub item id")))
        put(tool("apphub_fix_prompt", "Generate a structured Fix-Error checklist prompt for a failed app build.",
            listOf("id"),
            "id" to prop("string", "AppHub item id")))
        put(tool("apphub_list_vars", "List GitHub Actions Variables for a tracked repo (requires stored PAT).",
            listOf("repo"),
            "repo" to prop("string", "owner/name repo")))
        put(tool("apphub_export_backup", "Export AppHub apps, mode, and server ports to Download/AgentX/Backups/ as JSON."))
        put(tool("apphub_import_backup", "Restore AppHub apps, mode, and optional token from a backup JSON string.",
            listOf("json"),
            "json" to prop("string", "AppHub backup JSON string")))
    }

    private fun text(msg: String, isError: Boolean = false) = JSONObject().apply {
        put("content", JSONArray().put(JSONObject().put("type", "text").put("text", msg)))
        if (isError) put("isError", true)
    }

    private fun itemToJson(a: AppHubItem) = JSONObject()
        .put("id", a.id)
        .put("name", a.name)
        .put("repo", a.repo)
        .put("branch", a.branch)
        .put("workflow", a.workflow)
        .put("pinned", a.pinned)
        .put("installed_tag", a.installedTag)
        .put("latest_tag", a.latestTag)
        .put("has_update", a.hasUpdate)
        .put("run_id", a.latestRunId)
        .put("run_status", a.latestRunStatus)
        .put("run_conclusion", a.latestRunConclusion)
        .put("run_url", a.latestRunUrl)
        .put("error_excerpt", a.failedErrorExcerpt)
        .put("apk_url", a.latestApkUrl)

    suspend fun call(context: Context, name: String, args: JSONObject): JSONObject = try {
        AppHubStore.init(context)
        when (name) {
            "apphub_list_apps" -> {
                val arr = JSONArray().apply { AppHubStore.apps.value.forEach { put(itemToJson(it)) } }
                text(arr.toString(2))
            }
            "apphub_add_app" -> {
                val item = AppHubStore.addApp(
                    context = context,
                    name = args.optString("name"),
                    repo = args.optString("repo"),
                    branch = args.optString("branch", "main"),
                    workflow = args.optString("workflow", "release.yml")
                )
                text(itemToJson(item).toString(2))
            }
            "apphub_check_builds" -> {
                val id = args.optString("id").trim()
                if (id.isNotBlank()) {
                    val item = AppHubStore.refreshApp(context, id) ?: return text("App not found", true)
                    text(itemToJson(item).toString(2))
                } else {
                    AppHubStore.refreshAll(context)
                    val arr = JSONArray().apply { AppHubStore.apps.value.forEach { put(itemToJson(it)) } }
                    text(arr.toString(2))
                }
            }
            "apphub_trigger_build" -> {
                val id = args.optString("id")
                val app = AppHubStore.apps.value.firstOrNull { it.id == id } ?: return text("App not found", true)
                AppHubStore.triggerBuild(context, app).fold(
                    onSuccess = { text(it) },
                    onFailure = { text(it.message ?: "Dispatch failed", true) }
                )
            }
            "apphub_fix_prompt" -> {
                val id = args.optString("id")
                val app = AppHubStore.apps.value.firstOrNull { it.id == id } ?: return text("App not found", true)
                text(AppHubStore.buildFixErrorPrompt(app))
            }
            "apphub_list_vars" -> {
                val repo = args.optString("repo")
                val vars = AppHubStore.listVariables(context, repo)
                val arr = JSONArray().apply {
                    vars.forEach { put(JSONObject().put("name", it.name).put("value", it.value)) }
                }
                text(arr.toString(2))
            }
            "apphub_export_backup" -> {
                val f = AppHubStore.exportBackup(context, includeToken = false)
                text("Saved backup: ${f.absolutePath}")
            }
            "apphub_import_backup" -> {
                AppHubStore.importBackupJson(context, args.optString("json")).fold(
                    onSuccess = { text("Restored $it app(s)") },
                    onFailure = { text("Import failed: ${it.message}", true) }
                )
            }
            else -> text("Unknown apphub tool: $name", true)
        }
    } catch (e: Throwable) {
        text(e.message ?: e.javaClass.simpleName, true)
    }
}
