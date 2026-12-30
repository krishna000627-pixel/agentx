package dev.agentx.ui.navigation

import dev.agentx.ui.settings.SettingsSection
import dev.agentx.ui.settings.navigation.SettingsLaunch
import dev.agentx.ui.settings.navigation.SettingsRoute
import java.net.URLDecoder

/**
 * Resolves flexible `agentx://...` in-app links so AI replies can turn ANY label text
 * (e.g. `[fun](agentx://settings/pets)` or `[open it](agentx://themes)`) into a safe jump
 * straight to the matching AgentX screen. Strictly allowlisted to in-app navigation only.
 */
internal object AppIntentRouter {

    sealed interface Target {
        data class Settings(val launch: SettingsLaunch) : Target
        data class Tab(val name: String) : Target
        data object Sandbox : Target
    }

    private val aliases = mapOf(
        "settings" to SettingsSection.MAIN,
        "setting" to SettingsSection.MAIN,
        "main" to SettingsSection.MAIN,
        "home" to SettingsSection.MAIN,
        "globalcontext" to SettingsSection.GLOBAL_CONTEXT,
        "context" to SettingsSection.GLOBAL_CONTEXT,
        "instructions" to SettingsSection.GLOBAL_CONTEXT,
        "memory" to SettingsSection.AGENT_MEMORY,
        "agentmemory" to SettingsSection.AGENT_MEMORY,
        "memories" to SettingsSection.AGENT_MEMORY,
        "history" to SettingsSection.AGENT_HISTORY,
        "savedchats" to SettingsSection.AGENT_HISTORY,
        "mode" to SettingsSection.AGENTX_MODE,
        "agentxmode" to SettingsSection.AGENTX_MODE,
        "queue" to SettingsSection.MESSAGE_QUEUE,
        "rules" to SettingsSection.AGY_RULES,
        "permissions" to SettingsSection.COMMANDS,
        "commands" to SettingsSection.COMMANDS,
        "approval" to SettingsSection.AGY_APPROVAL,
        "theme" to SettingsSection.THEMES,
        "themes" to SettingsSection.THEMES,
        "colors" to SettingsSection.THEMES,
        "darkmode" to SettingsSection.THEMES,
        "appearance" to SettingsSection.APPEARANCE,
        "wallpaper" to SettingsSection.CHAT_WALLPAPER,
        "font" to SettingsSection.CUSTOM_FONTS,
        "fonts" to SettingsSection.CUSTOM_FONTS,
        "textsize" to SettingsSection.TEXT_SIZE,
        "pet" to SettingsSection.PETS,
        "pets" to SettingsSection.PETS,
        "mypets" to SettingsSection.MY_PETS,
        "petstore" to SettingsSection.PET_STORE,
        "links" to SettingsSection.CHAT_LINKS,
        "chatlinks" to SettingsSection.CHAT_LINKS,
        "header" to SettingsSection.CHAT_HEADER,
        "sidebar" to SettingsSection.CHAT_SIDEBAR,
        "jump" to SettingsSection.CHAT_JUMP,
        "bottomnav" to SettingsSection.BOTTOM_NAVIGATION,
        "navigation" to SettingsSection.FLOATING_PILLS,
        "pills" to SettingsSection.FLOATING_PILLS,
        "readaloud" to SettingsSection.READ_ALOUD,
        "notifications" to SettingsSection.NOTIFICATIONS,
        "battery" to SettingsSection.BATTERY,
        "power" to SettingsSection.BATTERY,
        "language" to SettingsSection.LANGUAGE,
        "github" to SettingsSection.GITHUB,
        "gitlab" to SettingsSection.GITLAB,
        "backup" to SettingsSection.BACKUPS,
        "backups" to SettingsSection.BACKUPS,
        "checkpoints" to SettingsSection.PROJECT_CHECKPOINTS,
        "protection" to SettingsSection.DATA_PROTECTION,
        "mcp" to SettingsSection.MCP,
        "skills" to SettingsSection.SKILLS_PLUGINS,
        "plugins" to SettingsSection.AGY_PLUGINS,
        "slashcommands" to SettingsSection.SLASH_COMMANDS,
        "agents" to SettingsSection.AGENTS,
        "antigravity" to SettingsSection.ANTIGRAVITY,
        "agy" to SettingsSection.ANTIGRAVITY,
        "account" to SettingsSection.AGY_ACCOUNT,
        "accounts" to SettingsSection.AGY_ACCOUNTS,
        "provider" to SettingsSection.AGY_PROVIDER,
        "claude" to SettingsSection.CLAUDE,
        "opencode" to SettingsSection.OPENCODE,
        "codex" to SettingsSection.CODEX,
        "local" to SettingsSection.LOCAL,
        "dsh" to SettingsSection.DSH,
        "jarvis" to SettingsSection.JARVIS,
        "teams" to SettingsSection.TEAMS,
        "voice" to SettingsSection.AGY_VOICE,
        "update" to SettingsSection.UPDATES,
        "updates" to SettingsSection.UPDATES,
        "changelog" to SettingsSection.CHANGELOG,
        "whatsnew" to SettingsSection.CHANGELOG,
        "about" to SettingsSection.ABOUT_HELP,
        "help" to SettingsSection.ABOUT_HELP,
        "troubleshoot" to SettingsSection.TROUBLESHOOT,
        "diagnostics" to SettingsSection.DIAGNOSTICS,
        "logs" to SettingsSection.DEV_LOGS,
        "developer" to SettingsSection.DEVELOPER,
        "adb" to SettingsSection.ADB_CONNECT,
        "android" to SettingsSection.ANDROID_DEV,
        "automation" to SettingsSection.ANDROID_AUTOMATION,
        "ubuntu" to SettingsSection.UBUNTU_CHROOT,
        "chroot" to SettingsSection.UBUNTU_CHROOT,
        "pc" to SettingsSection.CONNECT_PC,
        "servers" to SettingsSection.SERVERS,
        "terminalsettings" to SettingsSection.TERMINAL,
        "extensions" to SettingsSection.EXTENSIONS,
        "stem" to SettingsSection.STEM_RENDERING
    )

    private val tabs = setOf("terminal", "browser", "files", "notes", "ide")

    private fun normalize(raw: String): String =
        raw.lowercase().replace(Regex("""[^a-z0-9]"""), "")

    fun resolve(rawUri: String): Target? {
        val trimmed = rawUri.trim()
        if (!trimmed.startsWith("agentx://", ignoreCase = true)) return null
        val decoded = runCatching { URLDecoder.decode(trimmed, "UTF-8") }.getOrDefault(trimmed)
        val body = decoded.substringAfter("://").substringBefore('#').substringBefore('?').trim('/')
        if (body.isEmpty()) return Target.Settings(SettingsLaunch(SettingsSection.MAIN))

        val parts = body.split('/').map { it.trim() }.filter { it.isNotEmpty() }
        val head = normalize(parts[0])

        // Local UI Sandbox tester: agentx://sandbox / agentx://demo
        if (head == "sandbox" || head == "demo" || head == "uisandbox" || head == "testui") {
            return Target.Sandbox
        }

        // Top-level tabs: agentx://tab/terminal or agentx://terminal
        if (head == "tab" && parts.size >= 2) {
            val tabName = normalize(parts[1])
            if (tabName in tabs) return Target.Tab(tabName)
            if (tabName == "settings") return Target.Settings(SettingsLaunch(SettingsSection.MAIN))
        }
        if (parts.size == 1 && head in tabs) return Target.Tab(head)

        // Agent subpages: agentx://settings/CLAUDE_PAGE/MCP or agentx://claude/mcp
        val routeParts = if (head == "settings" || head == "open" || head == "page") parts.drop(1) else parts
        if (routeParts.isEmpty()) return Target.Settings(SettingsLaunch(SettingsSection.MAIN))

        if (routeParts.size >= 2) {
            val parentKey = normalize(routeParts[0])
            val subKey = routeParts[1].uppercase().replace('-', '_')
            val parentSection = when (parentKey) {
                "claude", "claudepage" -> SettingsSection.CLAUDE_PAGE
                "codex", "codexpage" -> SettingsSection.CODEX_PAGE
                "opencode", "opencodepage" -> SettingsSection.OPENCODE_PAGE
                "dsh", "dshpage" -> SettingsSection.DSH_PAGE
                "pet", "petedit" -> SettingsSection.PET_EDIT
                else -> null
            }
            if (parentSection != null) {
                val pageArg = if (parentSection == SettingsSection.PET_EDIT) routeParts[1] else subKey
                SettingsRoute.fromSearch(parentSection, pageArg)?.let {
                    return Target.Settings(SettingsLaunch(it))
                }
            }
        }

        // Exact enum / alias / fuzzy title match against all SettingsSection pages
        val query = normalize(routeParts.joinToString(""))
        val section = resolveSection(query) ?: return null
        return Target.Settings(SettingsLaunch(section))
    }

    private fun resolveSection(norm: String): SettingsSection? {
        if (norm.isEmpty()) return SettingsSection.MAIN
        // 1) Exact enum name (ignoring underscores/case)
        SettingsSection.entries.firstOrNull { normalize(it.name) == norm }?.let { return it }
        // 2) Friendly alias
        aliases[norm]?.let { return it }
        // 3) Exact localized title match
        SettingsSection.entries.firstOrNull {
            runCatching { normalize(it.title) == norm }.getOrDefault(false)
        }?.let { return it }
        // 4) Substring match on enum name or localized title (must be >= 3 chars to avoid noise)
        if (norm.length >= 3) {
            SettingsSection.entries.firstOrNull { normalize(it.name).contains(norm) }?.let { return it }
            SettingsSection.entries.firstOrNull {
                runCatching { normalize(it.title).contains(norm) }.getOrDefault(false)
            }?.let { return it }
        }
        return null
    }
}
