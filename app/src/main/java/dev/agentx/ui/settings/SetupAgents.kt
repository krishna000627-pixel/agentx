package dev.agentx.ui.settings

import dev.agentx.ui.components.AgentLogo
import dev.agentx.domain.model.AgentKind
import dev.agentx.ui.settings.SettingsSection.*
import dev.agentx.ui.settings.navigation.SettingsAvailability
import dev.agentx.ui.settings.navigation.SettingsRoute
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable

/** Only an explicit choice on the REA page can request the preset in a new MCP visit. */
internal val LocalReaPreset = compositionLocalOf { false }

@Composable
internal fun rememberReaEditor() = LocalReaPreset.current.let { requested ->
    rememberSaveable { mutableStateOf(requested) }
}

@Composable
internal fun SetupAgents(access: SettingsAvailability, open: (SettingsRoute) -> Unit) {
    val rows = listOf(
        Triple(ANTIGRAVITY, AgentKind.AGY, MCP),
        Triple(CLAUDE, AgentKind.CLAUDE, CLAUDE_PAGE),
        Triple(OPENCODE, AgentKind.OPENCODE, OPENCODE_PAGE),
        Triple(CODEX, AgentKind.CODEX, CODEX_PAGE),
        Triple(DSH, AgentKind.DSH, DSH_PAGE)
    ).mapNotNull { (section, agent, target) ->
        if (!access.allows(target)) return@mapNotNull null
        val route = SettingsRoute.fromSearch(target, "MCP") ?: return@mapNotNull null
        SettingsRowItem({ AgentLogo(agent, it) }, section.title, id = section.name) { open(route) }
    }
    if (rows.isNotEmpty()) SettingsRowGroup(rows)
    else dev.agentx.ui.settings.components.SettingsCardRow {
        dev.agentx.ui.settings.components.SettingsGroupLabel(dev.agentx.i18n.L.settings.setup.noAgents)
    }
}
