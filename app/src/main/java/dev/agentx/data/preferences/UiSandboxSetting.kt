package dev.agentx.data.preferences

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

@Immutable
data class UiSandboxConfig(
    /** Shows the pinned "UI Playground" shortcut right at the top of Today in the drawer. */
    val showInDrawer: Boolean = true,
    /** Lets AI replies emit custom ```agentx-mock-ci / ```agentx-mock-diff preview blocks. */
    val aiMockBlocks: Boolean = true
)

/**
 * Dedicated settings & lifecycle state for AgentX's isolated UI Playground chat
 * (Settings → Appearance → UI Playground).
 * - Persists the single sandbox chat ID so opening it never creates duplicates.
 * - Tracks creation timestamp so it auto-deletes after 3 days.
 * - Zero read/write/command permissions are enforced at the Antigravity core level.
 */
object UiSandboxSetting {
    private const val PREFS = "agentx_ui_sandbox"
    private const val KEY_CHAT_ID = "sandbox_chat_id"
    private const val KEY_CREATED_AT = "sandbox_created_at_ms"
    const val SANDBOX_TITLE = "UI Playground"
    private const val LEGACY_SANDBOX_TITLE = "UI Sandbox"
    const val SANDBOX_MAX_AGE_MS = 3L * 24L * 60L * 60L * 1000L

    private var sp: SharedPreferences? = null
    private val _config = MutableStateFlow(UiSandboxConfig())
    val config: StateFlow<UiSandboxConfig> = _config.asStateFlow()

    private val _sandboxChatId = MutableStateFlow<String?>(null)
    val sandboxChatId: StateFlow<String?> = _sandboxChatId.asStateFlow()

    private var sandboxCreatedAtMs: Long = 0L

    private val _openRequested = MutableStateFlow(false)
    val openRequested: StateFlow<Boolean> = _openRequested.asStateFlow()

    private val _previewRequested = MutableStateFlow(false)
    val previewRequested: StateFlow<Boolean> = _previewRequested.asStateFlow()

    fun init(context: Context) {
        if (sp != null) return
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        sp = p
        _config.value = UiSandboxConfig(
            showInDrawer = p.getBoolean("show_in_drawer", true),
            aiMockBlocks = p.getBoolean("ai_mock_blocks", true)
        )
        _sandboxChatId.value = p.getString(KEY_CHAT_ID, null)?.takeIf { it.isNotBlank() }
        sandboxCreatedAtMs = p.getLong(KEY_CREATED_AT, 0L)
    }

    fun update(next: UiSandboxConfig) {
        _config.value = next
        sp?.edit()
            ?.putBoolean("show_in_drawer", next.showInDrawer)
            ?.putBoolean("ai_mock_blocks", next.aiMockBlocks)
            ?.apply()
    }

    fun isSandboxTitle(title: String?): Boolean {
        val t = title?.trim().orEmpty()
        return t.equals(SANDBOX_TITLE, ignoreCase = true) || t.equals(LEGACY_SANDBOX_TITLE, ignoreCase = true)
    }

    fun isSandboxChat(chatId: String?, title: String? = null): Boolean {
        val saved = _sandboxChatId.value
        if (!saved.isNullOrBlank() && !chatId.isNullOrBlank() && chatId == saved) return true
        return isSandboxTitle(title)
    }

    fun recordSandboxChat(chatId: String, createdAtMs: Long = System.currentTimeMillis()) {
        val clean = chatId.trim()
        if (clean.isEmpty()) return
        val ts = if (createdAtMs > 0L) createdAtMs else System.currentTimeMillis()
        _sandboxChatId.value = clean
        sandboxCreatedAtMs = ts
        sp?.edit()
            ?.putString(KEY_CHAT_ID, clean)
            ?.putLong(KEY_CREATED_AT, ts)
            ?.apply()
    }

    fun clearSandboxChat() {
        _sandboxChatId.value = null
        sandboxCreatedAtMs = 0L
        sp?.edit()
            ?.remove(KEY_CHAT_ID)
            ?.remove(KEY_CREATED_AT)
            ?.apply()
    }

    fun isExpired(chatCreatedAtMs: Long = sandboxCreatedAtMs, nowMs: Long = System.currentTimeMillis()): Boolean {
        val ts = if (chatCreatedAtMs > 0L) chatCreatedAtMs else sandboxCreatedAtMs
        return ts > 0L && (nowMs - ts) >= SANDBOX_MAX_AGE_MS
    }

    /** Opens the single isolated AI-powered "UI Playground" conversation. */
    fun requestOpen() {
        _openRequested.value = true
    }

    fun consumeOpenRequest(): Boolean {
        if (!_openRequested.value) return false
        _openRequested.value = false
        return true
    }

    /** Opens the instant offline mock preview sheet. */
    fun requestPreview() {
        _previewRequested.value = true
    }

    fun consumePreviewRequest(): Boolean {
        if (!_previewRequested.value) return false
        _previewRequested.value = false
        return true
    }
}
