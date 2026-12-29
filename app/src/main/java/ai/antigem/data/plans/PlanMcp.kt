package ai.antigem.data.plans

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * `plan_mcp`: native AgentX Plan System MCP tools served at `/plan` on AndroidLocalBridgeServer.
 * Plans persist in `~/.agentx/plans/` and mirror as readable Markdown to `<project>/.agentx/plans/<id>.md`.
 */
object PlanMcp {
    const val INSTRUCTIONS =
        "Native AgentX Plan System. Use plan_create to create a multi-step plan before complex work, " +
        "plan_update_step to track progress live (todo / in_progress / done / blocked / skipped), " +
        "plan_add_step / plan_remove_step to adjust steps, plan_approve when confirmed, and plan_complete when finished. " +
        "Plans are visible live in the Tasks → Plans tab."

    private fun prop(type: String, description: String, enum: List<String>? = null) = JSONObject().apply {
        put("type", type)
        put("description", description)
        enum?.let { put("enum", JSONArray(it)) }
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
        put(tool("plan_create", "Create a new multi-step plan visible in AgentX Tasks → Plans.",
            listOf("title", "steps"),
            "title" to prop("string", "Short plan title"),
            "goal" to prop("string", "Goal / success criteria"),
            "steps" to prop("array", "Ordered list of step title strings"),
            "project" to prop("string", "Optional absolute project directory (mirrors plan as .agentx/plans/<id>.md)"),
            "chat_id" to prop("string", "Optional owning chat ID")))
        put(tool("plan_list", "List plans, optionally filtered by status or project.",
            emptyList(),
            "status" to prop("string", "Filter by status", PlanStatus.entries.map { it.key }),
            "project" to prop("string", "Filter by project path substring")))
        put(tool("plan_get", "Get full details and Markdown of a plan.",
            listOf("id"), "id" to prop("string", "Plan id")))
        put(tool("plan_update_step", "Update a step's status and optional note.",
            listOf("id", "step_id", "status"),
            "id" to prop("string", "Plan id"),
            "step_id" to prop("string", "Step id (e.g. s1, s2)"),
            "status" to prop("string", "New step status", StepStatus.entries.map { it.key }),
            "note" to prop("string", "Optional progress note")))
        put(tool("plan_add_step", "Append a new step to an existing plan.",
            listOf("id", "title"),
            "id" to prop("string", "Plan id"),
            "title" to prop("string", "Step title")))
        put(tool("plan_remove_step", "Remove a step from an existing plan.",
            listOf("id", "step_id"),
            "id" to prop("string", "Plan id"),
            "step_id" to prop("string", "Step id")))
        put(tool("plan_approve", "Mark a draft plan as approved.",
            listOf("id"), "id" to prop("string", "Plan id")))
        put(tool("plan_complete", "Mark a plan as completed with optional summary.",
            listOf("id"),
            "id" to prop("string", "Plan id"),
            "summary" to prop("string", "Optional completion summary")))
        put(tool("plan_archive", "Archive a plan.",
            listOf("id"), "id" to prop("string", "Plan id")))
    }

    private fun text(msg: String, isError: Boolean = false) = JSONObject().apply {
        put("content", JSONArray().put(JSONObject().put("type", "text").put("text", msg)))
        if (isError) put("isError", true)
    }

    private fun planToJson(p: AgentPlan): JSONObject = JSONObject().apply {
        put("id", p.id)
        put("title", p.title)
        put("goal", p.goal)
        put("project", p.projectPath)
        put("status", p.status.key)
        put("done", p.doneCount)
        put("total", p.steps.size)
        put("summary", p.summary)
        put("steps", JSONArray().apply {
            p.steps.forEach { s ->
                put(JSONObject()
                    .put("id", s.id)
                    .put("title", s.title)
                    .put("status", s.status.key)
                    .put("note", s.note))
            }
        })
    }

    fun call(context: Context, name: String, args: JSONObject): JSONObject = try {
        PlanStore.init(context)
        when (name) {
            "plan_create" -> {
                val stepsArr = args.optJSONArray("steps") ?: JSONArray()
                val steps = (0 until stepsArr.length()).map { stepsArr.optString(it) }
                val p = PlanStore.create(
                    context = context,
                    title = args.optString("title"),
                    goal = args.optString("goal"),
                    steps = steps,
                    projectPath = args.optString("project"),
                    chatId = args.optString("chat_id")
                )
                text(planToJson(p).toString(2))
            }
            "plan_list" -> {
                val statusFilter = args.optString("status").takeIf { it.isNotBlank() }?.let { PlanStatus.fromKey(it) }
                val projectFilter = args.optString("project").takeIf { it.isNotBlank() }
                val list = PlanStore.plans.value.filter { p ->
                    (statusFilter == null || p.status == statusFilter) &&
                        (projectFilter == null || p.projectPath.contains(projectFilter, ignoreCase = true))
                }
                text(JSONArray().apply { list.forEach { put(planToJson(it)) } }.toString(2))
            }
            "plan_get" -> {
                val p = PlanStore.get(context, args.optString("id")) ?: return text("Plan not found", true)
                text(planToJson(p).put("markdown", PlanStore.toMarkdown(p)).toString(2))
            }
            "plan_update_step" -> {
                val note = if (args.has("note")) args.optString("note") else null
                val p = PlanStore.updateStep(
                    context,
                    args.optString("id"),
                    args.optString("step_id"),
                    StepStatus.fromKey(args.optString("status")),
                    note
                ) ?: return text("Plan or step not found", true)
                text(planToJson(p).toString(2))
            }
            "plan_add_step" -> {
                val p = PlanStore.addStep(context, args.optString("id"), args.optString("title"))
                    ?: return text("Plan not found", true)
                text(planToJson(p).toString(2))
            }
            "plan_remove_step" -> {
                val p = PlanStore.removeStep(context, args.optString("id"), args.optString("step_id"))
                    ?: return text("Plan not found", true)
                text(planToJson(p).toString(2))
            }
            "plan_approve" -> {
                val p = PlanStore.setStatus(context, args.optString("id"), PlanStatus.APPROVED)
                    ?: return text("Plan not found", true)
                text(planToJson(p).toString(2))
            }
            "plan_complete" -> {
                val summary = if (args.has("summary")) args.optString("summary") else null
                val p = PlanStore.setStatus(context, args.optString("id"), PlanStatus.COMPLETED, summary)
                    ?: return text("Plan not found", true)
                text(planToJson(p).toString(2))
            }
            "plan_archive" -> {
                val p = PlanStore.setStatus(context, args.optString("id"), PlanStatus.ARCHIVED)
                    ?: return text("Plan not found", true)
                text(planToJson(p).toString(2))
            }
            else -> text("Unknown plan tool: $name", true)
        }
    } catch (e: Throwable) {
        text(e.message ?: e.javaClass.simpleName, true)
    }
}
