package dev.agentx.data.plans

import android.content.Context
import dev.agentx.data.local.LocalEnvironmentManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

enum class PlanStatus(val key: String) {
    DRAFT("draft"),
    APPROVED("approved"),
    IN_PROGRESS("in_progress"),
    COMPLETED("completed"),
    ARCHIVED("archived");

    companion object {
        fun fromKey(k: String): PlanStatus = entries.firstOrNull { it.key == k.lowercase() } ?: DRAFT
    }
}

enum class StepStatus(val key: String) {
    TODO("todo"),
    IN_PROGRESS("in_progress"),
    DONE("done"),
    BLOCKED("blocked"),
    SKIPPED("skipped");

    companion object {
        fun fromKey(k: String): StepStatus = entries.firstOrNull { it.key == k.lowercase() } ?: TODO
    }
}

data class PlanStep(
    val id: String,
    val title: String,
    val status: StepStatus = StepStatus.TODO,
    val note: String = ""
)

data class AgentPlan(
    val id: String,
    val title: String,
    val goal: String,
    val projectPath: String = "",
    val chatId: String = "",
    val status: PlanStatus = PlanStatus.DRAFT,
    val steps: List<PlanStep> = emptyList(),
    val summary: String = "",
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis()
) {
    val doneCount: Int get() = steps.count { it.status == StepStatus.DONE || it.status == StepStatus.SKIPPED }
    val progress: Float get() = if (steps.isEmpty()) 0f else (doneCount.toFloat() / steps.size).coerceIn(0f, 1f)
}

/**
 * Persistent Markdown + JSON Plan System stored in `~/.agentx/plans/index.json`
 * (and mirrored as readable Markdown to `<project>/.agentx/plans/<id>.md` when a project is set).
 */
object PlanStore {
    private val _plans = MutableStateFlow<List<AgentPlan>>(emptyList())
    val plans: StateFlow<List<AgentPlan>> = _plans.asStateFlow()

    @Volatile
    private var initialized = false
    private var rootDir: File? = null

    private fun indexFile(context: Context): File {
        val dir = rootDir ?: File(LocalEnvironmentManager.getHomeDir(context), ".agentx/plans").also {
            it.mkdirs()
            rootDir = it
        }
        return File(dir, "index.json")
    }

    @Synchronized
    fun init(context: Context) {
        if (initialized) return
        initialized = true
        load(context)
    }

    @Synchronized
    private fun load(context: Context) {
        val f = indexFile(context)
        if (!f.isFile) {
            _plans.value = emptyList()
            return
        }
        runCatching {
            val arr = JSONArray(f.readText())
            val list = ArrayList<AgentPlan>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val stepsArr = o.optJSONArray("steps") ?: JSONArray()
                val steps = (0 until stepsArr.length()).mapNotNull { j ->
                    val s = stepsArr.optJSONObject(j) ?: return@mapNotNull null
                    PlanStep(
                        id = s.optString("id").ifBlank { "s${j + 1}" },
                        title = s.optString("title"),
                        status = StepStatus.fromKey(s.optString("status", "todo")),
                        note = s.optString("note")
                    )
                }
                list += AgentPlan(
                    id = o.optString("id"),
                    title = o.optString("title"),
                    goal = o.optString("goal"),
                    projectPath = o.optString("projectPath"),
                    chatId = o.optString("chatId"),
                    status = PlanStatus.fromKey(o.optString("status", "draft")),
                    steps = steps,
                    summary = o.optString("summary"),
                    createdAtMs = o.optLong("createdAtMs"),
                    updatedAtMs = o.optLong("updatedAtMs")
                )
            }
            _plans.value = list.sortedByDescending { it.updatedAtMs }
        }
    }

    @Synchronized
    private fun persist(context: Context, list: List<AgentPlan>, touched: AgentPlan? = null) {
        val sorted = list.sortedByDescending { it.updatedAtMs }
        _plans.value = sorted
        val arr = JSONArray()
        for (p in sorted) {
            val stepsArr = JSONArray()
            p.steps.forEach { s ->
                stepsArr.put(
                    JSONObject()
                        .put("id", s.id)
                        .put("title", s.title)
                        .put("status", s.status.key)
                        .put("note", s.note)
                )
            }
            arr.put(
                JSONObject()
                    .put("id", p.id)
                    .put("title", p.title)
                    .put("goal", p.goal)
                    .put("projectPath", p.projectPath)
                    .put("chatId", p.chatId)
                    .put("status", p.status.key)
                    .put("steps", stepsArr)
                    .put("summary", p.summary)
                    .put("createdAtMs", p.createdAtMs)
                    .put("updatedAtMs", p.updatedAtMs)
            )
        }
        val f = indexFile(context)
        f.parentFile?.mkdirs()
        f.writeText(arr.toString(2))
        touched?.let { writeMarkdownMirror(context, it) }
    }

    private fun writeMarkdownMirror(context: Context, plan: AgentPlan) {
        runCatching {
            val md = toMarkdown(plan)
            val homePlans = File(LocalEnvironmentManager.getHomeDir(context), ".agentx/plans").apply { mkdirs() }
            File(homePlans, "${plan.id}.md").writeText(md)
            if (plan.projectPath.isNotBlank() && File(plan.projectPath).isDirectory) {
                val projPlans = File(plan.projectPath, ".agentx/plans").apply { mkdirs() }
                File(projPlans, "${plan.id}.md").writeText(md)
            }
        }
    }

    fun toMarkdown(plan: AgentPlan): String = buildString {
        val ts = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(plan.updatedAtMs))
        appendLine("# ${plan.title}")
        appendLine()
        appendLine("- **ID:** `${plan.id}`")
        appendLine("- **Status:** `${plan.status.key}` (${plan.doneCount}/${plan.steps.size} done)")
        if (plan.projectPath.isNotBlank()) appendLine("- **Project:** `${plan.projectPath}`")
        appendLine("- **Updated:** $ts")
        if (plan.goal.isNotBlank()) {
            appendLine()
            appendLine("## Goal")
            appendLine(plan.goal)
        }
        appendLine()
        appendLine("## Steps")
        plan.steps.forEachIndexed { idx, s ->
            val box = when (s.status) {
                StepStatus.DONE -> "[x]"
                StepStatus.IN_PROGRESS -> "[/]"
                StepStatus.BLOCKED -> "[!]"
                StepStatus.SKIPPED -> "[-]"
                StepStatus.TODO -> "[ ]"
            }
            appendLine("${idx + 1}. $box **${s.id}** ${s.title}")
            if (s.note.isNotBlank()) appendLine("   - ${s.note}")
        }
        if (plan.summary.isNotBlank()) {
            appendLine()
            appendLine("## Summary")
            appendLine(plan.summary)
        }
    }

    fun create(
        context: Context,
        title: String,
        goal: String,
        steps: List<String>,
        projectPath: String = "",
        chatId: String = ""
    ): AgentPlan {
        init(context)
        val now = System.currentTimeMillis()
        val id = UUID.randomUUID().toString().take(8)
        val plan = AgentPlan(
            id = id,
            title = title.trim().ifBlank { "Untitled Plan" },
            goal = goal.trim(),
            projectPath = projectPath.trim(),
            chatId = chatId.trim(),
            status = PlanStatus.DRAFT,
            steps = steps.mapIndexed { idx, t ->
                PlanStep(id = "s${idx + 1}", title = t.trim())
            }.filter { it.title.isNotEmpty() },
            createdAtMs = now,
            updatedAtMs = now
        )
        persist(context, _plans.value + plan, plan)
        return plan
    }

    fun get(context: Context, id: String): AgentPlan? {
        init(context)
        return _plans.value.firstOrNull { it.id == id }
    }

    fun updateStep(
        context: Context,
        planId: String,
        stepId: String,
        status: StepStatus,
        note: String? = null
    ): AgentPlan? {
        init(context)
        val cur = _plans.value.firstOrNull { it.id == planId } ?: return null
        val updatedSteps = cur.steps.map { s ->
            if (s.id == stepId) s.copy(status = status, note = note ?: s.note) else s
        }
        val nextStatus = when {
            updatedSteps.isNotEmpty() && updatedSteps.all { it.status == StepStatus.DONE || it.status == StepStatus.SKIPPED } ->
                PlanStatus.COMPLETED
            updatedSteps.any { it.status == StepStatus.IN_PROGRESS || it.status == StepStatus.DONE } && cur.status != PlanStatus.ARCHIVED ->
                PlanStatus.IN_PROGRESS
            else -> cur.status
        }
        val updated = cur.copy(steps = updatedSteps, status = nextStatus, updatedAtMs = System.currentTimeMillis())
        persist(context, _plans.value.map { if (it.id == planId) updated else it }, updated)
        return updated
    }

    fun addStep(context: Context, planId: String, title: String): AgentPlan? {
        init(context)
        val cur = _plans.value.firstOrNull { it.id == planId } ?: return null
        val nextNum = (cur.steps.mapNotNull { it.id.removePrefix("s").toIntOrNull() }.maxOrNull() ?: cur.steps.size) + 1
        val updated = cur.copy(
            steps = cur.steps + PlanStep(id = "s$nextNum", title = title.trim()),
            updatedAtMs = System.currentTimeMillis()
        )
        persist(context, _plans.value.map { if (it.id == planId) updated else it }, updated)
        return updated
    }

    fun removeStep(context: Context, planId: String, stepId: String): AgentPlan? {
        init(context)
        val cur = _plans.value.firstOrNull { it.id == planId } ?: return null
        val updated = cur.copy(
            steps = cur.steps.filterNot { it.id == stepId },
            updatedAtMs = System.currentTimeMillis()
        )
        persist(context, _plans.value.map { if (it.id == planId) updated else it }, updated)
        return updated
    }

    fun setStatus(context: Context, planId: String, status: PlanStatus, summary: String? = null): AgentPlan? {
        init(context)
        val cur = _plans.value.firstOrNull { it.id == planId } ?: return null
        val updated = cur.copy(
            status = status,
            summary = summary ?: cur.summary,
            updatedAtMs = System.currentTimeMillis()
        )
        persist(context, _plans.value.map { if (it.id == planId) updated else it }, updated)
        return updated
    }

    fun delete(context: Context, planId: String): Boolean {
        init(context)
        val cur = _plans.value.firstOrNull { it.id == planId } ?: return false
        persist(context, _plans.value.filterNot { it.id == planId })
        runCatching {
            File(LocalEnvironmentManager.getHomeDir(context), ".agentx/plans/${cur.id}.md").delete()
            if (cur.projectPath.isNotBlank()) File(cur.projectPath, ".agentx/plans/${cur.id}.md").delete()
        }
        return true
    }
}
