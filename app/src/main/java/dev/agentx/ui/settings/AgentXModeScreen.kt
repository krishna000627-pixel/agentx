package dev.agentx.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.agentx.data.modes.AgentXMode
import dev.agentx.data.modes.AgentXModes
import dev.agentx.i18n.L
import dev.agentx.ui.settings.components.*
import dev.agentx.ui.settings.search.SearchableSetting

/**
 * Simple mode picker subpage for AgentX workflow modes.
 * Uses native Eta grouped card styling so selecting a mode immediately updates
 * the prompt rule injected into every chat.
 */
@Composable
fun AgentXModeScreen() {
    val context = LocalContext.current
    val active by AgentXModes.active.collectAsState()
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    Column(
        Modifier
            .fillMaxSize()
            .settingsScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = SettingsGap),
        verticalArrangement = Arrangement.spacedBy(SettingsGap)
    ) {
        SearchableSetting(
            SettingsSection.AGENTX_MODE,
            L.settings.dialog.agentxMode,
            hint = L.settings.dialog.agentxModeSubtitle,
            keywords = "mode builder deep plan unkillable beginner focus workflow"
        ) {
            SettingsCardRow {
                AgentXMode.entries.forEachIndexed { index, mode ->
                    if (index > 0) SettingsRule()
                    val selected = mode == active
                    val icon = when (mode) {
                        AgentXMode.BUILDER -> Icons.Outlined.Build
                        AgentXMode.DEEP_PLAN -> Icons.Outlined.Checklist
                        AgentXMode.UNKILLABLE -> Icons.Outlined.BatteryChargingFull
                        AgentXMode.BEGINNER -> Icons.Outlined.School
                        AgentXMode.FOCUS -> Icons.Outlined.CenterFocusStrong
                    }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { AgentXModes.select(context, mode) }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            icon,
                            contentDescription = null,
                            modifier = Modifier.size(24.dp),
                            tint = if (selected) MaterialTheme.colorScheme.primary else muted
                        )
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                mode.label,
                                fontSize = 15.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                mode.summary,
                                fontSize = 12.5.sp,
                                lineHeight = 16.sp,
                                color = muted
                            )
                        }
                        if (selected) {
                            Icon(
                                Icons.Outlined.Check,
                                contentDescription = "Selected",
                                modifier = Modifier.size(20.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }

        SettingsGroupLabel("Active prompt rule")
        SettingsCardRow {
            Text(
                active.promptRule,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                color = muted
            )
        }
    }
}
