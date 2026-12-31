package dev.agentx.data.agent

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import dev.agentx.data.local.LocalEnvironmentManager
import dev.agentx.data.remote.AgyHubClient
import dev.agentx.domain.model.AgentKind
import dev.agentx.ui.chat.ChatViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Automatic chat renaming driven by lightweight ```agentx-title fenced blocks
 * (with fallback to the latest ```plan card title, annotation pbtxt sync,
 * and first-message summary for generic titles). Zero extra LLM calls unless
 * the user explicitly runs "Ask every generic chat AI to rename itself".
 */
object ChatAutoTitle {
    private const val PREFS = "agentx_auto_title"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_APPLIED = "applied_keys"
    private const val KEY_LOCKED = "manual_locked_ids"
    private const val TITLE_CHECK_INTERVAL = 6
    private const val MAX_LEN = 60
    private const val ASK_PROMPT =
        "Reply ONLY with a 3-6 word ```agentx-title block naming the main task of this chat. Do not run tools or edit files."

    private val _enabled = MutableStateFlow(true)
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    private val appliedByChat = ConcurrentHashMap<String, String>()
    private val manualLockedIds = ConcurrentHashMap.newKeySet<String>()
    private val lastCheckedTurn = ConcurrentHashMap<String, Int>()
    private val autoSyncedIds = ConcurrentHashMap.newKeySet<String>()
    private var prefs: android.content.SharedPreferences? = null

    private val genericTitleRe = Regex(
        """^(hi|hello|hey|test|new chat|untitled|chat|conversation|help|start|go|ok|continue|hmm|bruh|\s)*$""",
        RegexOption.IGNORE_CASE
    )
    private val autoStubRe = Regex(
        """(focus-brick|^initialize\b|^configure agent\b|^configure (?:agentx|antigem)\b|^review agent memory|^process system\b)""",
        RegexOption.IGNORE_CASE
    )
    private val legacyBrandRe = Regex("""\bantigem\b""", RegexOption.IGNORE_CASE)
    private val pbtxtTitleRe = Regex("""title\s*:\s*"((?:[^"\\]|\\.)*)"""")

    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs = p
        _enabled.value = p.getBoolean(KEY_ENABLED, true)
        p.getStringSet(KEY_APPLIED, emptySet()).orEmpty().forEach { entry ->
            val sep = entry.indexOf('\t')
            if (sep > 0) appliedByChat[entry.substring(0, sep)] = entry.substring(sep + 1)
        }
        manualLockedIds.addAll(p.getStringSet(KEY_LOCKED, emptySet()).orEmpty())
    }

    /** Marks a chat title as manually edited by the user so auto-title won't overwrite it. */
    fun lockManualTitle(chatId: String) {
        if (chatId.isBlank()) return
        manualLockedIds.add(chatId)
        prefs?.edit()?.putStringSet(KEY_LOCKED, manualLockedIds.toSet())?.apply()
    }

    /** Returns a short hidden prompt reminder when a title is generic or due for its 6-turn check. */
    fun titleReminderIfDue(chatId: String, currentTitle: String?, userTurnCount: Int): String? {
        if (!_enabled.value || chatId.isBlank() || manualLockedIds.contains(chatId) ||
            dev.agentx.data.preferences.UiSandboxSetting.isSandboxChat(chatId, currentTitle)) return null
        val cur = currentTitle.orEmpty().trim()
        val generic = isGenericOrLegacyTitle(cur)
        if (!generic) {
            val prev = lastCheckedTurn[chatId] ?: 0
            if (userTurnCount < TITLE_CHECK_INTERVAL || userTurnCount - prev < TITLE_CHECK_INTERVAL) return null
            lastCheckedTurn[chatId] = userTurnCount
        }
        val label = if (cur.isBlank()) "New Chat" else cur.replace('"', '\'')
        return if (generic) {
            "This chat still has a generic title (\"$label\"). Include a crisp 3-6 word ```agentx-title block naming the main task."
        } else {
            "Current chat title: \"$label\". If this chat is now mainly about a different task, include a crisp 3-6 word ```agentx-title block. Otherwise ignore this line."
        }
    }

    fun setEnabled(context: Context, value: Boolean) {
        if (prefs == null) init(context)
        _enabled.value = value
        prefs?.edit()?.putBoolean(KEY_ENABLED, value)?.apply()
    }

    fun isGenericOrLegacyTitle(title: String?): Boolean {
        val t = title.orEmpty().trim()
        if (t.isEmpty()) return true
        return genericTitleRe.matches(t) || autoStubRe.containsMatchIn(t) || legacyBrandRe.containsMatchIn(t)
    }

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

    /** Applies an automatic rename once per block key when enabled (manual titles remain editable too). */
    fun tryApply(
        viewModel: ChatViewModel,
        chatId: String,
        currentTitle: String?,
        rawCandidate: String,
        sourceKey: String,
        fromPlanFallback: Boolean = false
    ) {
        if (!_enabled.value || chatId.isBlank() || manualLockedIds.contains(chatId) ||
            dev.agentx.data.preferences.UiSandboxSetting.isSandboxChat(chatId, currentTitle)) return
        val candidate = extractCleanTitle(rawCandidate) ?: return
        val signature = "$sourceKey:$candidate"
        if (appliedByChat[chatId] == signature) return
        val cur = currentTitle.orEmpty().trim()
        if (cur.equals(candidate, ignoreCase = false)) {
            rememberApplied(chatId, signature)
            return
        }
        // Plan fallback only updates generic titles or short titles, never fights explicit titles.
        if (fromPlanFallback && cur.isNotEmpty() && !isGenericOrLegacyTitle(cur) && cur.length > 18) {
            return
        }
        rememberApplied(chatId, signature)
        viewModel.renameConversation(chatId, candidate)
    }

    private fun rememberApplied(chatId: String, signature: String) {
        appliedByChat[chatId] = signature
        val encoded = appliedByChat.entries.take(200).map { "${it.key}\t${it.value}" }.toSet()
        prefs?.edit()?.putStringSet(KEY_APPLIED, encoded)?.apply()
    }

    /**
     * Live background sync (zero LLM calls): pushes real titles from annotation pbtxt files,
     * replaces leftover "AntiGem" -> "AgentX", and derives clean titles for generic chats
     * directly through AgentX's authenticated hub connection (no restart needed).
     */
    suspend fun syncAllLive(
        context: Context,
        viewModel: ChatViewModel,
        force: Boolean = false
    ): Int = withContext(Dispatchers.IO) {
        if (!force && !_enabled.value) return@withContext 0
        val home = LocalEnvironmentManager.getHomeDir(context)
        val annDir = File(home, ".gemini/antigravity-cli/annotations")
        val dbFile = File(home, ".gemini/antigravity-cli/conversation_summaries.db")
        val convs = viewModel.allConversations.value
        var changed = 0

        val db = if (dbFile.exists()) {
            runCatching { SQLiteDatabase.openDatabase(dbFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY) }.getOrNull()
        } else null
        try {
            for (conv in convs) {
                if (manualLockedIds.contains(conv.id) ||
                    dev.agentx.data.preferences.UiSandboxSetting.isSandboxChat(conv.id, conv.title)) continue
                if (!force && !autoSyncedIds.add(conv.id)) continue
                val cur = conv.title.trim()
                if (!isGenericOrLegacyTitle(cur)) continue

                // 1) Prefer real non-generic title already stored in annotations/<id>.pbtxt
                var candidate: String? = if (conv.agent == AgentKind.AGY) {
                    readPbtxtTitle(File(annDir, "${conv.id}.pbtxt"))
                        ?.takeIf { !isGenericOrLegacyTitle(it) }
                } else null

                // 2) Replace leftover "AntiGem" -> "AgentX"
                if (candidate == null && legacyBrandRe.containsMatchIn(cur)) {
                    candidate = legacyBrandRe.replace(cur, "AgentX")
                }

                // 3) Derive a concise title from the first real user prompt in conversations_fts
                if (candidate == null && conv.agent == AgentKind.AGY && db != null) {
                    candidate = readFirstPromptTitle(db, conv.id)
                }

                val clean = candidate?.let(::extractCleanTitle) ?: continue
                if (clean != cur) {
                    withContext(Dispatchers.Main) {
                        viewModel.renameConversation(conv.id, clean)
                    }
                    changed++
                }
            }
        } finally {
            runCatching { db?.close() }
        }
        changed
    }

    private fun readPbtxtTitle(file: File): String? {
        if (!file.exists()) return null
        return runCatching {
            val text = file.readText()
            val raw = pbtxtTitleRe.find(text)?.groupValues?.getOrNull(1) ?: return null
            raw.replace("\\\"", "\"").replace("\\\\", "\\").trim().takeIf { it.isNotEmpty() }
        }.getOrNull()
    }

    private fun readFirstPromptTitle(db: SQLiteDatabase, chatId: String): String? = runCatching {
        db.rawQuery(
            "SELECT user_body FROM conversations_fts WHERE conversation_id = ? AND chunk_index = 0 LIMIT 1",
            arrayOf(chatId)
        ).use { c ->
            if (!c.moveToFirst()) return null
            var body = c.getString(0).orEmpty()
            body = body.replace(Regex("""<(?:agentx|antigem)-expansion.*?</(?:agentx|antigem)-expansion>""", RegexOption.DOT_MATCHES_ALL), " ")
            body = body.replace(Regex("""<voice_instructions>.*?</voice_instructions>""", RegexOption.DOT_MATCHES_ALL), " ")
            body = body.replace(Regex("""\[(?:AntiGem|AgentX) (?:agent memory|app context).*?\n\n""", RegexOption.DOT_MATCHES_ALL), " ")
            body = body.replace(Regex("""\s+"""), " ").trim()
            if (body.length < 4) return null
            body.split(' ').filter { it.isNotBlank() }.take(6).joinToString(" ").take(50)
        }
    }.getOrNull()

    /** Returns generic Agy chats eligible for a one-line AI rename request. */
    fun genericAgyChatIds(viewModel: ChatViewModel, limit: Int = 15): List<String> =
        viewModel.allConversations.value
            .filter {
                it.agent == AgentKind.AGY &&
                    !manualLockedIds.contains(it.id) &&
                    !dev.agentx.data.preferences.UiSandboxSetting.isSandboxChat(it.id, it.title) &&
                    isGenericOrLegacyTitle(it.title)
            }
            .take(limit)
            .map { it.id }

    /** Sends a tiny 1-line rename request to each generic Agy chat (max 15 per tap). */
    suspend fun askGenericChatsToRename(viewModel: ChatViewModel, limit: Int = 15): Int =
        withContext(Dispatchers.IO) {
            val ids = genericAgyChatIds(viewModel, limit)
            val hub = AgyHubClient()
            var sent = 0
            for (id in ids) {
                val res = runCatching { hub.sendUserPrompt(cascadeId = id, text = ASK_PROMPT) }.getOrNull()
                if (res?.isSuccess == true) sent++
            }
            sent
        }

    /** Batch-cleans all loaded conversations containing leftover "AntiGem" in their titles. */
    fun fixLegacyBrandTitles(viewModel: ChatViewModel): Int {
        var changed = 0
        for (conv in viewModel.allConversations.value) {
            val old = conv.title
            if (legacyBrandRe.containsMatchIn(old)) {
                val updated = legacyBrandRe.replace(old, "AgentX")
                if (updated != old) {
                    viewModel.renameConversation(conv.id, updated)
                    changed++
                }
            }
        }
        return changed
    }
}
