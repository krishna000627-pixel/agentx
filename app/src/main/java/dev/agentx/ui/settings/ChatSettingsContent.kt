package dev.agentx.ui.settings

import dev.agentx.data.daemon.IdeDaemonManager
import dev.agentx.data.debug.DeveloperOptions
import dev.agentx.data.jarvis.JarvisPreferences
import dev.agentx.data.local.LocalServerManager
import dev.agentx.data.local.chroot.ChrootManager
import dev.agentx.data.preferences.AuthPreferences
import dev.agentx.i18n.L
import dev.agentx.theme.AppFontScale
import dev.agentx.ui.agents.AgentStatusEntry
import dev.agentx.ui.chat.ChatViewModel
import dev.agentx.ui.settings.agents.AgentDestination
import dev.agentx.ui.settings.components.*
import dev.agentx.ui.settings.chat.*
import dev.agentx.ui.settings.home.SettingsHome
import dev.agentx.ui.settings.terminal.*
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.collect
import dev.agentx.ui.settings.appearance.*
import androidx.compose.runtime.*
import dev.agentx.ui.settings.SettingsSection.*
import dev.agentx.ui.settings.navigation.SettingsAvailability
import dev.agentx.ui.settings.navigation.SettingsLaunch
import dev.agentx.ui.settings.navigation.SettingsRoute
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/**
 * Feature bindings for the window-owned Settings presentation. Only this boundary and its
 * feature bindings translate ChatViewModel into the legacy pages' inputs. Remove each branch
 * as its feature migrates. The host itself has no dependency on chat or an agent backend.
 */
@Composable
internal fun ChatSettingsContent(
    vm: ChatViewModel,
    floating: Boolean,
    serverDrafts: MutableMap<Long, dev.agentx.ui.settings.connections.ServerDraft>,
    teamRules: MutableMap<Long, dev.agentx.ui.teams.TeamRuleDraft>,
    terminalDrafts: MutableMap<Long, TerminalDraft>,
    windowVisible: Boolean,
    launch: SettingsLaunch?,
    agentStatuses: List<AgentStatusEntry>,
    localInstalled: Boolean?,
    chatFontScale: Float,
    onInstallLocalTools: () -> Unit,
    onOpenTerminal: () -> Unit,
    onOpenTeams: (() -> Unit)?,
    onOpenNetworkInspector: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val pc = dev.agentx.data.pc.PcConnect
    val activePc = pc.activeId.homeValue()
    val installed = localInstalled ?: if (LocalSettingsReady.current)
        vm.isLocalToolsInstalled.collectAsState(initial = null).value else null
    val access = SettingsAvailability(
        analyticsAvailable = remember(context) { dev.agentx.data.analytics.AndroidAnalytics.available(context) },
        pcActive = pc.enabled.homeValue() && activePc != null && pc.pcs.homeValue().any { it.id == activePc },
        agents = vm.enabledAgents.homeValue(),
        developer = DeveloperOptions.enabled,
        remote = AuthPreferences.currentRemoteMode,
        localInstalled = installed,
        jarvisEnabled = JarvisPreferences.enabled.state.homeValue(),
        voiceAssistant = JarvisPreferences.voiceAssistant.state.homeValue()
    )
    val settingsScope = rememberCoroutineScope()
    val pets = remember(vm) { PetPreferences(vm.authPreferences, settingsScope) }
    val terminal = remember(vm) { TerminalSettingsState() }
    if (windowVisible && LocalSettingsPresented.current) LaunchedEffect(vm) {
        vm.authPreferences.terminalDestination.collect { terminal.destination = it }
    }
    val jarvisChecks = remember { mutableStateMapOf<dev.agentx.domain.model.AgentKind, Boolean>() }
    var reaPresetVisit by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<Long?>(null) }
    SettingsScreen(launch, access, {
        val servers = vm.mcpServers.homeValue()
        remember(servers) { servers.map { it.name } }
    }, vm.authPreferences.petSettingsJson, windowVisible, onDismiss, serverDrafts, terminalDrafts, teamRules) { visit, nav ->
        SideEffect { teamRules.keys.removeAll { !nav.contains(it) } }
        val route = visit.route
        SideEffect { serverDrafts.keys.removeAll { !nav.contains(it) } }
        SideEffect { terminalDrafts.keys.removeAll { !nav.contains(it) } }
        val bg = dev.agentx.ui.settings.components.settingsCardColor()
        val border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
        val section = route.section
        val groups = { nav.openPrerequisite(REA_GROUPS) }
        val adb = { nav.open(ADB_CONNECT) }
        val plugins = { nav.open(WEBVIEW_EXTENSIONS) }
        SettingsDestination(route, vm.authPreferences, access.remote, reaPresetVisit == visit.id, agentStatuses, nav::openPrerequisite) { destination, chroot ->
            when (destination) {
                TERMUX_ONLY -> if (section == BACKUPS && access.allows(UBUNTU_BACKUP)) {
                    UbuntuBackupLink { nav.open(UBUNTU_BACKUP) }
                } else dev.agentx.ui.settings.chroot.TermuxOnlyNotice(
                    section.title, note = if (section == BACKUPS) L.settings.dialog.theUbuntuChrootHasItsOwn else null
                ) { nav.open(SERVERS) }
                MAIN -> SettingsHome(access, nav::open)
                ANALYTICS -> PrivacyAnalyticsPage()
                DATA_RECOVERY -> DataRecovery(access, nav::open)
                AGENTS, CONNECTIONS, DEVICE_TOOLS, EXTENSIONS, AGENT_TOOLS,
                CHAT_NAVIGATION, HOME_SCREEN, FLOATING_PILLS ->
                    dev.agentx.ui.settings.home.SettingsDirectory(section, access, nav::open) {
                        if (section == CONNECTIONS) dev.agentx.ui.settings.connections.RuntimeSummary(vm.isBridgeOnline.homeValue(), vm.isServerOnline.homeValue())
                        else if (section == CHAT_NAVIGATION) ChatLayoutKey(
                            vm.authPreferences, vm.chatHeaderItems.homeValue(), floating, vm.isDevModeEnabled.homeValue(),
                            vm.floatingSwitcherHandleIcon.homeValue(), vm.floatingSwitcherOrientation.homeValue()
                        )
                        else if (section == FLOATING_PILLS) PillLayoutKey(
                            vm.authPreferences, vm.floatingSwitcherHandleIcon.homeValue(),
                            vm.floatingSwitcherItems.homeValue(), vm.floatingSwitcherOrientation.homeValue()
                        )
                    }
                BATTERY -> BatteryPage(nav::open)
                NOTIFICATIONS -> dev.agentx.ui.settings.notifications.NotificationsPage(nav::open)
                LANGUAGE, LANGUAGE_STORE, LANGUAGE_CREATE -> LanguageScreen(section, nav::open) { nav.open(SettingsRoute.LanguageTexts(it)) }
                LANGUAGE_TEXTS -> dev.agentx.ui.settings.language.LanguageTextsScreen((route as SettingsRoute.LanguageTexts).id,
                    onGone = { nav.missingEntity(visit.id) }) {
                    nav.open(SettingsRoute.LanguageTexts(it))
                }
                PETS, MY_PETS, PET_ADD, PET_BEHAVIOR, PET_OUTSIDE, PET_POWER, PET_STORE, PET_EDIT ->
                    PetDestination(pets, route, nav::open, { nav.open(SettingsRoute.Pet(it)) }, nav::done,
                        { if (nav.visit.id == visit.id && !nav.searchOpen) nav.back() },
                        { nav.missingEntity(visit.id) })
                THEMES -> ThemesPage(vm.themeMode.homeValue(), vm::setThemeMode)
                APPEARANCE -> AppearancePage(nav::open)
                CHAT_WALLPAPER -> ChatWallpaperPage()
                GLASS_MOTION -> GlassMotionPage()
                UI_SANDBOX -> UiSandboxSettingsPage(
                    onOpenSandbox = {
                        dev.agentx.data.preferences.UiSandboxSetting.requestOpen()
                        nav.done()
                    },
                    onOpenOfflinePreview = {
                        dev.agentx.data.preferences.UiSandboxSetting.requestPreview()
                        nav.done()
                    }
                )
                CUSTOM_FONTS -> CustomFontsPage(vm.authPreferences, chatFontScale, nav.caller(visit.id) in setOf(TERMINAL, TERMINAL_TEXT))
                TEXT_SIZE -> TextSizePage(
                    vm.chatFontScale.collectAsState(initial = chatFontScale).value, vm::setChatFontScale, nav.caller(visit.id) == CHAT_NAVIGATION
                ) { scale ->
                    vm.setAppFontScale(scale)
                    AppFontScale.restart(context)
                }
                READ_ALOUD -> dev.agentx.ui.settings.speech.ReadAloudSettings()
                CHAT_JUMP -> FloatingChatControlsPage { nav.back() }
                MESSAGE_DETAILS -> MessageDetailsPage(vm.showMessageStats.homeValue(), vm::setShowMessageStats, chatFontScale)
                AGENT_STEPS -> AgentStepsPage(vm.groupAgentSteps.homeValue(), vm::setGroupAgentSteps,
                    vm.groupStepsMin.homeValue(), vm::setGroupStepsMin, chatFontScale)
                CHAT_LINKS -> LinkSettings(vm.authPreferences)
                AGENT_PICKER -> AgentPickerPage()
                CHAT_HEADER -> ChatHeaderPage(vm.chatHeaderItems.homeValue(), vm::setChatHeaderItems, floating, vm.isDevModeEnabled.homeValue())
                CHAT_SIDEBAR -> ChatSidebarPage()
                BOTTOM_NAVIGATION -> BottomNavigationPage(vm.authPreferences)
                PILL_HANDLE, PILL_PAGES, PILL_OVERVIEW, PILL_POSITION -> FloatingPillsSubScreen(
                    section = section, open = nav::open, prefs = vm.authPreferences,
                    floatingSwitcherOrientation = vm.floatingSwitcherOrientation.homeValue(),
                    floatingSwitcherItems = vm.floatingSwitcherItems.homeValue(),
                    floatingSwitcherAutoCollapseSec = vm.floatingSwitcherAutoCollapseSec.homeValue(),
                    floatingSwitcherHandleIcon = vm.floatingSwitcherHandleIcon.homeValue(),
                    onSetFloatingSwitcherOrientation = vm::setFloatingSwitcherOrientation,
                    onSetFloatingSwitcherHandleIcon = vm::setFloatingSwitcherHandleIcon,
                    onSetFloatingSwitcherItems = vm::setFloatingSwitcherItems,
                    onSetFloatingSwitcherAutoCollapseSec = vm::setFloatingSwitcherAutoCollapseSec,
                    onResetFloatingSwitcherPosition = vm::resetFloatingSwitcherPosition
                )
                APP_RESET -> dev.agentx.ui.settings.connections.ResetPage()
                SERVERS, SERVER_ADDRESSES, SERVER_SSH, SERVER_CONTROL, SERVER_FORWARDS, SERVER_SECURITY, SERVER_PATHS ->
                    dev.agentx.ui.settings.connections.ServerPage(vm, nav, visit, onInstallLocalTools)
                UBUNTU_CHROOT, UBUNTU_SESSION, UBUNTU_STORAGE, UBUNTU_NETWORK, UBUNTU_PACKAGES, UBUNTU_BACKUP, UBUNTU_MAINTENANCE -> dev.agentx.ui.settings.chroot.ChrootManageScreen(
                    section = section,
                    open = { page, path -> nav.open(SettingsRoute.Ubuntu(path, page)) },
                    link = nav::open,
                    path = (route as SettingsRoute.Ubuntu).path,
                    onOpenTerminal = onOpenTerminal,
                    onDeleted = { if (nav.visit.id == visit.id) nav.open(SERVERS) }
                )
                CONNECT_PC -> dev.agentx.ui.pc.ConnectPcScreen(onTerminal = onOpenTerminal)
                WEBVIEW_EXTENSIONS, PLUGIN_REPOSITORIES, PLUGIN_AUTHORS, SLASH_COMMANDS,
                MCP, AGY_MCP_CATALOG, SKILLS_PLUGINS, AGY_PLUGINS -> ExtensionDestination(vm, nav, section)
                PROJECT_CHECKPOINTS -> dev.agentx.ui.checkpoint.ProjectCheckpointsScreen()
                TERMINAL, TERMINAL_TEXT, TERMINAL_STARTUP, TERMINAL_SESSIONS, TERMINAL_KEYBOARD, TERMINAL_KEYS,
                TERMINAL_CONNECTION, TERMINAL_GESTURES -> TerminalPage(
                    section, remember(visit.id) { terminalDrafts.getOrPut(visit.id) { TerminalDraft() } },
                    vm.authPreferences, terminal, installed, vm.viewModelScope, vm::setUseSshTerminal, nav::open
                ) { if (nav.visit.id == visit.id && !nav.searchOpen) onOpenTerminal() }
                TERMINAL_LINUX -> LinuxIntegrations(chroot, nav::open)
                TERMUX_SUPPORT -> TermuxSupport(nav::open)
                TERMUX_API -> TermuxApiPage(terminal, nav::open)
                BACKUPS -> when {
                    access.allows(BACKUPS) && dev.agentx.data.local.LocalEnvironmentManager.isTermuxInstalled(context) -> BackupsSubScreen({ nav.open(SERVERS) }) { LocalServerManager.stopServer() }
                    access.localInstalled == null && !access.remote && !access.pcActive -> LegacySettingsBody { androidx.compose.material3.Text(L.common.loading) }
                    else -> BackupUnavailable { nav.open(SERVERS) }
                }
                DATA_PROTECTION -> DataProtectionSubScreen()
                DIAGNOSTICS -> DiagnosticsSubScreen(
                    isFloatingDiagnosticsEnabled = vm.isFloatingDiagnosticsEnabled.homeValue(),
                    onToggleFloatingDiagnostics = vm::setFloatingDiagnosticsEnabled,
                    isNetworkInspectorEnabled = vm.isNetworkInspectorEnabled.homeValue(),
                    isFloatingNetworkInspectorEnabled = vm.isFloatingNetworkInspectorEnabled.homeValue(),
                    onToggleFloatingNetworkInspector = vm::setFloatingNetworkInspectorEnabled,
                    onOpenNetworkInspector = onOpenNetworkInspector
                )
                AGENT_SELECTION, GLOBAL_CONTEXT, AGENTX_MODE, ENVIRONMENT, AGENT_MEMORY, MEMORY_LIST, AGENT_HISTORY,
                EGM, EGM_SETUP, EGM_REVIEW, EGM_REPORTS, EGM_INSTRUCTIONS,
                ANTIGRAVITY, AGY_CLI, AGY_ACCOUNT, AGY_ACCOUNTS, AGY_PROVIDER, AGY_PRIVACY, AGY_VOICE, AGY_CLOUD,
                COMMANDS, AGY_RULES, AGY_PROJECTS, AGY_APPROVAL, LOCAL, LOCAL_RUNTIME, LOCAL_MODELS, LOCAL_DEFAULTS,
                CLAUDE, OPENCODE, CODEX, DSH, CLAUDE_PAGE, OPENCODE_PAGE, CODEX_PAGE, DSH_PAGE ->
                    AgentDestination(vm, visit, nav, agentStatuses)
                MESSAGE_QUEUE -> MessageQueueSettings(vm.messageQueue)
                STEM_RENDERING, STEM_BUNDLE, STEM_INSTRUCTIONS -> StemRenderingScreen(section, nav::open)
                TEAMS, TEAMS_HISTORY, TEAMS_FRESH, TEAMS_NOTIFICATIONS,
                TEAMS_BUDGET, TEAMS_KNOWLEDGE, TEAMS_RULE, TEAMS_CARRY ->
                    dev.agentx.ui.teams.TeamsSettingsContent(vm, visit, nav, onOpenTeams)
                JARVIS, JARVIS_AGENT, JARVIS_PERSONALITY, JARVIS_SETUP,
                JARVIS_WAKE, JARVIS_LISTEN, JARVIS_VOICE, JARVIS_TASKS,
                JARVIS_APPROVALS, JARVIS_SCREEN, JARVIS_CHAT, JARVIS_SEND,
                JARVIS_FOLLOW_UP, JARVIS_INTERRUPTIONS, JARVIS_RECOGNITION, JARVIS_SHORTCUTS,
                JARVIS_ENGINE, JARVIS_DELIVERY, JARVIS_RESULTS, JARVIS_ANNOUNCEMENTS,
                JARVIS_COMMAND_CENTER, JARVIS_CONVERSATION, JARVIS_OUTSIDE, JARVIS_AVATAR,
                JARVIS_VISIBILITY, JARVIS_CONTEXT, JARVIS_FRESH ->
                    dev.agentx.ui.jarvis.JarvisSettingsScreen(section, agentStatuses, jarvisChecks, nav::open)
                HOME_TERMINAL -> LegacyCardColumn { LauncherSettings(vm.authPreferences) }
                HOME_WIDGETS, HOME_LOOK, HOME_CHATS, HOME_MENU, HOME_SCRIPTS, HOME_SECURITY ->
                    LegacyCardColumn { dev.agentx.ui.homescreen.HomeScreenSettingsCard(section, nav::open) }
                FILE_PICKER -> LegacyCardColumn { dev.agentx.ui.files.FilePickerSettingsCard() }
                UTILITIES -> Unit // Empty compatibility ID, excluded by SettingsAvailability.
                GITHUB, GITHUB_ACCOUNT, GITHUB_IDENTITY, GITHUB_REPOS -> GitHubScreen(
                    section, nav::open, fromOverview = nav.caller(visit.id) == GITHUB
                ) { project ->
                    if (nav.visit.id != visit.id || nav.searchOpen) return@GitHubScreen
                    IdeDaemonManager.setActiveProject(project)
                    vm.onProjectChanged(project.path)
                    nav.done()
                }
                GITLAB, GITLAB_ACCOUNT, GITLAB_IDENTITY, GITLAB_REPOS -> GitLabScreen(
                    section, nav::open, fromOverview = nav.caller(visit.id) == GITLAB
                ) { project ->
                    if (nav.visit.id != visit.id || nav.searchOpen) return@GitLabScreen
                    IdeDaemonManager.setActiveProject(project)
                    vm.onProjectChanged(project.path)
                    nav.done()
                }
                ADB_CONNECT -> AdbConnectScreen(bg, border)
                ANDROID_AUTOMATION -> AndroidAutomationScreen(bg, border, adb) { SetupAgents(access, nav::open) }
                NETWORK_INTERCEPTOR -> NetcapSettingsScreen(bg, border)
                REA -> ReaScreen(bg, border, onOpenTerminalSetup = { nav.open(TERMINAL) },
                    agentLinks = {
                        SetupAgents(access) { target ->
                            val from = nav.visit.id
                            nav.open(target)
                            if (nav.current == target && nav.visit.id > from) reaPresetVisit = nav.visit.id
                        }
                    }, onOpenGroups = groups, onOpenAdbConnect = adb, onOpenPlugins = plugins)
                ANDROID_DEV -> AndroidDevScreen(bg, border, onOpenTerminalSetup = { nav.open(TERMINAL) }, onOpenAdbConnect = adb, onOpenPlugins = plugins)
                REA_GROUPS -> ReaGroupsScreen(bg, border, onOpenRea = { nav.open(REA) },
                    editing = (route as? SettingsRoute.ReaGroup)?.id,
                    onOpenGroup = { nav.open(SettingsRoute.ReaGroup(it)) },
                    onMissingGroup = { if (nav.visit.id == visit.id) nav.back() })
                ABOUT_HELP -> AboutHelp(access.allows(DONATE), nav::open)
                ABOUT -> AppInformation()
                CHANGELOG -> ChangelogScreen()
                UPDATES -> UpdateSettingsScreen(agentsFirst = nav.caller(visit.id) == AGENTS)
                DEVELOPER -> DeveloperOptionsScreen(
                    onNavigate = nav::open,
                    onTurnedOff = { nav.open(MAIN) },
                    onCloseSettings = nav::done
                )
                DEV_LOGS -> DeveloperLogScreen()
                DEV_RUNTIME -> DeveloperRuntimeScreen()
                TROUBLESHOOT -> TroubleshootScreen(nav::open)
                DONATE -> dev.agentx.ui.donate.DonatePage()
            }
        }
    }
}

/** Pages with their own inset-aware list draw edge to edge. Keep other legacy forms below the measured bar. */
@Composable
private fun SettingsDestination(
    route: SettingsRoute,
    prefs: AuthPreferences,
    remote: Boolean,
    openReaPreset: Boolean,
    statuses: List<AgentStatusEntry>,
    openSetup: (SettingsSection) -> Unit,
    render: @Composable (SettingsSection, Boolean) -> Unit
) {
    val section = route.section
    val needsRuntime = !remote && dev.agentx.BuildConfig.HAS_CHROOT &&
        (section == TERMINAL_LINUX || section.termuxOnly)
    // Application startup initializes the runtime selection. It is already available
    // during the slide, including on a restored visit with a saved scroll offset.
    val chroot = needsRuntime && prefs.isChrootModeSync() && ChrootManager.activePath.homeValue() != null &&
        ChrootManager.activeInstallNow() != null
    val target = if (section.termuxOnly && chroot) TERMUX_ONLY else section
    CompositionLocalProvider(
        LocalReaPreset provides openReaPreset,
        LocalToolStatuses provides statuses,
        LocalToolSetup provides openSetup
    ) {
        when (target) {
            SERVER_ADDRESSES, SERVER_SSH, SERVER_CONTROL, SERVER_FORWARDS, SERVER_SECURITY, SERVER_PATHS, UBUNTU_SESSION, UBUNTU_STORAGE, UBUNTU_NETWORK, UBUNTU_PACKAGES, UBUNTU_BACKUP, UBUNTU_MAINTENANCE, GITHUB_ACCOUNT, GITHUB_IDENTITY, GITHUB_REPOS, GITLAB_ACCOUNT, GITLAB_IDENTITY, GITLAB_REPOS, APP_RESET, CONNECT_PC, UBUNTU_CHROOT, GITHUB, GITLAB,
            TERMUX_ONLY, MAIN, AGENTS, CONNECTIONS, DEVICE_TOOLS, EXTENSIONS, AGENT_TOOLS, ANALYTICS, DATA_RECOVERY, ABOUT_HELP, BATTERY, NOTIFICATIONS,
            READ_ALOUD, MESSAGE_DETAILS, AGENT_STEPS, CHAT_LINKS, AGENT_PICKER, CHAT_HEADER, CHAT_SIDEBAR, CHAT_JUMP,
            BOTTOM_NAVIGATION, PILL_HANDLE, PILL_PAGES, PILL_OVERVIEW, PILL_POSITION,
            LANGUAGE_STORE, LANGUAGE_CREATE,
            HOME_WIDGETS, HOME_LOOK, HOME_CHATS, HOME_MENU, HOME_SCRIPTS, HOME_TERMINAL, HOME_SECURITY,
            MESSAGE_QUEUE, STEM_RENDERING, STEM_BUNDLE, STEM_INSTRUCTIONS, CHAT_NAVIGATION, THEMES, TEXT_SIZE, GLASS_MOTION, UI_SANDBOX, CHAT_WALLPAPER, CUSTOM_FONTS, APPEARANCE, FLOATING_PILLS, TERMUX_SUPPORT, TERMUX_API, TERMINAL,
            TERMINAL_TEXT, TERMINAL_STARTUP, TERMINAL_SESSIONS, TERMINAL_KEYBOARD, TERMINAL_KEYS,
            TERMINAL_CONNECTION, TERMINAL_GESTURES, TERMINAL_LINUX,
            LANGUAGE, LANGUAGE_TEXTS, PETS, MY_PETS, PET_ADD, PET_BEHAVIOR, PET_OUTSIDE, PET_POWER, PET_EDIT, PET_STORE, REA, REA_GROUPS, ANDROID_DEV, ANDROID_AUTOMATION, NETWORK_INTERCEPTOR, ADB_CONNECT, SERVERS, OPENCODE_PAGE,
            JARVIS, JARVIS_AGENT, JARVIS_PERSONALITY, JARVIS_SETUP,
            JARVIS_WAKE, JARVIS_LISTEN, JARVIS_VOICE, JARVIS_TASKS,
            JARVIS_APPROVALS, JARVIS_SCREEN, JARVIS_CHAT, JARVIS_SEND,
            JARVIS_FOLLOW_UP, JARVIS_INTERRUPTIONS, JARVIS_RECOGNITION, JARVIS_SHORTCUTS,
            JARVIS_ENGINE, JARVIS_DELIVERY, JARVIS_RESULTS, JARVIS_ANNOUNCEMENTS,
            JARVIS_COMMAND_CENTER, JARVIS_CONVERSATION, JARVIS_OUTSIDE, JARVIS_AVATAR,
            JARVIS_VISIBILITY, JARVIS_CONTEXT, JARVIS_FRESH, TEAMS,
            TEAMS_HISTORY, TEAMS_FRESH, TEAMS_NOTIFICATIONS, TEAMS_BUDGET,
            TEAMS_KNOWLEDGE, TEAMS_RULE, TEAMS_CARRY,
            AGENT_SELECTION, GLOBAL_CONTEXT, AGENTX_MODE, ENVIRONMENT, AGENT_MEMORY, MEMORY_LIST, AGENT_HISTORY,
            EGM, EGM_SETUP, EGM_REVIEW, EGM_REPORTS, EGM_INSTRUCTIONS,
            LOCAL, LOCAL_RUNTIME, LOCAL_MODELS, LOCAL_DEFAULTS, AGY_ACCOUNT, AGY_ACCOUNTS, AGY_PROVIDER, AGY_PRIVACY,
            AGY_RULES, AGY_PROJECTS, AGY_APPROVAL,
            ANTIGRAVITY, CLAUDE, CODEX, DSH, OPENCODE, AGY_CLI, AGY_VOICE, AGY_CLOUD, HOME_SCREEN,
            WEBVIEW_EXTENSIONS, PLUGIN_REPOSITORIES, PLUGIN_AUTHORS, MCP, AGY_MCP_CATALOG, SKILLS_PLUGINS, AGY_PLUGINS,
            UPDATES, DONATE, DEVELOPER, DEV_RUNTIME, DEV_LOGS, PROJECT_CHECKPOINTS, CHANGELOG,
            SLASH_COMMANDS, FILE_PICKER, BACKUPS, DATA_PROTECTION, COMMANDS, DIAGNOSTICS, ABOUT -> render(target, chroot)
            CLAUDE_PAGE, CODEX_PAGE, DSH_PAGE -> render(target, chroot)
            else -> LegacySettingsBody { render(target, chroot) }
        }
    }
}

@Composable
private fun LegacyCardColumn(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().settingsScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content
    )
}
