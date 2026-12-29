package dev.agentx.data.agent.agy

import dev.agentx.data.agent.BackgroundTasksTracker
import dev.agentx.data.agent.CommandState
import dev.agentx.data.agent.RunningCommand
import dev.agentx.data.agent.RunningCommandKillScope
import dev.agentx.domain.model.AgentKind
import exa.language_server_pb.AgentStateUpdate
import exa.language_server_pb.CascadeRunStatus
import exa.language_server_pb.CortexStepStatus
import exa.language_server_pb.CortexStepType
import exa.language_server_pb.Step
import exa.language_server_pb.TaskSnapshot
import exa.language_server_pb.Timestamp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Lives across trajectory resets. The task list's slot numbers are unrelated to trajectory step indices. */
internal class AgyCommands {
    private val current = MutableStateFlow<List<RunningCommand>>(emptyList())
    val commands = current.asStateFlow()
    private var chat: String? = null
    private var revision = 0L
    private val foreground = mutableMapOf<Int, RunningCommand>()
    private val background = mutableMapOf<String, RunningCommand>()
    private val trackedAll = mutableMapOf<String, BackgroundTasksTracker.TrackedTask>()
    private val slots = mutableMapOf<Int, String>()

    @Synchronized fun select(id: String?) {
        if (chat == id) return
        chat = id
        revision++
        foreground.clear()
        background.clear()
        trackedAll.clear()
        slots.clear()
        current.value = emptyList()
    }

    @Synchronized fun disconnected(id: String) {
        if (id != chat) return
        revision++
        slots.clear()
        for (entry in foreground.entries) entry.setValue(entry.value.copy(state = CommandState.UNCONFIRMED))
        for (entry in background.entries) entry.setValue(entry.value.copy(state = CommandState.UNCONFIRMED))
        publish()
    }

    /** Return a token if the caller should fetch a fresh list. A later push supersedes that request. */
    @Synchronized fun accept(id: String, update: AgentStateUpdate, initial: Boolean): Long? {
        if (chat != id || (update.conversation_id.isNotBlank() && update.conversation_id != id)) return null
        if (initial) {
            revision++
            slots.clear()
        }
        if (update.fully_idle) {
            revision++
            foreground.clear()
            background.clear()
            trackedAll.clear()
            slots.clear()
            BackgroundTasksTracker.clearChat(id)
            publish()
            return null
        }
        val idle = update.status == CascadeRunStatus.CASCADE_RUN_STATUS_IDLE
        val steps = update.main_trajectory_update?.steps_update
        var refresh = initial
        val previousSteps = if (update.background_tasks_update == null) emptyMap() else foreground.toMap()
        if (idle) foreground.values.removeAll { !it.isBackground }
        if (!idle && steps != null) {
            // An initial page may omit an older call. Only a step update or the end of
            // the run settles that call. Never treat the history boundary as an exit.
            if (steps.total_length > 0) foreground.keys.removeAll { it >= steps.total_length }
            steps.steps.forEachIndexed { i, step ->
                val index = steps.indices.getOrNull(i) ?: i
                val old = foreground[index]
                val task = step.task_details
                val taskId = task?.id.orEmpty()
                if (step.status != CortexStepStatus.CORTEX_STEP_STATUS_RUNNING || !step.isCommand() ||
                    task?.requires_input_approval == true) {
                    foreground.remove(index)
                } else if (taskId.isNotBlank()) {
                    // The step acquires its task ID before the slot update arrives. Keep
                    // the live command through this handoff, never infer jobs from history.
                    if (!initial && taskId !in background && old?.isBackground != true) {
                        if (old != null) foreground[index] = old.copy(id = taskId, isBackground = true)
                        refresh = true
                    }
                } else {
                    val meta = step.metadata
                    val key = step.run_command?.command_id.orEmpty().ifBlank {
                        meta?.tool_call?.id.orEmpty().ifBlank { "${update.trajectory_id}:$index" }
                    }
                    val start = meta?.started_at.ms()
                    val logUri = task?.log_uri?.takeIf { it.isNotBlank() } ?: old?.logUri
                    val buffered = step.outputPreview()?.takeIf { it.isNotBlank() } ?: old?.bufferedOutput
                    foreground[index] = RunningCommand(
                        AgentKind.AGY, id, key, step.label().ifBlank { "run_command" },
                        start ?: old?.takeIf { it.id == key }?.startedAtMs ?: System.currentTimeMillis(),
                        false, RunningCommandKillScope.COMMAND, toolCallId = meta?.tool_call?.id,
                        stepIndex = index, startTimeEstimated = start == null, logUri = logUri,
                        bufferedOutput = buffered
                    )
                }
            }
        }
        update.background_tasks_update?.let { delta ->
            revision++
            val full = delta.background_tasks.size == delta.total_length
            if (full) slots.clear()
            slots.keys.removeAll { it >= delta.total_length }
            val incoming = mutableMapOf<String, RunningCommand>()
            val incomingTracked = mutableMapOf<String, BackgroundTasksTracker.TrackedTask>()
            delta.background_tasks.forEachIndexed { i, row ->
                val slot = delta.indices.getOrNull(i) ?: i
                val task = row.task_snapshot
                slots[slot] = task?.task_id.orEmpty()
                if (task != null) {
                    task.tracked(id, row.step, previousSteps[task.step_index])?.let { incomingTracked[it.id] = it }
                    task.command(id, row.step, previousSteps[task.step_index])?.let { incoming[it.id] = it }
                }
            }
            if (slots.size == delta.total_length) {
                background.keys.retainAll(slots.values.toSet())
                trackedAll.keys.retainAll(slots.values.toSet())
                foreground.values.removeAll { it.isBackground }
                refresh = false
            } else {
                // A unary list doesn't promise the same order as the stream.
                refresh = true
            }
            background.putAll(incoming)
            trackedAll.putAll(incomingTracked)
            BackgroundTasksTracker.replaceForChat(id, trackedAll.values.toList())
        }
        publish()
        if (!refresh) return null
        revision++
        return revision
    }

    @Synchronized fun snapshot(id: String, token: Long, tasks: List<TaskSnapshot>) {
        if (id != chat || token != revision) return
        val next = tasks.mapNotNull { it.command(id, null) }
        val nextTracked = tasks.mapNotNull { it.tracked(id, null) }
        background.clear()
        trackedAll.clear()
        foreground.values.removeAll { it.isBackground }
        for (command in next) background[command.id] = command
        for (t in nextTracked) trackedAll[t.id] = t
        BackgroundTasksTracker.replaceForChat(id, trackedAll.values.toList())
        publish()
    }

    private fun TaskSnapshot.tracked(chatId: String, step: Step?, handoff: RunningCommand? = null): BackgroundTasksTracker.TrackedTask? {
        if (task_id.isBlank()) return null
        val prev = trackedAll[task_id]
        val start = prev?.takeUnless { it.startTimeEstimated }?.startedAtMs
            ?: step?.metadata?.started_at.ms()
            ?: start_time.ms()
            ?: handoff?.startedAtMs
        val tool = tool_name.ifBlank { step?.metadata?.tool_call?.name.orEmpty() }.ifBlank { "task" }
        val lower = tool.lowercase()
        val isSchedule = lower == "schedule" || description.contains("schedule", ignoreCase = true) ||
            description.contains("timer", ignoreCase = true) || tool_summary.contains("timer", ignoreCase = true)
        val rawArgs = step?.generic?.args?.get("DurationSeconds").orEmpty()
        val prompt = step?.generic?.args?.get("Prompt").orEmpty()
        val title = tool_summary.ifBlank { step?.metadata?.tool_summary.orEmpty() }
            .ifBlank { step?.label().orEmpty() }
            .ifBlank { description.ifBlank { tool } }
        val desc = prompt.ifBlank { description.ifBlank { step?.label().orEmpty() } }
        val dur = BackgroundTasksTracker.parseDurationSeconds(
            if (rawArgs.isNotBlank()) "DurationSeconds:$rawArgs" else "",
            description,
            tool_summary,
            prompt
        ) ?: prev?.durationSeconds
        return BackgroundTasksTracker.TrackedTask(
            id = task_id,
            chatId = chatId,
            toolName = tool,
            title = title,
            description = desc,
            startedAtMs = start ?: prev?.startedAtMs ?: System.currentTimeMillis(),
            isSchedule = isSchedule,
            durationSeconds = dur,
            stepIndex = step_index,
            startTimeEstimated = start == null && prev?.startTimeEstimated != false
        )
    }

    private fun publish() {
        for (job in background.values) job.stepIndex?.let { foreground.remove(it) }
        current.value = (foreground.values + background.values).sortedBy { it.startedAtMs }
    }

    private fun TaskSnapshot.command(chatId: String, step: Step?, handoff: RunningCommand? = null): RunningCommand? {
        if (task_id.isBlank() || (tool_name.lowercase() !in shellTools && step?.isCommand() != true)) return null
        val previous = background[task_id] ?: foreground[step_index] ?: handoff
        val start = previous?.takeUnless { it.startTimeEstimated }?.startedAtMs
            ?: step?.metadata?.started_at.ms() ?: start_time.ms()
        return RunningCommand(
            AgentKind.AGY, chatId, task_id,
            step?.label().orEmpty().ifBlank { description.ifBlank { previous?.command ?: tool_summary.ifBlank { tool_name } } },
            start ?: previous?.startedAtMs ?: System.currentTimeMillis(), true,
            RunningCommandKillScope.COMMAND,
            stepIndex = step_index, toolCallId = previous?.toolCallId ?: step?.metadata?.tool_call?.id,
            startTimeEstimated = start == null && previous?.startTimeEstimated != false,
            logUri = log_uri.takeIf { it.isNotBlank() }
                ?: step?.task_details?.log_uri?.takeIf { it.isNotBlank() }
                ?: previous?.logUri,
            bufferedOutput = step?.outputPreview()?.takeIf { it.isNotBlank() }
                ?: previous?.bufferedOutput
        )
    }

    private val shellTools = setOf("run_command", "bash", "terminal", "shell_exec")
    private fun Step.isCommand() = !generic?.args?.get("CommandLine").isNullOrBlank() ||
        run_command != null || type == CortexStepType.CORTEX_STEP_TYPE_RUN_COMMAND ||
        metadata?.tool_call?.name.orEmpty().lowercase() in shellTools
    private fun Step.label() = run_command?.command_line.orEmpty()
        .ifBlank { run_command?.proposed_command_line.orEmpty() }
        .ifBlank { run_command?.command.orEmpty() }
        .ifBlank { generic?.args?.get("CommandLine").orEmpty() }
        .ifBlank { metadata?.tool_summary.orEmpty() }
    private fun Step.outputPreview(): String? {
        val rc = run_command ?: return null
        val combined = rc.combined_output?.full?.takeIf { it.isNotBlank() }
            ?: rc.combined_output_snapshot?.full?.takeIf { it.isNotBlank() }
            ?: buildString {
                val out = rc.stdout_buffer.ifBlank { rc.stdout }
                val err = rc.stderr_buffer.ifBlank { rc.stderr }
                if (out.isNotBlank()) append(out)
                if (err.isNotBlank()) {
                    if (isNotEmpty()) append("\n")
                    append(err)
                }
            }.takeIf { it.isNotBlank() }
            ?: return null
        return if (combined.length > 4_000) combined.takeLast(4_000) else combined
    }
    private fun Timestamp?.ms() = this?.let { it.seconds * 1000L + it.nanos / 1_000_000L }?.takeIf { it > 0 }
}
