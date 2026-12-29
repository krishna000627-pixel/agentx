# Kotlin source map

[Guide](README.md) · [Feature owners](SCOPE.md) · [Settings](SETTINGS.md)

Planning snapshot of 966 Kotlin source files across 171 source directories under the six application and library src trees, including tests. Generated build outputs, external sources, Java, Gradle scripts, Go and VS Code are outside this list. Wire generates types from the separate proto tree. Paths link to the pre-move sources. Record moves in PROGRESS.

Markers are lexical cues for inspection, including fully qualified references. They can match comments and miss indirect dependencies. An unmarked file still needs import and caller review. JVM APIs are usually reusable in a JVM module even when unavailable in commonMain.

| Code | Look for |
|---|---|
| A | Android packages or selected Android Jetpack integrations |
| V | Platform view, canvas, context or activity ownership |
| J | Java or javax dependency |
| C | Compose code |
| G | Generated build configuration, resources or indexes |
| W | WebView or interactive block host |
| S | Settings search call site |

### app/src/androidTest/java/dev/agentx/theme

[EtaMigrationTest](../../app/src/androidTest/java/dev/agentx/theme/EtaMigrationTest.kt) `AJ`

### app/src/androidTest/java/dev/agentx/ui/agents

[AccountsUiTest](../../app/src/androidTest/java/dev/agentx/ui/agents/AccountsUiTest.kt) `C`

### app/src/androidTest/java/dev/agentx/ui/chat

[ChatComparisonTest](../../app/src/androidTest/java/dev/agentx/ui/chat/ChatComparisonTest.kt) `AVJC`

### app/src/androidTest/java/dev/agentx/ui/components

[ChatMenuResizeTest](../../app/src/androidTest/java/dev/agentx/ui/components/ChatMenuResizeTest.kt) `C` · [ChatMenuTest](../../app/src/androidTest/java/dev/agentx/ui/components/ChatMenuTest.kt) `C` · [ChatPickerSheetTest](../../app/src/androidTest/java/dev/agentx/ui/components/ChatPickerSheetTest.kt) `C` · [ComposerOverlayTest](../../app/src/androidTest/java/dev/agentx/ui/components/ComposerOverlayTest.kt) `C` · [ModelPickerDropdownTest](../../app/src/androidTest/java/dev/agentx/ui/components/ModelPickerDropdownTest.kt) `C` · [NewChatAgentPickerTest](../../app/src/androidTest/java/dev/agentx/ui/components/NewChatAgentPickerTest.kt) `C` · [ReplyControlsUiTest](../../app/src/androidTest/java/dev/agentx/ui/components/ReplyControlsUiTest.kt) `C`

### app/src/androidTest/java/dev/agentx/ui/drawer

[HistoryOverlayTest](../../app/src/androidTest/java/dev/agentx/ui/drawer/HistoryOverlayTest.kt) `JC` · [TeamChatListTest](../../app/src/androidTest/java/dev/agentx/ui/drawer/TeamChatListTest.kt) `AJ`

### app/src/androidTest/java/dev/agentx/ui/main

[MainScreenTest](../../app/src/androidTest/java/dev/agentx/ui/main/MainScreenTest.kt) `AC`

### app/src/main/java/dev/agentx

[AntiGemApplication](../../app/src/main/java/dev/agentx/AntiGemApplication.kt) `ACGW` · [InterceptorActivity](../../app/src/main/java/dev/agentx/InterceptorActivity.kt) `AC` · [MainActivity](../../app/src/main/java/dev/agentx/MainActivity.kt) `AVJCGW` · [Navigation](../../app/src/main/java/dev/agentx/Navigation.kt) `C` · [NavigationKeys](../../app/src/main/java/dev/agentx/NavigationKeys.kt) · [SafeActivity](../../app/src/main/java/dev/agentx/SafeActivity.kt) `A` · [TerminalActivity](../../app/src/main/java/dev/agentx/TerminalActivity.kt) `ACG`

### app/src/main/java/dev/agentx/app

[TermuxOpenActivity](../../app/src/main/java/dev/agentx/app/TermuxOpenActivity.kt) · [TermuxOpenReceiver](../../app/src/main/java/dev/agentx/app/TermuxOpenReceiver.kt) `A` · [TermuxService](../../app/src/main/java/dev/agentx/app/TermuxService.kt) · [TermuxSystemReceiver](../../app/src/main/java/dev/agentx/app/TermuxSystemReceiver.kt)

### app/src/main/java/dev/agentx/crash

[CrashActivity](../../app/src/main/java/dev/agentx/crash/CrashActivity.kt) `AJCG` · [CrashBreadcrumbs](../../app/src/main/java/dev/agentx/crash/CrashBreadcrumbs.kt) `AJ` · [CrashBuddy](../../app/src/main/java/dev/agentx/crash/CrashBuddy.kt) `C` · [CrashHandler](../../app/src/main/java/dev/agentx/crash/CrashHandler.kt) `AJGW` · [CrashReportScrubber](../../app/src/main/java/dev/agentx/crash/CrashReportScrubber.kt) `A` · [ForegroundServiceCrash](../../app/src/main/java/dev/agentx/crash/ForegroundServiceCrash.kt) `A`

### app/src/main/java/dev/agentx/data

[DataRepository](../../app/src/main/java/dev/agentx/data/DataRepository.kt)

### app/src/main/java/dev/agentx/data/adb

[AdbConnectManager](../../app/src/main/java/dev/agentx/data/adb/AdbConnectManager.kt) `AJG` · [AdbPairingService](../../app/src/main/java/dev/agentx/data/adb/AdbPairingService.kt) `A` · [DeviceAccess](../../app/src/main/java/dev/agentx/data/adb/DeviceAccess.kt) `AJ` · [DeviceShellService](../../app/src/main/java/dev/agentx/data/adb/DeviceShellService.kt) `AJ` · [RootShell](../../app/src/main/java/dev/agentx/data/adb/RootShell.kt) `AJ` · [ShizukuShell](../../app/src/main/java/dev/agentx/data/adb/ShizukuShell.kt) `AJG`

### app/src/main/java/dev/agentx/data/admin

[AntiGemDeviceAdminReceiver](../../app/src/main/java/dev/agentx/data/admin/AntiGemDeviceAdminReceiver.kt) `A`

### app/src/main/java/dev/agentx/data/agent

[AgentChatBackend](../../app/src/main/java/dev/agentx/data/agent/AgentChatBackend.kt) · [AgentPreferences](../../app/src/main/java/dev/agentx/data/agent/AgentPreferences.kt) `A` · [AgentTeamLinks](../../app/src/main/java/dev/agentx/data/agent/AgentTeamLinks.kt) · [ChatCompletionMonitor](../../app/src/main/java/dev/agentx/data/agent/ChatCompletionMonitor.kt) `A` · [ChatSessionStore](../../app/src/main/java/dev/agentx/data/agent/ChatSessionStore.kt) · [HiddenChats](../../app/src/main/java/dev/agentx/data/agent/HiddenChats.kt)

### app/src/main/java/dev/agentx/data/agent/agy

[AgyChatBackend](../../app/src/main/java/dev/agentx/data/agent/agy/AgyChatBackend.kt) `AVJ` · [AgyCloud](../../app/src/main/java/dev/agentx/data/agent/agy/AgyCloud.kt) `AJ` · [AgyMcpManager](../../app/src/main/java/dev/agentx/data/agent/agy/AgyMcpManager.kt) `AVJG` · [AgyPluginsManager](../../app/src/main/java/dev/agentx/data/agent/agy/AgyPluginsManager.kt) `AVJ` · [AgySecuritySettingsManager](../../app/src/main/java/dev/agentx/data/agent/agy/AgySecuritySettingsManager.kt) `AVJ` · [AgyWebAccess](../../app/src/main/java/dev/agentx/data/agent/agy/AgyWebAccess.kt) `J` · [CloudPreviewServer](../../app/src/main/java/dev/agentx/data/agent/agy/CloudPreviewServer.kt) `AJ`

### app/src/main/java/dev/agentx/data/agent/claude

[ClaudeAccountManager](../../app/src/main/java/dev/agentx/data/agent/claude/ClaudeAccountManager.kt) · [ClaudeBridgeClient](../../app/src/main/java/dev/agentx/data/agent/claude/ClaudeBridgeClient.kt) `J` · [ClaudeChatBackend](../../app/src/main/java/dev/agentx/data/agent/claude/ClaudeChatBackend.kt) `AJ` · [ClaudeConfigManager](../../app/src/main/java/dev/agentx/data/agent/claude/ClaudeConfigManager.kt) · [ClaudePreferences](../../app/src/main/java/dev/agentx/data/agent/claude/ClaudePreferences.kt) `A` · [ClaudeProtocol](../../app/src/main/java/dev/agentx/data/agent/claude/ClaudeProtocol.kt) · [ClaudeQuotaGroups](../../app/src/main/java/dev/agentx/data/agent/claude/ClaudeQuotaGroups.kt) `J` · [ClaudeStatus](../../app/src/main/java/dev/agentx/data/agent/claude/ClaudeStatus.kt) `C` · [ClaudeTranscript](../../app/src/main/java/dev/agentx/data/agent/claude/ClaudeTranscript.kt) `J` · [ClaudeVoiceTranscriber](../../app/src/main/java/dev/agentx/data/agent/claude/ClaudeVoiceTranscriber.kt) `AJ`

### app/src/main/java/dev/agentx/data/agent/codex

[CodexBridgeClient](../../app/src/main/java/dev/agentx/data/agent/codex/CodexBridgeClient.kt) `J` · [CodexChatBackend](../../app/src/main/java/dev/agentx/data/agent/codex/CodexChatBackend.kt) `AJ` · [CodexPreferences](../../app/src/main/java/dev/agentx/data/agent/codex/CodexPreferences.kt) `A` · [CodexProviders](../../app/src/main/java/dev/agentx/data/agent/codex/CodexProviders.kt) `J` · [CodexTranscript](../../app/src/main/java/dev/agentx/data/agent/codex/CodexTranscript.kt)

### app/src/main/java/dev/agentx/data/agent/dsh

[DshBridgeClient](../../app/src/main/java/dev/agentx/data/agent/dsh/DshBridgeClient.kt) `J` · [DshChatBackend](../../app/src/main/java/dev/agentx/data/agent/dsh/DshChatBackend.kt) `AJ` · [DshPreferences](../../app/src/main/java/dev/agentx/data/agent/dsh/DshPreferences.kt) `A` · [DshSettings](../../app/src/main/java/dev/agentx/data/agent/dsh/DshSettings.kt) · [DshTranscript](../../app/src/main/java/dev/agentx/data/agent/dsh/DshTranscript.kt) `J`

### app/src/main/java/dev/agentx/data/agent/local

[LocalAgentPreferences](../../app/src/main/java/dev/agentx/data/agent/local/LocalAgentPreferences.kt) `A` · [LocalChatBackend](../../app/src/main/java/dev/agentx/data/agent/local/LocalChatBackend.kt) `AJ` · [LocalChatStore](../../app/src/main/java/dev/agentx/data/agent/local/LocalChatStore.kt) `AJ`

### app/src/main/java/dev/agentx/data/agent/opencode

[OpenCodeAuth](../../app/src/main/java/dev/agentx/data/agent/opencode/OpenCodeAuth.kt) `J` · [OpenCodeBridgeClient](../../app/src/main/java/dev/agentx/data/agent/opencode/OpenCodeBridgeClient.kt) `J` · [OpenCodeChatBackend](../../app/src/main/java/dev/agentx/data/agent/opencode/OpenCodeChatBackend.kt) `AJ` · [OpenCodePreferences](../../app/src/main/java/dev/agentx/data/agent/opencode/OpenCodePreferences.kt) `A` · [OpenCodeTranscript](../../app/src/main/java/dev/agentx/data/agent/opencode/OpenCodeTranscript.kt) `J`

### app/src/main/java/dev/agentx/data/agent/queue

[AndroidQueueStorage](../../app/src/main/java/dev/agentx/data/agent/queue/AndroidQueueStorage.kt) `AJ` · [MessageQueueManager](../../app/src/main/java/dev/agentx/data/agent/queue/MessageQueueManager.kt) `J` · [QueueLimits](../../app/src/main/java/dev/agentx/data/agent/queue/QueueLimits.kt)

### app/src/main/java/dev/agentx/data/androiddev

[AndroidDevManager](../../app/src/main/java/dev/agentx/data/androiddev/AndroidDevManager.kt) `AJG`

### app/src/main/java/dev/agentx/data/attention

[AgentNotifier](../../app/src/main/java/dev/agentx/data/attention/AgentNotifier.kt) `AG` · [AttentionActionReceiver](../../app/src/main/java/dev/agentx/data/attention/AttentionActionReceiver.kt) `A` · [AttentionHub](../../app/src/main/java/dev/agentx/data/attention/AttentionHub.kt) `A`

### app/src/main/java/dev/agentx/data/audio

[AgyAudioTranscriptionManager](../../app/src/main/java/dev/agentx/data/audio/AgyAudioTranscriptionManager.kt) `AJ` · [ChatReadAloud](../../app/src/main/java/dev/agentx/data/audio/ChatReadAloud.kt) `AJ` · [SpeechTranscriber](../../app/src/main/java/dev/agentx/data/audio/SpeechTranscriber.kt)

### app/src/main/java/dev/agentx/data/automation

[AndroidAutomation](../../app/src/main/java/dev/agentx/data/automation/AndroidAutomation.kt) `AJ` · [AutomationAccessibilityService](../../app/src/main/java/dev/agentx/data/automation/AutomationAccessibilityService.kt) `AJ`

### app/src/main/java/dev/agentx/data/changelog

[Changelog](../../app/src/main/java/dev/agentx/data/changelog/Changelog.kt) `JG`

### app/src/main/java/dev/agentx/data/checkpoint

[ProjectCheckpoints](../../app/src/main/java/dev/agentx/data/checkpoint/ProjectCheckpoints.kt) `AJ`

### app/src/main/java/dev/agentx/data/clipboard

[SafeClipboard](../../app/src/main/java/dev/agentx/data/clipboard/SafeClipboard.kt) `AJC`

### app/src/main/java/dev/agentx/data/context

[GlobalContext](../../app/src/main/java/dev/agentx/data/context/GlobalContext.kt) `AJG`

### app/src/main/java/dev/agentx/data/daemon

[GitApiClient](../../app/src/main/java/dev/agentx/data/daemon/GitApiClient.kt) `AJ` · [IdeApiClient](../../app/src/main/java/dev/agentx/data/daemon/IdeApiClient.kt) `AJ` · [IdeDaemonManager](../../app/src/main/java/dev/agentx/data/daemon/IdeDaemonManager.kt) `AJ`

### app/src/main/java/dev/agentx/data/debug

[DeveloperOptions](../../app/src/main/java/dev/agentx/data/debug/DeveloperOptions.kt) `AC` · [PerfMeter](../../app/src/main/java/dev/agentx/data/debug/PerfMeter.kt) `AJC` · [Troubleshoot](../../app/src/main/java/dev/agentx/data/debug/Troubleshoot.kt) `AJG`

### app/src/main/java/dev/agentx/data/egm

[EgmManager](../../app/src/main/java/dev/agentx/data/egm/EgmManager.kt) `AJG`

### app/src/main/java/dev/agentx/data/file

[FileToolExecutor](../../app/src/main/java/dev/agentx/data/file/FileToolExecutor.kt) `A`

### app/src/main/java/dev/agentx/data/files

[AntiGemDocumentsProvider](../../app/src/main/java/dev/agentx/data/files/AntiGemDocumentsProvider.kt) `AJG` · [AntiGemFileProvider](../../app/src/main/java/dev/agentx/data/files/AntiGemFileProvider.kt) `A` · [AttachedFiles](../../app/src/main/java/dev/agentx/data/files/AttachedFiles.kt) `A` · [CacheJanitor](../../app/src/main/java/dev/agentx/data/files/CacheJanitor.kt) `AJ` · [ExplorerPrefs](../../app/src/main/java/dev/agentx/data/files/ExplorerPrefs.kt) `A` · [ExplorerSource](../../app/src/main/java/dev/agentx/data/files/ExplorerSource.kt) `AJ` · [FileExplorerApi](../../app/src/main/java/dev/agentx/data/files/FileExplorerApi.kt) `AJ` · [FileKinds](../../app/src/main/java/dev/agentx/data/files/FileKinds.kt) `AJC` · [FileOpener](../../app/src/main/java/dev/agentx/data/files/FileOpener.kt) `AJ` · [FileProbe](../../app/src/main/java/dev/agentx/data/files/FileProbe.kt) `J` · [IdeFileLauncher](../../app/src/main/java/dev/agentx/data/files/IdeFileLauncher.kt) `J` · [ImageShrinker](../../app/src/main/java/dev/agentx/data/files/ImageShrinker.kt) `AJ` · [IncomingShare](../../app/src/main/java/dev/agentx/data/files/IncomingShare.kt) `AJ` · [IncomingUriGuard](../../app/src/main/java/dev/agentx/data/files/IncomingUriGuard.kt) `AJ`

### app/src/main/java/dev/agentx/data/github

[GitHubManager](../../app/src/main/java/dev/agentx/data/github/GitHubManager.kt) `AJ`

### app/src/main/java/dev/agentx/data/homescreen

[HomeAction](../../app/src/main/java/dev/agentx/data/homescreen/HomeAction.kt) `G` · [HomeIcons](../../app/src/main/java/dev/agentx/data/homescreen/HomeIcons.kt) `A` · [HomeLaunchActivity](../../app/src/main/java/dev/agentx/data/homescreen/HomeLaunchActivity.kt) `A` · [HomeLaunchers](../../app/src/main/java/dev/agentx/data/homescreen/HomeLaunchers.kt) `A` · [HomeLinks](../../app/src/main/java/dev/agentx/data/homescreen/HomeLinks.kt) `AJ` · [HomePrefs](../../app/src/main/java/dev/agentx/data/homescreen/HomePrefs.kt) `A` · [HomeRouter](../../app/src/main/java/dev/agentx/data/homescreen/HomeRouter.kt) `A` · [HomeScripts](../../app/src/main/java/dev/agentx/data/homescreen/HomeScripts.kt) `AJG` · [HomeShortcuts](../../app/src/main/java/dev/agentx/data/homescreen/HomeShortcuts.kt) `AG` · [HomeSnapshot](../../app/src/main/java/dev/agentx/data/homescreen/HomeSnapshot.kt) `AJC` · [ScriptControlsService](../../app/src/main/java/dev/agentx/data/homescreen/ScriptControlsService.kt) `AJG` · [ShortcutIcons](../../app/src/main/java/dev/agentx/data/homescreen/ShortcutIcons.kt) `AJ`

### app/src/main/java/dev/agentx/data/http

[HttpReason](../../app/src/main/java/dev/agentx/data/http/HttpReason.kt)

### app/src/main/java/dev/agentx/data/ide

[RunConfigManager](../../app/src/main/java/dev/agentx/data/ide/RunConfigManager.kt) `AJ`

### app/src/main/java/dev/agentx/data/jarvis

[AndroidSpeechTranscriber](../../app/src/main/java/dev/agentx/data/jarvis/AndroidSpeechTranscriber.kt) `A` · [JarvisAppGuide](../../app/src/main/java/dev/agentx/data/jarvis/JarvisAppGuide.kt) · [JarvisAvatar](../../app/src/main/java/dev/agentx/data/jarvis/JarvisAvatar.kt) `AJC` · [JarvisController](../../app/src/main/java/dev/agentx/data/jarvis/JarvisController.kt) `AJG` · [JarvisDriver](../../app/src/main/java/dev/agentx/data/jarvis/JarvisDriver.kt) `J` · [JarvisEvents](../../app/src/main/java/dev/agentx/data/jarvis/JarvisEvents.kt) `AJ` · [JarvisLauncher](../../app/src/main/java/dev/agentx/data/jarvis/JarvisLauncher.kt) `AG` · [JarvisManagers](../../app/src/main/java/dev/agentx/data/jarvis/JarvisManagers.kt) `AJ` · [JarvisMcp](../../app/src/main/java/dev/agentx/data/jarvis/JarvisMcp.kt) `AJ` · [JarvisPhrases](../../app/src/main/java/dev/agentx/data/jarvis/JarvisPhrases.kt) · [JarvisPreferences](../../app/src/main/java/dev/agentx/data/jarvis/JarvisPreferences.kt) `A` · [JarvisService](../../app/src/main/java/dev/agentx/data/jarvis/JarvisService.kt) `AJG` · [JarvisSkill](../../app/src/main/java/dev/agentx/data/jarvis/JarvisSkill.kt) `J` · [JarvisTalkActivity](../../app/src/main/java/dev/agentx/data/jarvis/JarvisTalkActivity.kt) `A` · [JarvisTasks](../../app/src/main/java/dev/agentx/data/jarvis/JarvisTasks.kt) `AJ` · [JarvisText](../../app/src/main/java/dev/agentx/data/jarvis/JarvisText.kt) · [JarvisTileService](../../app/src/main/java/dev/agentx/data/jarvis/JarvisTileService.kt) `A` · [JarvisVoice](../../app/src/main/java/dev/agentx/data/jarvis/JarvisVoice.kt) `AJ` · [JarvisYesNo](../../app/src/main/java/dev/agentx/data/jarvis/JarvisYesNo.kt)

### app/src/main/java/dev/agentx/data/local

[ChatBackups](../../app/src/main/java/dev/agentx/data/local/ChatBackups.kt) `J` · [LocalEnvironmentManager](../../app/src/main/java/dev/agentx/data/local/LocalEnvironmentManager.kt) `AJG` · [LocalInstallerState](../../app/src/main/java/dev/agentx/data/local/LocalInstallerState.kt) · [LocalServerManager](../../app/src/main/java/dev/agentx/data/local/LocalServerManager.kt) `AJG` · [LocalTerminalBridge](../../app/src/main/java/dev/agentx/data/local/LocalTerminalBridge.kt) `AJ` · [LocalTerminalManager](../../app/src/main/java/dev/agentx/data/local/LocalTerminalManager.kt) `AJG` · [ProcessCompat](../../app/src/main/java/dev/agentx/data/local/ProcessCompat.kt) `AJ` · [StoragePaths](../../app/src/main/java/dev/agentx/data/local/StoragePaths.kt) `A` · [StorageSpace](../../app/src/main/java/dev/agentx/data/local/StorageSpace.kt) `AJ` · [TerminalExtraKeys](../../app/src/main/java/dev/agentx/data/local/TerminalExtraKeys.kt) `A` · [TermuxApiInstall](../../app/src/main/java/dev/agentx/data/local/TermuxApiInstall.kt) `A` · [TermuxRelocation](../../app/src/main/java/dev/agentx/data/local/TermuxRelocation.kt) `AJ` · [TermuxStorageSetupManager](../../app/src/main/java/dev/agentx/data/local/TermuxStorageSetupManager.kt) `AJ` · [TmuxControlParser](../../app/src/main/java/dev/agentx/data/local/TmuxControlParser.kt) `J` · [UbuntuSetup](../../app/src/main/java/dev/agentx/data/local/UbuntuSetup.kt)

### app/src/main/java/dev/agentx/data/local/chroot

[ChrootInstaller](../../app/src/main/java/dev/agentx/data/local/chroot/ChrootInstaller.kt) `AJ` · [ChrootManager](../../app/src/main/java/dev/agentx/data/local/chroot/ChrootManager.kt) `AJG` · [ChrootModels](../../app/src/main/java/dev/agentx/data/local/chroot/ChrootModels.kt) `A` · [ChrootScripts](../../app/src/main/java/dev/agentx/data/local/chroot/ChrootScripts.kt) · [ChrootSetup](../../app/src/main/java/dev/agentx/data/local/chroot/ChrootSetup.kt) `AJ`

### app/src/main/java/dev/agentx/data/localllm

[LocalLlm](../../app/src/main/java/dev/agentx/data/localllm/LocalLlm.kt) `AG` · [LocalLlmBridgeClient](../../app/src/main/java/dev/agentx/data/localllm/LocalLlmBridgeClient.kt) · [LocalLlmEngine](../../app/src/main/java/dev/agentx/data/localllm/LocalLlmEngine.kt) `AJ`

### app/src/main/java/dev/agentx/data/media

[YouTubeMediaSessionManager](../../app/src/main/java/dev/agentx/data/media/YouTubeMediaSessionManager.kt) `AGW`

### app/src/main/java/dev/agentx/data/memory

[AgentMemory](../../app/src/main/java/dev/agentx/data/memory/AgentMemory.kt) `A` · [MemoryBridgeClient](../../app/src/main/java/dev/agentx/data/memory/MemoryBridgeClient.kt) `AJ` · [MemoryPage](../../app/src/main/java/dev/agentx/data/memory/MemoryPage.kt) `J` · [MemorySync](../../app/src/main/java/dev/agentx/data/memory/MemorySync.kt) `AJ` · [PagedTurns](../../app/src/main/java/dev/agentx/data/memory/PagedTurns.kt) `J`

### app/src/main/java/dev/agentx/data/miniapps

[MiniAppBackgroundWorker](../../app/src/main/java/dev/agentx/data/miniapps/MiniAppBackgroundWorker.kt) `AJGW` · [MiniAppCookies](../../app/src/main/java/dev/agentx/data/miniapps/MiniAppCookies.kt) `AJ` · [MiniAppFs](../../app/src/main/java/dev/agentx/data/miniapps/MiniAppFs.kt) `AJW` · [MiniAppIdb](../../app/src/main/java/dev/agentx/data/miniapps/MiniAppIdb.kt) `AJW` · [MiniAppInstaller](../../app/src/main/java/dev/agentx/data/miniapps/MiniAppInstaller.kt) `AJ` · [MiniAppIntents](../../app/src/main/java/dev/agentx/data/miniapps/MiniAppIntents.kt) `A` · [MiniAppKv](../../app/src/main/java/dev/agentx/data/miniapps/MiniAppKv.kt) `AJ` · [MiniAppMcpAccess](../../app/src/main/java/dev/agentx/data/miniapps/MiniAppMcpAccess.kt) `A` · [MiniAppMedia](../../app/src/main/java/dev/agentx/data/miniapps/MiniAppMedia.kt) `AJW` · [MiniAppNet](../../app/src/main/java/dev/agentx/data/miniapps/MiniAppNet.kt) `AJW` · [MiniAppNotify](../../app/src/main/java/dev/agentx/data/miniapps/MiniAppNotify.kt) `AJG` · [MiniAppPermissions](../../app/src/main/java/dev/agentx/data/miniapps/MiniAppPermissions.kt) `AJG` · [MiniAppRuntime](../../app/src/main/java/dev/agentx/data/miniapps/MiniAppRuntime.kt) `AJW` · [MiniAppScheduler](../../app/src/main/java/dev/agentx/data/miniapps/MiniAppScheduler.kt) `AJ` · [MiniAppSigning](../../app/src/main/java/dev/agentx/data/miniapps/MiniAppSigning.kt) `AJ` · [MiniAppStore](../../app/src/main/java/dev/agentx/data/miniapps/MiniAppStore.kt) `AJG` · [MiniApps](../../app/src/main/java/dev/agentx/data/miniapps/MiniApps.kt) `AJ`

### app/src/main/java/dev/agentx/data/netcap

[ApiClient](../../app/src/main/java/dev/agentx/data/netcap/ApiClient.kt) `C` · [NetApps](../../app/src/main/java/dev/agentx/data/netcap/NetApps.kt) `AC` · [NetStore](../../app/src/main/java/dev/agentx/data/netcap/NetStore.kt) `AJ` · [NetcapApi](../../app/src/main/java/dev/agentx/data/netcap/NetcapApi.kt) `JC` · [NetcapCaptureRequests](../../app/src/main/java/dev/agentx/data/netcap/NetcapCaptureRequests.kt) `J` · [NetcapCert](../../app/src/main/java/dev/agentx/data/netcap/NetcapCert.kt) `AJ` · [NetcapConsentActivity](../../app/src/main/java/dev/agentx/data/netcap/NetcapConsentActivity.kt) `A` · [NetcapDeviceFacts](../../app/src/main/java/dev/agentx/data/netcap/NetcapDeviceFacts.kt) `AJ` · [NetcapFeature](../../app/src/main/java/dev/agentx/data/netcap/NetcapFeature.kt) `A` · [NetcapManager](../../app/src/main/java/dev/agentx/data/netcap/NetcapManager.kt) `AJG` · [NetcapPausedNotice](../../app/src/main/java/dev/agentx/data/netcap/NetcapPausedNotice.kt) `AG` · [NetcapRootCapture](../../app/src/main/java/dev/agentx/data/netcap/NetcapRootCapture.kt) `AJ` · [NetcapTileService](../../app/src/main/java/dev/agentx/data/netcap/NetcapTileService.kt) `A` · [NetcapVpnService](../../app/src/main/java/dev/agentx/data/netcap/NetcapVpnService.kt) `AG`

### app/src/main/java/dev/agentx/data/notes

[NotesMcp](../../app/src/main/java/dev/agentx/data/notes/NotesMcp.kt) `AJ` · [NotesRepository](../../app/src/main/java/dev/agentx/data/notes/NotesRepository.kt) `AJ`

### app/src/main/java/dev/agentx/data/pc

[PcConnect](../../app/src/main/java/dev/agentx/data/pc/PcConnect.kt) `AJ` · [PcPairingCrypto](../../app/src/main/java/dev/agentx/data/pc/PcPairingCrypto.kt) `AJ`

### app/src/main/java/dev/agentx/data/preferences

[AuthPreferences](../../app/src/main/java/dev/agentx/data/preferences/AuthPreferences.kt) `AJG` · [JumpButtonSetting](../../app/src/main/java/dev/agentx/data/preferences/JumpButtonSetting.kt) `AC` · [PinnedChats](../../app/src/main/java/dev/agentx/data/preferences/PinnedChats.kt) `A` · [ReplyCostSetting](../../app/src/main/java/dev/agentx/data/preferences/ReplyCostSetting.kt) `A` · [TerminalLauncherManager](../../app/src/main/java/dev/agentx/data/preferences/TerminalLauncherManager.kt) `A`

### app/src/main/java/dev/agentx/data/privatespace

[PrivateSpace](../../app/src/main/java/dev/agentx/data/privatespace/PrivateSpace.kt) `AJ` · [SpaceCrypto](../../app/src/main/java/dev/agentx/data/privatespace/SpaceCrypto.kt) `AJ` · [SpaceHardwareKeys](../../app/src/main/java/dev/agentx/data/privatespace/SpaceHardwareKeys.kt) `AJ` · [SpaceModel](../../app/src/main/java/dev/agentx/data/privatespace/SpaceModel.kt) `J` · [SpaceTools](../../app/src/main/java/dev/agentx/data/privatespace/SpaceTools.kt) `AJ`

### app/src/main/java/dev/agentx/data/rea

[ReaManager](../../app/src/main/java/dev/agentx/data/rea/ReaManager.kt) `AJG` · [ReaSetupTerminal](../../app/src/main/java/dev/agentx/data/rea/ReaSetupTerminal.kt) `AJ` · [ReaWebBridge](../../app/src/main/java/dev/agentx/data/rea/ReaWebBridge.kt) `AJW`

### app/src/main/java/dev/agentx/data/receiver

[TermuxApiReceiver](../../app/src/main/java/dev/agentx/data/receiver/TermuxApiReceiver.kt) `AJG` · [TermuxOpenActivity](../../app/src/main/java/dev/agentx/data/receiver/TermuxOpenActivity.kt) `A` · [TermuxOpenReceiver](../../app/src/main/java/dev/agentx/data/receiver/TermuxOpenReceiver.kt) `AJG` · [TermuxSystemReceiver](../../app/src/main/java/dev/agentx/data/receiver/TermuxSystemReceiver.kt) `A`

### app/src/main/java/dev/agentx/data/remote

[AdbTunnel](../../app/src/main/java/dev/agentx/data/remote/AdbTunnel.kt) `AJ` · [AgyAccounts](../../app/src/main/java/dev/agentx/data/remote/AgyAccounts.kt) · [AgyBridgeService](../../app/src/main/java/dev/agentx/data/remote/AgyBridgeService.kt) `AJG` · [AgyHubClient](../../app/src/main/java/dev/agentx/data/remote/AgyHubClient.kt) `J` · [AndroidLocalBridgeServer](../../app/src/main/java/dev/agentx/data/remote/AndroidLocalBridgeServer.kt) `AJGW` · [BridgeInfo](../../app/src/main/java/dev/agentx/data/remote/BridgeInfo.kt) `AG` · [CustomSlashCommands](../../app/src/main/java/dev/agentx/data/remote/CustomSlashCommands.kt) `AC` · [HostFileUri](../../app/src/main/java/dev/agentx/data/remote/HostFileUri.kt) `J` · [HubMediaResolver](../../app/src/main/java/dev/agentx/data/remote/HubMediaResolver.kt) `AJ` · [LocalServerAuth](../../app/src/main/java/dev/agentx/data/remote/LocalServerAuth.kt) `AJ` · [McpDeviceId](../../app/src/main/java/dev/agentx/data/remote/McpDeviceId.kt) `J` · [PromptExpansion](../../app/src/main/java/dev/agentx/data/remote/PromptExpansion.kt) · [RemoteServerManager](../../app/src/main/java/dev/agentx/data/remote/RemoteServerManager.kt) `AJG` · [SlashCommandsCache](../../app/src/main/java/dev/agentx/data/remote/SlashCommandsCache.kt) `A` · [SystemConnectionState](../../app/src/main/java/dev/agentx/data/remote/SystemConnectionState.kt) `C`

### app/src/main/java/dev/agentx/data/remote/core

[AgyCsrfManager](../../app/src/main/java/dev/agentx/data/remote/core/AgyCsrfManager.kt) `A` · [AgyOkHttpClient](../../app/src/main/java/dev/agentx/data/remote/core/AgyOkHttpClient.kt) `J` · [AntiGemLiveDiagnostics](../../app/src/main/java/dev/agentx/data/remote/core/AntiGemLiveDiagnostics.kt) `J` · [LocalDirectProxySelector](../../app/src/main/java/dev/agentx/data/remote/core/LocalDirectProxySelector.kt) `J`

### app/src/main/java/dev/agentx/data/remote/core/hubws

[HubProtoJson](../../app/src/main/java/dev/agentx/data/remote/core/hubws/HubProtoJson.kt) `J` · [HubProtoSchema](../../app/src/main/java/dev/agentx/data/remote/core/hubws/HubProtoSchema.kt) `J` · [HubTransport](../../app/src/main/java/dev/agentx/data/remote/core/hubws/HubTransport.kt) `A` · [HubWebSocket](../../app/src/main/java/dev/agentx/data/remote/core/hubws/HubWebSocket.kt) `AJ` · [WebSocketGrpcClient](../../app/src/main/java/dev/agentx/data/remote/core/hubws/WebSocketGrpcClient.kt) `J`

### app/src/main/java/dev/agentx/data/remote/inspector

[NetworkInspectorInterceptor](../../app/src/main/java/dev/agentx/data/remote/inspector/NetworkInspectorInterceptor.kt) `J` · [NetworkInspectorManager](../../app/src/main/java/dev/agentx/data/remote/inspector/NetworkInspectorManager.kt) · [NetworkLogEntry](../../app/src/main/java/dev/agentx/data/remote/inspector/NetworkLogEntry.kt) `J`

### app/src/main/java/dev/agentx/data/remote/services

[AgyAudioService](../../app/src/main/java/dev/agentx/data/remote/services/AgyAudioService.kt) · [AgyAuthService](../../app/src/main/java/dev/agentx/data/remote/services/AgyAuthService.kt) `A` · [AgyChatService](../../app/src/main/java/dev/agentx/data/remote/services/AgyChatService.kt) `AJ` · [AgyConversationService](../../app/src/main/java/dev/agentx/data/remote/services/AgyConversationService.kt) `AJ` · [AgyLanguageService](../../app/src/main/java/dev/agentx/data/remote/services/AgyLanguageService.kt) `AJ` · [AgyMcpService](../../app/src/main/java/dev/agentx/data/remote/services/AgyMcpService.kt) · [AgyModelService](../../app/src/main/java/dev/agentx/data/remote/services/AgyModelService.kt) `AJ` · [AgyPluginService](../../app/src/main/java/dev/agentx/data/remote/services/AgyPluginService.kt) `AJG` · [AgyProjectService](../../app/src/main/java/dev/agentx/data/remote/services/AgyProjectService.kt) `A`

### app/src/main/java/dev/agentx/data/render

[ChemNotation](../../app/src/main/java/dev/agentx/data/render/ChemNotation.kt) `W` · [RenderBundle](../../app/src/main/java/dev/agentx/data/render/RenderBundle.kt) `AJGW`

### app/src/main/java/dev/agentx/data/run

[RunManager](../../app/src/main/java/dev/agentx/data/run/RunManager.kt) `AJ` · [RunTemplates](../../app/src/main/java/dev/agentx/data/run/RunTemplates.kt) `AJ`

### app/src/main/java/dev/agentx/data/security

[AppIntentKey](../../app/src/main/java/dev/agentx/data/security/AppIntentKey.kt) `AJ` · [LocalPorts](../../app/src/main/java/dev/agentx/data/security/LocalPorts.kt) `J` · [SecretClipboard](../../app/src/main/java/dev/agentx/data/security/SecretClipboard.kt) `A` · [UserConfirm](../../app/src/main/java/dev/agentx/data/security/UserConfirm.kt) `AJG`

### app/src/main/java/dev/agentx/data/service

[AntiGemService](../../app/src/main/java/dev/agentx/data/service/AntiGemService.kt) `AG` · [BackgroundRecovery](../../app/src/main/java/dev/agentx/data/service/BackgroundRecovery.kt) `A`

### app/src/main/java/dev/agentx/data/skills

[AgentSkillsClient](../../app/src/main/java/dev/agentx/data/skills/AgentSkillsClient.kt) `J`

### app/src/main/java/dev/agentx/data/ssh

[SshSessionFactory](../../app/src/main/java/dev/agentx/data/ssh/SshSessionFactory.kt) `AJ` · [SshSessionManager](../../app/src/main/java/dev/agentx/data/ssh/SshSessionManager.kt) `AJ`

### app/src/main/java/dev/agentx/data/teams

[JarvisTeams](../../app/src/main/java/dev/agentx/data/teams/JarvisTeams.kt) · [TeamCore](../../app/src/main/java/dev/agentx/data/teams/TeamCore.kt) `AJ` · [TeamModels](../../app/src/main/java/dev/agentx/data/teams/TeamModels.kt) · [TeamSecret](../../app/src/main/java/dev/agentx/data/teams/TeamSecret.kt) `AJ` · [TeamTurns](../../app/src/main/java/dev/agentx/data/teams/TeamTurns.kt) `AJ`

### app/src/main/java/dev/agentx/data/teams/attention

[TeamNotifier](../../app/src/main/java/dev/agentx/data/teams/attention/TeamNotifier.kt) `AJG`

### app/src/main/java/dev/agentx/data/teams/chats

[ChatEngine](../../app/src/main/java/dev/agentx/data/teams/chats/ChatEngine.kt) `J` · [ChatRouter](../../app/src/main/java/dev/agentx/data/teams/chats/ChatRouter.kt) · [ChatTurns](../../app/src/main/java/dev/agentx/data/teams/chats/ChatTurns.kt) `AJ`

### app/src/main/java/dev/agentx/data/teams/engine

[EngineRunner](../../app/src/main/java/dev/agentx/data/teams/engine/EngineRunner.kt) `AJ` · [EngineSessions](../../app/src/main/java/dev/agentx/data/teams/engine/EngineSessions.kt)

### app/src/main/java/dev/agentx/data/teams/growth

[Growth](../../app/src/main/java/dev/agentx/data/teams/growth/Growth.kt) `J` · [GrowthText](../../app/src/main/java/dev/agentx/data/teams/growth/GrowthText.kt) `J` · [MemberNotes](../../app/src/main/java/dev/agentx/data/teams/growth/MemberNotes.kt) `J`

### app/src/main/java/dev/agentx/data/teams/health

[MemberHealth](../../app/src/main/java/dev/agentx/data/teams/health/MemberHealth.kt)

### app/src/main/java/dev/agentx/data/teams/mail

[Power](../../app/src/main/java/dev/agentx/data/teams/mail/Power.kt) `A` · [Scheduler](../../app/src/main/java/dev/agentx/data/teams/mail/Scheduler.kt) `AJ`

### app/src/main/java/dev/agentx/data/teams/mcp

[TeamAdminTools](../../app/src/main/java/dev/agentx/data/teams/mcp/TeamAdminTools.kt) `J` · [TeamHistory](../../app/src/main/java/dev/agentx/data/teams/mcp/TeamHistory.kt) `J` · [TeamHistoryTool](../../app/src/main/java/dev/agentx/data/teams/mcp/TeamHistoryTool.kt) · [TeamMcp](../../app/src/main/java/dev/agentx/data/teams/mcp/TeamMcp.kt) `G` · [TeamTaskTool](../../app/src/main/java/dev/agentx/data/teams/mcp/TeamTaskTool.kt) · [TeamTools](../../app/src/main/java/dev/agentx/data/teams/mcp/TeamTools.kt)

### app/src/main/java/dev/agentx/data/teams/run

[FinalText](../../app/src/main/java/dev/agentx/data/teams/run/FinalText.kt) · [Persona](../../app/src/main/java/dev/agentx/data/teams/run/Persona.kt) `J` · [TurnNotes](../../app/src/main/java/dev/agentx/data/teams/run/TurnNotes.kt) `J` · [TurnRunner](../../app/src/main/java/dev/agentx/data/teams/run/TurnRunner.kt)

### app/src/main/java/dev/agentx/data/teams/safety

[Broker](../../app/src/main/java/dev/agentx/data/teams/safety/Broker.kt) `AJ` · [Needs](../../app/src/main/java/dev/agentx/data/teams/safety/Needs.kt) · [Policy](../../app/src/main/java/dev/agentx/data/teams/safety/Policy.kt)

### app/src/main/java/dev/agentx/data/teams/share

[TeamShare](../../app/src/main/java/dev/agentx/data/teams/share/TeamShare.kt) `J`

### app/src/main/java/dev/agentx/data/teams/store

[TeamFiles](../../app/src/main/java/dev/agentx/data/teams/store/TeamFiles.kt) `J` · [TeamsDb](../../app/src/main/java/dev/agentx/data/teams/store/TeamsDb.kt) `AJ`

### app/src/main/java/dev/agentx/data/teams/tasks

[TaskEngine](../../app/src/main/java/dev/agentx/data/teams/tasks/TaskEngine.kt) `J` · [TaskTurns](../../app/src/main/java/dev/agentx/data/teams/tasks/TaskTurns.kt) `J`

### app/src/main/java/dev/agentx/data/teams/timers

[RoutineAlarm](../../app/src/main/java/dev/agentx/data/teams/timers/RoutineAlarm.kt) `A` · [RoutineSchedule](../../app/src/main/java/dev/agentx/data/teams/timers/RoutineSchedule.kt) `J` · [Routines](../../app/src/main/java/dev/agentx/data/teams/timers/Routines.kt) `J`

### app/src/main/java/dev/agentx/data/updater

[AppUpdateManager](../../app/src/main/java/dev/agentx/data/updater/AppUpdateManager.kt) `AJG` · [PluginUpdateCheckWorker](../../app/src/main/java/dev/agentx/data/updater/PluginUpdateCheckWorker.kt) `AJG` · [UpdateCheckWorker](../../app/src/main/java/dev/agentx/data/updater/UpdateCheckWorker.kt) `AJG`

### app/src/main/java/dev/agentx/data/voice

[AgyVoiceCall](../../app/src/main/java/dev/agentx/data/voice/AgyVoiceCall.kt) `AJ` · [AgyVoiceCallService](../../app/src/main/java/dev/agentx/data/voice/AgyVoiceCallService.kt) `AG` · [AgyVoiceChats](../../app/src/main/java/dev/agentx/data/voice/AgyVoiceChats.kt) `J` · [AgyVoiceDiagnostics](../../app/src/main/java/dev/agentx/data/voice/AgyVoiceDiagnostics.kt) `AJG` · [AgyVoicePreferences](../../app/src/main/java/dev/agentx/data/voice/AgyVoicePreferences.kt) `AJ` · [AgyVoicePreview](../../app/src/main/java/dev/agentx/data/voice/AgyVoicePreview.kt) `AJ` · [VoiceCallLaunchActivity](../../app/src/main/java/dev/agentx/data/voice/VoiceCallLaunchActivity.kt) `A` · [VoiceCallLauncher](../../app/src/main/java/dev/agentx/data/voice/VoiceCallLauncher.kt) `AG` · [VoiceCallTileService](../../app/src/main/java/dev/agentx/data/voice/VoiceCallTileService.kt) `A`

### app/src/main/java/dev/agentx/data/vscreen

[VScreen](../../app/src/main/java/dev/agentx/data/vscreen/VScreen.kt) `AJ` · [VScreenBinderProvider](../../app/src/main/java/dev/agentx/data/vscreen/VScreenBinderProvider.kt) `A` · [VScreenHidden](../../app/src/main/java/dev/agentx/data/vscreen/VScreenHidden.kt) `AJ` · [VScreenMain](../../app/src/main/java/dev/agentx/data/vscreen/VScreenMain.kt) `A` · [VScreenNotice](../../app/src/main/java/dev/agentx/data/vscreen/VScreenNotice.kt) `AG` · [VScreenService](../../app/src/main/java/dev/agentx/data/vscreen/VScreenService.kt) `AJ`

### app/src/main/java/dev/agentx/data/web

[WebSearchManager](../../app/src/main/java/dev/agentx/data/web/WebSearchManager.kt) `AJ`

### app/src/main/java/dev/agentx/data/x11

[X11DesktopManager](../../app/src/main/java/dev/agentx/data/x11/X11DesktopManager.kt) `AJG`

### app/src/main/java/dev/agentx/domain/chat

[TrajectoryEngine](../../app/src/main/java/dev/agentx/domain/chat/TrajectoryEngine.kt)

### app/src/main/java/dev/agentx/domain/model

[AgentKind](../../app/src/main/java/dev/agentx/domain/model/AgentKind.kt) · [ModelQuotaGroups](../../app/src/main/java/dev/agentx/domain/model/ModelQuotaGroups.kt) `AJ` · [Models](../../app/src/main/java/dev/agentx/domain/model/Models.kt) `J`

### app/src/main/java/dev/agentx/i18n

[LanguageManager](../../app/src/main/java/dev/agentx/i18n/LanguageManager.kt) `AJCG` · [LanguageMcp](../../app/src/main/java/dev/agentx/i18n/LanguageMcp.kt) `A` · [LanguageRepo](../../app/src/main/java/dev/agentx/i18n/LanguageRepo.kt) `JC` · [LanguageUpdateCheck](../../app/src/main/java/dev/agentx/i18n/LanguageUpdateCheck.kt) `AC` · [LocalLanguage](../../app/src/main/java/dev/agentx/i18n/LocalLanguage.kt) `AVC` · [ProtectedTexts](../../app/src/main/java/dev/agentx/i18n/ProtectedTexts.kt)

### app/src/main/java/dev/agentx/theme

[AppFontScale](../../app/src/main/java/dev/agentx/theme/AppFontScale.kt) `AC` · [AppTheme](../../app/src/main/java/dev/agentx/theme/AppTheme.kt) `C` · [ChatType](../../app/src/main/java/dev/agentx/theme/ChatType.kt) `CG` · [ChatWallpaper](../../app/src/main/java/dev/agentx/theme/ChatWallpaper.kt) `AJC` · [Color](../../app/src/main/java/dev/agentx/theme/Color.kt) `C` · [CustomFonts](../../app/src/main/java/dev/agentx/theme/CustomFonts.kt) `AJCG` · [EtaAppearance](../../app/src/main/java/dev/agentx/theme/EtaAppearance.kt) `AC` · [FontFiles](../../app/src/main/java/dev/agentx/theme/FontFiles.kt) `AJ` · [ModernUi](../../app/src/main/java/dev/agentx/theme/ModernUi.kt) `AC` · [Theme](../../app/src/main/java/dev/agentx/theme/Theme.kt) `AVC` · [ThemeArt](../../app/src/main/java/dev/agentx/theme/ThemeArt.kt) `JC` · [ThemeExtras](../../app/src/main/java/dev/agentx/theme/ThemeExtras.kt) `AJC` · [ThemeManager](../../app/src/main/java/dev/agentx/theme/ThemeManager.kt) `AJC` · [ThemeMcp](../../app/src/main/java/dev/agentx/theme/ThemeMcp.kt) · [ThemeTerminal](../../app/src/main/java/dev/agentx/theme/ThemeTerminal.kt) `AJC` · [Type](../../app/src/main/java/dev/agentx/theme/Type.kt) `C`

### app/src/main/java/dev/agentx/ui/agents

[AccountsUi](../../app/src/main/java/dev/agentx/ui/agents/AccountsUi.kt) `C` · [AgentApprovalPanel](../../app/src/main/java/dev/agentx/ui/agents/AgentApprovalPanel.kt) `C` · [AgentQuestionPanel](../../app/src/main/java/dev/agentx/ui/agents/AgentQuestionPanel.kt) `C` · [AgentSheetUi](../../app/src/main/java/dev/agentx/ui/agents/AgentSheetUi.kt) `C` · [AgentStatusUi](../../app/src/main/java/dev/agentx/ui/agents/AgentStatusUi.kt) `C` · [AgentTimeoutCard](../../app/src/main/java/dev/agentx/ui/agents/AgentTimeoutCard.kt) `C` · [AgentUninstallUi](../../app/src/main/java/dev/agentx/ui/agents/AgentUninstallUi.kt) `JC` · [AgentsSetupUi](../../app/src/main/java/dev/agentx/ui/agents/AgentsSetupUi.kt) `VCGS` · [AgyAccountsUi](../../app/src/main/java/dev/agentx/ui/agents/AgyAccountsUi.kt) `JCS` · [AgyApprovals](../../app/src/main/java/dev/agentx/ui/agents/AgyApprovals.kt) `C` · [AgyBrowserAccessCard](../../app/src/main/java/dev/agentx/ui/agents/AgyBrowserAccessCard.kt) `CS` · [AgyHubConnectionCard](../../app/src/main/java/dev/agentx/ui/agents/AgyHubConnectionCard.kt) `AVCS` · [AgyTelemetryCard](../../app/src/main/java/dev/agentx/ui/agents/AgyTelemetryCard.kt) `VCS` · [BridgeUi](../../app/src/main/java/dev/agentx/ui/agents/BridgeUi.kt) `VCGS`

### app/src/main/java/dev/agentx/ui/attention

[AttentionBanner](../../app/src/main/java/dev/agentx/ui/attention/AttentionBanner.kt) `C` · [ChatAlertsSettings](../../app/src/main/java/dev/agentx/ui/attention/ChatAlertsSettings.kt) `AVCS`

### app/src/main/java/dev/agentx/ui/browser

[BrowserAutomationController](../../app/src/main/java/dev/agentx/ui/browser/BrowserAutomationController.kt) `A` · [BrowserAutomationScripts](../../app/src/main/java/dev/agentx/ui/browser/BrowserAutomationScripts.kt) · [BrowserExtensionManager](../../app/src/main/java/dev/agentx/ui/browser/BrowserExtensionManager.kt) `AJCW` · [BrowserIdentity](../../app/src/main/java/dev/agentx/ui/browser/BrowserIdentity.kt) `AW` · [BrowserScreen](../../app/src/main/java/dev/agentx/ui/browser/BrowserScreen.kt) `AVJCW` · [BrowserSessionManager](../../app/src/main/java/dev/agentx/ui/browser/BrowserSessionManager.kt) `AJCGW` · [ErudaHelper](../../app/src/main/java/dev/agentx/ui/browser/ErudaHelper.kt) `AW` · [ExtensionSkills](../../app/src/main/java/dev/agentx/ui/browser/ExtensionSkills.kt) `J` · [PluginBridge](../../app/src/main/java/dev/agentx/ui/browser/PluginBridge.kt) `AJ` · [PluginRepositories](../../app/src/main/java/dev/agentx/ui/browser/PluginRepositories.kt) `AC` · [ResourceBlocker](../../app/src/main/java/dev/agentx/ui/browser/ResourceBlocker.kt) `AJW` · [WebDebug](../../app/src/main/java/dev/agentx/ui/browser/WebDebug.kt) `AJGW` · [WebViewDataDir](../../app/src/main/java/dev/agentx/ui/browser/WebViewDataDir.kt) `AJW` · [WebViewExtensionDeveloper](../../app/src/main/java/dev/agentx/ui/browser/WebViewExtensionDeveloper.kt) `A`

### app/src/main/java/dev/agentx/ui/browser/mcp

[BrowserAgentIndicator](../../app/src/main/java/dev/agentx/ui/browser/mcp/BrowserAgentIndicator.kt) `ACW` · [BrowserAgentLock](../../app/src/main/java/dev/agentx/ui/browser/mcp/BrowserAgentLock.kt) `AJCW` · [BrowserKeys](../../app/src/main/java/dev/agentx/ui/browser/mcp/BrowserKeys.kt) `A` · [BrowserMcp](../../app/src/main/java/dev/agentx/ui/browser/mcp/BrowserMcp.kt) `AJW` · [CdpBrowserMux](../../app/src/main/java/dev/agentx/ui/browser/mcp/CdpBrowserMux.kt) `AJW` · [CdpEndpoint](../../app/src/main/java/dev/agentx/ui/browser/mcp/CdpEndpoint.kt) `AJW` · [CdpEndpointSheet](../../app/src/main/java/dev/agentx/ui/browser/mcp/CdpEndpointSheet.kt) `VC` · [WebViewCdp](../../app/src/main/java/dev/agentx/ui/browser/mcp/WebViewCdp.kt) `AJW`

### app/src/main/java/dev/agentx/ui/bubble

[FloatingBubbleView](../../app/src/main/java/dev/agentx/ui/bubble/FloatingBubbleView.kt) `C` · [FloatingChatActivity](../../app/src/main/java/dev/agentx/ui/bubble/FloatingChatActivity.kt) `ACG`

### app/src/main/java/dev/agentx/ui/chat

[AgyBrowserDialog](../../app/src/main/java/dev/agentx/ui/chat/AgyBrowserDialog.kt) `AVC` · [AgyChatControls](../../app/src/main/java/dev/agentx/ui/chat/AgyChatControls.kt) `JC` · [ChatFeedCache](../../app/src/main/java/dev/agentx/ui/chat/ChatFeedCache.kt) `AJC` · [ChatFrame](../../app/src/main/java/dev/agentx/ui/chat/ChatFrame.kt) `AVC` · [ChatHeader](../../app/src/main/java/dev/agentx/ui/chat/ChatHeader.kt) `VC` · [ChatJumpButton](../../app/src/main/java/dev/agentx/ui/chat/ChatJumpButton.kt) `C` · [ChatPerf](../../app/src/main/java/dev/agentx/ui/chat/ChatPerf.kt) `AJG` · [ChatScreen](../../app/src/main/java/dev/agentx/ui/chat/ChatScreen.kt) `AVJC` · [ChatSettingsRequests](../../app/src/main/java/dev/agentx/ui/chat/ChatSettingsRequests.kt) `VC` · [ChatTails](../../app/src/main/java/dev/agentx/ui/chat/ChatTails.kt) `AJC` · [ChatTalkBackAnnouncer](../../app/src/main/java/dev/agentx/ui/chat/ChatTalkBackAnnouncer.kt) `VC` · [ChatViewModel](../../app/src/main/java/dev/agentx/ui/chat/ChatViewModel.kt) `AVJC` · [ChatViewModelHolder](../../app/src/main/java/dev/agentx/ui/chat/ChatViewModelHolder.kt) `AV` · [ConversationOrder](../../app/src/main/java/dev/agentx/ui/chat/ConversationOrder.kt) `C` · [FeedWindow](../../app/src/main/java/dev/agentx/ui/chat/FeedWindow.kt) `JC` · [HistorySettingsTransition](../../app/src/main/java/dev/agentx/ui/chat/HistorySettingsTransition.kt) `AC` · [MessageMotion](../../app/src/main/java/dev/agentx/ui/chat/MessageMotion.kt) `C` · [PromptNavigator](../../app/src/main/java/dev/agentx/ui/chat/PromptNavigator.kt) `AJC` · [SlashCommandOverlay](../../app/src/main/java/dev/agentx/ui/chat/SlashCommandOverlay.kt) `C` · [StepGroupPill](../../app/src/main/java/dev/agentx/ui/chat/StepGroupPill.kt) `JC` · [TeamDmHandoff](../../app/src/main/java/dev/agentx/ui/chat/TeamDmHandoff.kt)

### app/src/main/java/dev/agentx/ui/checkpoint

[CheckpointRestoreSheet](../../app/src/main/java/dev/agentx/ui/checkpoint/CheckpointRestoreSheet.kt) `JC` · [ProjectCheckpointsScreen](../../app/src/main/java/dev/agentx/ui/checkpoint/ProjectCheckpointsScreen.kt) `CS`

### app/src/main/java/dev/agentx/ui/claude

[ClaudeChatControls](../../app/src/main/java/dev/agentx/ui/claude/ClaudeChatControls.kt) `AVJC` · [ClaudeEditors](../../app/src/main/java/dev/agentx/ui/claude/ClaudeEditors.kt) `JCS` · [ClaudeLoginDialog](../../app/src/main/java/dev/agentx/ui/claude/ClaudeLoginDialog.kt) `AVC` · [ClaudeMcpPage](../../app/src/main/java/dev/agentx/ui/claude/ClaudeMcpPage.kt) `CS` · [ClaudeModeSheets](../../app/src/main/java/dev/agentx/ui/claude/ClaudeModeSheets.kt) `C` · [ClaudePermissionPanel](../../app/src/main/java/dev/agentx/ui/claude/ClaudePermissionPanel.kt) `C` · [ClaudePluginsPage](../../app/src/main/java/dev/agentx/ui/claude/ClaudePluginsPage.kt) `CS` · [ClaudeProvidersPage](../../app/src/main/java/dev/agentx/ui/claude/ClaudeProvidersPage.kt) `AVCS` · [ClaudeSettingsScreen](../../app/src/main/java/dev/agentx/ui/claude/ClaudeSettingsScreen.kt) `AVJCS` · [ClaudeStatusViews](../../app/src/main/java/dev/agentx/ui/claude/ClaudeStatusViews.kt) `C` · [ClaudeUiKit](../../app/src/main/java/dev/agentx/ui/claude/ClaudeUiKit.kt) `JC`

### app/src/main/java/dev/agentx/ui/cloud

[AgyCloudUi](../../app/src/main/java/dev/agentx/ui/cloud/AgyCloudUi.kt) `CS` · [CloudPreview](../../app/src/main/java/dev/agentx/ui/cloud/CloudPreview.kt) `AVCW`

### app/src/main/java/dev/agentx/ui/codex

[CodexChatUi](../../app/src/main/java/dev/agentx/ui/codex/CodexChatUi.kt) `AVJC` · [CodexMcpPage](../../app/src/main/java/dev/agentx/ui/codex/CodexMcpPage.kt) `CS` · [CodexPluginsPage](../../app/src/main/java/dev/agentx/ui/codex/CodexPluginsPage.kt) `CS` · [CodexProvidersPage](../../app/src/main/java/dev/agentx/ui/codex/CodexProvidersPage.kt) `AVCS` · [CodexSettingsScreen](../../app/src/main/java/dev/agentx/ui/codex/CodexSettingsScreen.kt) `AVCS`

### app/src/main/java/dev/agentx/ui/components

[A11y](../../app/src/main/java/dev/agentx/ui/components/A11y.kt) `AVCW` · [AgentControlMenu](../../app/src/main/java/dev/agentx/ui/components/AgentControlMenu.kt) `AC` · [AgentLogo](../../app/src/main/java/dev/agentx/ui/components/AgentLogo.kt) `CG` · [AgentPicker](../../app/src/main/java/dev/agentx/ui/components/AgentPicker.kt) `C` · [AgentToolCallCard](../../app/src/main/java/dev/agentx/ui/components/AgentToolCallCard.kt) `AVJC` · [AgentWorkingSpinner](../../app/src/main/java/dev/agentx/ui/components/AgentWorkingSpinner.kt) `JC` · [AppFocusCoordinator](../../app/src/main/java/dev/agentx/ui/components/AppFocusCoordinator.kt) `AC` · [AppIconImage](../../app/src/main/java/dev/agentx/ui/components/AppIconImage.kt) `CG` · [AppPermissionsDialog](../../app/src/main/java/dev/agentx/ui/components/AppPermissionsDialog.kt) `AVC` · [AppQueueCard](../../app/src/main/java/dev/agentx/ui/components/AppQueueCard.kt) `C` · [AppToastHelper](../../app/src/main/java/dev/agentx/ui/components/AppToastHelper.kt) · [ArtifactDownloadHelper](../../app/src/main/java/dev/agentx/ui/components/ArtifactDownloadHelper.kt) `AJC` · [AttachmentSelectorBottomSheet](../../app/src/main/java/dev/agentx/ui/components/AttachmentSelectorBottomSheet.kt) `C` · [BouncyOverscroll](../../app/src/main/java/dev/agentx/ui/components/BouncyOverscroll.kt) `C` · [ChatActionIcons](../../app/src/main/java/dev/agentx/ui/components/ChatActionIcons.kt) `C` · [ChatAudioPlayer](../../app/src/main/java/dev/agentx/ui/components/ChatAudioPlayer.kt) `AVJC` · [ChatBackdrop](../../app/src/main/java/dev/agentx/ui/components/ChatBackdrop.kt) `VCW` · [ChatChoices](../../app/src/main/java/dev/agentx/ui/components/ChatChoices.kt) `VC` · [ChatCircleButton](../../app/src/main/java/dev/agentx/ui/components/ChatCircleButton.kt) `C` · [ChatCommandRunDialog](../../app/src/main/java/dev/agentx/ui/components/ChatCommandRunDialog.kt) `C` · [ChatGlass](../../app/src/main/java/dev/agentx/ui/components/ChatGlass.kt) `VC` · [ChatImageSource](../../app/src/main/java/dev/agentx/ui/components/ChatImageSource.kt) `AVJC` · [ChatInputBar](../../app/src/main/java/dev/agentx/ui/components/ChatInputBar.kt) `AVJC` · [ChatMenu](../../app/src/main/java/dev/agentx/ui/components/ChatMenu.kt) `C` · [ChatMenuHost](../../app/src/main/java/dev/agentx/ui/components/ChatMenuHost.kt) `AVC` · [ChatTelemetryDialog](../../app/src/main/java/dev/agentx/ui/components/ChatTelemetryDialog.kt) `JC` · [ChatUrlOpener](../../app/src/main/java/dev/agentx/ui/components/ChatUrlOpener.kt) `AC` · [ChatWebViewCache](../../app/src/main/java/dev/agentx/ui/components/ChatWebViewCache.kt) `AVJCW` · [ChoiceQuestionnaireCard](../../app/src/main/java/dev/agentx/ui/components/ChoiceQuestionnaireCard.kt) `C` · [CodeBlock](../../app/src/main/java/dev/agentx/ui/components/CodeBlock.kt) `AVJCW` · [CompactAgentPicker](../../app/src/main/java/dev/agentx/ui/components/CompactAgentPicker.kt) `C` · [ComposerActions](../../app/src/main/java/dev/agentx/ui/components/ComposerActions.kt) `C` · [ComposerAttachments](../../app/src/main/java/dev/agentx/ui/components/ComposerAttachments.kt) `AVJC` · [ComposerDetailMenu](../../app/src/main/java/dev/agentx/ui/components/ComposerDetailMenu.kt) `C` · [ComposerEditor](../../app/src/main/java/dev/agentx/ui/components/ComposerEditor.kt) `C` · [ConnectionStatusBadge](../../app/src/main/java/dev/agentx/ui/components/ConnectionStatusBadge.kt) `C` · [ContextSummaryCard](../../app/src/main/java/dev/agentx/ui/components/ContextSummaryCard.kt) `AVC` · [ConversationExportHelper](../../app/src/main/java/dev/agentx/ui/components/ConversationExportHelper.kt) `AJC` · [ConversationLoadingSkeleton](../../app/src/main/java/dev/agentx/ui/components/ConversationLoadingSkeleton.kt) `C` · [ConversationShareHelper](../../app/src/main/java/dev/agentx/ui/components/ConversationShareHelper.kt) `AJC` · [CustomSystemPromptDialog](../../app/src/main/java/dev/agentx/ui/components/CustomSystemPromptDialog.kt) `AVJCG` · [DiffHighlight](../../app/src/main/java/dev/agentx/ui/components/DiffHighlight.kt) `C` · [FileDetailsDialog](../../app/src/main/java/dev/agentx/ui/components/FileDetailsDialog.kt) `AVJC` · [FileLinkHandler](../../app/src/main/java/dev/agentx/ui/components/FileLinkHandler.kt) `AVJC` · [FilePickerLauncher](../../app/src/main/java/dev/agentx/ui/components/FilePickerLauncher.kt) `AVC` · [FilterObscuredTouches](../../app/src/main/java/dev/agentx/ui/components/FilterObscuredTouches.kt) `VC` · [FloatingDiagnosticsOverlay](../../app/src/main/java/dev/agentx/ui/components/FloatingDiagnosticsOverlay.kt) `C` · [FloatingMascot](../../app/src/main/java/dev/agentx/ui/components/FloatingMascot.kt) `C` · [FloatingNetworkInspectorBubble](../../app/src/main/java/dev/agentx/ui/components/FloatingNetworkInspectorBubble.kt) `C` · [FloatingSwitcherWidget](../../app/src/main/java/dev/agentx/ui/components/FloatingSwitcherWidget.kt) `AVC` · [FloatingTerminalInspector](../../app/src/main/java/dev/agentx/ui/components/FloatingTerminalInspector.kt) `AVC` · [FloatingVideoPlayerOverlay](../../app/src/main/java/dev/agentx/ui/components/FloatingVideoPlayerOverlay.kt) `VC` · [FullPromptDialog](../../app/src/main/java/dev/agentx/ui/components/FullPromptDialog.kt) `AVC` · [FullScreenImageDialog](../../app/src/main/java/dev/agentx/ui/components/FullScreenImageDialog.kt) `AVJC` · [GitCloneDialog](../../app/src/main/java/dev/agentx/ui/components/GitCloneDialog.kt) `AVJC` · [ImageDownloadHelper](../../app/src/main/java/dev/agentx/ui/components/ImageDownloadHelper.kt) `AJC` · [ImeOverlays](../../app/src/main/java/dev/agentx/ui/components/ImeOverlays.kt) `AC` · [InteractiveUiSite](../../app/src/main/java/dev/agentx/ui/components/InteractiveUiSite.kt) `AJW` · [InteractiveUiView](../../app/src/main/java/dev/agentx/ui/components/InteractiveUiView.kt) `AVCW` · [LocalServerOutputDialog](../../app/src/main/java/dev/agentx/ui/components/LocalServerOutputDialog.kt) `AVC` · [LocalTerminalDialog](../../app/src/main/java/dev/agentx/ui/components/LocalTerminalDialog.kt) `AVC` · [MarkdownContent](../../app/src/main/java/dev/agentx/ui/components/MarkdownContent.kt) `AVJCW` · [MemoryChip](../../app/src/main/java/dev/agentx/ui/components/MemoryChip.kt) `C` · [MessageBubble](../../app/src/main/java/dev/agentx/ui/components/MessageBubble.kt) `AVJC` · [MessageStyle](../../app/src/main/java/dev/agentx/ui/components/MessageStyle.kt) `C` · [NetworkInspectorDialog](../../app/src/main/java/dev/agentx/ui/components/NetworkInspectorDialog.kt) `AVJC` · [PageOverview](../../app/src/main/java/dev/agentx/ui/components/PageOverview.kt) `AVC` · [PerfMeterOverlay](../../app/src/main/java/dev/agentx/ui/components/PerfMeterOverlay.kt) `C` · [ProjectPickerBottomSheet](../../app/src/main/java/dev/agentx/ui/components/ProjectPickerBottomSheet.kt) `VC` · [QueuedMessagesCard](../../app/src/main/java/dev/agentx/ui/components/QueuedMessagesCard.kt) `C` · [RawPayloadDialog](../../app/src/main/java/dev/agentx/ui/components/RawPayloadDialog.kt) `AVC` · [ReadAloudReader](../../app/src/main/java/dev/agentx/ui/components/ReadAloudReader.kt) `VC` · [ReadAloudUi](../../app/src/main/java/dev/agentx/ui/components/ReadAloudUi.kt) `VC` · [SafeActionModeLayout](../../app/src/main/java/dev/agentx/ui/components/SafeActionModeLayout.kt) `ACG` · [SelectTextSheet](../../app/src/main/java/dev/agentx/ui/components/SelectTextSheet.kt) `AVC` · [SettingsResetNoticeDialog](../../app/src/main/java/dev/agentx/ui/components/SettingsResetNoticeDialog.kt) `C` · [SharedChatViewerModal](../../app/src/main/java/dev/agentx/ui/components/SharedChatViewerModal.kt) `C` · [SmoothTextReveal](../../app/src/main/java/dev/agentx/ui/components/SmoothTextReveal.kt) `AJC` · [SpeechToTextModeDialog](../../app/src/main/java/dev/agentx/ui/components/SpeechToTextModeDialog.kt) `C` · [StemBlocks](../../app/src/main/java/dev/agentx/ui/components/StemBlocks.kt) `AVJCW` · [StopGenerationDialog](../../app/src/main/java/dev/agentx/ui/components/StopGenerationDialog.kt) `C` · [SummaryModelPickerDialog](../../app/src/main/java/dev/agentx/ui/components/SummaryModelPickerDialog.kt) `C` · [TerminalSessionsDrawer](../../app/src/main/java/dev/agentx/ui/components/TerminalSessionsDrawer.kt) `C` · [ThinkingAccordion](../../app/src/main/java/dev/agentx/ui/components/ThinkingAccordion.kt) `C` · [TokenUsageDropdown](../../app/src/main/java/dev/agentx/ui/components/TokenUsageDropdown.kt) `AVJC` · [ToolCallExpansionCache](../../app/src/main/java/dev/agentx/ui/components/ToolCallExpansionCache.kt) `C` · [ToolCardText](../../app/src/main/java/dev/agentx/ui/components/ToolCardText.kt) `J` · [ToolHeader](../../app/src/main/java/dev/agentx/ui/components/ToolHeader.kt) `VC` · [ToolOutputDialog](../../app/src/main/java/dev/agentx/ui/components/ToolOutputDialog.kt) `AVC` · [ToolOutputText](../../app/src/main/java/dev/agentx/ui/components/ToolOutputText.kt) `C` · [ToolPictures](../../app/src/main/java/dev/agentx/ui/components/ToolPictures.kt) `C` · [ToolSourceHighlight](../../app/src/main/java/dev/agentx/ui/components/ToolSourceHighlight.kt) `C` · [TouchClock](../../app/src/main/java/dev/agentx/ui/components/TouchClock.kt) `A` · [TwoFingerTapDetector](../../app/src/main/java/dev/agentx/ui/components/TwoFingerTapDetector.kt) `A` · [UserConfirmHost](../../app/src/main/java/dev/agentx/ui/components/UserConfirmHost.kt) `C` · [VideoPlayerController](../../app/src/main/java/dev/agentx/ui/components/VideoPlayerController.kt) `AJC` · [VideoPlayerUi](../../app/src/main/java/dev/agentx/ui/components/VideoPlayerUi.kt) `AVC` · [VideoThumbnailCache](../../app/src/main/java/dev/agentx/ui/components/VideoThumbnailCache.kt) `A` · [WaveDivider](../../app/src/main/java/dev/agentx/ui/components/WaveDivider.kt) `C` · [WorkTimeline](../../app/src/main/java/dev/agentx/ui/components/WorkTimeline.kt) `C` · [WorkspaceFolderBrowserDialog](../../app/src/main/java/dev/agentx/ui/components/WorkspaceFolderBrowserDialog.kt) `JC`

### app/src/main/java/dev/agentx/ui/components/feedselect

[FeedSelection](../../app/src/main/java/dev/agentx/ui/components/feedselect/FeedSelection.kt) `JC` · [FeedSelectionLayer](../../app/src/main/java/dev/agentx/ui/components/feedselect/FeedSelectionLayer.kt) `AVC`

### app/src/main/java/dev/agentx/ui/components/pet

[PetAttention](../../app/src/main/java/dev/agentx/ui/components/pet/PetAttention.kt) `C` · [PetFloating](../../app/src/main/java/dev/agentx/ui/components/pet/PetFloating.kt) `AVJC` · [PetGlance](../../app/src/main/java/dev/agentx/ui/components/pet/PetGlance.kt) `C` · [PetKinds](../../app/src/main/java/dev/agentx/ui/components/pet/PetKinds.kt) · [PetLoop](../../app/src/main/java/dev/agentx/ui/components/pet/PetLoop.kt)

### app/src/main/java/dev/agentx/ui/components/pet/pack

[PackAtlas](../../app/src/main/java/dev/agentx/ui/components/pet/pack/PackAtlas.kt) `AJC` · [PackBaker](../../app/src/main/java/dev/agentx/ui/components/pet/pack/PackBaker.kt) `AJ` · [PackFrames](../../app/src/main/java/dev/agentx/ui/components/pet/pack/PackFrames.kt) `AJ` · [PackImport](../../app/src/main/java/dev/agentx/ui/components/pet/pack/PackImport.kt) `J` · [PackLive](../../app/src/main/java/dev/agentx/ui/components/pet/pack/PackLive.kt) `AJ` · [PackManifest](../../app/src/main/java/dev/agentx/ui/components/pet/pack/PackManifest.kt) `J` · [PetMcp](../../app/src/main/java/dev/agentx/ui/components/pet/pack/PetMcp.kt) `AJ` · [PetPacks](../../app/src/main/java/dev/agentx/ui/components/pet/pack/PetPacks.kt) `AJ` · [PetStore](../../app/src/main/java/dev/agentx/ui/components/pet/pack/PetStore.kt) `AJ` · [SpritePetArt](../../app/src/main/java/dev/agentx/ui/components/pet/pack/SpritePetArt.kt) `AVC`

### app/src/main/java/dev/agentx/ui/donate

[Donate](../../app/src/main/java/dev/agentx/ui/donate/Donate.kt) `AG` · [DonateArt](../../app/src/main/java/dev/agentx/ui/donate/DonateArt.kt) `AVC` · [DonateAsk](../../app/src/main/java/dev/agentx/ui/donate/DonateAsk.kt) `VC` · [DonatePage](../../app/src/main/java/dev/agentx/ui/donate/DonatePage.kt) `VCS`

### app/src/main/java/dev/agentx/ui/drawer

[ArtifactsDrawerContent](../../app/src/main/java/dev/agentx/ui/drawer/ArtifactsDrawerContent.kt) `AVJC` · [ChatHistoryDrawer](../../app/src/main/java/dev/agentx/ui/drawer/ChatHistoryDrawer.kt) `AVC` · [ChatHistoryFilters](../../app/src/main/java/dev/agentx/ui/drawer/ChatHistoryFilters.kt) `C` · [HistoryChrome](../../app/src/main/java/dev/agentx/ui/drawer/HistoryChrome.kt) `AVC` · [HistoryListState](../../app/src/main/java/dev/agentx/ui/drawer/HistoryListState.kt) `C` · [HistoryPane](../../app/src/main/java/dev/agentx/ui/drawer/HistoryPane.kt) `AC` · [HistoryRows](../../app/src/main/java/dev/agentx/ui/drawer/HistoryRows.kt) `J` · [HistorySearchDialog](../../app/src/main/java/dev/agentx/ui/drawer/HistorySearchDialog.kt) `C` · [HistorySnapshot](../../app/src/main/java/dev/agentx/ui/drawer/HistorySnapshot.kt) `C` · [ProfileDetailDialog](../../app/src/main/java/dev/agentx/ui/drawer/ProfileDetailDialog.kt) `AVC`

### app/src/main/java/dev/agentx/ui/dsh

[DshChatUi](../../app/src/main/java/dev/agentx/ui/dsh/DshChatUi.kt) `AVC` · [DshMcpPage](../../app/src/main/java/dev/agentx/ui/dsh/DshMcpPage.kt) `CS` · [DshPluginsPage](../../app/src/main/java/dev/agentx/ui/dsh/DshPluginsPage.kt) `JCS` · [DshProvidersPage](../../app/src/main/java/dev/agentx/ui/dsh/DshProvidersPage.kt) `AVCS` · [DshReinstallDialog](../../app/src/main/java/dev/agentx/ui/dsh/DshReinstallDialog.kt) `C` · [DshSettingsScreen](../../app/src/main/java/dev/agentx/ui/dsh/DshSettingsScreen.kt) `JCS`

### app/src/main/java/dev/agentx/ui/files

[ExplorerComponents](../../app/src/main/java/dev/agentx/ui/files/ExplorerComponents.kt) `VJC` · [ExplorerDialogs](../../app/src/main/java/dev/agentx/ui/files/ExplorerDialogs.kt) `C` · [FileExplorer](../../app/src/main/java/dev/agentx/ui/files/FileExplorer.kt) `AVJC` · [FileLinkOpener](../../app/src/main/java/dev/agentx/ui/files/FileLinkOpener.kt) `AVJC` · [FilePickerSettings](../../app/src/main/java/dev/agentx/ui/files/FilePickerSettings.kt) `AVCGS` · [IncomingShareDialog](../../app/src/main/java/dev/agentx/ui/files/IncomingShareDialog.kt) `VJC`

### app/src/main/java/dev/agentx/ui/homescreen

[ActionsWidget](../../app/src/main/java/dev/agentx/ui/homescreen/ActionsWidget.kt) `AVC` · [ChatsWidget](../../app/src/main/java/dev/agentx/ui/homescreen/ChatsWidget.kt) `AVCG` · [HomeScreenSettings](../../app/src/main/java/dev/agentx/ui/homescreen/HomeScreenSettings.kt) `AVCS` · [HomeWidgets](../../app/src/main/java/dev/agentx/ui/homescreen/HomeWidgets.kt) `AJG` · [ScriptShortcutActivity](../../app/src/main/java/dev/agentx/ui/homescreen/ScriptShortcutActivity.kt) `AC` · [ScriptsWidget](../../app/src/main/java/dev/agentx/ui/homescreen/ScriptsWidget.kt) `AVCG` · [ShortcutIconDialog](../../app/src/main/java/dev/agentx/ui/homescreen/ShortcutIconDialog.kt) `AVCG` · [WidgetConfigActivity](../../app/src/main/java/dev/agentx/ui/homescreen/WidgetConfigActivity.kt) `AC` · [WidgetUi](../../app/src/main/java/dev/agentx/ui/homescreen/WidgetUi.kt) `AVJCG`

### app/src/main/java/dev/agentx/ui/ide

[ActiveFilePathBar](../../app/src/main/java/dev/agentx/ui/ide/ActiveFilePathBar.kt) `AVJC` · [CodeEditorView](../../app/src/main/java/dev/agentx/ui/ide/CodeEditorView.kt) `AVJC` · [CodeSyntaxHighlighter](../../app/src/main/java/dev/agentx/ui/ide/CodeSyntaxHighlighter.kt) `JC` · [DaemonLogsDialog](../../app/src/main/java/dev/agentx/ui/ide/DaemonLogsDialog.kt) `C` · [GitSourceControlView](../../app/src/main/java/dev/agentx/ui/ide/GitSourceControlView.kt) `AVJC` · [HtmlFilePreview](../../app/src/main/java/dev/agentx/ui/ide/HtmlFilePreview.kt) `AVJCW` · [IdeExecutionRunner](../../app/src/main/java/dev/agentx/ui/ide/IdeExecutionRunner.kt) `AVJC` · [IdeFileTreeState](../../app/src/main/java/dev/agentx/ui/ide/IdeFileTreeState.kt) `C` · [IdeScreen](../../app/src/main/java/dev/agentx/ui/ide/IdeScreen.kt) `AVJC` · [ImageAssetViewer](../../app/src/main/java/dev/agentx/ui/ide/ImageAssetViewer.kt) `AVJC` · [NewProjectDialog](../../app/src/main/java/dev/agentx/ui/ide/NewProjectDialog.kt) `C` · [ProjectSidebar](../../app/src/main/java/dev/agentx/ui/ide/ProjectSidebar.kt) `AVJC` · [UnifiedDiffViewer](../../app/src/main/java/dev/agentx/ui/ide/UnifiedDiffViewer.kt) `JC` · [UniversalCodeLanguage](../../app/src/main/java/dev/agentx/ui/ide/UniversalCodeLanguage.kt) `A`

### app/src/main/java/dev/agentx/ui/jarvis

[JarvisAvatarUi](../../app/src/main/java/dev/agentx/ui/jarvis/JarvisAvatarUi.kt) `AVC` · [JarvisBot](../../app/src/main/java/dev/agentx/ui/jarvis/JarvisBot.kt) `C` · [JarvisChatSettings](../../app/src/main/java/dev/agentx/ui/jarvis/JarvisChatSettings.kt) `AVCS` · [JarvisCommandCenter](../../app/src/main/java/dev/agentx/ui/jarvis/JarvisCommandCenter.kt) `C` · [JarvisDisplaySettings](../../app/src/main/java/dev/agentx/ui/jarvis/JarvisDisplaySettings.kt) `AVCS` · [JarvisFloating](../../app/src/main/java/dev/agentx/ui/jarvis/JarvisFloating.kt) `AVC` · [JarvisListeningSettings](../../app/src/main/java/dev/agentx/ui/jarvis/JarvisListeningSettings.kt) `CS` · [JarvisOverlay](../../app/src/main/java/dev/agentx/ui/jarvis/JarvisOverlay.kt) `AVC` · [JarvisPanel](../../app/src/main/java/dev/agentx/ui/jarvis/JarvisPanel.kt) `AC` · [JarvisPhraseSettings](../../app/src/main/java/dev/agentx/ui/jarvis/JarvisPhraseSettings.kt) `AVCS` · [JarvisQuickSettings](../../app/src/main/java/dev/agentx/ui/jarvis/JarvisQuickSettings.kt) `AC` · [JarvisSettingsScreen](../../app/src/main/java/dev/agentx/ui/jarvis/JarvisSettingsScreen.kt) `CS` · [JarvisSetup](../../app/src/main/java/dev/agentx/ui/jarvis/JarvisSetup.kt) `AVCS` · [JarvisTaskSettings](../../app/src/main/java/dev/agentx/ui/jarvis/JarvisTaskSettings.kt) `CS` · [JarvisVoiceSettings](../../app/src/main/java/dev/agentx/ui/jarvis/JarvisVoiceSettings.kt) `ACS`

### app/src/main/java/dev/agentx/ui/local

[LocalChatUi](../../app/src/main/java/dev/agentx/ui/local/LocalChatUi.kt) `AVCS` · [LocalModelsPage](../../app/src/main/java/dev/agentx/ui/local/LocalModelsPage.kt) `VCS`

### app/src/main/java/dev/agentx/ui/main

[MainScreen](../../app/src/main/java/dev/agentx/ui/main/MainScreen.kt) `C` · [MainScreenViewModel](../../app/src/main/java/dev/agentx/ui/main/MainScreenViewModel.kt)

### app/src/main/java/dev/agentx/ui/miniapps

[MiniAppActivity](../../app/src/main/java/dev/agentx/ui/miniapps/MiniAppActivity.kt) `AVJCGW` · [MiniAppDevMcp](../../app/src/main/java/dev/agentx/ui/miniapps/MiniAppDevMcp.kt) `AJ` · [MiniAppHost](../../app/src/main/java/dev/agentx/ui/miniapps/MiniAppHost.kt) `AJ` · [MiniAppInstallActivity](../../app/src/main/java/dev/agentx/ui/miniapps/MiniAppInstallActivity.kt) `AC` · [MiniAppInstallUi](../../app/src/main/java/dev/agentx/ui/miniapps/MiniAppInstallUi.kt) `AVJC` · [MiniAppLaunchActivity](../../app/src/main/java/dev/agentx/ui/miniapps/MiniAppLaunchActivity.kt) `A` · [MiniAppMediaViewer](../../app/src/main/java/dev/agentx/ui/miniapps/MiniAppMediaViewer.kt) `AVJC` · [MiniAppPage](../../app/src/main/java/dev/agentx/ui/miniapps/MiniAppPage.kt) `AJW` · [MiniAppShareActivity](../../app/src/main/java/dev/agentx/ui/miniapps/MiniAppShareActivity.kt) `AJ` · [MiniAppStoreActivity](../../app/src/main/java/dev/agentx/ui/miniapps/MiniAppStoreActivity.kt) `AVJCG` · [MiniAppUi](../../app/src/main/java/dev/agentx/ui/miniapps/MiniAppUi.kt) `AVJC` · [MiniAppsActivity](../../app/src/main/java/dev/agentx/ui/miniapps/MiniAppsActivity.kt) `AVCG`

### app/src/main/java/dev/agentx/ui/models

[ModelPickerDropdown](../../app/src/main/java/dev/agentx/ui/models/ModelPickerDropdown.kt) `C` · [ModelSearch](../../app/src/main/java/dev/agentx/ui/models/ModelSearch.kt) `C` · [ModelSelectorBottomSheet](../../app/src/main/java/dev/agentx/ui/models/ModelSelectorBottomSheet.kt) `AVJC` · [ProviderFilterRow](../../app/src/main/java/dev/agentx/ui/models/ProviderFilterRow.kt) `C` · [QuotaGroupUi](../../app/src/main/java/dev/agentx/ui/models/QuotaGroupUi.kt) `C` · [ThinkingSelectorBottomSheet](../../app/src/main/java/dev/agentx/ui/models/ThinkingSelectorBottomSheet.kt) `C`

### app/src/main/java/dev/agentx/ui/navigation

[BackPreview](../../app/src/main/java/dev/agentx/ui/navigation/BackPreview.kt) `AC` · [DrawerAnchor](../../app/src/main/java/dev/agentx/ui/navigation/DrawerAnchor.kt) · [WindowHistory](../../app/src/main/java/dev/agentx/ui/navigation/WindowHistory.kt) `C` · [WindowNavigation](../../app/src/main/java/dev/agentx/ui/navigation/WindowNavigation.kt) `AC` · [WindowSettings](../../app/src/main/java/dev/agentx/ui/navigation/WindowSettings.kt) `C` · [WindowState](../../app/src/main/java/dev/agentx/ui/navigation/WindowState.kt) `AC`

### app/src/main/java/dev/agentx/ui/netcap

[ApiRequest](../../app/src/main/java/dev/agentx/ui/netcap/ApiRequest.kt) `AVJC` · [ApiScreens](../../app/src/main/java/dev/agentx/ui/netcap/ApiScreens.kt) `AVJC` · [ApiTab](../../app/src/main/java/dev/agentx/ui/netcap/ApiTab.kt) `VJC` · [NetAppPicker](../../app/src/main/java/dev/agentx/ui/netcap/NetAppPicker.kt) `VC` · [NetBody](../../app/src/main/java/dev/agentx/ui/netcap/NetBody.kt) `AVJC` · [NetCommon](../../app/src/main/java/dev/agentx/ui/netcap/NetCommon.kt) `AVJC` · [NetComposer](../../app/src/main/java/dev/agentx/ui/netcap/NetComposer.kt) `VJC` · [NetDetail](../../app/src/main/java/dev/agentx/ui/netcap/NetDetail.kt) `AVC` · [NetExtras](../../app/src/main/java/dev/agentx/ui/netcap/NetExtras.kt) `AVJC` · [NetFloating](../../app/src/main/java/dev/agentx/ui/netcap/NetFloating.kt) `AVC` · [NetPaused](../../app/src/main/java/dev/agentx/ui/netcap/NetPaused.kt) `JC` · [NetRules](../../app/src/main/java/dev/agentx/ui/netcap/NetRules.kt) `C` · [NetScripts](../../app/src/main/java/dev/agentx/ui/netcap/NetScripts.kt) `VC` · [NetTools](../../app/src/main/java/dev/agentx/ui/netcap/NetTools.kt) `VC` · [NetTraffic](../../app/src/main/java/dev/agentx/ui/netcap/NetTraffic.kt) `VC` · [NetWindows](../../app/src/main/java/dev/agentx/ui/netcap/NetWindows.kt) `AVCG` · [NetworkScreen](../../app/src/main/java/dev/agentx/ui/netcap/NetworkScreen.kt) `AVC`

### app/src/main/java/dev/agentx/ui/notes

[NotesScreen](../../app/src/main/java/dev/agentx/ui/notes/NotesScreen.kt) `AVJC`

### app/src/main/java/dev/agentx/ui/onboarding

[AlphaPreviewScreen](../../app/src/main/java/dev/agentx/ui/onboarding/AlphaPreviewScreen.kt) `AVCG` · [FirstSetup](../../app/src/main/java/dev/agentx/ui/onboarding/FirstSetup.kt) `A` · [LanguageGlass](../../app/src/main/java/dev/agentx/ui/onboarding/LanguageGlass.kt) `AC` · [LanguagePicker](../../app/src/main/java/dev/agentx/ui/onboarding/LanguagePicker.kt) `JC` · [LinuxSetup](../../app/src/main/java/dev/agentx/ui/onboarding/LinuxSetup.kt) `AVC` · [MenuTip](../../app/src/main/java/dev/agentx/ui/onboarding/MenuTip.kt) `C` · [OnboardingHost](../../app/src/main/java/dev/agentx/ui/onboarding/OnboardingHost.kt) `AVC` · [OnboardingStep](../../app/src/main/java/dev/agentx/ui/onboarding/OnboardingStep.kt) `C` · [OnboardingSteps](../../app/src/main/java/dev/agentx/ui/onboarding/OnboardingSteps.kt) `VJC` · [SecurityReviewDialog](../../app/src/main/java/dev/agentx/ui/onboarding/SecurityReviewDialog.kt) `AVC` · [SetupArtwork](../../app/src/main/java/dev/agentx/ui/onboarding/SetupArtwork.kt) `C` · [SetupFrame](../../app/src/main/java/dev/agentx/ui/onboarding/SetupFrame.kt) `VC` · [SetupKit](../../app/src/main/java/dev/agentx/ui/onboarding/SetupKit.kt) `AC` · [TerminalLauncherOnboardingDialog](../../app/src/main/java/dev/agentx/ui/onboarding/TerminalLauncherOnboardingDialog.kt) `VCG`

### app/src/main/java/dev/agentx/ui/opencode

[OpenCodeChatUi](../../app/src/main/java/dev/agentx/ui/opencode/OpenCodeChatUi.kt) `AVC` · [OpenCodeMcpPage](../../app/src/main/java/dev/agentx/ui/opencode/OpenCodeMcpPage.kt) `CS` · [OpenCodeModelSheet](../../app/src/main/java/dev/agentx/ui/opencode/OpenCodeModelSheet.kt) `AVC` · [OpenCodeProvidersPage](../../app/src/main/java/dev/agentx/ui/opencode/OpenCodeProvidersPage.kt) `AVCS` · [OpenCodeSettingsScreen](../../app/src/main/java/dev/agentx/ui/opencode/OpenCodeSettingsScreen.kt) `CS` · [OpenCodeUiEvents](../../app/src/main/java/dev/agentx/ui/opencode/OpenCodeUiEvents.kt)

### app/src/main/java/dev/agentx/ui/pc

[ConnectPcScreen](../../app/src/main/java/dev/agentx/ui/pc/ConnectPcScreen.kt) `VJCS`

### app/src/main/java/dev/agentx/ui/privatespace

[PrivateSpaceScreen](../../app/src/main/java/dev/agentx/ui/privatespace/PrivateSpaceScreen.kt) `AVC` · [SpaceBackupUi](../../app/src/main/java/dev/agentx/ui/privatespace/SpaceBackupUi.kt) `AVC` · [SpaceBiometricPrompt](../../app/src/main/java/dev/agentx/ui/privatespace/SpaceBiometricPrompt.kt) `AJ` · [SpaceCommon](../../app/src/main/java/dev/agentx/ui/privatespace/SpaceCommon.kt) `AVC` · [SpaceItemsUi](../../app/src/main/java/dev/agentx/ui/privatespace/SpaceItemsUi.kt) `AVC` · [SpaceSettingsUi](../../app/src/main/java/dev/agentx/ui/privatespace/SpaceSettingsUi.kt) `AC`

### app/src/main/java/dev/agentx/ui/run

[RunScreen](../../app/src/main/java/dev/agentx/ui/run/RunScreen.kt) `AVC`

### app/src/main/java/dev/agentx/ui/settings

[AboutEasterEgg](../../app/src/main/java/dev/agentx/ui/settings/AboutEasterEgg.kt) `AVC` · [AdbConnectScreen](../../app/src/main/java/dev/agentx/ui/settings/AdbConnectScreen.kt) `AVCS` · [AgentHistoryScreen](../../app/src/main/java/dev/agentx/ui/settings/AgentHistoryScreen.kt) `JCS` · [AgentMemoryScreen](../../app/src/main/java/dev/agentx/ui/settings/AgentMemoryScreen.kt) `JCS` · [AndroidAutomationScreen](../../app/src/main/java/dev/agentx/ui/settings/AndroidAutomationScreen.kt) `AVCS` · [AndroidDevScreen](../../app/src/main/java/dev/agentx/ui/settings/AndroidDevScreen.kt) `VCS` · [ChangelogScreen](../../app/src/main/java/dev/agentx/ui/settings/ChangelogScreen.kt) `VCG` · [ChatBackupsDialog](../../app/src/main/java/dev/agentx/ui/settings/ChatBackupsDialog.kt) `AVJC` · [ChatSettingsContent](../../app/src/main/java/dev/agentx/ui/settings/ChatSettingsContent.kt) `VCG` · [ChatWallpaperCard](../../app/src/main/java/dev/agentx/ui/settings/ChatWallpaperCard.kt) `AVC` · [DeveloperLogScreen](../../app/src/main/java/dev/agentx/ui/settings/DeveloperLogScreen.kt) `AVJCS` · [DeveloperOptionsScreen](../../app/src/main/java/dev/agentx/ui/settings/DeveloperOptionsScreen.kt) `AVCGS` · [DeveloperRuntimeScreen](../../app/src/main/java/dev/agentx/ui/settings/DeveloperRuntimeScreen.kt) `AVJCGWS` · [EgmScreen](../../app/src/main/java/dev/agentx/ui/settings/EgmScreen.kt) `AVCS` · [GemVault](../../app/src/main/java/dev/agentx/ui/settings/GemVault.kt) `AVC` · [GitHubScreen](../../app/src/main/java/dev/agentx/ui/settings/GitHubScreen.kt) `AVJCS` · [GlobalContextScreen](../../app/src/main/java/dev/agentx/ui/settings/GlobalContextScreen.kt) `CS` · [LanguageScreen](../../app/src/main/java/dev/agentx/ui/settings/LanguageScreen.kt) `AVJCS` · [LauncherSettings](../../app/src/main/java/dev/agentx/ui/settings/LauncherSettings.kt) `VCGS` · [LocalToolsInstallDialog](../../app/src/main/java/dev/agentx/ui/settings/LocalToolsInstallDialog.kt) `AVC` · [ManageSpaceActivity](../../app/src/main/java/dev/agentx/ui/settings/ManageSpaceActivity.kt) `AVJC` · [NetcapCertSection](../../app/src/main/java/dev/agentx/ui/settings/NetcapCertSection.kt) `AVCS` · [NetcapSettingsScreen](../../app/src/main/java/dev/agentx/ui/settings/NetcapSettingsScreen.kt) `AVCS` · [ReaGroupsScreen](../../app/src/main/java/dev/agentx/ui/settings/ReaGroupsScreen.kt) `VCS` · [ReaScreen](../../app/src/main/java/dev/agentx/ui/settings/ReaScreen.kt) `AVCS` · [ReaServerDialog](../../app/src/main/java/dev/agentx/ui/settings/ReaServerDialog.kt) `VC` · [ReaTerminalDialog](../../app/src/main/java/dev/agentx/ui/settings/ReaTerminalDialog.kt) `C` · [SettingsRows](../../app/src/main/java/dev/agentx/ui/settings/SettingsRows.kt) `C` · [SettingsScreen](../../app/src/main/java/dev/agentx/ui/settings/SettingsScreen.kt) `AVC` · [SettingsSection](../../app/src/main/java/dev/agentx/ui/settings/SettingsSection.kt) `GS` · [SettingsVisibility](../../app/src/main/java/dev/agentx/ui/settings/SettingsVisibility.kt) `C` · [SetupAgents](../../app/src/main/java/dev/agentx/ui/settings/SetupAgents.kt) `C` · [SetupFiles](../../app/src/main/java/dev/agentx/ui/settings/SetupFiles.kt) `C` · [SetupOutput](../../app/src/main/java/dev/agentx/ui/settings/SetupOutput.kt) `VJC` · [SetupParts](../../app/src/main/java/dev/agentx/ui/settings/SetupParts.kt) `C` · [StemRenderingScreen](../../app/src/main/java/dev/agentx/ui/settings/StemRenderingScreen.kt) `VJCS` · [SwitcherOverviewSettings](../../app/src/main/java/dev/agentx/ui/settings/SwitcherOverviewSettings.kt) `VCS` · [ThemeGallery](../../app/src/main/java/dev/agentx/ui/settings/ThemeGallery.kt) `CS` · [ThemeQuickPanel](../../app/src/main/java/dev/agentx/ui/settings/ThemeQuickPanel.kt) `AC` · [TroubleshootScreen](../../app/src/main/java/dev/agentx/ui/settings/TroubleshootScreen.kt) `AVJCS` · [UpdateSettingsScreen](../../app/src/main/java/dev/agentx/ui/settings/UpdateSettingsScreen.kt) `VJCGS`

### app/src/main/java/dev/agentx/ui/settings/agents

[AgentDestination](../../app/src/main/java/dev/agentx/ui/settings/agents/AgentDestination.kt) `C` · [AgentDirectory](../../app/src/main/java/dev/agentx/ui/settings/agents/AgentDirectory.kt) `C` · [AgentPermissions](../../app/src/main/java/dev/agentx/ui/settings/agents/AgentPermissions.kt) `CS` · [EgmGuide](../../app/src/main/java/dev/agentx/ui/settings/agents/EgmGuide.kt) `C` · [PermissionRules](../../app/src/main/java/dev/agentx/ui/settings/agents/PermissionRules.kt) `CS` · [ProviderEditor](../../app/src/main/java/dev/agentx/ui/settings/agents/ProviderEditor.kt) `C`

### app/src/main/java/dev/agentx/ui/settings/appearance

[AddPetPage](../../app/src/main/java/dev/agentx/ui/settings/appearance/AddPetPage.kt) `AVCS` · [AppearancePage](../../app/src/main/java/dev/agentx/ui/settings/appearance/AppearancePage.kt) `C` · [CustomFontsPage](../../app/src/main/java/dev/agentx/ui/settings/appearance/CustomFontsPage.kt) `AVCS` · [GlassMotionPage](../../app/src/main/java/dev/agentx/ui/settings/appearance/GlassMotionPage.kt) `VCS` · [PetBehavior](../../app/src/main/java/dev/agentx/ui/settings/appearance/PetBehavior.kt) `AVCS` · [PetCollection](../../app/src/main/java/dev/agentx/ui/settings/appearance/PetCollection.kt) `AC` · [PetDestination](../../app/src/main/java/dev/agentx/ui/settings/appearance/PetDestination.kt) `AVCS` · [PetDetails](../../app/src/main/java/dev/agentx/ui/settings/appearance/PetDetails.kt) `AVCS` · [PetStoreScreen](../../app/src/main/java/dev/agentx/ui/settings/appearance/PetStoreScreen.kt) `AVCS` · [SettingsPetSample](../../app/src/main/java/dev/agentx/ui/settings/appearance/SettingsPetSample.kt) `C` · [TextSizePage](../../app/src/main/java/dev/agentx/ui/settings/appearance/TextSizePage.kt) `CS` · [ThemesPage](../../app/src/main/java/dev/agentx/ui/settings/appearance/ThemesPage.kt) `CS`

### app/src/main/java/dev/agentx/ui/settings/chat

[ChatHeaderIconsCard](../../app/src/main/java/dev/agentx/ui/settings/chat/ChatHeaderIconsCard.kt) `CS` · [ChatNavigationPage](../../app/src/main/java/dev/agentx/ui/settings/chat/ChatNavigationPage.kt) `VCS` · [JumpButtonPage](../../app/src/main/java/dev/agentx/ui/settings/chat/JumpButtonPage.kt) `CS` · [MessageQueueSettings](../../app/src/main/java/dev/agentx/ui/settings/chat/MessageQueueSettings.kt) `CS` · [OrderGroups](../../app/src/main/java/dev/agentx/ui/settings/chat/OrderGroups.kt) `C` · [PillPages](../../app/src/main/java/dev/agentx/ui/settings/chat/PillPages.kt) `VCS`

### app/src/main/java/dev/agentx/ui/settings/chroot

[ChrootBuildScreen](../../app/src/main/java/dev/agentx/ui/settings/chroot/ChrootBuildScreen.kt) `AVJC` · [ChrootFoldersEditor](../../app/src/main/java/dev/agentx/ui/settings/chroot/ChrootFoldersEditor.kt) `AVCS` · [ChrootSettingsScreens](../../app/src/main/java/dev/agentx/ui/settings/chroot/ChrootSettingsScreens.kt) `AVJCGS` · [ChrootSetupScreen](../../app/src/main/java/dev/agentx/ui/settings/chroot/ChrootSetupScreen.kt) `AVJCG` · [ChrootUi](../../app/src/main/java/dev/agentx/ui/settings/chroot/ChrootUi.kt) `C` · [UbuntuEditors](../../app/src/main/java/dev/agentx/ui/settings/chroot/UbuntuEditors.kt) `AVCS`

### app/src/main/java/dev/agentx/ui/settings/components

[SettingsCards](../../app/src/main/java/dev/agentx/ui/settings/components/SettingsCards.kt) `C` · [SettingsChoices](../../app/src/main/java/dev/agentx/ui/settings/components/SettingsChoices.kt) `C` · [SettingsForm](../../app/src/main/java/dev/agentx/ui/settings/components/SettingsForm.kt) `C` · [SettingsHeader](../../app/src/main/java/dev/agentx/ui/settings/components/SettingsHeader.kt) `C` · [SettingsMotion](../../app/src/main/java/dev/agentx/ui/settings/components/SettingsMotion.kt) `C` · [SettingsOverlays](../../app/src/main/java/dev/agentx/ui/settings/components/SettingsOverlays.kt) `C` · [SettingsScaffold](../../app/src/main/java/dev/agentx/ui/settings/components/SettingsScaffold.kt) `VC` · [SettingsStatus](../../app/src/main/java/dev/agentx/ui/settings/components/SettingsStatus.kt) `C`

### app/src/main/java/dev/agentx/ui/settings/connections

[FactoryReset](../../app/src/main/java/dev/agentx/ui/settings/connections/FactoryReset.kt) `VC` · [ServerAccess](../../app/src/main/java/dev/agentx/ui/settings/connections/ServerAccess.kt) `AVCGS` · [ServerApply](../../app/src/main/java/dev/agentx/ui/settings/connections/ServerApply.kt) `AVJCGS` · [ServerControl](../../app/src/main/java/dev/agentx/ui/settings/connections/ServerControl.kt) `AVCS` · [ServerDefaults](../../app/src/main/java/dev/agentx/ui/settings/connections/ServerDefaults.kt) `G` · [ServerDraft](../../app/src/main/java/dev/agentx/ui/settings/connections/ServerDraft.kt) `ACG` · [ServerPage](../../app/src/main/java/dev/agentx/ui/settings/connections/ServerPage.kt) `VJCGS` · [ServerPaths](../../app/src/main/java/dev/agentx/ui/settings/connections/ServerPaths.kt) `CS` · [ServerProbes](../../app/src/main/java/dev/agentx/ui/settings/connections/ServerProbes.kt) `J` · [ServerProfiles](../../app/src/main/java/dev/agentx/ui/settings/connections/ServerProfiles.kt) `CS` · [ServerSecurity](../../app/src/main/java/dev/agentx/ui/settings/connections/ServerSecurity.kt) `AVCS`

### app/src/main/java/dev/agentx/ui/settings/extensions

[AgentSkillsPanel](../../app/src/main/java/dev/agentx/ui/settings/extensions/AgentSkillsPanel.kt) `CS` · [AntigravityLibrary](../../app/src/main/java/dev/agentx/ui/settings/extensions/AntigravityLibrary.kt) `CS` · [AntigravityMcp](../../app/src/main/java/dev/agentx/ui/settings/extensions/AntigravityMcp.kt) `CS` · [AntigravityServerEditor](../../app/src/main/java/dev/agentx/ui/settings/extensions/AntigravityServerEditor.kt) `C` · [CascadeMcpCatalogDialog](../../app/src/main/java/dev/agentx/ui/settings/extensions/CascadeMcpCatalogDialog.kt) `JCS` · [CustomSlashCommandsScreen](../../app/src/main/java/dev/agentx/ui/settings/extensions/CustomSlashCommandsScreen.kt) `VCS` · [ExtensionDestination](../../app/src/main/java/dev/agentx/ui/settings/extensions/ExtensionDestination.kt) `C` · [McpControls](../../app/src/main/java/dev/agentx/ui/settings/extensions/McpControls.kt) `AVC` · [McpDeviceIdUi](../../app/src/main/java/dev/agentx/ui/settings/extensions/McpDeviceIdUi.kt) `VC` · [PluginDetailsDialog](../../app/src/main/java/dev/agentx/ui/settings/extensions/PluginDetailsDialog.kt) `AVJC` · [PluginRepositoriesTab](../../app/src/main/java/dev/agentx/ui/settings/extensions/PluginRepositoriesTab.kt) `AVCS` · [PluginUi](../../app/src/main/java/dev/agentx/ui/settings/extensions/PluginUi.kt) `AVJC` · [SetupWithAiDialog](../../app/src/main/java/dev/agentx/ui/settings/extensions/SetupWithAiDialog.kt) `AVC` · [ToolDialogs](../../app/src/main/java/dev/agentx/ui/settings/extensions/ToolDialogs.kt) `C` · [WebViewExtensionsScreen](../../app/src/main/java/dev/agentx/ui/settings/extensions/WebViewExtensionsScreen.kt) `AVCS`

### app/src/main/java/dev/agentx/ui/settings/home

[SettingsDirectories](../../app/src/main/java/dev/agentx/ui/settings/home/SettingsDirectories.kt) `C` · [SettingsHome](../../app/src/main/java/dev/agentx/ui/settings/home/SettingsHome.kt) `C` · [SettingsHomeIcons](../../app/src/main/java/dev/agentx/ui/settings/home/SettingsHomeIcons.kt) `C` · [ThemeCard](../../app/src/main/java/dev/agentx/ui/settings/home/ThemeCard.kt) `C`

### app/src/main/java/dev/agentx/ui/settings/language

[LanguageTextsScreen](../../app/src/main/java/dev/agentx/ui/settings/language/LanguageTextsScreen.kt) `C`

### app/src/main/java/dev/agentx/ui/settings/navigation

[SettingsAvailability](../../app/src/main/java/dev/agentx/ui/settings/navigation/SettingsAvailability.kt) `G` · [SettingsLeaveDialog](../../app/src/main/java/dev/agentx/ui/settings/navigation/SettingsLeaveDialog.kt) `C` · [SettingsNavigation](../../app/src/main/java/dev/agentx/ui/settings/navigation/SettingsNavigation.kt) `AC` · [SettingsRoute](../../app/src/main/java/dev/agentx/ui/settings/navigation/SettingsRoute.kt)

### app/src/main/java/dev/agentx/ui/settings/notifications

[NotificationsPage](../../app/src/main/java/dev/agentx/ui/settings/notifications/NotificationsPage.kt) `CS`

### app/src/main/java/dev/agentx/ui/settings/search

[SearchList](../../app/src/main/java/dev/agentx/ui/settings/search/SearchList.kt) `C` · [SearchPresentation](../../app/src/main/java/dev/agentx/ui/settings/search/SearchPresentation.kt) `AVC` · [SearchTargets](../../app/src/main/java/dev/agentx/ui/settings/search/SearchTargets.kt) `CG` · [SettingsResultRow](../../app/src/main/java/dev/agentx/ui/settings/search/SettingsResultRow.kt) `C` · [SettingsSearchApi](../../app/src/main/java/dev/agentx/ui/settings/search/SettingsSearchApi.kt) `AVCGS` · [SettingsSearchData](../../app/src/main/java/dev/agentx/ui/settings/search/SettingsSearchData.kt) `AGS` · [SettingsSearchField](../../app/src/main/java/dev/agentx/ui/settings/search/SettingsSearchField.kt) `C` · [SettingsSearchIndex](../../app/src/main/java/dev/agentx/ui/settings/search/SettingsSearchIndex.kt) `JG` · [SettingsSearchScreen](../../app/src/main/java/dev/agentx/ui/settings/search/SettingsSearchScreen.kt) `VC` · [SettingsSearchSession](../../app/src/main/java/dev/agentx/ui/settings/search/SettingsSearchSession.kt) `AVC`

### app/src/main/java/dev/agentx/ui/settings/system

[AboutHelp](../../app/src/main/java/dev/agentx/ui/settings/system/AboutHelp.kt) `AVCGS` · [BackupRun](../../app/src/main/java/dev/agentx/ui/settings/system/BackupRun.kt) `AVJC` · [Backups](../../app/src/main/java/dev/agentx/ui/settings/system/Backups.kt) `AVCS` · [DataProtection](../../app/src/main/java/dev/agentx/ui/settings/system/DataProtection.kt) `AVCS` · [Diagnostics](../../app/src/main/java/dev/agentx/ui/settings/system/Diagnostics.kt) `AVCS` · [ProjectArchives](../../app/src/main/java/dev/agentx/ui/settings/system/ProjectArchives.kt) `AVJCG`

### app/src/main/java/dev/agentx/ui/settings/terminal

[ExtraKeysEditor](../../app/src/main/java/dev/agentx/ui/settings/terminal/ExtraKeysEditor.kt) `VCS` · [KeyDialogs](../../app/src/main/java/dev/agentx/ui/settings/terminal/KeyDialogs.kt) `CS` · [KeyDraft](../../app/src/main/java/dev/agentx/ui/settings/terminal/KeyDraft.kt) `JC` · [SshFields](../../app/src/main/java/dev/agentx/ui/settings/terminal/SshFields.kt) `JCS` · [TerminalDisplay](../../app/src/main/java/dev/agentx/ui/settings/terminal/TerminalDisplay.kt) `AVCS` · [TerminalPage](../../app/src/main/java/dev/agentx/ui/settings/terminal/TerminalPage.kt) `CS` · [TermuxApiPage](../../app/src/main/java/dev/agentx/ui/settings/terminal/TermuxApiPage.kt) `AVCS` · [X11DesktopPage](../../app/src/main/java/dev/agentx/ui/settings/terminal/X11DesktopPage.kt) `AVCS` · [X11Setup](../../app/src/main/java/dev/agentx/ui/settings/terminal/X11Setup.kt) `VCS`

### app/src/main/java/dev/agentx/ui/teams

[MemberEditor](../../app/src/main/java/dev/agentx/ui/teams/MemberEditor.kt) `C` · [MemberFace](../../app/src/main/java/dev/agentx/ui/teams/MemberFace.kt) `C` · [MemberPage](../../app/src/main/java/dev/agentx/ui/teams/MemberPage.kt) `JC` · [MemberStrip](../../app/src/main/java/dev/agentx/ui/teams/MemberStrip.kt) `C` · [NeedsUi](../../app/src/main/java/dev/agentx/ui/teams/NeedsUi.kt) `C` · [PlanUi](../../app/src/main/java/dev/agentx/ui/teams/PlanUi.kt) `AVC` · [RoutinesUi](../../app/src/main/java/dev/agentx/ui/teams/RoutinesUi.kt) `JC` · [TasksUi](../../app/src/main/java/dev/agentx/ui/teams/TasksUi.kt) `C` · [TeamChatMenu](../../app/src/main/java/dev/agentx/ui/teams/TeamChatMenu.kt) `C` · [TeamChatScreen](../../app/src/main/java/dev/agentx/ui/teams/TeamChatScreen.kt) `AVC` · [TeamPage](../../app/src/main/java/dev/agentx/ui/teams/TeamPage.kt) `C` · [TeamRuleSettings](../../app/src/main/java/dev/agentx/ui/teams/TeamRuleSettings.kt) `CS` · [TeamsFrame](../../app/src/main/java/dev/agentx/ui/teams/TeamsFrame.kt) `C` · [TeamsHistory](../../app/src/main/java/dev/agentx/ui/teams/TeamsHistory.kt) `AC` · [TeamsHomeLists](../../app/src/main/java/dev/agentx/ui/teams/TeamsHomeLists.kt) `JC` · [TeamsIcon](../../app/src/main/java/dev/agentx/ui/teams/TeamsIcon.kt) `C` · [TeamsNav](../../app/src/main/java/dev/agentx/ui/teams/TeamsNav.kt) · [TeamsScreen](../../app/src/main/java/dev/agentx/ui/teams/TeamsScreen.kt) `AVC` · [TeamsSettings](../../app/src/main/java/dev/agentx/ui/teams/TeamsSettings.kt) `CS`

### app/src/main/java/dev/agentx/ui/updater

[AppUpdateDialog](../../app/src/main/java/dev/agentx/ui/updater/AppUpdateDialog.kt) `AVJC` · [BetaOffNoticeDialog](../../app/src/main/java/dev/agentx/ui/updater/BetaOffNoticeDialog.kt) `CG` · [LanguageUpdateDialog](../../app/src/main/java/dev/agentx/ui/updater/LanguageUpdateDialog.kt) `AVC`

### app/src/main/java/dev/agentx/ui/voice

[AgyVoiceBubble](../../app/src/main/java/dev/agentx/ui/voice/AgyVoiceBubble.kt) `AVC` · [AgyVoiceCallSettings](../../app/src/main/java/dev/agentx/ui/voice/AgyVoiceCallSettings.kt) `AVCS` · [AgyVoiceCallUi](../../app/src/main/java/dev/agentx/ui/voice/AgyVoiceCallUi.kt) `AVC` · [AgyVoicePicker](../../app/src/main/java/dev/agentx/ui/voice/AgyVoicePicker.kt) `VC` · [AgyVoiceTranscript](../../app/src/main/java/dev/agentx/ui/voice/AgyVoiceTranscript.kt) `AVJC`

### app/src/main/java/dev/agentx/ui/vscreen

[VScreenActivity](../../app/src/main/java/dev/agentx/ui/vscreen/VScreenActivity.kt) `AC` · [VScreenOverlay](../../app/src/main/java/dev/agentx/ui/vscreen/VScreenOverlay.kt) `AVC` · [VScreenScreen](../../app/src/main/java/dev/agentx/ui/vscreen/VScreenScreen.kt) `AVC` · [VScreenSettingsCard](../../app/src/main/java/dev/agentx/ui/vscreen/VScreenSettingsCard.kt) `AVCS` · [VScreenView](../../app/src/main/java/dev/agentx/ui/vscreen/VScreenView.kt) `A` · [VScreenWatchLink](../../app/src/main/java/dev/agentx/ui/vscreen/VScreenWatchLink.kt) `AVC`

### app/src/test/java/dev/agentx/crash

[ForegroundServiceCrashTest](../../app/src/test/java/dev/agentx/crash/ForegroundServiceCrashTest.kt) `AJ`

### app/src/test/java/dev/agentx/data/agent

[ReasoningEffortTest](../../app/src/test/java/dev/agentx/data/agent/ReasoningEffortTest.kt)

### app/src/test/java/dev/agentx/data/agent/claude

[ClaudeP3Test](../../app/src/test/java/dev/agentx/data/agent/claude/ClaudeP3Test.kt) · [ClaudeP4Test](../../app/src/test/java/dev/agentx/data/agent/claude/ClaudeP4Test.kt) · [ClaudeSubagentTranscriptTest](../../app/src/test/java/dev/agentx/data/agent/claude/ClaudeSubagentTranscriptTest.kt) · [ClaudeToolMediaTest](../../app/src/test/java/dev/agentx/data/agent/claude/ClaudeToolMediaTest.kt) · [ClaudeTranscriptExposureTest](../../app/src/test/java/dev/agentx/data/agent/claude/ClaudeTranscriptExposureTest.kt)

### app/src/test/java/dev/agentx/data/agent/codex

[CodexTranscriptTest](../../app/src/test/java/dev/agentx/data/agent/codex/CodexTranscriptTest.kt)

### app/src/test/java/dev/agentx/data/agent/dsh

[DshHistoryPagingTest](../../app/src/test/java/dev/agentx/data/agent/dsh/DshHistoryPagingTest.kt)

### app/src/test/java/dev/agentx/data/agent/opencode

[OpenCodeAuthTest](../../app/src/test/java/dev/agentx/data/agent/opencode/OpenCodeAuthTest.kt) · [OpenCodeNoticesTest](../../app/src/test/java/dev/agentx/data/agent/opencode/OpenCodeNoticesTest.kt) · [OpenCodeP4Test](../../app/src/test/java/dev/agentx/data/agent/opencode/OpenCodeP4Test.kt) · [OpenCodeToolMetaTest](../../app/src/test/java/dev/agentx/data/agent/opencode/OpenCodeToolMetaTest.kt) · [OpenCodeToolTypeTest](../../app/src/test/java/dev/agentx/data/agent/opencode/OpenCodeToolTypeTest.kt) · [OpenCodeTranscriptTest](../../app/src/test/java/dev/agentx/data/agent/opencode/OpenCodeTranscriptTest.kt)

### app/src/test/java/dev/agentx/data/agent/queue

[MessageQueueManagerTest](../../app/src/test/java/dev/agentx/data/agent/queue/MessageQueueManagerTest.kt) `J` · [QueueFilesTest](../../app/src/test/java/dev/agentx/data/agent/queue/QueueFilesTest.kt) `J`

### app/src/test/java/dev/agentx/data/http

[HttpReasonTest](../../app/src/test/java/dev/agentx/data/http/HttpReasonTest.kt)

### app/src/test/java/dev/agentx/data/jarvis

[JarvisYesNoTest](../../app/src/test/java/dev/agentx/data/jarvis/JarvisYesNoTest.kt)

### app/src/test/java/dev/agentx/data/local

[ChatBackupsTest](../../app/src/test/java/dev/agentx/data/local/ChatBackupsTest.kt) `J` · [RootfsTargetTest](../../app/src/test/java/dev/agentx/data/local/RootfsTargetTest.kt) `J` · [TermuxRelocationTest](../../app/src/test/java/dev/agentx/data/local/TermuxRelocationTest.kt) `J`

### app/src/test/java/dev/agentx/data/memory

[MemorySyncTest](../../app/src/test/java/dev/agentx/data/memory/MemorySyncTest.kt) `J`

### app/src/test/java/dev/agentx/data/netcap

[NetcapCaptureRequestsTest](../../app/src/test/java/dev/agentx/data/netcap/NetcapCaptureRequestsTest.kt)

### app/src/test/java/dev/agentx/data/privatespace

[PrivateSpaceCryptoTest](../../app/src/test/java/dev/agentx/data/privatespace/PrivateSpaceCryptoTest.kt)

### app/src/test/java/dev/agentx/data/remote

[McpDeviceIdTest](../../app/src/test/java/dev/agentx/data/remote/McpDeviceIdTest.kt) · [PromptExpansionTest](../../app/src/test/java/dev/agentx/data/remote/PromptExpansionTest.kt) `J`

### app/src/test/java/dev/agentx/data/remote/core/hubws

[HubProtoJsonTest](../../app/src/test/java/dev/agentx/data/remote/core/hubws/HubProtoJsonTest.kt) `J`

### app/src/test/java/dev/agentx/data/teams

[TeamDmHandoffTest](../../app/src/test/java/dev/agentx/data/teams/TeamDmHandoffTest.kt) · [TeamHistoryTest](../../app/src/test/java/dev/agentx/data/teams/TeamHistoryTest.kt) `C` · [TeamsPhase0Test](../../app/src/test/java/dev/agentx/data/teams/TeamsPhase0Test.kt) · [TeamsPhase1Test](../../app/src/test/java/dev/agentx/data/teams/TeamsPhase1Test.kt) · [TeamsPhase2Test](../../app/src/test/java/dev/agentx/data/teams/TeamsPhase2Test.kt) · [TeamsPhase3Test](../../app/src/test/java/dev/agentx/data/teams/TeamsPhase3Test.kt) · [TeamsPhase4Test](../../app/src/test/java/dev/agentx/data/teams/TeamsPhase4Test.kt) · [TeamsPhase5Test](../../app/src/test/java/dev/agentx/data/teams/TeamsPhase5Test.kt) · [TeamsPhase6Test](../../app/src/test/java/dev/agentx/data/teams/TeamsPhase6Test.kt) `J` · [TeamsPhase7Test](../../app/src/test/java/dev/agentx/data/teams/TeamsPhase7Test.kt)

### app/src/test/java/dev/agentx/domain/chat

[NumberedLinesTest](../../app/src/test/java/dev/agentx/domain/chat/NumberedLinesTest.kt) · [TrajectoryErrorIngestionTest](../../app/src/test/java/dev/agentx/domain/chat/TrajectoryErrorIngestionTest.kt) · [TrajectoryIdleTest](../../app/src/test/java/dev/agentx/domain/chat/TrajectoryIdleTest.kt) · [TrajectoryStepTypesTest](../../app/src/test/java/dev/agentx/domain/chat/TrajectoryStepTypesTest.kt) · [TrajectoryToolExposureTest](../../app/src/test/java/dev/agentx/domain/chat/TrajectoryToolExposureTest.kt) · [TrajectoryToolImagesTest](../../app/src/test/java/dev/agentx/domain/chat/TrajectoryToolImagesTest.kt)

### app/src/test/java/dev/agentx/theme

[ChatRenderingTest](../../app/src/test/java/dev/agentx/theme/ChatRenderingTest.kt) · [EtaAppearanceTest](../../app/src/test/java/dev/agentx/theme/EtaAppearanceTest.kt) `C` · [EtaPaletteTest](../../app/src/test/java/dev/agentx/theme/EtaPaletteTest.kt) `C`

### app/src/test/java/dev/agentx/ui/agents

[AgentApiStatusTest](../../app/src/test/java/dev/agentx/ui/agents/AgentApiStatusTest.kt)

### app/src/test/java/dev/agentx/ui/browser

[ExtensionSkillsTest](../../app/src/test/java/dev/agentx/ui/browser/ExtensionSkillsTest.kt) `J` · [PluginRepositoriesTest](../../app/src/test/java/dev/agentx/ui/browser/PluginRepositoriesTest.kt) `J`

### app/src/test/java/dev/agentx/ui/browser/mcp

[CdpFrameTest](../../app/src/test/java/dev/agentx/ui/browser/mcp/CdpFrameTest.kt) `J`

### app/src/test/java/dev/agentx/ui/components

[BouncyOverscrollEffectTest](../../app/src/test/java/dev/agentx/ui/components/BouncyOverscrollEffectTest.kt) `C` · [ChatMenuPositionTest](../../app/src/test/java/dev/agentx/ui/components/ChatMenuPositionTest.kt) `C` · [CodeBlockPreviewTest](../../app/src/test/java/dev/agentx/ui/components/CodeBlockPreviewTest.kt) · [ContextBlocksTest](../../app/src/test/java/dev/agentx/ui/components/ContextBlocksTest.kt) · [DiffAndDetailsTest](../../app/src/test/java/dev/agentx/ui/components/DiffAndDetailsTest.kt) · [FootnoteTest](../../app/src/test/java/dev/agentx/ui/components/FootnoteTest.kt) · [MarkdownGapTest](../../app/src/test/java/dev/agentx/ui/components/MarkdownGapTest.kt) `C` · [ReplyControlsTest](../../app/src/test/java/dev/agentx/ui/components/ReplyControlsTest.kt) · [ToolCardTextTest](../../app/src/test/java/dev/agentx/ui/components/ToolCardTextTest.kt)

### app/src/test/java/dev/agentx/ui/drawer

[HistoryPaneTest](../../app/src/test/java/dev/agentx/ui/drawer/HistoryPaneTest.kt) · [HistorySnapshotTest](../../app/src/test/java/dev/agentx/ui/drawer/HistorySnapshotTest.kt) `J`

### app/src/test/java/dev/agentx/ui/main

[MainScreenViewModelTest](../../app/src/test/java/dev/agentx/ui/main/MainScreenViewModelTest.kt)

### app/src/test/java/dev/agentx/ui/models

[ModelPickerTest](../../app/src/test/java/dev/agentx/ui/models/ModelPickerTest.kt) `C`

### app/src/test/java/dev/agentx/ui/navigation

[WindowHistoryTest](../../app/src/test/java/dev/agentx/ui/navigation/WindowHistoryTest.kt)

### app/src/test/java/dev/agentx/ui/settings/navigation

[SettingsNavigationTest](../../app/src/test/java/dev/agentx/ui/settings/navigation/SettingsNavigationTest.kt) `C`

### app/src/test/java/dev/agentx/ui/settings/search

[SettingsSearchIndexTest](../../app/src/test/java/dev/agentx/ui/settings/search/SettingsSearchIndexTest.kt)

### chat-engine/src/main/java/dev/agentx/data/media

[InlineMediaStore](../../chat-engine/src/main/java/dev/agentx/data/media/InlineMediaStore.kt) `AJ`

### chat-engine/src/main/java/dev/agentx/domain/chat

[NumberedLines](../../chat-engine/src/main/java/dev/agentx/domain/chat/NumberedLines.kt) · [TrajectoryParser](../../chat-engine/src/main/java/dev/agentx/domain/chat/TrajectoryParser.kt) `AJ` · [TrajectoryProcessor](../../chat-engine/src/main/java/dev/agentx/domain/chat/TrajectoryProcessor.kt) `J` · [VoiceTurn](../../chat-engine/src/main/java/dev/agentx/domain/chat/VoiceTurn.kt)

### chat-models/src/main/java/dev/agentx/data/remote/dto

[AgyPluginDto](../../chat-models/src/main/java/dev/agentx/data/remote/dto/AgyPluginDto.kt) · [CloudCodeDto](../../chat-models/src/main/java/dev/agentx/data/remote/dto/CloudCodeDto.kt) · [CortexInteractionDto](../../chat-models/src/main/java/dev/agentx/data/remote/dto/CortexInteractionDto.kt) · [CortexTrajectoryDto](../../chat-models/src/main/java/dev/agentx/data/remote/dto/CortexTrajectoryDto.kt)

### chat-models/src/main/java/dev/agentx/domain/model

[ChatModels](../../chat-models/src/main/java/dev/agentx/domain/model/ChatModels.kt) `J` · [ChatTurnModels](../../chat-models/src/main/java/dev/agentx/domain/model/ChatTurnModels.kt) · [ChoiceQuestionModels](../../chat-models/src/main/java/dev/agentx/domain/model/ChoiceQuestionModels.kt) `J`

### i18n-core/src/main/java/dev/agentx/i18n

[I18n](../../i18n-core/src/main/java/dev/agentx/i18n/I18n.kt)

### pet-engine/src/main/java/dev/agentx/ui/components/pet

[PetArt](../../pet-engine/src/main/java/dev/agentx/ui/components/pet/PetArt.kt) `AVC` · [PetBeep](../../pet-engine/src/main/java/dev/agentx/ui/components/pet/PetBeep.kt) `C` · [PetCinder](../../pet-engine/src/main/java/dev/agentx/ui/components/pet/PetCinder.kt) `C` · [PetDrawing](../../pet-engine/src/main/java/dev/agentx/ui/components/pet/PetDrawing.kt) · [PetFrost](../../pet-engine/src/main/java/dev/agentx/ui/components/pet/PetFrost.kt) `C` · [PetGemmy](../../pet-engine/src/main/java/dev/agentx/ui/components/pet/PetGemmy.kt) `C` · [PetKitsu](../../pet-engine/src/main/java/dev/agentx/ui/components/pet/PetKitsu.kt) `C` · [PetLotl](../../pet-engine/src/main/java/dev/agentx/ui/components/pet/PetLotl.kt) `C` · [PetMist](../../pet-engine/src/main/java/dev/agentx/ui/components/pet/PetMist.kt) `C` · [PetMochi](../../pet-engine/src/main/java/dev/agentx/ui/components/pet/PetMochi.kt) `C` · [PetSim](../../pet-engine/src/main/java/dev/agentx/ui/components/pet/PetSim.kt) `C`

