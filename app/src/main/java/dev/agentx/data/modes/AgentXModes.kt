package dev.agentx.data.modes

import android.content.Context
import dev.agentx.data.power.NetworkKeepAlive
import dev.agentx.data.power.WorkPower
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 1-tap AgentX workflow modes and prompt presets.
 * Swaps injected agent guardrails, power policy, and UI simplification hints.
 */
enum class AgentXMode(
    val id: String,
    val label: String,
    val summary: String,
    val promptRule: String
) {
    BUILDER(
        id = "builder",
        label = "Builder",
        summary = "Full tools: inline plan cards, Terminal & Files",
        promptRule = "Mode: BUILDER — full autonomy with terminal and file tools. Keep edits focused and summarize shipped commits and CI run URLs."
    ),
    DEEP_PLAN(
        id = "deep_plan",
        label = "Deep Plan",
        summary = "Plan-first guardrail: emit an inline ```plan card before coding",
        promptRule = "Mode: DEEP PLAN — ALWAYS create an up-to-date plan before modifying code and re-update it as steps progress: prefer a plan tool (`update_plan`, `TodoWrite`/`todowrite`, `update_steps`) when one is available and keep working after calling it; otherwise emit a structured inline ```plan fenced Markdown block (`[ ]` todo, `[/]` active, `[x]` done) and re-emit it updated."
    ),
    UNKILLABLE(
        id = "unkillable",
        label = "Unkillable",
        summary = "Holds CPU + Wi-Fi WakeLock & NetworkKeepAlive for long runs",
        promptRule = "Mode: UNKILLABLE — long-running background work is protected with CPU + Wi-Fi WakeLocks. Prefer resilient watchers (`gh run watch` / retry loops) over fixed timers."
    ),
    BEGINNER(
        id = "beginner",
        label = "Beginner",
        summary = "Simplified guidance & plain-English explanations",
        promptRule = "Mode: BEGINNER — explain steps in plain, jargon-free English. Give one clear next action at a time, avoid unnecessary flags, and ask before destructive changes."
    ),
    FOCUS(
        id = "focus",
        label = "Focus",
        summary = "Minimal replies & distraction-free Chat",
        promptRule = "Mode: FOCUS — keep responses ultra-concise and action-oriented. No fluff; finish the active step cleanly."
    );

    companion object {
        fun fromId(id: String?): AgentXMode = entries.firstOrNull { it.id == id } ?: BUILDER
    }
}

object AgentXModes {
    private const val PREFS = "agentx_modes"
    private const val KEY_MODE = "active_mode"

    private val _active = MutableStateFlow(AgentXMode.BUILDER)
    val active: StateFlow<AgentXMode> = _active.asStateFlow()

    @Volatile
    private var initialized = false

    fun init(context: Context) {
        if (initialized) return
        initialized = true
        val saved = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_MODE, null)
        _active.value = AgentXMode.fromId(saved)
    }

    fun select(context: Context, mode: AgentXMode) {
        _active.value = mode
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_MODE, mode.id).apply()
        if (mode == AgentXMode.UNKILLABLE) {
            WorkPower.setManual(true)
            NetworkKeepAlive.set(context, true)
        }
    }

    val isBeginner: Boolean get() = _active.value == AgentXMode.BEGINNER
}
