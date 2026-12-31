package dev.agentx.data.preferences

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

@Immutable
data class GlassSurfacesConfig(
    val plan: Boolean = true,
    val ci: Boolean = true,
    val diff: Boolean = true,
    val titleChips: Boolean = true,
    val editBadges: Boolean = true
)

/**
 * Per-surface frosted glass toggles (Settings → Appearance → Glass & motion).
 * Lets users turn real-blur glass ON/OFF independently for Live Plan, CI Tracker,
 * Changes/Diff sheet, Chat title chips, and expanded tool output boxes (Thought untouched).
 */
object GlassSurfacesSetting {
    private const val PREFS = "agentx_glass_surfaces"
    private var sp: SharedPreferences? = null
    private val _config = MutableStateFlow(GlassSurfacesConfig())
    val config: StateFlow<GlassSurfacesConfig> = _config.asStateFlow()

    fun init(context: Context) {
        if (sp != null) return
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        sp = p
        _config.value = GlassSurfacesConfig(
            plan = p.getBoolean("plan", true),
            ci = p.getBoolean("ci", true),
            diff = p.getBoolean("diff", true),
            titleChips = p.getBoolean("title_chips", true),
            editBadges = p.getBoolean("edit_badges", true)
        )
    }

    fun update(next: GlassSurfacesConfig) {
        _config.value = next
        sp?.edit()
            ?.putBoolean("plan", next.plan)
            ?.putBoolean("ci", next.ci)
            ?.putBoolean("diff", next.diff)
            ?.putBoolean("title_chips", next.titleChips)
            ?.putBoolean("edit_badges", next.editBadges)
            ?.apply()
    }
}
