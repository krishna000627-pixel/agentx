package dev.agentx.data.preferences

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

enum class JumpButtonPosition { LEFT, CENTER, RIGHT }

/** Three non-fighting layouts coordinating the Jump button (↓), Live Plan pill, and Task timer ball. */
enum class FloatingControlsPreset(val label: String, val hint: String) {
    BALANCED("Balanced", "Plan left · Task ball & ↓ right"),
    LEFT_DOCK("Left Dock", "Plan & task ball left · ↓ right"),
    RIGHT_FOCUS("Right Focus", "Plan right · Task ball & ↓ left")
}

@Immutable
data class JumpButtonConfig(
    val position: JumpButtonPosition = JumpButtonPosition.RIGHT,
    val preset: FloatingControlsPreset = FloatingControlsPreset.BALANCED,
    val defaultOpacity: Float = 1f,
    val idleOpacity: Float = 0.65f,
    val idleDelayMs: Long = 0L,
    val bottomOffsetDp: Int = 8,
    val sideOffsetDp: Int = 12,
    val combinedDock: Boolean = true,
    val autoCollapseIdle: Boolean = true
)

/**
 * Appearance and placement of the floating chat controls (jump button, live plan pill, CI timer, task ball).
 * Read straight by `ChatJumpButton` and `ChatScreen` so changing it never recomposes unrelated UI.
 */
object JumpButtonSetting {
    private const val KEY_POSITION = "jump_btn_position"
    private const val KEY_PRESET = "floating_controls_preset"
    private const val KEY_DEFAULT_OPACITY = "jump_btn_default_opacity"
    private const val KEY_IDLE_OPACITY = "jump_btn_idle_opacity"
    private const val KEY_IDLE_DELAY_MS = "jump_btn_idle_delay_ms"
    private const val KEY_BOTTOM_OFFSET_DP = "jump_btn_bottom_offset_dp"
    private const val KEY_SIDE_OFFSET_DP = "jump_btn_side_offset_dp"
    private const val KEY_COMBINED_DOCK = "floating_controls_combined_dock"
    private const val KEY_AUTO_COLLAPSE_IDLE = "floating_controls_auto_collapse_idle"

    private var sp: SharedPreferences? = null
    private val _config = MutableStateFlow(JumpButtonConfig())
    val config: StateFlow<JumpButtonConfig> = _config

    fun init(context: Context) {
        if (sp != null) return
        val p = context.applicationContext.getSharedPreferences("anti_gem_sync_prefs", Context.MODE_PRIVATE)
        sp = p
        val defaults = JumpButtonConfig()
        val pos = runCatching {
            JumpButtonPosition.valueOf(p.getString(KEY_POSITION, defaults.position.name) ?: defaults.position.name)
        }.getOrDefault(defaults.position)
        val preset = runCatching {
            FloatingControlsPreset.valueOf(p.getString(KEY_PRESET, defaults.preset.name) ?: defaults.preset.name)
        }.getOrDefault(defaults.preset)
        _config.value = sanitize(
            JumpButtonConfig(
                position = pos,
                preset = preset,
                defaultOpacity = p.getFloat(KEY_DEFAULT_OPACITY, defaults.defaultOpacity),
                idleOpacity = p.getFloat(KEY_IDLE_OPACITY, defaults.idleOpacity),
                idleDelayMs = p.getLong(KEY_IDLE_DELAY_MS, defaults.idleDelayMs),
                bottomOffsetDp = p.getInt(KEY_BOTTOM_OFFSET_DP, defaults.bottomOffsetDp),
                sideOffsetDp = p.getInt(KEY_SIDE_OFFSET_DP, defaults.sideOffsetDp),
                combinedDock = p.getBoolean(KEY_COMBINED_DOCK, defaults.combinedDock),
                autoCollapseIdle = p.getBoolean(KEY_AUTO_COLLAPSE_IDLE, defaults.autoCollapseIdle)
            )
        )
    }

    fun update(newConfig: JumpButtonConfig) {
        val clean = sanitize(newConfig)
        if (clean == _config.value) return
        _config.value = clean
        sp?.edit()
            ?.putString(KEY_POSITION, clean.position.name)
            ?.putString(KEY_PRESET, clean.preset.name)
            ?.putFloat(KEY_DEFAULT_OPACITY, clean.defaultOpacity)
            ?.putFloat(KEY_IDLE_OPACITY, clean.idleOpacity)
            ?.putLong(KEY_IDLE_DELAY_MS, clean.idleDelayMs)
            ?.putInt(KEY_BOTTOM_OFFSET_DP, clean.bottomOffsetDp)
            ?.putInt(KEY_SIDE_OFFSET_DP, clean.sideOffsetDp)
            ?.putBoolean(KEY_COMBINED_DOCK, clean.combinedDock)
            ?.putBoolean(KEY_AUTO_COLLAPSE_IDLE, clean.autoCollapseIdle)
            ?.apply()
    }

    fun applyPreset(preset: FloatingControlsPreset) {
        val jumpPos = when (preset) {
            FloatingControlsPreset.BALANCED -> JumpButtonPosition.RIGHT
            FloatingControlsPreset.LEFT_DOCK -> JumpButtonPosition.RIGHT
            FloatingControlsPreset.RIGHT_FOCUS -> JumpButtonPosition.LEFT
        }
        update(_config.value.copy(preset = preset, position = jumpPos))
    }

    fun reset() = update(JumpButtonConfig())

    private fun sanitize(c: JumpButtonConfig): JumpButtonConfig {
        val delay = if (c.idleDelayMs <= 0L) 0L else c.idleDelayMs.coerceIn(500L, 10_000L)
        return c.copy(
            defaultOpacity = c.defaultOpacity.coerceIn(0.5f, 1f),
            idleOpacity = c.idleOpacity.coerceIn(0.25f, 1f),
            idleDelayMs = delay,
            bottomOffsetDp = c.bottomOffsetDp.coerceIn(0, 48),
            sideOffsetDp = c.sideOffsetDp.coerceIn(0, 48)
        )
    }
}
