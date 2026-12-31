package dev.agentx.data.preferences

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

@Immutable
data class UiSandboxConfig(
    /** Shows the pinned "UI Sandbox" shortcut right at the top of Today in the drawer. */
    val showInDrawer: Boolean = true,
    /** Lets AI replies emit custom ```agentx-mock-ci / ```agentx-mock-diff preview blocks. */
    val aiMockBlocks: Boolean = true
)

/**
 * Dedicated settings for AgentX's built-in UI Sandbox (Settings → Appearance → UI Sandbox).
 */
object UiSandboxSetting {
    private const val PREFS = "agentx_ui_sandbox"
    private var sp: SharedPreferences? = null
    private val _config = MutableStateFlow(UiSandboxConfig())
    val config: StateFlow<UiSandboxConfig> = _config.asStateFlow()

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
    }

    fun update(next: UiSandboxConfig) {
        _config.value = next
        sp?.edit()
            ?.putBoolean("show_in_drawer", next.showInDrawer)
            ?.putBoolean("ai_mock_blocks", next.aiMockBlocks)
            ?.apply()
    }

    /** Opens the real AI-powered "UI Sandbox" conversation. */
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
