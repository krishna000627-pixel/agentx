package dev.agentx.ui.vscreen

import android.os.Bundle
import dev.agentx.SafeComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import dev.agentx.data.preferences.AuthPreferences
import dev.agentx.data.vscreen.VScreen
import dev.agentx.theme.GeminiTheme
import dev.agentx.theme.isSystemInDarkThemeRobust

/**
 * The virtual screen's live preview in a window of its own (docs/vscreen/04-preview-ui.md): opened from Settings →
 * Android Automation, the notification's Watch and the Watch link on android tool cards.
 */
class VScreenActivity : SafeComponentActivity() {

    private val authPreferences: AuthPreferences by lazy { AuthPreferences(applicationContext) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        VScreen.init(this)
        enableEdgeToEdge()
        setContent {
            val initialThemeMode = remember { authPreferences.getThemeModeSync() }
            val themeMode by authPreferences.themeMode.collectAsState(initial = initialThemeMode)
            val isSystemDark = isSystemInDarkThemeRobust()
            val dark = when (themeMode) {
                "DARK" -> true
                "LIGHT" -> false
                else -> isSystemDark
            }
            GeminiTheme(darkTheme = dark) {
                VScreenScreen(onClose = { finish() }, onLeave = { moveTaskToBack(true) })
            }
        }
    }
}
