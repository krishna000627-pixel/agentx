package dev.agentx.data.agent

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap

/**
 * Live registry of all background tasks and scheduled wakeup timers reported by active agents
 * (including non-shell tools like `schedule` timers, `invoke_subagent`, and `run_command`).
 */
object BackgroundTasksTracker {
    data class TrackedTask(
        val id: String,
        val chatId: String,
        val toolName: String,
        val title: String,
        val description: String,
        val startedAtMs: Long,
        val isSchedule: Boolean = false,
        val durationSeconds: Long? = null,
        val stepIndex: Int? = null,
        val startTimeEstimated: Boolean = false
    ) {
        fun elapsedMs(nowMs: Long = System.currentTimeMillis()): Long =
            (nowMs - startedAtMs).coerceAtLeast(0L)

        fun remainingMs(nowMs: Long = System.currentTimeMillis()): Long? =
            durationSeconds?.let { ((startedAtMs + it * 1000L) - nowMs).coerceAtLeast(0L) }

        fun progress(nowMs: Long = System.currentTimeMillis()): Float? =
            durationSeconds?.takeIf { it > 0 }?.let { (elapsedMs(nowMs) / (it * 1000f)).coerceIn(0f, 1f) }
    }

    private val byChat = ConcurrentHashMap<String, List<TrackedTask>>()
    private val _tasks = MutableStateFlow<List<TrackedTask>>(emptyList())
    val tasks = _tasks.asStateFlow()

    fun replaceForChat(chatId: String, items: List<TrackedTask>) {
        if (chatId.isBlank()) return
        if (items.isEmpty()) byChat.remove(chatId)
        else byChat[chatId] = items
        publish()
    }

    fun clearChat(chatId: String) {
        if (byChat.remove(chatId) != null) publish()
    }

    private fun publish() {
        _tasks.value = byChat.values.flatten().sortedBy { it.startedAtMs }
    }

    fun parseDurationSeconds(vararg texts: String): Long? {
        val patterns = listOf(
            Regex("""DurationSeconds["']?\s*[:=]\s*(\d+)""", RegexOption.IGNORE_CASE),
            Regex("""\b(\d+)\s*(?:seconds?|secs?)\b""", RegexOption.IGNORE_CASE),
            Regex("""\b(\d+)\s*(?:minutes?|mins?)\b""", RegexOption.IGNORE_CASE),
            Regex("""\b(\d+)\s*s\b"""),
            Regex("""\b(\d+)\s*m\b""")
        )
        for (text in texts) {
            if (text.isBlank()) continue
            patterns[0].find(text)?.groupValues?.getOrNull(1)?.toLongOrNull()?.let { return it }
            patterns[1].find(text)?.groupValues?.getOrNull(1)?.toLongOrNull()?.let { return it }
            patterns[2].find(text)?.groupValues?.getOrNull(1)?.toLongOrNull()?.let { return it * 60L }
            patterns[3].find(text)?.groupValues?.getOrNull(1)?.toLongOrNull()?.takeIf { it in 1..86400 }?.let { return it }
            patterns[4].find(text)?.groupValues?.getOrNull(1)?.toLongOrNull()?.takeIf { it in 1..1440 }?.let { return it * 60L }
        }
        return null
    }

    fun formatDuration(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        val h = totalSec / 3600L
        val m = (totalSec % 3600L) / 60L
        val s = totalSec % 60L
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
    }
}
