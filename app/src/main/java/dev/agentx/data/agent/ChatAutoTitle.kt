package dev.agentx.data.agent

import android.content.Context
import dev.agentx.ui.chat.ChatViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap

/**
 * Automatic chat renaming driven by lightweight ```agentx-title fenced blocks
 * (with fallback to the latest ```plan card title when no explicit title block is present).
 * Zero extra LLM calls; respects chats manually renamed by the user.
 */
object ChatAutoTitle {
    private const val PREFS = "agentx_auto_title"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_LOCKED = "locked_chats"
    private const val KEY_APPLIED = "applied_keys"
    private const val MAX_LEN = 60

    private val _enabled = MutableStateFlow(true)
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    private val locked = ConcurrentHashMap.newKeySet<String>()
    private val appliedByChat = ConcurrentHashMap<String, String>()
    private var prefs: android.content.SharedPreferences? = null

    private val genericTitleRe = Regex(
        """^(hi|hello|hey|test|new chat|untitled|chat|conversation|help|start|go|ok|continue|hmm|bruh|\s)*$""",
        RegexOption.IGNORE_CASE
    )
    private val legacyBrandRe = Regex("""\bantigem\b""", RegexOption.IGNORE_CASE)

    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs = p
        _enabled.value = p.getBoolean(KEY_ENABLED, true)
        locked.addAll(p.getStringSet(KEY_LOCKED, emptySet()).orEmpty())
        p.getStringSet(KEY_APPLIED, emptySet()).orEmpty().forEach { entry ->
            val sep = entry.indexOf('\t')
            if (sep > 0) appliedByChat[entry.substring(0, sep)] = entry.substring(sep + 1)
        }
    }

    fun setEnabled(context: Context, value: Boolean) {
        if (prefs == null) init(context)
        _enabled.value = value
        prefs?.edit()?.putBoolean(KEY_ENABLED, value)?.apply()
    }

    /** Called when the user manually renames a chat so auto-rename never overwrites it. */
    fun lockChat(chatId: String) {
        if (chatId.isBlank()) return
        locked.add(chatId)
        prefs?.edit()?.putStringSet(KEY_LOCKED, locked.toSet())?.apply()
    }

    fun isLocked(chatId: String): Boolean = chatId in locked

    /** Cleans a raw ```agentx-title or plan header line into a crisp single-line chat title. */
    fun extractCleanTitle(raw: String): String? {
        val first = raw.lineSequence()
            .map { it.trim() }
            .firstOrNull { it.isNotEmpty() }
            ?: return null
        val cleaned = first
            .trimStart('#', '-', '*')
            .trim()
            .trim('`', '"', '\'', '“', '”')
            .replace(Regex("""\s+"""), " ")
            .trim()
        if (cleaned.length < 2) return null
        return if (cleaned.length > MAX_LEN) cleaned.take(MAX_LEN).trimEnd() else cleaned
    }

    /** Applies an automatic rename once per block key if enabled and the chat isn't manually locked. */
    fun tryApply(
        viewModel: ChatViewModel,
        chatId: String,
        currentTitle: String?,
        rawCandidate: String,
        sourceKey: String,
        fromPlanFallback: Boolean = false
    ) {
        if (!_enabled.value || chatId.isBlank() || isLocked(chatId)) return
        val candidate = extractCleanTitle(rawCandidate) ?: return
        val signature = "$sourceKey:$candidate"
        if (appliedByChat[chatId] == signature) return
        val cur = currentTitle.orEmpty().trim()
        if (cur.equals(candidate, ignoreCase = false)) {
            rememberApplied(chatId, signature)
            return
        }
        // Plan fallback only updates generic titles or clearly different plans, never fights explicit titles.
        if (fromPlanFallback && cur.isNotEmpty() && !genericTitleRe.matches(cur) &&
            !legacyBrandRe.containsMatchIn(cur) && cur.length > 18
        ) {
            return
        }
        rememberApplied(chatId, signature)
        viewModel.renameConversation(chatId, candidate, fromAuto = true)
    }

    private fun rememberApplied(chatId: String, signature: String) {
        appliedByChat[chatId] = signature
        val encoded = appliedByChat.entries.take(200).map { "${it.key}\t${it.value}" }.toSet()
        prefs?.edit()?.putStringSet(KEY_APPLIED, encoded)?.apply()
    }

    /** Batch-cleans all loaded conversations containing leftover "AntiGem" in their titles. */
    fun fixLegacyBrandTitles(viewModel: ChatViewModel): Int {
        var changed = 0
        for (conv in viewModel.allConversations.value) {
            val old = conv.title
            if (legacyBrandRe.containsMatchIn(old)) {
                val updated = legacyBrandRe.replace(old, "AgentX")
                if (updated != old) {
                    viewModel.renameConversation(conv.id, updated, fromAuto = true)
                    changed++
                }
            }
        }
        return changed
    }
}
