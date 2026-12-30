# AgentX changelog

Every change in every AgentX release, newest first. Prereleases are marked *alpha* or *beta*.
This file is made from the history of `version.json` by `scripts/changelog_history.py` after each release: don't
edit it by hand.

For what the app can do today, see the [README](README.md) and the [docs](https://github.com/krishna000627-pixel/agentx#readme). The whole
documentation as one text file, for AI tools: [llms-full.txt](https://github.com/krishna000627-pixel/agentx#readme).

## 3.0.0-beta.23 (beta) · 2026-12-30

1. Standalone AgentX cleanup: switched plugins and Pet Store to your forked repos (krishna000627-pixel/agentx_plugins and krishna000627-pixel/agentx-pets), removed X11/termux-x11 screens and code, hid Ubuntu chroot pages in Settings/Search, and updated remaining app code, Go helpers, scripts, en.json keys, schemes (agentx://, agentx-miniapp://, /_agentx/, /__agentx/login, chrome.agentx, agentx.invalid), and all docs to AgentX (keeping only migration helpers for old chats and backups)
2. Upgraded the AgentX launcher icon with a sharp adaptive AX prism monogram (obsidian carbon glow canvas, electric cyan/blue/white blades, plus Android 13+ monochrome icon)
3. Moved the pinned Inline Plan progress pill out of the middle of the page and docked it cleanly above the message input bar (opposite the command/timer circle)
4. Fixed the ChatAutoTitle nested comment build error so live launch-time chat title sync, free one-tap batch rename, and ask-AI rename ship cleanly
5. Rebranded 15 bundled asset files (backup/restore/git scripts, Download/AgentX/backups, browser runtime, mini-apps SDK, render guide, chrootctl) from AntiGem to AgentX while preserving backward compatibility
6. Added automatic live chat title sync on launch (pushes real titles from annotations/*.pbtxt, cleans legacy AntiGem titles, and summarizes generic chats from their first prompt — no waiting to open each chat)
7. Added two buttons in Settings → Agents → Global context: Auto-rename all generic chats now (free) and Ask every generic chat AI to rename itself (sends a 1-line prompt with confirmation)
8. Added automatic chat renaming via lightweight ```agentx-title blocks (zero extra API calls, works across all 6 agents, falls back to the latest ```plan card title, and manual edits stay auto-renamable anytime)
9. Added Auto-rename chats toggle and a one-tap Rename old AntiGem chat titles → AgentX button in Settings → Agents → Global context
10. Added Global Context instruction so every chat automatically keeps a sharp 3–6 word title as its work shifts
11. Complete AgentX rename: renamed core classes (AgentXApplication, AgentXService, AgentXFileProvider, AgentXDocumentsProvider, AgentXDeviceAdminReceiver, AgentXGuide, AgentXLiveDiagnostics), notification/chime resources, app themes, APK archive names, Manifest labels, RenderBundle header, and rewrote README.md as standalone AgentX
12. Removed remaining AntiGem Discord links from About and Crash screens (Crash screen now links to AgentX GitHub Issues) and added the AgentX repo URL (krishna000627-pixel/agentx) to built-in Global Context
13. Added a simple AgentX mode picker subpage under Settings → Agents → AgentX mode (also linked from Global Context) to switch between Builder, Deep Plan, Unkillable, Beginner, and Focus
14. Upgraded the floating command/timer circle: shows both command count and live schedule countdown seconds together when both are active, reuses existing Terminal tabs for the same running command, and prints clear completion markers
15. Added a compact pinned Inline Plan progress chip (e.g. 3/5 done · 1 active) at the top of chat while a plan is unfinished — tap to jump to the live card, auto-hides when complete
16. Inline Plan Cards now keep only one live card per plan title in chat: older copies automatically collapse away as updated plans arrive
17. Updated agent instructions so inline plan cards are only re-emitted when a step changes or finishes
18. Removed the standalone Tasks page from navigation, bottom bar, floating pills, page overview, and Settings home while keeping the floating command/timer circle in chat
19. Upgraded the floating command/timer circle to show live schedule countdown seconds (e.g. 42s) when timers are waiting, command count when commands are running, and exact live status inside the popup
20. Added 1-tap open in Terminal on running commands: streams the real live command log via tail -n 200 -f (remapped to dev.agentx) or displays buffered stdout/stderr and matching processes if no log file exists yet
21. Removed App Hub and Plans pages (and plan_mcp / apphub_mcp presets) while keeping Tasks and AI-checked Inline Plan Cards
22. Made Inline Plan Cards read-only for the user and updated strictly by the AI ([ ] pending, [/] active, [x] done) across all chats including resumed and backed-up chats
23. Added native Antigravity Plan Mode (Default / Plan) inside the composer control menu, matching OpenCode's switcher and wired to Antigravity's native planner_mode + plan_execute fields while keeping voice calling working
24. Redesigned the Pill & Bottom Navigation editor (OrderGroups, PillPages, BottomNavigationPage, SwitcherOverviewSettings) with crisp Eta grouped cards, one-tap up/down buttons, smooth drag handle, add/remove buttons, and clean symbol picker
25. Replaced remaining AntiGem prompt/memory tags with AgentX (agentx-expansion, agentx-memory, [AgentX agent memory: ...]) while keeping backward compatibility for old chats and saved memories
26. Fixed the single-digit wrap in the New Update Available dialog so long beta version ranges (e.g. v3.0.0-beta.15 → v3.0.0-beta.16) always stay on one line
27. Restyled Tasks, Plans, App Hub, and Inline Plan Cards with AgentX's native Eta UI (GlassTopAppBar large serif header, SettingsCardRow grouped rounded cards, SettingsRule hairlines, SettingsChoice dropdowns, AppColors theme roles, AMOLED pure black surface)
28. Added portable App Hub Backup & Restore (saves tracked apps, active AgentX mode, server ports 1240/1241/8769, and optional GitHub PAT to Download/AgentX/Backups/ as JSON; 1-tap restore from saved files or pasted JSON)
29. Added apphub_export_backup and apphub_import_backup MCP tools to apphub_mcp
30. Included .agentx/apphub/apps.json and agentx-meta.json (mode + ports) in daily rotating auto-backup & Backup Logins Only zip
31. Split Tasks & Plans into 2 separate top-level pages (no more shared tab bar)
32. Added Inline Markdown Plan Cards inside normal chat: any ```plan fenced block renders as an interactive checklist card with progress bar and one-tap Save to Plans
33. Merged App Hub (from krishna000627-pixel/apphub) natively into AgentX: new App Hub page (CI runs, error cards, latest APK vs installed tag, Import Repos, Trigger Build, Fix-Error prompt, GitHub Actions Variables) + apphub_mcp (/apphub)
34. Added 1-tap AgentX Modes (Builder, Deep Plan, Unkillable, Beginner, Focus) in Tasks and injected into agent context
35. Added plan_mcp (/plan) and apphub_mcp (/apphub) one-tap presets to Settings → MCP for Agy, Claude Code, Codex, OpenCode, and DSH
36. Reordered default navigation tools to put Chat, Tasks, Plans, App Hub, Terminal, and Files first — removed IDE from default pins (still available in Settings)
37. Full standalone AgentX rewire: internal Kotlin package renamed from ai.antigem.* to dev.agentx.* across all modules, buildSrc, manifests, and ProGuard rules
38. Rewired all URLs, netcap, RenderBundle, catalogs, Go modules (agentx/netcap, agentx-bridge), Download/AgentX, ~/.agentx & ~/.agentx_bridge, en.json strings, /agentx guide, JS globals (agentX + compat alias), and removed upstream AntiGem watcher, donate, and unused workflows
39. Upgraded GitHub Actions release.yml to Node 24-compatible action versions
40. Added safe one-time backed-up LegacyMigration (auto-migrates ~/.antigem -> ~/.agentx, ~/.antigem_bridge -> ~/.agentx_bridge, and byte-for-byte rewrites legacy /ai.antigem/ paths inside ~/.gemini SQLite DBs before agy starts) + TermuxRelocation safeguards (skips git repos and Java class names)
41. Added native Plan System (plan_mcp at /plan + Markdown mirror in .agentx/plans/ + Tasks | Plans tab with live checklist, progress bars, approve/complete/archive/share)
42. Upgraded Tasks screen: stopped borrowing Teams labels (dedicated L.common.tasks), tap any Terminal/Termux session row to inspect cwd, command, and live tail output, added Stop button on running IDE commands, and one-tap Unkillable Mode preset
43. Added live next-wakeup schedule countdown and active task count in the persistent foreground notification
44. Added daily rotating auto-backup (WorkManager) + 1-tap Backup Logins Only button in Backups, in-app AgentX CI build trigger & status card in About, and optional synthesized whip-crack sound effect
45. Fixed migrated-chat workspace path errors: automatically remaps legacy /data/user/0/ai.antigem/ paths to /data/user/0/dev.agentx/ (falling back to $HOME) across Agy, Claude Code, Codex, OpenCode, DSH, Terminal, Git, and shell execution
46. PetMenu now stays strictly a 6-chip (2×3) grid: Whip replaces Nap when enabled
47. Made whip a native pet move and line in pet_create / pet_update / pet_preview with combo shake, escalating sparkles, and haptic feedback across both menu and pet_whip
48. Added built-in AgentX update & tools reminder prompt for agents (app rename, dev.agentx, ports 1240/1241/8769, Tasks tab, WakeLock+Wi-Fi, pet_whip)
49. Removed the onboarding Security Review quiz step (auto-completes cleanly)
50. Added playful pet_whip MCP tool and Whip button on the floating pet menu (compatible with all old pets; new pets can define custom whip animations & lines.whip)
51. Long-press your floating pet over another app and tap Talk to start Jarvis. For a shortcut, set Double-tap to “Talk to Jarvis” in Settings → Appearance → Pets → Outside the app
52. Scroll wide chat tables sideways in Grid. For tables with three or more columns that don’t fit the screen, switch to Cards to expand one row or all rows at once
53. Zoomed images look sharper in chat and Mini Apps. Tap a full-screen chat image to hide or show the controls, or tap Reset Zoom to fit it to the screen
54. Set a separate startup timeout for each Codex MCP server. After saving, check the connection, view error details or retry a failed reload without re-entering your settings
55. Jarvis no longer marks Antigravity cloud tasks as finished too early. It keeps watching after a “no progress” alert so it can report the result when it arrives
56. Improved Antigravity cloud chat recovery after a connection drops. Fixed out-of-order messages and missing approval alerts
57. Jarvis quick settings now let you choose how long to wait for a follow-up, from 2 to 30 seconds. Starting Jarvis from the pet won’t interrupt an active voice call
58. Try the bottom bar in Settings without switching away from floating pills. Preview math and diagram formats without changing which ones are enabled
59. Improved Settings layouts in narrow windows and with large text. You can now use TalkBack actions or arrow keys to position a Jarvis picture or shortcut icon while cropping
60. Fixed the Connect to PC switch ignoring taps. You can now tap anywhere on the row to turn it on or off
61. REA now detects older JADX installations and checks that each component is installed before reporting success

## 3.0.0-beta.22 (beta) · 2026-12-30

1. Upgraded the AgentX launcher icon with a sharp adaptive AX prism monogram (obsidian carbon glow canvas, electric cyan/blue/white blades, plus Android 13+ monochrome icon)
2. Moved the pinned Inline Plan progress pill out of the middle of the page and docked it cleanly above the message input bar (opposite the command/timer circle)
3. Fixed the ChatAutoTitle nested comment build error so live launch-time chat title sync, free one-tap batch rename, and ask-AI rename ship cleanly
4. Rebranded 15 bundled asset files (backup/restore/git scripts, Download/AgentX/backups, browser runtime, mini-apps SDK, render guide, chrootctl) from AntiGem to AgentX while preserving backward compatibility
5. Added automatic live chat title sync on launch (pushes real titles from annotations/*.pbtxt, cleans legacy AntiGem titles, and summarizes generic chats from their first prompt — no waiting to open each chat)
6. Added two buttons in Settings → Agents → Global context: Auto-rename all generic chats now (free) and Ask every generic chat AI to rename itself (sends a 1-line prompt with confirmation)
7. Added automatic chat renaming via lightweight ```agentx-title blocks (zero extra API calls, works across all 6 agents, falls back to the latest ```plan card title, and manual edits stay auto-renamable anytime)
8. Added Auto-rename chats toggle and a one-tap Rename old AntiGem chat titles → AgentX button in Settings → Agents → Global context
9. Added Global Context instruction so every chat automatically keeps a sharp 3–6 word title as its work shifts
10. Complete AgentX rename: renamed core classes (AgentXApplication, AgentXService, AgentXFileProvider, AgentXDocumentsProvider, AgentXDeviceAdminReceiver, AgentXGuide, AgentXLiveDiagnostics), notification/chime resources, app themes, APK archive names, Manifest labels, RenderBundle header, and rewrote README.md as standalone AgentX
11. Removed remaining AntiGem Discord links from About and Crash screens (Crash screen now links to AgentX GitHub Issues) and added the AgentX repo URL (krishna000627-pixel/agentx) to built-in Global Context
12. Added a simple AgentX mode picker subpage under Settings → Agents → AgentX mode (also linked from Global Context) to switch between Builder, Deep Plan, Unkillable, Beginner, and Focus
13. Upgraded the floating command/timer circle: shows both command count and live schedule countdown seconds together when both are active, reuses existing Terminal tabs for the same running command, and prints clear completion markers
14. Added a compact pinned Inline Plan progress chip (e.g. 3/5 done · 1 active) at the top of chat while a plan is unfinished — tap to jump to the live card, auto-hides when complete
15. Inline Plan Cards now keep only one live card per plan title in chat: older copies automatically collapse away as updated plans arrive
16. Updated agent instructions so inline plan cards are only re-emitted when a step changes or finishes
17. Removed the standalone Tasks page from navigation, bottom bar, floating pills, page overview, and Settings home while keeping the floating command/timer circle in chat
18. Upgraded the floating command/timer circle to show live schedule countdown seconds (e.g. 42s) when timers are waiting, command count when commands are running, and exact live status inside the popup
19. Added 1-tap open in Terminal on running commands: streams the real live command log via tail -n 200 -f (remapped to dev.agentx) or displays buffered stdout/stderr and matching processes if no log file exists yet
20. Removed App Hub and Plans pages (and plan_mcp / apphub_mcp presets) while keeping Tasks and AI-checked Inline Plan Cards
21. Made Inline Plan Cards read-only for the user and updated strictly by the AI ([ ] pending, [/] active, [x] done) across all chats including resumed and backed-up chats
22. Added native Antigravity Plan Mode (Default / Plan) inside the composer control menu, matching OpenCode's switcher and wired to Antigravity's native planner_mode + plan_execute fields while keeping voice calling working
23. Redesigned the Pill & Bottom Navigation editor (OrderGroups, PillPages, BottomNavigationPage, SwitcherOverviewSettings) with crisp Eta grouped cards, one-tap up/down buttons, smooth drag handle, add/remove buttons, and clean symbol picker
24. Replaced remaining AntiGem prompt/memory tags with AgentX (agentx-expansion, agentx-memory, [AgentX agent memory: ...]) while keeping backward compatibility for old chats and saved memories
25. Fixed the single-digit wrap in the New Update Available dialog so long beta version ranges (e.g. v3.0.0-beta.15 → v3.0.0-beta.16) always stay on one line
26. Restyled Tasks, Plans, App Hub, and Inline Plan Cards with AgentX's native Eta UI (GlassTopAppBar large serif header, SettingsCardRow grouped rounded cards, SettingsRule hairlines, SettingsChoice dropdowns, AppColors theme roles, AMOLED pure black surface)
27. Added portable App Hub Backup & Restore (saves tracked apps, active AgentX mode, server ports 1240/1241/8769, and optional GitHub PAT to Download/AgentX/Backups/ as JSON; 1-tap restore from saved files or pasted JSON)
28. Added apphub_export_backup and apphub_import_backup MCP tools to apphub_mcp
29. Included .agentx/apphub/apps.json and agentx-meta.json (mode + ports) in daily rotating auto-backup & Backup Logins Only zip
30. Split Tasks & Plans into 2 separate top-level pages (no more shared tab bar)
31. Added Inline Markdown Plan Cards inside normal chat: any ```plan fenced block renders as an interactive checklist card with progress bar and one-tap Save to Plans
32. Merged App Hub (from krishna000627-pixel/apphub) natively into AgentX: new App Hub page (CI runs, error cards, latest APK vs installed tag, Import Repos, Trigger Build, Fix-Error prompt, GitHub Actions Variables) + apphub_mcp (/apphub)
33. Added 1-tap AgentX Modes (Builder, Deep Plan, Unkillable, Beginner, Focus) in Tasks and injected into agent context
34. Added plan_mcp (/plan) and apphub_mcp (/apphub) one-tap presets to Settings → MCP for Agy, Claude Code, Codex, OpenCode, and DSH
35. Reordered default navigation tools to put Chat, Tasks, Plans, App Hub, Terminal, and Files first — removed IDE from default pins (still available in Settings)
36. Full standalone AgentX rewire: internal Kotlin package renamed from ai.antigem.* to dev.agentx.* across all modules, buildSrc, manifests, and ProGuard rules
37. Rewired all URLs, netcap, RenderBundle, catalogs, Go modules (agentx/netcap, agentx-bridge), Download/AgentX, ~/.agentx & ~/.agentx_bridge, en.json strings, /agentx guide, JS globals (agentX + compat alias), and removed upstream AntiGem watcher, donate, and unused workflows
38. Upgraded GitHub Actions release.yml to Node 24-compatible action versions
39. Added safe one-time backed-up LegacyMigration (auto-migrates ~/.antigem -> ~/.agentx, ~/.antigem_bridge -> ~/.agentx_bridge, and byte-for-byte rewrites legacy /ai.antigem/ paths inside ~/.gemini SQLite DBs before agy starts) + TermuxRelocation safeguards (skips git repos and Java class names)
40. Added native Plan System (plan_mcp at /plan + Markdown mirror in .agentx/plans/ + Tasks | Plans tab with live checklist, progress bars, approve/complete/archive/share)
41. Upgraded Tasks screen: stopped borrowing Teams labels (dedicated L.common.tasks), tap any Terminal/Termux session row to inspect cwd, command, and live tail output, added Stop button on running IDE commands, and one-tap Unkillable Mode preset
42. Added live next-wakeup schedule countdown and active task count in the persistent foreground notification
43. Added daily rotating auto-backup (WorkManager) + 1-tap Backup Logins Only button in Backups, in-app AgentX CI build trigger & status card in About, and optional synthesized whip-crack sound effect
44. Fixed migrated-chat workspace path errors: automatically remaps legacy /data/user/0/ai.antigem/ paths to /data/user/0/dev.agentx/ (falling back to $HOME) across Agy, Claude Code, Codex, OpenCode, DSH, Terminal, Git, and shell execution
45. PetMenu now stays strictly a 6-chip (2×3) grid: Whip replaces Nap when enabled
46. Made whip a native pet move and line in pet_create / pet_update / pet_preview with combo shake, escalating sparkles, and haptic feedback across both menu and pet_whip
47. Added built-in AgentX update & tools reminder prompt for agents (app rename, dev.agentx, ports 1240/1241/8769, Tasks tab, WakeLock+Wi-Fi, pet_whip)
48. Removed the onboarding Security Review quiz step (auto-completes cleanly)
49. Added playful pet_whip MCP tool and Whip button on the floating pet menu (compatible with all old pets; new pets can define custom whip animations & lines.whip)
50. Long-press your floating pet over another app and tap Talk to start Jarvis. For a shortcut, set Double-tap to “Talk to Jarvis” in Settings → Appearance → Pets → Outside the app
51. Scroll wide chat tables sideways in Grid. For tables with three or more columns that don’t fit the screen, switch to Cards to expand one row or all rows at once
52. Zoomed images look sharper in chat and Mini Apps. Tap a full-screen chat image to hide or show the controls, or tap Reset Zoom to fit it to the screen
53. Set a separate startup timeout for each Codex MCP server. After saving, check the connection, view error details or retry a failed reload without re-entering your settings
54. Jarvis no longer marks Antigravity cloud tasks as finished too early. It keeps watching after a “no progress” alert so it can report the result when it arrives
55. Improved Antigravity cloud chat recovery after a connection drops. Fixed out-of-order messages and missing approval alerts
56. Jarvis quick settings now let you choose how long to wait for a follow-up, from 2 to 30 seconds. Starting Jarvis from the pet won’t interrupt an active voice call
57. Try the bottom bar in Settings without switching away from floating pills. Preview math and diagram formats without changing which ones are enabled
58. Improved Settings layouts in narrow windows and with large text. You can now use TalkBack actions or arrow keys to position a Jarvis picture or shortcut icon while cropping
59. Fixed the Connect to PC switch ignoring taps. You can now tap anywhere on the row to turn it on or off
60. REA now detects older JADX installations and checks that each component is installed before reporting success

## 3.0.0-beta.21 (beta) · 2026-12-30

1. Added automatic live chat title sync on launch (pushes real titles from annotations/*.pbtxt, cleans legacy AntiGem titles, and summarizes generic chats from their first prompt — no waiting to open each chat)
2. Added two buttons in Settings → Agents → Global context: Auto-rename all generic chats now (free) and Ask every generic chat AI to rename itself (sends a 1-line prompt with confirmation)
3. Added automatic chat renaming via lightweight ```agentx-title blocks (zero extra API calls, works across all 6 agents, falls back to the latest ```plan card title, and manual edits stay auto-renamable anytime)
4. Added Auto-rename chats toggle and a one-tap Rename old AntiGem chat titles → AgentX button in Settings → Agents → Global context
5. Added Global Context instruction so every chat automatically keeps a sharp 3–6 word title as its work shifts
6. Complete AgentX rename: renamed core classes (AgentXApplication, AgentXService, AgentXFileProvider, AgentXDocumentsProvider, AgentXDeviceAdminReceiver, AgentXGuide, AgentXLiveDiagnostics), notification/chime resources, app themes, APK archive names, Manifest labels, RenderBundle header, and rewrote README.md as standalone AgentX
7. Removed remaining AntiGem Discord links from About and Crash screens (Crash screen now links to AgentX GitHub Issues) and added the AgentX repo URL (krishna000627-pixel/agentx) to built-in Global Context
8. Added a simple AgentX mode picker subpage under Settings → Agents → AgentX mode (also linked from Global Context) to switch between Builder, Deep Plan, Unkillable, Beginner, and Focus
9. Upgraded the floating command/timer circle: shows both command count and live schedule countdown seconds together when both are active, reuses existing Terminal tabs for the same running command, and prints clear completion markers
10. Added a compact pinned Inline Plan progress chip (e.g. 3/5 done · 1 active) at the top of chat while a plan is unfinished — tap to jump to the live card, auto-hides when complete
11. Inline Plan Cards now keep only one live card per plan title in chat: older copies automatically collapse away as updated plans arrive
12. Updated agent instructions so inline plan cards are only re-emitted when a step changes or finishes
13. Removed the standalone Tasks page from navigation, bottom bar, floating pills, page overview, and Settings home while keeping the floating command/timer circle in chat
14. Upgraded the floating command/timer circle to show live schedule countdown seconds (e.g. 42s) when timers are waiting, command count when commands are running, and exact live status inside the popup
15. Added 1-tap open in Terminal on running commands: streams the real live command log via tail -n 200 -f (remapped to dev.agentx) or displays buffered stdout/stderr and matching processes if no log file exists yet
16. Removed App Hub and Plans pages (and plan_mcp / apphub_mcp presets) while keeping Tasks and AI-checked Inline Plan Cards
17. Made Inline Plan Cards read-only for the user and updated strictly by the AI ([ ] pending, [/] active, [x] done) across all chats including resumed and backed-up chats
18. Added native Antigravity Plan Mode (Default / Plan) inside the composer control menu, matching OpenCode's switcher and wired to Antigravity's native planner_mode + plan_execute fields while keeping voice calling working
19. Redesigned the Pill & Bottom Navigation editor (OrderGroups, PillPages, BottomNavigationPage, SwitcherOverviewSettings) with crisp Eta grouped cards, one-tap up/down buttons, smooth drag handle, add/remove buttons, and clean symbol picker
20. Replaced remaining AntiGem prompt/memory tags with AgentX (agentx-expansion, agentx-memory, [AgentX agent memory: ...]) while keeping backward compatibility for old chats and saved memories
21. Fixed the single-digit wrap in the New Update Available dialog so long beta version ranges (e.g. v3.0.0-beta.15 → v3.0.0-beta.16) always stay on one line
22. Restyled Tasks, Plans, App Hub, and Inline Plan Cards with AgentX's native Eta UI (GlassTopAppBar large serif header, SettingsCardRow grouped rounded cards, SettingsRule hairlines, SettingsChoice dropdowns, AppColors theme roles, AMOLED pure black surface)
23. Added portable App Hub Backup & Restore (saves tracked apps, active AgentX mode, server ports 1240/1241/8769, and optional GitHub PAT to Download/AgentX/Backups/ as JSON; 1-tap restore from saved files or pasted JSON)
24. Added apphub_export_backup and apphub_import_backup MCP tools to apphub_mcp
25. Included .agentx/apphub/apps.json and agentx-meta.json (mode + ports) in daily rotating auto-backup & Backup Logins Only zip
26. Split Tasks & Plans into 2 separate top-level pages (no more shared tab bar)
27. Added Inline Markdown Plan Cards inside normal chat: any ```plan fenced block renders as an interactive checklist card with progress bar and one-tap Save to Plans
28. Merged App Hub (from krishna000627-pixel/apphub) natively into AgentX: new App Hub page (CI runs, error cards, latest APK vs installed tag, Import Repos, Trigger Build, Fix-Error prompt, GitHub Actions Variables) + apphub_mcp (/apphub)
29. Added 1-tap AgentX Modes (Builder, Deep Plan, Unkillable, Beginner, Focus) in Tasks and injected into agent context
30. Added plan_mcp (/plan) and apphub_mcp (/apphub) one-tap presets to Settings → MCP for Agy, Claude Code, Codex, OpenCode, and DSH
31. Reordered default navigation tools to put Chat, Tasks, Plans, App Hub, Terminal, and Files first — removed IDE from default pins (still available in Settings)
32. Full standalone AgentX rewire: internal Kotlin package renamed from ai.antigem.* to dev.agentx.* across all modules, buildSrc, manifests, and ProGuard rules
33. Rewired all URLs, netcap, RenderBundle, catalogs, Go modules (agentx/netcap, agentx-bridge), Download/AgentX, ~/.agentx & ~/.agentx_bridge, en.json strings, /agentx guide, JS globals (agentX + compat alias), and removed upstream AntiGem watcher, donate, and unused workflows
34. Upgraded GitHub Actions release.yml to Node 24-compatible action versions
35. Added safe one-time backed-up LegacyMigration (auto-migrates ~/.antigem -> ~/.agentx, ~/.antigem_bridge -> ~/.agentx_bridge, and byte-for-byte rewrites legacy /ai.antigem/ paths inside ~/.gemini SQLite DBs before agy starts) + TermuxRelocation safeguards (skips git repos and Java class names)
36. Added native Plan System (plan_mcp at /plan + Markdown mirror in .agentx/plans/ + Tasks | Plans tab with live checklist, progress bars, approve/complete/archive/share)
37. Upgraded Tasks screen: stopped borrowing Teams labels (dedicated L.common.tasks), tap any Terminal/Termux session row to inspect cwd, command, and live tail output, added Stop button on running IDE commands, and one-tap Unkillable Mode preset
38. Added live next-wakeup schedule countdown and active task count in the persistent foreground notification
39. Added daily rotating auto-backup (WorkManager) + 1-tap Backup Logins Only button in Backups, in-app AgentX CI build trigger & status card in About, and optional synthesized whip-crack sound effect
40. Fixed migrated-chat workspace path errors: automatically remaps legacy /data/user/0/ai.antigem/ paths to /data/user/0/dev.agentx/ (falling back to $HOME) across Agy, Claude Code, Codex, OpenCode, DSH, Terminal, Git, and shell execution
41. PetMenu now stays strictly a 6-chip (2×3) grid: Whip replaces Nap when enabled
42. Made whip a native pet move and line in pet_create / pet_update / pet_preview with combo shake, escalating sparkles, and haptic feedback across both menu and pet_whip
43. Added built-in AgentX update & tools reminder prompt for agents (app rename, dev.agentx, ports 1240/1241/8769, Tasks tab, WakeLock+Wi-Fi, pet_whip)
44. Removed the onboarding Security Review quiz step (auto-completes cleanly)
45. Added playful pet_whip MCP tool and Whip button on the floating pet menu (compatible with all old pets; new pets can define custom whip animations & lines.whip)
46. Long-press your floating pet over another app and tap Talk to start Jarvis. For a shortcut, set Double-tap to “Talk to Jarvis” in Settings → Appearance → Pets → Outside the app
47. Scroll wide chat tables sideways in Grid. For tables with three or more columns that don’t fit the screen, switch to Cards to expand one row or all rows at once
48. Zoomed images look sharper in chat and Mini Apps. Tap a full-screen chat image to hide or show the controls, or tap Reset Zoom to fit it to the screen
49. Set a separate startup timeout for each Codex MCP server. After saving, check the connection, view error details or retry a failed reload without re-entering your settings
50. Jarvis no longer marks Antigravity cloud tasks as finished too early. It keeps watching after a “no progress” alert so it can report the result when it arrives
51. Improved Antigravity cloud chat recovery after a connection drops. Fixed out-of-order messages and missing approval alerts
52. Jarvis quick settings now let you choose how long to wait for a follow-up, from 2 to 30 seconds. Starting Jarvis from the pet won’t interrupt an active voice call
53. Try the bottom bar in Settings without switching away from floating pills. Preview math and diagram formats without changing which ones are enabled
54. Improved Settings layouts in narrow windows and with large text. You can now use TalkBack actions or arrow keys to position a Jarvis picture or shortcut icon while cropping
55. Fixed the Connect to PC switch ignoring taps. You can now tap anywhere on the row to turn it on or off
56. REA now detects older JADX installations and checks that each component is installed before reporting success

## 3.0.0-beta.20 (beta) · 2026-12-30

1. Added automatic chat renaming via lightweight ```agentx-title blocks (zero extra API calls, works across all 6 agents, falls back to the latest ```plan card title, and manual edits stay auto-renamable anytime)
2. Added Auto-rename chats toggle and a one-tap Rename old AntiGem chat titles → AgentX button in Settings → Agents → Global context
3. Added Global Context instruction so every chat automatically keeps a sharp 3–6 word title as its work shifts
4. Complete AgentX rename: renamed core classes (AgentXApplication, AgentXService, AgentXFileProvider, AgentXDocumentsProvider, AgentXDeviceAdminReceiver, AgentXGuide, AgentXLiveDiagnostics), notification/chime resources, app themes, APK archive names, Manifest labels, RenderBundle header, and rewrote README.md as standalone AgentX
5. Removed remaining AntiGem Discord links from About and Crash screens (Crash screen now links to AgentX GitHub Issues) and added the AgentX repo URL (krishna000627-pixel/agentx) to built-in Global Context
6. Added a simple AgentX mode picker subpage under Settings → Agents → AgentX mode (also linked from Global Context) to switch between Builder, Deep Plan, Unkillable, Beginner, and Focus
7. Upgraded the floating command/timer circle: shows both command count and live schedule countdown seconds together when both are active, reuses existing Terminal tabs for the same running command, and prints clear completion markers
8. Added a compact pinned Inline Plan progress chip (e.g. 3/5 done · 1 active) at the top of chat while a plan is unfinished — tap to jump to the live card, auto-hides when complete
9. Inline Plan Cards now keep only one live card per plan title in chat: older copies automatically collapse away as updated plans arrive
10. Updated agent instructions so inline plan cards are only re-emitted when a step changes or finishes
11. Removed the standalone Tasks page from navigation, bottom bar, floating pills, page overview, and Settings home while keeping the floating command/timer circle in chat
12. Upgraded the floating command/timer circle to show live schedule countdown seconds (e.g. 42s) when timers are waiting, command count when commands are running, and exact live status inside the popup
13. Added 1-tap open in Terminal on running commands: streams the real live command log via tail -n 200 -f (remapped to dev.agentx) or displays buffered stdout/stderr and matching processes if no log file exists yet
14. Removed App Hub and Plans pages (and plan_mcp / apphub_mcp presets) while keeping Tasks and AI-checked Inline Plan Cards
15. Made Inline Plan Cards read-only for the user and updated strictly by the AI ([ ] pending, [/] active, [x] done) across all chats including resumed and backed-up chats
16. Added native Antigravity Plan Mode (Default / Plan) inside the composer control menu, matching OpenCode's switcher and wired to Antigravity's native planner_mode + plan_execute fields while keeping voice calling working
17. Redesigned the Pill & Bottom Navigation editor (OrderGroups, PillPages, BottomNavigationPage, SwitcherOverviewSettings) with crisp Eta grouped cards, one-tap up/down buttons, smooth drag handle, add/remove buttons, and clean symbol picker
18. Replaced remaining AntiGem prompt/memory tags with AgentX (agentx-expansion, agentx-memory, [AgentX agent memory: ...]) while keeping backward compatibility for old chats and saved memories
19. Fixed the single-digit wrap in the New Update Available dialog so long beta version ranges (e.g. v3.0.0-beta.15 → v3.0.0-beta.16) always stay on one line
20. Restyled Tasks, Plans, App Hub, and Inline Plan Cards with AgentX's native Eta UI (GlassTopAppBar large serif header, SettingsCardRow grouped rounded cards, SettingsRule hairlines, SettingsChoice dropdowns, AppColors theme roles, AMOLED pure black surface)
21. Added portable App Hub Backup & Restore (saves tracked apps, active AgentX mode, server ports 1240/1241/8769, and optional GitHub PAT to Download/AgentX/Backups/ as JSON; 1-tap restore from saved files or pasted JSON)
22. Added apphub_export_backup and apphub_import_backup MCP tools to apphub_mcp
23. Included .agentx/apphub/apps.json and agentx-meta.json (mode + ports) in daily rotating auto-backup & Backup Logins Only zip
24. Split Tasks & Plans into 2 separate top-level pages (no more shared tab bar)
25. Added Inline Markdown Plan Cards inside normal chat: any ```plan fenced block renders as an interactive checklist card with progress bar and one-tap Save to Plans
26. Merged App Hub (from krishna000627-pixel/apphub) natively into AgentX: new App Hub page (CI runs, error cards, latest APK vs installed tag, Import Repos, Trigger Build, Fix-Error prompt, GitHub Actions Variables) + apphub_mcp (/apphub)
27. Added 1-tap AgentX Modes (Builder, Deep Plan, Unkillable, Beginner, Focus) in Tasks and injected into agent context
28. Added plan_mcp (/plan) and apphub_mcp (/apphub) one-tap presets to Settings → MCP for Agy, Claude Code, Codex, OpenCode, and DSH
29. Reordered default navigation tools to put Chat, Tasks, Plans, App Hub, Terminal, and Files first — removed IDE from default pins (still available in Settings)
30. Full standalone AgentX rewire: internal Kotlin package renamed from ai.antigem.* to dev.agentx.* across all modules, buildSrc, manifests, and ProGuard rules
31. Rewired all URLs, netcap, RenderBundle, catalogs, Go modules (agentx/netcap, agentx-bridge), Download/AgentX, ~/.agentx & ~/.agentx_bridge, en.json strings, /agentx guide, JS globals (agentX + compat alias), and removed upstream AntiGem watcher, donate, and unused workflows
32. Upgraded GitHub Actions release.yml to Node 24-compatible action versions
33. Added safe one-time backed-up LegacyMigration (auto-migrates ~/.antigem -> ~/.agentx, ~/.antigem_bridge -> ~/.agentx_bridge, and byte-for-byte rewrites legacy /ai.antigem/ paths inside ~/.gemini SQLite DBs before agy starts) + TermuxRelocation safeguards (skips git repos and Java class names)
34. Added native Plan System (plan_mcp at /plan + Markdown mirror in .agentx/plans/ + Tasks | Plans tab with live checklist, progress bars, approve/complete/archive/share)
35. Upgraded Tasks screen: stopped borrowing Teams labels (dedicated L.common.tasks), tap any Terminal/Termux session row to inspect cwd, command, and live tail output, added Stop button on running IDE commands, and one-tap Unkillable Mode preset
36. Added live next-wakeup schedule countdown and active task count in the persistent foreground notification
37. Added daily rotating auto-backup (WorkManager) + 1-tap Backup Logins Only button in Backups, in-app AgentX CI build trigger & status card in About, and optional synthesized whip-crack sound effect
38. Fixed migrated-chat workspace path errors: automatically remaps legacy /data/user/0/ai.antigem/ paths to /data/user/0/dev.agentx/ (falling back to $HOME) across Agy, Claude Code, Codex, OpenCode, DSH, Terminal, Git, and shell execution
39. PetMenu now stays strictly a 6-chip (2×3) grid: Whip replaces Nap when enabled
40. Made whip a native pet move and line in pet_create / pet_update / pet_preview with combo shake, escalating sparkles, and haptic feedback across both menu and pet_whip
41. Added built-in AgentX update & tools reminder prompt for agents (app rename, dev.agentx, ports 1240/1241/8769, Tasks tab, WakeLock+Wi-Fi, pet_whip)
42. Removed the onboarding Security Review quiz step (auto-completes cleanly)
43. Added playful pet_whip MCP tool and Whip button on the floating pet menu (compatible with all old pets; new pets can define custom whip animations & lines.whip)
44. Long-press your floating pet over another app and tap Talk to start Jarvis. For a shortcut, set Double-tap to “Talk to Jarvis” in Settings → Appearance → Pets → Outside the app
45. Scroll wide chat tables sideways in Grid. For tables with three or more columns that don’t fit the screen, switch to Cards to expand one row or all rows at once
46. Zoomed images look sharper in chat and Mini Apps. Tap a full-screen chat image to hide or show the controls, or tap Reset Zoom to fit it to the screen
47. Set a separate startup timeout for each Codex MCP server. After saving, check the connection, view error details or retry a failed reload without re-entering your settings
48. Jarvis no longer marks Antigravity cloud tasks as finished too early. It keeps watching after a “no progress” alert so it can report the result when it arrives
49. Improved Antigravity cloud chat recovery after a connection drops. Fixed out-of-order messages and missing approval alerts
50. Jarvis quick settings now let you choose how long to wait for a follow-up, from 2 to 30 seconds. Starting Jarvis from the pet won’t interrupt an active voice call
51. Try the bottom bar in Settings without switching away from floating pills. Preview math and diagram formats without changing which ones are enabled
52. Improved Settings layouts in narrow windows and with large text. You can now use TalkBack actions or arrow keys to position a Jarvis picture or shortcut icon while cropping
53. Fixed the Connect to PC switch ignoring taps. You can now tap anywhere on the row to turn it on or off
54. REA now detects older JADX installations and checks that each component is installed before reporting success

## 3.0.0-beta.19 (beta) · 2026-12-30

1. Complete AgentX rename: renamed core classes (AgentXApplication, AgentXService, AgentXFileProvider, AgentXDocumentsProvider, AgentXDeviceAdminReceiver, AgentXGuide, AgentXLiveDiagnostics), notification/chime resources, app themes, APK archive names, Manifest labels, RenderBundle header, and rewrote README.md as standalone AgentX
2. Removed remaining AntiGem Discord links from About and Crash screens (Crash screen now links to AgentX GitHub Issues) and added the AgentX repo URL (krishna000627-pixel/agentx) to built-in Global Context
3. Added a simple AgentX mode picker subpage under Settings → Agents → AgentX mode (also linked from Global Context) to switch between Builder, Deep Plan, Unkillable, Beginner, and Focus
4. Upgraded the floating command/timer circle: shows both command count and live schedule countdown seconds together when both are active, reuses existing Terminal tabs for the same running command, and prints clear completion markers
5. Added a compact pinned Inline Plan progress chip (e.g. 3/5 done · 1 active) at the top of chat while a plan is unfinished — tap to jump to the live card, auto-hides when complete
6. Inline Plan Cards now keep only one live card per plan title in chat: older copies automatically collapse away as updated plans arrive
7. Updated agent instructions so inline plan cards are only re-emitted when a step changes or finishes
8. Removed the standalone Tasks page from navigation, bottom bar, floating pills, page overview, and Settings home while keeping the floating command/timer circle in chat
9. Upgraded the floating command/timer circle to show live schedule countdown seconds (e.g. 42s) when timers are waiting, command count when commands are running, and exact live status inside the popup
10. Added 1-tap open in Terminal on running commands: streams the real live command log via tail -n 200 -f (remapped to dev.agentx) or displays buffered stdout/stderr and matching processes if no log file exists yet
11. Removed App Hub and Plans pages (and plan_mcp / apphub_mcp presets) while keeping Tasks and AI-checked Inline Plan Cards
12. Made Inline Plan Cards read-only for the user and updated strictly by the AI ([ ] pending, [/] active, [x] done) across all chats including resumed and backed-up chats
13. Added native Antigravity Plan Mode (Default / Plan) inside the composer control menu, matching OpenCode's switcher and wired to Antigravity's native planner_mode + plan_execute fields while keeping voice calling working
14. Redesigned the Pill & Bottom Navigation editor (OrderGroups, PillPages, BottomNavigationPage, SwitcherOverviewSettings) with crisp Eta grouped cards, one-tap up/down buttons, smooth drag handle, add/remove buttons, and clean symbol picker
15. Replaced remaining AntiGem prompt/memory tags with AgentX (agentx-expansion, agentx-memory, [AgentX agent memory: ...]) while keeping backward compatibility for old chats and saved memories
16. Fixed the single-digit wrap in the New Update Available dialog so long beta version ranges (e.g. v3.0.0-beta.15 → v3.0.0-beta.16) always stay on one line
17. Restyled Tasks, Plans, App Hub, and Inline Plan Cards with AgentX's native Eta UI (GlassTopAppBar large serif header, SettingsCardRow grouped rounded cards, SettingsRule hairlines, SettingsChoice dropdowns, AppColors theme roles, AMOLED pure black surface)
18. Added portable App Hub Backup & Restore (saves tracked apps, active AgentX mode, server ports 1240/1241/8769, and optional GitHub PAT to Download/AgentX/Backups/ as JSON; 1-tap restore from saved files or pasted JSON)
19. Added apphub_export_backup and apphub_import_backup MCP tools to apphub_mcp
20. Included .agentx/apphub/apps.json and agentx-meta.json (mode + ports) in daily rotating auto-backup & Backup Logins Only zip
21. Split Tasks & Plans into 2 separate top-level pages (no more shared tab bar)
22. Added Inline Markdown Plan Cards inside normal chat: any ```plan fenced block renders as an interactive checklist card with progress bar and one-tap Save to Plans
23. Merged App Hub (from krishna000627-pixel/apphub) natively into AgentX: new App Hub page (CI runs, error cards, latest APK vs installed tag, Import Repos, Trigger Build, Fix-Error prompt, GitHub Actions Variables) + apphub_mcp (/apphub)
24. Added 1-tap AgentX Modes (Builder, Deep Plan, Unkillable, Beginner, Focus) in Tasks and injected into agent context
25. Added plan_mcp (/plan) and apphub_mcp (/apphub) one-tap presets to Settings → MCP for Agy, Claude Code, Codex, OpenCode, and DSH
26. Reordered default navigation tools to put Chat, Tasks, Plans, App Hub, Terminal, and Files first — removed IDE from default pins (still available in Settings)
27. Full standalone AgentX rewire: internal Kotlin package renamed from ai.antigem.* to dev.agentx.* across all modules, buildSrc, manifests, and ProGuard rules
28. Rewired all URLs, netcap, RenderBundle, catalogs, Go modules (agentx/netcap, agentx-bridge), Download/AgentX, ~/.agentx & ~/.agentx_bridge, en.json strings, /agentx guide, JS globals (agentX + compat alias), and removed upstream AntiGem watcher, donate, and unused workflows
29. Upgraded GitHub Actions release.yml to Node 24-compatible action versions
30. Added safe one-time backed-up LegacyMigration (auto-migrates ~/.antigem -> ~/.agentx, ~/.antigem_bridge -> ~/.agentx_bridge, and byte-for-byte rewrites legacy /ai.antigem/ paths inside ~/.gemini SQLite DBs before agy starts) + TermuxRelocation safeguards (skips git repos and Java class names)
31. Added native Plan System (plan_mcp at /plan + Markdown mirror in .agentx/plans/ + Tasks | Plans tab with live checklist, progress bars, approve/complete/archive/share)
32. Upgraded Tasks screen: stopped borrowing Teams labels (dedicated L.common.tasks), tap any Terminal/Termux session row to inspect cwd, command, and live tail output, added Stop button on running IDE commands, and one-tap Unkillable Mode preset
33. Added live next-wakeup schedule countdown and active task count in the persistent foreground notification
34. Added daily rotating auto-backup (WorkManager) + 1-tap Backup Logins Only button in Backups, in-app AgentX CI build trigger & status card in About, and optional synthesized whip-crack sound effect
35. Fixed migrated-chat workspace path errors: automatically remaps legacy /data/user/0/ai.antigem/ paths to /data/user/0/dev.agentx/ (falling back to $HOME) across Agy, Claude Code, Codex, OpenCode, DSH, Terminal, Git, and shell execution
36. PetMenu now stays strictly a 6-chip (2×3) grid: Whip replaces Nap when enabled
37. Made whip a native pet move and line in pet_create / pet_update / pet_preview with combo shake, escalating sparkles, and haptic feedback across both menu and pet_whip
38. Added built-in AgentX update & tools reminder prompt for agents (app rename, dev.agentx, ports 1240/1241/8769, Tasks tab, WakeLock+Wi-Fi, pet_whip)
39. Removed the onboarding Security Review quiz step (auto-completes cleanly)
40. Added playful pet_whip MCP tool and Whip button on the floating pet menu (compatible with all old pets; new pets can define custom whip animations & lines.whip)
41. Long-press your floating pet over another app and tap Talk to start Jarvis. For a shortcut, set Double-tap to “Talk to Jarvis” in Settings → Appearance → Pets → Outside the app
42. Scroll wide chat tables sideways in Grid. For tables with three or more columns that don’t fit the screen, switch to Cards to expand one row or all rows at once
43. Zoomed images look sharper in chat and Mini Apps. Tap a full-screen chat image to hide or show the controls, or tap Reset Zoom to fit it to the screen
44. Set a separate startup timeout for each Codex MCP server. After saving, check the connection, view error details or retry a failed reload without re-entering your settings
45. Jarvis no longer marks Antigravity cloud tasks as finished too early. It keeps watching after a “no progress” alert so it can report the result when it arrives
46. Improved Antigravity cloud chat recovery after a connection drops. Fixed out-of-order messages and missing approval alerts
47. Jarvis quick settings now let you choose how long to wait for a follow-up, from 2 to 30 seconds. Starting Jarvis from the pet won’t interrupt an active voice call
48. Try the bottom bar in Settings without switching away from floating pills. Preview math and diagram formats without changing which ones are enabled
49. Improved Settings layouts in narrow windows and with large text. You can now use TalkBack actions or arrow keys to position a Jarvis picture or shortcut icon while cropping
50. Fixed the Connect to PC switch ignoring taps. You can now tap anywhere on the row to turn it on or off
51. REA now detects older JADX installations and checks that each component is installed before reporting success

## 3.0.0-beta.18 (beta) · 2026-12-30

1. Inline Plan Cards now keep only one live card per plan title in chat: older copies automatically collapse away as updated plans arrive
2. Updated agent instructions so inline plan cards are only re-emitted when a step changes or finishes
3. Removed the standalone Tasks page from navigation, bottom bar, floating pills, page overview, and Settings home while keeping the floating command/timer circle in chat
4. Upgraded the floating command/timer circle to show live schedule countdown seconds (e.g. 42s) when timers are waiting, command count when commands are running, and exact live status inside the popup
5. Added 1-tap open in Terminal on running commands: streams the real live command log via tail -n 200 -f (remapped to dev.agentx) or displays buffered stdout/stderr and matching processes if no log file exists yet
6. Removed App Hub and Plans pages (and plan_mcp / apphub_mcp presets) while keeping Tasks and AI-checked Inline Plan Cards
7. Made Inline Plan Cards read-only for the user and updated strictly by the AI ([ ] pending, [/] active, [x] done) across all chats including resumed and backed-up chats
8. Added native Antigravity Plan Mode (Default / Plan) inside the composer control menu, matching OpenCode's switcher and wired to Antigravity's native planner_mode + plan_execute fields while keeping voice calling working
9. Redesigned the Pill & Bottom Navigation editor (OrderGroups, PillPages, BottomNavigationPage, SwitcherOverviewSettings) with crisp Eta grouped cards, one-tap up/down buttons, smooth drag handle, add/remove buttons, and clean symbol picker
10. Replaced remaining AntiGem prompt/memory tags with AgentX (agentx-expansion, agentx-memory, [AgentX agent memory: ...]) while keeping backward compatibility for old chats and saved memories
11. Fixed the single-digit wrap in the New Update Available dialog so long beta version ranges (e.g. v3.0.0-beta.15 → v3.0.0-beta.16) always stay on one line
12. Restyled Tasks, Plans, App Hub, and Inline Plan Cards with AgentX's native Eta UI (GlassTopAppBar large serif header, SettingsCardRow grouped rounded cards, SettingsRule hairlines, SettingsChoice dropdowns, AppColors theme roles, AMOLED pure black surface)
13. Added portable App Hub Backup & Restore (saves tracked apps, active AgentX mode, server ports 1240/1241/8769, and optional GitHub PAT to Download/AgentX/Backups/ as JSON; 1-tap restore from saved files or pasted JSON)
14. Added apphub_export_backup and apphub_import_backup MCP tools to apphub_mcp
15. Included .agentx/apphub/apps.json and agentx-meta.json (mode + ports) in daily rotating auto-backup & Backup Logins Only zip
16. Split Tasks & Plans into 2 separate top-level pages (no more shared tab bar)
17. Added Inline Markdown Plan Cards inside normal chat: any ```plan fenced block renders as an interactive checklist card with progress bar and one-tap Save to Plans
18. Merged App Hub (from krishna000627-pixel/apphub) natively into AgentX: new App Hub page (CI runs, error cards, latest APK vs installed tag, Import Repos, Trigger Build, Fix-Error prompt, GitHub Actions Variables) + apphub_mcp (/apphub)
19. Added 1-tap AgentX Modes (Builder, Deep Plan, Unkillable, Beginner, Focus) in Tasks and injected into agent context
20. Added plan_mcp (/plan) and apphub_mcp (/apphub) one-tap presets to Settings → MCP for Agy, Claude Code, Codex, OpenCode, and DSH
21. Reordered default navigation tools to put Chat, Tasks, Plans, App Hub, Terminal, and Files first — removed IDE from default pins (still available in Settings)
22. Full standalone AgentX rewire: internal Kotlin package renamed from ai.antigem.* to dev.agentx.* across all modules, buildSrc, manifests, and ProGuard rules
23. Rewired all URLs, netcap, RenderBundle, catalogs, Go modules (agentx/netcap, agentx-bridge), Download/AgentX, ~/.agentx & ~/.agentx_bridge, en.json strings, /agentx guide, JS globals (agentX + compat alias), and removed upstream AntiGem watcher, donate, and unused workflows
24. Upgraded GitHub Actions release.yml to Node 24-compatible action versions
25. Added safe one-time backed-up LegacyMigration (auto-migrates ~/.antigem -> ~/.agentx, ~/.antigem_bridge -> ~/.agentx_bridge, and byte-for-byte rewrites legacy /ai.antigem/ paths inside ~/.gemini SQLite DBs before agy starts) + TermuxRelocation safeguards (skips git repos and Java class names)
26. Added native Plan System (plan_mcp at /plan + Markdown mirror in .agentx/plans/ + Tasks | Plans tab with live checklist, progress bars, approve/complete/archive/share)
27. Upgraded Tasks screen: stopped borrowing Teams labels (dedicated L.common.tasks), tap any Terminal/Termux session row to inspect cwd, command, and live tail output, added Stop button on running IDE commands, and one-tap Unkillable Mode preset
28. Added live next-wakeup schedule countdown and active task count in the persistent foreground notification
29. Added daily rotating auto-backup (WorkManager) + 1-tap Backup Logins Only button in Backups, in-app AgentX CI build trigger & status card in About, and optional synthesized whip-crack sound effect
30. Fixed migrated-chat workspace path errors: automatically remaps legacy /data/user/0/ai.antigem/ paths to /data/user/0/dev.agentx/ (falling back to $HOME) across Agy, Claude Code, Codex, OpenCode, DSH, Terminal, Git, and shell execution
31. PetMenu now stays strictly a 6-chip (2×3) grid: Whip replaces Nap when enabled
32. Made whip a native pet move and line in pet_create / pet_update / pet_preview with combo shake, escalating sparkles, and haptic feedback across both menu and pet_whip
33. Added built-in AgentX update & tools reminder prompt for agents (app rename, dev.agentx, ports 1240/1241/8769, Tasks tab, WakeLock+Wi-Fi, pet_whip)
34. Removed the onboarding Security Review quiz step (auto-completes cleanly)
35. Added playful pet_whip MCP tool and Whip button on the floating pet menu (compatible with all old pets; new pets can define custom whip animations & lines.whip)
36. Long-press your floating pet over another app and tap Talk to start Jarvis. For a shortcut, set Double-tap to “Talk to Jarvis” in Settings → Appearance → Pets → Outside the app
37. Scroll wide chat tables sideways in Grid. For tables with three or more columns that don’t fit the screen, switch to Cards to expand one row or all rows at once
38. Zoomed images look sharper in chat and Mini Apps. Tap a full-screen chat image to hide or show the controls, or tap Reset Zoom to fit it to the screen
39. Set a separate startup timeout for each Codex MCP server. After saving, check the connection, view error details or retry a failed reload without re-entering your settings
40. Jarvis no longer marks Antigravity cloud tasks as finished too early. It keeps watching after a “no progress” alert so it can report the result when it arrives
41. Improved Antigravity cloud chat recovery after a connection drops. Fixed out-of-order messages and missing approval alerts
42. Jarvis quick settings now let you choose how long to wait for a follow-up, from 2 to 30 seconds. Starting Jarvis from the pet won’t interrupt an active voice call
43. Try the bottom bar in Settings without switching away from floating pills. Preview math and diagram formats without changing which ones are enabled
44. Improved Settings layouts in narrow windows and with large text. You can now use TalkBack actions or arrow keys to position a Jarvis picture or shortcut icon while cropping
45. Fixed the Connect to PC switch ignoring taps. You can now tap anywhere on the row to turn it on or off
46. REA now detects older JADX installations and checks that each component is installed before reporting success

## 3.0.0-beta.17 (beta) · 2026-12-30

1. Removed the standalone Tasks page from navigation, bottom bar, floating pills, page overview, and Settings home while keeping the floating command/timer circle in chat
2. Upgraded the floating command/timer circle to show live schedule countdown seconds (e.g. 42s) when timers are waiting, command count when commands are running, and exact live status inside the popup
3. Added 1-tap open in Terminal on running commands: streams the real live command log via tail -n 200 -f (remapped to dev.agentx) or displays buffered stdout/stderr and matching processes if no log file exists yet
4. Removed App Hub and Plans pages (and plan_mcp / apphub_mcp presets) while keeping Tasks and AI-checked Inline Plan Cards
5. Made Inline Plan Cards read-only for the user and updated strictly by the AI ([ ] pending, [/] active, [x] done) across all chats including resumed and backed-up chats
6. Added native Antigravity Plan Mode (Default / Plan) inside the composer control menu, matching OpenCode's switcher and wired to Antigravity's native planner_mode + plan_execute fields while keeping voice calling working
7. Redesigned the Pill & Bottom Navigation editor (OrderGroups, PillPages, BottomNavigationPage, SwitcherOverviewSettings) with crisp Eta grouped cards, one-tap up/down buttons, smooth drag handle, add/remove buttons, and clean symbol picker
8. Replaced remaining AntiGem prompt/memory tags with AgentX (agentx-expansion, agentx-memory, [AgentX agent memory: ...]) while keeping backward compatibility for old chats and saved memories
9. Fixed the single-digit wrap in the New Update Available dialog so long beta version ranges (e.g. v3.0.0-beta.15 → v3.0.0-beta.16) always stay on one line
10. Restyled Tasks, Plans, App Hub, and Inline Plan Cards with AgentX's native Eta UI (GlassTopAppBar large serif header, SettingsCardRow grouped rounded cards, SettingsRule hairlines, SettingsChoice dropdowns, AppColors theme roles, AMOLED pure black surface)
11. Added portable App Hub Backup & Restore (saves tracked apps, active AgentX mode, server ports 1240/1241/8769, and optional GitHub PAT to Download/AgentX/Backups/ as JSON; 1-tap restore from saved files or pasted JSON)
12. Added apphub_export_backup and apphub_import_backup MCP tools to apphub_mcp
13. Included .agentx/apphub/apps.json and agentx-meta.json (mode + ports) in daily rotating auto-backup & Backup Logins Only zip
14. Split Tasks & Plans into 2 separate top-level pages (no more shared tab bar)
15. Added Inline Markdown Plan Cards inside normal chat: any ```plan fenced block renders as an interactive checklist card with progress bar and one-tap Save to Plans
16. Merged App Hub (from krishna000627-pixel/apphub) natively into AgentX: new App Hub page (CI runs, error cards, latest APK vs installed tag, Import Repos, Trigger Build, Fix-Error prompt, GitHub Actions Variables) + apphub_mcp (/apphub)
17. Added 1-tap AgentX Modes (Builder, Deep Plan, Unkillable, Beginner, Focus) in Tasks and injected into agent context
18. Added plan_mcp (/plan) and apphub_mcp (/apphub) one-tap presets to Settings → MCP for Agy, Claude Code, Codex, OpenCode, and DSH
19. Reordered default navigation tools to put Chat, Tasks, Plans, App Hub, Terminal, and Files first — removed IDE from default pins (still available in Settings)
20. Full standalone AgentX rewire: internal Kotlin package renamed from ai.antigem.* to dev.agentx.* across all modules, buildSrc, manifests, and ProGuard rules
21. Rewired all URLs, netcap, RenderBundle, catalogs, Go modules (agentx/netcap, agentx-bridge), Download/AgentX, ~/.agentx & ~/.agentx_bridge, en.json strings, /agentx guide, JS globals (agentX + compat alias), and removed upstream AntiGem watcher, donate, and unused workflows
22. Upgraded GitHub Actions release.yml to Node 24-compatible action versions
23. Added safe one-time backed-up LegacyMigration (auto-migrates ~/.antigem -> ~/.agentx, ~/.antigem_bridge -> ~/.agentx_bridge, and byte-for-byte rewrites legacy /ai.antigem/ paths inside ~/.gemini SQLite DBs before agy starts) + TermuxRelocation safeguards (skips git repos and Java class names)
24. Added native Plan System (plan_mcp at /plan + Markdown mirror in .agentx/plans/ + Tasks | Plans tab with live checklist, progress bars, approve/complete/archive/share)
25. Upgraded Tasks screen: stopped borrowing Teams labels (dedicated L.common.tasks), tap any Terminal/Termux session row to inspect cwd, command, and live tail output, added Stop button on running IDE commands, and one-tap Unkillable Mode preset
26. Added live next-wakeup schedule countdown and active task count in the persistent foreground notification
27. Added daily rotating auto-backup (WorkManager) + 1-tap Backup Logins Only button in Backups, in-app AgentX CI build trigger & status card in About, and optional synthesized whip-crack sound effect
28. Fixed migrated-chat workspace path errors: automatically remaps legacy /data/user/0/ai.antigem/ paths to /data/user/0/dev.agentx/ (falling back to $HOME) across Agy, Claude Code, Codex, OpenCode, DSH, Terminal, Git, and shell execution
29. PetMenu now stays strictly a 6-chip (2×3) grid: Whip replaces Nap when enabled
30. Made whip a native pet move and line in pet_create / pet_update / pet_preview with combo shake, escalating sparkles, and haptic feedback across both menu and pet_whip
31. Added built-in AgentX update & tools reminder prompt for agents (app rename, dev.agentx, ports 1240/1241/8769, Tasks tab, WakeLock+Wi-Fi, pet_whip)
32. Removed the onboarding Security Review quiz step (auto-completes cleanly)
33. Added playful pet_whip MCP tool and Whip button on the floating pet menu (compatible with all old pets; new pets can define custom whip animations & lines.whip)
34. Long-press your floating pet over another app and tap Talk to start Jarvis. For a shortcut, set Double-tap to “Talk to Jarvis” in Settings → Appearance → Pets → Outside the app
35. Scroll wide chat tables sideways in Grid. For tables with three or more columns that don’t fit the screen, switch to Cards to expand one row or all rows at once
36. Zoomed images look sharper in chat and Mini Apps. Tap a full-screen chat image to hide or show the controls, or tap Reset Zoom to fit it to the screen
37. Set a separate startup timeout for each Codex MCP server. After saving, check the connection, view error details or retry a failed reload without re-entering your settings
38. Jarvis no longer marks Antigravity cloud tasks as finished too early. It keeps watching after a “no progress” alert so it can report the result when it arrives
39. Improved Antigravity cloud chat recovery after a connection drops. Fixed out-of-order messages and missing approval alerts
40. Jarvis quick settings now let you choose how long to wait for a follow-up, from 2 to 30 seconds. Starting Jarvis from the pet won’t interrupt an active voice call
41. Try the bottom bar in Settings without switching away from floating pills. Preview math and diagram formats without changing which ones are enabled
42. Improved Settings layouts in narrow windows and with large text. You can now use TalkBack actions or arrow keys to position a Jarvis picture or shortcut icon while cropping
43. Fixed the Connect to PC switch ignoring taps. You can now tap anywhere on the row to turn it on or off
44. REA now detects older JADX installations and checks that each component is installed before reporting success

## 3.0.0-beta.16 (beta) · 2026-12-29

1. Removed App Hub and Plans pages (and plan_mcp / apphub_mcp presets) while keeping Tasks and AI-checked Inline Plan Cards
2. Made Inline Plan Cards read-only for the user and updated strictly by the AI ([ ] pending, [/] active, [x] done) across all chats including resumed and backed-up chats
3. Added native Antigravity Plan Mode (Default / Plan) inside the composer control menu, matching OpenCode's switcher and wired to Antigravity's native planner_mode + plan_execute fields while keeping voice calling working
4. Redesigned the Pill & Bottom Navigation editor (OrderGroups, PillPages, BottomNavigationPage, SwitcherOverviewSettings) with crisp Eta grouped cards, one-tap up/down buttons, smooth drag handle, add/remove buttons, and clean symbol picker
5. Replaced remaining AntiGem prompt/memory tags with AgentX (agentx-expansion, agentx-memory, [AgentX agent memory: ...]) while keeping backward compatibility for old chats and saved memories
6. Fixed the single-digit wrap in the New Update Available dialog so long beta version ranges (e.g. v3.0.0-beta.15 → v3.0.0-beta.16) always stay on one line
7. Restyled Tasks, Plans, App Hub, and Inline Plan Cards with AgentX's native Eta UI (GlassTopAppBar large serif header, SettingsCardRow grouped rounded cards, SettingsRule hairlines, SettingsChoice dropdowns, AppColors theme roles, AMOLED pure black surface)
8. Added portable App Hub Backup & Restore (saves tracked apps, active AgentX mode, server ports 1240/1241/8769, and optional GitHub PAT to Download/AgentX/Backups/ as JSON; 1-tap restore from saved files or pasted JSON)
9. Added apphub_export_backup and apphub_import_backup MCP tools to apphub_mcp
10. Included .agentx/apphub/apps.json and agentx-meta.json (mode + ports) in daily rotating auto-backup & Backup Logins Only zip
11. Split Tasks & Plans into 2 separate top-level pages (no more shared tab bar)
12. Added Inline Markdown Plan Cards inside normal chat: any ```plan fenced block renders as an interactive checklist card with progress bar and one-tap Save to Plans
13. Merged App Hub (from krishna000627-pixel/apphub) natively into AgentX: new App Hub page (CI runs, error cards, latest APK vs installed tag, Import Repos, Trigger Build, Fix-Error prompt, GitHub Actions Variables) + apphub_mcp (/apphub)
14. Added 1-tap AgentX Modes (Builder, Deep Plan, Unkillable, Beginner, Focus) in Tasks and injected into agent context
15. Added plan_mcp (/plan) and apphub_mcp (/apphub) one-tap presets to Settings → MCP for Agy, Claude Code, Codex, OpenCode, and DSH
16. Reordered default navigation tools to put Chat, Tasks, Plans, App Hub, Terminal, and Files first — removed IDE from default pins (still available in Settings)
17. Full standalone AgentX rewire: internal Kotlin package renamed from ai.antigem.* to dev.agentx.* across all modules, buildSrc, manifests, and ProGuard rules
18. Rewired all URLs, netcap, RenderBundle, catalogs, Go modules (agentx/netcap, agentx-bridge), Download/AgentX, ~/.agentx & ~/.agentx_bridge, en.json strings, /agentx guide, JS globals (agentX + compat alias), and removed upstream AntiGem watcher, donate, and unused workflows
19. Upgraded GitHub Actions release.yml to Node 24-compatible action versions
20. Added safe one-time backed-up LegacyMigration (auto-migrates ~/.antigem -> ~/.agentx, ~/.antigem_bridge -> ~/.agentx_bridge, and byte-for-byte rewrites legacy /ai.antigem/ paths inside ~/.gemini SQLite DBs before agy starts) + TermuxRelocation safeguards (skips git repos and Java class names)
21. Added native Plan System (plan_mcp at /plan + Markdown mirror in .agentx/plans/ + Tasks | Plans tab with live checklist, progress bars, approve/complete/archive/share)
22. Upgraded Tasks screen: stopped borrowing Teams labels (dedicated L.common.tasks), tap any Terminal/Termux session row to inspect cwd, command, and live tail output, added Stop button on running IDE commands, and one-tap Unkillable Mode preset
23. Added live next-wakeup schedule countdown and active task count in the persistent foreground notification
24. Added daily rotating auto-backup (WorkManager) + 1-tap Backup Logins Only button in Backups, in-app AgentX CI build trigger & status card in About, and optional synthesized whip-crack sound effect
25. Fixed migrated-chat workspace path errors: automatically remaps legacy /data/user/0/ai.antigem/ paths to /data/user/0/dev.agentx/ (falling back to $HOME) across Agy, Claude Code, Codex, OpenCode, DSH, Terminal, Git, and shell execution
26. PetMenu now stays strictly a 6-chip (2×3) grid: Whip replaces Nap when enabled
27. Made whip a native pet move and line in pet_create / pet_update / pet_preview with combo shake, escalating sparkles, and haptic feedback across both menu and pet_whip
28. Added built-in AgentX update & tools reminder prompt for agents (app rename, dev.agentx, ports 1240/1241/8769, Tasks tab, WakeLock+Wi-Fi, pet_whip)
29. Removed the onboarding Security Review quiz step (auto-completes cleanly)
30. Added playful pet_whip MCP tool and Whip button on the floating pet menu (compatible with all old pets; new pets can define custom whip animations & lines.whip)
31. Long-press your floating pet over another app and tap Talk to start Jarvis. For a shortcut, set Double-tap to “Talk to Jarvis” in Settings → Appearance → Pets → Outside the app
32. Scroll wide chat tables sideways in Grid. For tables with three or more columns that don’t fit the screen, switch to Cards to expand one row or all rows at once
33. Zoomed images look sharper in chat and Mini Apps. Tap a full-screen chat image to hide or show the controls, or tap Reset Zoom to fit it to the screen
34. Set a separate startup timeout for each Codex MCP server. After saving, check the connection, view error details or retry a failed reload without re-entering your settings
35. Jarvis no longer marks Antigravity cloud tasks as finished too early. It keeps watching after a “no progress” alert so it can report the result when it arrives
36. Improved Antigravity cloud chat recovery after a connection drops. Fixed out-of-order messages and missing approval alerts
37. Jarvis quick settings now let you choose how long to wait for a follow-up, from 2 to 30 seconds. Starting Jarvis from the pet won’t interrupt an active voice call
38. Try the bottom bar in Settings without switching away from floating pills. Preview math and diagram formats without changing which ones are enabled
39. Improved Settings layouts in narrow windows and with large text. You can now use TalkBack actions or arrow keys to position a Jarvis picture or shortcut icon while cropping
40. Fixed the Connect to PC switch ignoring taps. You can now tap anywhere on the row to turn it on or off
41. REA now detects older JADX installations and checks that each component is installed before reporting success

## 3.0.0-beta.15 (beta) · 2026-12-29

1. Restyled Tasks, Plans, App Hub, and Inline Plan Cards with AgentX's native Eta UI (GlassTopAppBar large serif header, SettingsCardRow grouped rounded cards, SettingsRule hairlines, SettingsChoice dropdowns, AppColors theme roles, AMOLED pure black surface)
2. Added portable App Hub Backup & Restore (saves tracked apps, active AgentX mode, server ports 1240/1241/8769, and optional GitHub PAT to Download/AgentX/Backups/ as JSON; 1-tap restore from saved files or pasted JSON)
3. Added apphub_export_backup and apphub_import_backup MCP tools to apphub_mcp
4. Included .agentx/apphub/apps.json and agentx-meta.json (mode + ports) in daily rotating auto-backup & Backup Logins Only zip
5. Split Tasks & Plans into 2 separate top-level pages (no more shared tab bar)
6. Added Inline Markdown Plan Cards inside normal chat: any ```plan fenced block renders as an interactive checklist card with progress bar and one-tap Save to Plans
7. Merged App Hub (from krishna000627-pixel/apphub) natively into AgentX: new App Hub page (CI runs, error cards, latest APK vs installed tag, Import Repos, Trigger Build, Fix-Error prompt, GitHub Actions Variables) + apphub_mcp (/apphub)
8. Added 1-tap AgentX Modes (Builder, Deep Plan, Unkillable, Beginner, Focus) in Tasks and injected into agent context
9. Added plan_mcp (/plan) and apphub_mcp (/apphub) one-tap presets to Settings → MCP for Agy, Claude Code, Codex, OpenCode, and DSH
10. Reordered default navigation tools to put Chat, Tasks, Plans, App Hub, Terminal, and Files first — removed IDE from default pins (still available in Settings)
11. Full standalone AgentX rewire: internal Kotlin package renamed from ai.antigem.* to dev.agentx.* across all modules, buildSrc, manifests, and ProGuard rules
12. Rewired all URLs, netcap, RenderBundle, catalogs, Go modules (agentx/netcap, agentx-bridge), Download/AgentX, ~/.agentx & ~/.agentx_bridge, en.json strings, /agentx guide, JS globals (agentX + compat alias), and removed upstream AntiGem watcher, donate, and unused workflows
13. Upgraded GitHub Actions release.yml to Node 24-compatible action versions
14. Added safe one-time backed-up LegacyMigration (auto-migrates ~/.antigem -> ~/.agentx, ~/.antigem_bridge -> ~/.agentx_bridge, and byte-for-byte rewrites legacy /ai.antigem/ paths inside ~/.gemini SQLite DBs before agy starts) + TermuxRelocation safeguards (skips git repos and Java class names)
15. Added native Plan System (plan_mcp at /plan + Markdown mirror in .agentx/plans/ + Tasks | Plans tab with live checklist, progress bars, approve/complete/archive/share)
16. Upgraded Tasks screen: stopped borrowing Teams labels (dedicated L.common.tasks), tap any Terminal/Termux session row to inspect cwd, command, and live tail output, added Stop button on running IDE commands, and one-tap Unkillable Mode preset
17. Added live next-wakeup schedule countdown and active task count in the persistent foreground notification
18. Added daily rotating auto-backup (WorkManager) + 1-tap Backup Logins Only button in Backups, in-app AgentX CI build trigger & status card in About, and optional synthesized whip-crack sound effect
19. Fixed migrated-chat workspace path errors: automatically remaps legacy /data/user/0/ai.antigem/ paths to /data/user/0/dev.agentx/ (falling back to $HOME) across Agy, Claude Code, Codex, OpenCode, DSH, Terminal, Git, and shell execution
20. PetMenu now stays strictly a 6-chip (2×3) grid: Whip replaces Nap when enabled
21. Made whip a native pet move and line in pet_create / pet_update / pet_preview with combo shake, escalating sparkles, and haptic feedback across both menu and pet_whip
22. Added built-in AgentX update & tools reminder prompt for agents (app rename, dev.agentx, ports 1240/1241/8769, Tasks tab, WakeLock+Wi-Fi, pet_whip)
23. Removed the onboarding Security Review quiz step (auto-completes cleanly)
24. Added playful pet_whip MCP tool and Whip button on the floating pet menu (compatible with all old pets; new pets can define custom whip animations & lines.whip)
25. Long-press your floating pet over another app and tap Talk to start Jarvis. For a shortcut, set Double-tap to “Talk to Jarvis” in Settings → Appearance → Pets → Outside the app
26. Scroll wide chat tables sideways in Grid. For tables with three or more columns that don’t fit the screen, switch to Cards to expand one row or all rows at once
27. Zoomed images look sharper in chat and Mini Apps. Tap a full-screen chat image to hide or show the controls, or tap Reset Zoom to fit it to the screen
28. Set a separate startup timeout for each Codex MCP server. After saving, check the connection, view error details or retry a failed reload without re-entering your settings
29. Jarvis no longer marks Antigravity cloud tasks as finished too early. It keeps watching after a “no progress” alert so it can report the result when it arrives
30. Improved Antigravity cloud chat recovery after a connection drops. Fixed out-of-order messages and missing approval alerts
31. Jarvis quick settings now let you choose how long to wait for a follow-up, from 2 to 30 seconds. Starting Jarvis from the pet won’t interrupt an active voice call
32. Try the bottom bar in Settings without switching away from floating pills. Preview math and diagram formats without changing which ones are enabled
33. Improved Settings layouts in narrow windows and with large text. You can now use TalkBack actions or arrow keys to position a Jarvis picture or shortcut icon while cropping
34. Fixed the Connect to PC switch ignoring taps. You can now tap anywhere on the row to turn it on or off
35. REA now detects older JADX installations and checks that each component is installed before reporting success

## 3.0.0-beta.14 (beta) · 2026-12-29

1. Added portable App Hub Backup & Restore (saves tracked apps, active AgentX mode, server ports 1240/1241/8769, and optional GitHub PAT to Download/AgentX/Backups/ as JSON; 1-tap restore from saved files or pasted JSON)
2. Added apphub_export_backup and apphub_import_backup MCP tools to apphub_mcp
3. Included .agentx/apphub/apps.json and agentx-meta.json (mode + ports) in daily rotating auto-backup & Backup Logins Only zip
4. Split Tasks & Plans into 2 separate top-level pages (no more shared tab bar)
5. Added Inline Markdown Plan Cards inside normal chat: any ```plan fenced block renders as an interactive checklist card with progress bar and one-tap Save to Plans
6. Merged App Hub (from krishna000627-pixel/apphub) natively into AgentX: new App Hub page (CI runs, error cards, latest APK vs installed tag, Import Repos, Trigger Build, Fix-Error prompt, GitHub Actions Variables) + apphub_mcp (/apphub)
7. Added 1-tap AgentX Modes (Builder, Deep Plan, Unkillable, Beginner, Focus) in Tasks and injected into agent context
8. Added plan_mcp (/plan) and apphub_mcp (/apphub) one-tap presets to Settings → MCP for Agy, Claude Code, Codex, OpenCode, and DSH
9. Reordered default navigation tools to put Chat, Tasks, Plans, App Hub, Terminal, and Files first — removed IDE from default pins (still available in Settings)
10. Full standalone AgentX rewire: internal Kotlin package renamed from ai.antigem.* to dev.agentx.* across all modules, buildSrc, manifests, and ProGuard rules
11. Rewired all URLs, netcap, RenderBundle, catalogs, Go modules (agentx/netcap, agentx-bridge), Download/AgentX, ~/.agentx & ~/.agentx_bridge, en.json strings, /agentx guide, JS globals (agentX + compat alias), and removed upstream AntiGem watcher, donate, and unused workflows
12. Upgraded GitHub Actions release.yml to Node 24-compatible action versions
13. Added safe one-time backed-up LegacyMigration (auto-migrates ~/.antigem -> ~/.agentx, ~/.antigem_bridge -> ~/.agentx_bridge, and byte-for-byte rewrites legacy /ai.antigem/ paths inside ~/.gemini SQLite DBs before agy starts) + TermuxRelocation safeguards (skips git repos and Java class names)
14. Added native Plan System (plan_mcp at /plan + Markdown mirror in .agentx/plans/ + Tasks | Plans tab with live checklist, progress bars, approve/complete/archive/share)
15. Upgraded Tasks screen: stopped borrowing Teams labels (dedicated L.common.tasks), tap any Terminal/Termux session row to inspect cwd, command, and live tail output, added Stop button on running IDE commands, and one-tap Unkillable Mode preset
16. Added live next-wakeup schedule countdown and active task count in the persistent foreground notification
17. Added daily rotating auto-backup (WorkManager) + 1-tap Backup Logins Only button in Backups, in-app AgentX CI build trigger & status card in About, and optional synthesized whip-crack sound effect
18. Fixed migrated-chat workspace path errors: automatically remaps legacy /data/user/0/ai.antigem/ paths to /data/user/0/dev.agentx/ (falling back to $HOME) across Agy, Claude Code, Codex, OpenCode, DSH, Terminal, Git, and shell execution
19. PetMenu now stays strictly a 6-chip (2×3) grid: Whip replaces Nap when enabled
20. Made whip a native pet move and line in pet_create / pet_update / pet_preview with combo shake, escalating sparkles, and haptic feedback across both menu and pet_whip
21. Added built-in AgentX update & tools reminder prompt for agents (app rename, dev.agentx, ports 1240/1241/8769, Tasks tab, WakeLock+Wi-Fi, pet_whip)
22. Removed the onboarding Security Review quiz step (auto-completes cleanly)
23. Added playful pet_whip MCP tool and Whip button on the floating pet menu (compatible with all old pets; new pets can define custom whip animations & lines.whip)
24. Long-press your floating pet over another app and tap Talk to start Jarvis. For a shortcut, set Double-tap to “Talk to Jarvis” in Settings → Appearance → Pets → Outside the app
25. Scroll wide chat tables sideways in Grid. For tables with three or more columns that don’t fit the screen, switch to Cards to expand one row or all rows at once
26. Zoomed images look sharper in chat and Mini Apps. Tap a full-screen chat image to hide or show the controls, or tap Reset Zoom to fit it to the screen
27. Set a separate startup timeout for each Codex MCP server. After saving, check the connection, view error details or retry a failed reload without re-entering your settings
28. Jarvis no longer marks Antigravity cloud tasks as finished too early. It keeps watching after a “no progress” alert so it can report the result when it arrives
29. Improved Antigravity cloud chat recovery after a connection drops. Fixed out-of-order messages and missing approval alerts
30. Jarvis quick settings now let you choose how long to wait for a follow-up, from 2 to 30 seconds. Starting Jarvis from the pet won’t interrupt an active voice call
31. Try the bottom bar in Settings without switching away from floating pills. Preview math and diagram formats without changing which ones are enabled
32. Improved Settings layouts in narrow windows and with large text. You can now use TalkBack actions or arrow keys to position a Jarvis picture or shortcut icon while cropping
33. Fixed the Connect to PC switch ignoring taps. You can now tap anywhere on the row to turn it on or off
34. REA now detects older JADX installations and checks that each component is installed before reporting success

## 3.0.0-beta.13 (beta) · 2026-12-29

1. Split Tasks & Plans into 2 separate top-level pages (no more shared tab bar)
2. Added Inline Markdown Plan Cards inside normal chat: any ```plan fenced block renders as an interactive checklist card with progress bar and one-tap Save to Plans
3. Merged App Hub (from krishna000627-pixel/apphub) natively into AgentX: new App Hub page (CI runs, error cards, latest APK vs installed tag, Import Repos, Trigger Build, Fix-Error prompt, GitHub Actions Variables) + apphub_mcp (/apphub)
4. Added 1-tap AgentX Modes (Builder, Deep Plan, Unkillable, Beginner, Focus) in Tasks and injected into agent context
5. Added plan_mcp (/plan) and apphub_mcp (/apphub) one-tap presets to Settings → MCP for Agy, Claude Code, Codex, OpenCode, and DSH
6. Reordered default navigation tools to put Chat, Tasks, Plans, App Hub, Terminal, and Files first — removed IDE from default pins (still available in Settings)
7. Full standalone AgentX rewire: internal Kotlin package renamed from ai.antigem.* to dev.agentx.* across all modules, buildSrc, manifests, and ProGuard rules
8. Rewired all URLs, netcap, RenderBundle, catalogs, Go modules (agentx/netcap, agentx-bridge), Download/AgentX, ~/.agentx & ~/.agentx_bridge, en.json strings, /agentx guide, JS globals (agentX + compat alias), and removed upstream AntiGem watcher, donate, and unused workflows
9. Upgraded GitHub Actions release.yml to Node 24-compatible action versions
10. Added safe one-time backed-up LegacyMigration (auto-migrates ~/.antigem -> ~/.agentx, ~/.antigem_bridge -> ~/.agentx_bridge, and byte-for-byte rewrites legacy /ai.antigem/ paths inside ~/.gemini SQLite DBs before agy starts) + TermuxRelocation safeguards (skips git repos and Java class names)
11. Added native Plan System (plan_mcp at /plan + Markdown mirror in .agentx/plans/ + Tasks | Plans tab with live checklist, progress bars, approve/complete/archive/share)
12. Upgraded Tasks screen: stopped borrowing Teams labels (dedicated L.common.tasks), tap any Terminal/Termux session row to inspect cwd, command, and live tail output, added Stop button on running IDE commands, and one-tap Unkillable Mode preset
13. Added live next-wakeup schedule countdown and active task count in the persistent foreground notification
14. Added daily rotating auto-backup (WorkManager) + 1-tap Backup Logins Only button in Backups, in-app AgentX CI build trigger & status card in About, and optional synthesized whip-crack sound effect
15. Fixed migrated-chat workspace path errors: automatically remaps legacy /data/user/0/ai.antigem/ paths to /data/user/0/dev.agentx/ (falling back to $HOME) across Agy, Claude Code, Codex, OpenCode, DSH, Terminal, Git, and shell execution
16. PetMenu now stays strictly a 6-chip (2×3) grid: Whip replaces Nap when enabled
17. Made whip a native pet move and line in pet_create / pet_update / pet_preview with combo shake, escalating sparkles, and haptic feedback across both menu and pet_whip
18. Added built-in AgentX update & tools reminder prompt for agents (app rename, dev.agentx, ports 1240/1241/8769, Tasks tab, WakeLock+Wi-Fi, pet_whip)
19. Removed the onboarding Security Review quiz step (auto-completes cleanly)
20. Added playful pet_whip MCP tool and Whip button on the floating pet menu (compatible with all old pets; new pets can define custom whip animations & lines.whip)
21. Long-press your floating pet over another app and tap Talk to start Jarvis. For a shortcut, set Double-tap to “Talk to Jarvis” in Settings → Appearance → Pets → Outside the app
22. Scroll wide chat tables sideways in Grid. For tables with three or more columns that don’t fit the screen, switch to Cards to expand one row or all rows at once
23. Zoomed images look sharper in chat and Mini Apps. Tap a full-screen chat image to hide or show the controls, or tap Reset Zoom to fit it to the screen
24. Set a separate startup timeout for each Codex MCP server. After saving, check the connection, view error details or retry a failed reload without re-entering your settings
25. Jarvis no longer marks Antigravity cloud tasks as finished too early. It keeps watching after a “no progress” alert so it can report the result when it arrives
26. Improved Antigravity cloud chat recovery after a connection drops. Fixed out-of-order messages and missing approval alerts
27. Jarvis quick settings now let you choose how long to wait for a follow-up, from 2 to 30 seconds. Starting Jarvis from the pet won’t interrupt an active voice call
28. Try the bottom bar in Settings without switching away from floating pills. Preview math and diagram formats without changing which ones are enabled
29. Improved Settings layouts in narrow windows and with large text. You can now use TalkBack actions or arrow keys to position a Jarvis picture or shortcut icon while cropping
30. Fixed the Connect to PC switch ignoring taps. You can now tap anywhere on the row to turn it on or off
31. REA now detects older JADX installations and checks that each component is installed before reporting success

## 3.0.0-beta.12 (beta) · 2026-12-29

1. Full standalone AgentX rewire: internal Kotlin package renamed from ai.antigem.* to dev.agentx.* across all modules, buildSrc, manifests, and ProGuard rules
2. Rewired all URLs, netcap, RenderBundle, catalogs, Go modules (agentx/netcap, agentx-bridge), Download/AgentX, ~/.agentx & ~/.agentx_bridge, en.json strings, /agentx guide, JS globals (agentX + compat alias), and removed upstream AntiGem watcher, donate, and unused workflows
3. Upgraded GitHub Actions release.yml to Node 24-compatible action versions
4. Added safe one-time backed-up LegacyMigration (auto-migrates ~/.antigem -> ~/.agentx, ~/.antigem_bridge -> ~/.agentx_bridge, and byte-for-byte rewrites legacy /ai.antigem/ paths inside ~/.gemini SQLite DBs before agy starts) + TermuxRelocation safeguards (skips git repos and Java class names)
5. Added native Plan System (plan_mcp at /plan + Markdown mirror in .agentx/plans/ + Tasks | Plans tab with live checklist, progress bars, approve/complete/archive/share)
6. Upgraded Tasks screen: stopped borrowing Teams labels (dedicated L.common.tasks), tap any Terminal/Termux session row to inspect cwd, command, and live tail output, added Stop button on running IDE commands, and one-tap Unkillable Mode preset
7. Added live next-wakeup schedule countdown and active task count in the persistent foreground notification
8. Added daily rotating auto-backup (WorkManager) + 1-tap Backup Logins Only button in Backups, in-app AgentX CI build trigger & status card in About, and optional synthesized whip-crack sound effect
9. Fixed migrated-chat workspace path errors: automatically remaps legacy /data/user/0/ai.antigem/ paths to /data/user/0/dev.agentx/ (falling back to $HOME) across Agy, Claude Code, Codex, OpenCode, DSH, Terminal, Git, and shell execution
10. PetMenu now stays strictly a 6-chip (2×3) grid: Whip replaces Nap when enabled
11. Made whip a native pet move and line in pet_create / pet_update / pet_preview with combo shake, escalating sparkles, and haptic feedback across both menu and pet_whip
12. Added built-in AgentX update & tools reminder prompt for agents (app rename, dev.agentx, ports 1240/1241/8769, Tasks tab, WakeLock+Wi-Fi, pet_whip)
13. Removed the onboarding Security Review quiz step (auto-completes cleanly)
14. Added playful pet_whip MCP tool and Whip button on the floating pet menu (compatible with all old pets; new pets can define custom whip animations & lines.whip)
15. Long-press your floating pet over another app and tap Talk to start Jarvis. For a shortcut, set Double-tap to “Talk to Jarvis” in Settings → Appearance → Pets → Outside the app
16. Scroll wide chat tables sideways in Grid. For tables with three or more columns that don’t fit the screen, switch to Cards to expand one row or all rows at once
17. Zoomed images look sharper in chat and Mini Apps. Tap a full-screen chat image to hide or show the controls, or tap Reset Zoom to fit it to the screen
18. Set a separate startup timeout for each Codex MCP server. After saving, check the connection, view error details or retry a failed reload without re-entering your settings
19. Jarvis no longer marks Antigravity cloud tasks as finished too early. It keeps watching after a “no progress” alert so it can report the result when it arrives
20. Improved Antigravity cloud chat recovery after a connection drops. Fixed out-of-order messages and missing approval alerts
21. Jarvis quick settings now let you choose how long to wait for a follow-up, from 2 to 30 seconds. Starting Jarvis from the pet won’t interrupt an active voice call
22. Try the bottom bar in Settings without switching away from floating pills. Preview math and diagram formats without changing which ones are enabled
23. Improved Settings layouts in narrow windows and with large text. You can now use TalkBack actions or arrow keys to position a Jarvis picture or shortcut icon while cropping
24. Fixed the Connect to PC switch ignoring taps. You can now tap anywhere on the row to turn it on or off
25. REA now detects older JADX installations and checks that each component is installed before reporting success

## 3.0.0-beta.11 (beta) · 2026-12-29

1. Fixed migrated-chat workspace path errors: automatically remaps legacy /data/user/0/ai.antigem/ paths to /data/user/0/dev.agentx/ (falling back to $HOME) across Agy, Claude Code, Codex, OpenCode, DSH, Terminal, Git, and shell execution
2. PetMenu now stays strictly a 6-chip (2×3) grid: Whip replaces Nap when enabled
3. Made whip a native pet move and line in pet_create / pet_update / pet_preview with combo shake, escalating sparkles, and haptic feedback across both menu and pet_whip
4. Added built-in AgentX update & tools reminder prompt for agents (app rename, dev.agentx, ports 1240/1241/8769, Tasks tab, WakeLock+Wi-Fi, pet_whip)
5. Removed the onboarding Security Review quiz step (auto-completes cleanly)
6. Added playful pet_whip MCP tool and Whip button on the floating pet menu (compatible with all old pets; new pets can define custom whip animations & lines.whip)
7. Long-press your floating pet over another app and tap Talk to start Jarvis. For a shortcut, set Double-tap to “Talk to Jarvis” in Settings → Appearance → Pets → Outside the app
8. Scroll wide chat tables sideways in Grid. For tables with three or more columns that don’t fit the screen, switch to Cards to expand one row or all rows at once
9. Zoomed images look sharper in chat and Mini Apps. Tap a full-screen chat image to hide or show the controls, or tap Reset Zoom to fit it to the screen
10. Set a separate startup timeout for each Codex MCP server. After saving, check the connection, view error details or retry a failed reload without re-entering your settings
11. Jarvis no longer marks Antigravity cloud tasks as finished too early. It keeps watching after a “no progress” alert so it can report the result when it arrives
12. Improved Antigravity cloud chat recovery after a connection drops. Fixed out-of-order messages and missing approval alerts
13. Jarvis quick settings now let you choose how long to wait for a follow-up, from 2 to 30 seconds. Starting Jarvis from the pet won’t interrupt an active voice call
14. Try the bottom bar in Settings without switching away from floating pills. Preview math and diagram formats without changing which ones are enabled
15. Improved Settings layouts in narrow windows and with large text. You can now use TalkBack actions or arrow keys to position a Jarvis picture or shortcut icon while cropping
16. Fixed the Connect to PC switch ignoring taps. You can now tap anywhere on the row to turn it on or off
17. REA now detects older JADX installations and checks that each component is installed before reporting success

## 3.0.0-beta.10 (beta) · 2026-12-29

1. Added built-in AgentX update & tools reminder prompt for agents (app rename, dev.agentx, ports 1240/1241/8769, Tasks tab, WakeLock+Wi-Fi, pet_whip)
2. Removed the onboarding Security Review quiz step (auto-completes cleanly)
3. Added playful pet_whip MCP tool and Whip button on the floating pet menu (compatible with all old pets; new pets can define custom whip animations & lines.whip)
4. Long-press your floating pet over another app and tap Talk to start Jarvis. For a shortcut, set Double-tap to “Talk to Jarvis” in Settings → Appearance → Pets → Outside the app
5. Scroll wide chat tables sideways in Grid. For tables with three or more columns that don’t fit the screen, switch to Cards to expand one row or all rows at once
6. Zoomed images look sharper in chat and Mini Apps. Tap a full-screen chat image to hide or show the controls, or tap Reset Zoom to fit it to the screen
7. Set a separate startup timeout for each Codex MCP server. After saving, check the connection, view error details or retry a failed reload without re-entering your settings
8. Jarvis no longer marks Antigravity cloud tasks as finished too early. It keeps watching after a “no progress” alert so it can report the result when it arrives
9. Improved Antigravity cloud chat recovery after a connection drops. Fixed out-of-order messages and missing approval alerts
10. Jarvis quick settings now let you choose how long to wait for a follow-up, from 2 to 30 seconds. Starting Jarvis from the pet won’t interrupt an active voice call
11. Try the bottom bar in Settings without switching away from floating pills. Preview math and diagram formats without changing which ones are enabled
12. Improved Settings layouts in narrow windows and with large text. You can now use TalkBack actions or arrow keys to position a Jarvis picture or shortcut icon while cropping
13. Fixed the Connect to PC switch ignoring taps. You can now tap anywhere on the row to turn it on or off
14. REA now detects older JADX installations and checks that each component is installed before reporting success

## 3.0.0-beta.9 (beta) · 2026-12-29

1. Long-press your floating pet over another app and tap Talk to start Jarvis. For a shortcut, set Double-tap to “Talk to Jarvis” in Settings → Appearance → Pets → Outside the app
2. Scroll wide chat tables sideways in Grid. For tables with three or more columns that don’t fit the screen, switch to Cards to expand one row or all rows at once
3. Zoomed images look sharper in chat and Mini Apps. Tap a full-screen chat image to hide or show the controls, or tap Reset Zoom to fit it to the screen
4. Set a separate startup timeout for each Codex MCP server. After saving, check the connection, view error details or retry a failed reload without re-entering your settings
5. Jarvis no longer marks Antigravity cloud tasks as finished too early. It keeps watching after a “no progress” alert so it can report the result when it arrives
6. Improved Antigravity cloud chat recovery after a connection drops. Fixed out-of-order messages and missing approval alerts
7. Jarvis quick settings now let you choose how long to wait for a follow-up, from 2 to 30 seconds. Starting Jarvis from the pet won’t interrupt an active voice call
8. Try the bottom bar in Settings without switching away from floating pills. Preview math and diagram formats without changing which ones are enabled
9. Improved Settings layouts in narrow windows and with large text. You can now use TalkBack actions or arrow keys to position a Jarvis picture or shortcut icon while cropping
10. Fixed the Connect to PC switch ignoring taps. You can now tap anywhere on the row to turn it on or off
11. REA now detects older JADX installations and checks that each component is installed before reporting success

## 3.0.0-alpha.2 (alpha) · 2026-12-30

1. Added more options to Settings. The update is still in progress.

## 2.0.9 · 2026-12-30

1. This is the final update for AntiGem v2: development is now shifting to AntiGem v3 (alpha testing starting soon), and the next update will go straight to v3
2. Queue follow-up messages while any agent is replying. Edit, reorder or remove messages, pause the queue, or send each one manually
3. In Settings → Agents → Message queue, choose how long to wait before sending the next message and whether to keep queued messages and attachments after a restart. Restored queues start paused for review
4. Use Read aloud on a chat reply or selected text. Pause, resume, stop, or change the playback speed from 0.5× to 2×
5. The full-screen reader highlights the current sentence and word as it reads. Tap a sentence to jump to it, skip to the previous or next sentence, or turn auto-scroll off
6. Redesigned group and team chats. They now appear alongside other conversations in the sidebar, and the sidebar and New Chat offer shortcuts to start a group, message a member, or open Teams Hub
7. Teams members can now look up older decisions and exact messages in chats they have access to, including earlier DMs after a fresh start. They can also check their own work history and read the messages around a match
8. One-to-one Teams chats now use the agent and model you choose in New Chat. Group chats and tasks keep each member's configured agent and model, and changing a member's model or provider takes effect on their next reply in an existing chat
9. Your first message and a working indicator now appear while a Teams DM opens, group chats have more space around the text you type, picking an @mention places the cursor after the name and a space, and Teams overflow menus open next to their buttons
10. Built-in browser now supports file uploads with the system file picker (single and multiple files, accept-type filtering, and camera capture). Toggle it anytime under File uploads in the browser menu; the menu button now uses a three-line menu icon
11. Plain web links in chat are now tappable. Choose AntiGem's built-in browser or your phone's default browser and optionally remember your choice. Change it in Settings → Appearance → Open chat links in
12. Added a draggable button that opens the live Virtual screen preview while the display is running. Minimize the preview to return to the button
13. Preview and choose a custom font in Settings → Terminal. The terminal also reads ~/.termux/font.ttf and uses ~/.termux/colors.properties when Use app theme is off
14. Fixed accidental Page Up and Page Down presses when swiping across the terminal's extra keys to the text input page. The sessions drawer now has one Settings button, and you can hide the left-edge marker in Settings → Terminal → Show drawer swipe hint
15. Uninstall the CLI for Antigravity, Claude Code, Codex, OpenCode, or DeepSeek Harness from that agent's settings to free up storage. AntiGem keeps your chats, settings, and saved logins unless you choose to delete them too
16. Agent logos now appear in New Chat, Settings, onboarding, and the Sessions drawer (with icon filters), and Jarvis is available in the New Chat agent picker
17. Unsent New Chat drafts are now preserved when switching conversations, and the chat input card is slightly translucent when a theme wallpaper is active
18. Added a 0+ option for tool call grouping (previously 1+), and refreshed the token usage pill with a borderless look, softer colors, and exact cache counts for input, output, cache hits, cost, and model name
19. Jump-to-bottom button (↓) in chats now sits on the bottom-right by default with a translucent look, gently fades after 1s while you read, brightens as you scroll, and stays at full contrast with TalkBack on. Customize its position, edge distance, height above the input box, background/idle opacity, and fade delay with a live preview in Settings → Appearance → Jump to Bottom Button
20. Floating switcher and page overview settings are now in Settings → Appearance → Navigation pills. The switcher has a sparkles icon by default, an optional resizable right-edge handle you can drag up or down, and long-press to lock or unlock its position (with adjustable hold duration and panel lock button)
21. Added a configurable Response timeout setting under Providers for OpenCode, Claude Code, Codex, and DeepSeek Harness (with quick presets, custom duration, and per-provider overrides)
22. Fixed model thinking and reasoning effort controls across Codex, Claude Code, DeepSeek Harness, and OpenCode, including custom provider reasoning effort levels in OpenCode
23. OpenCode now loads its models automatically even when you use another agent by default, applies model and provider switches before the next message (including after a rate-limit error), and lets you name or rename connected provider accounts under Custom providers
24. Codex and Claude Code now show when a custom API is configured. If your selected model requires sign-in, New Chat offers configured API models and keeps your draft. Codex also shows when you're using an OpenAI API key and offers Switch to ChatGPT in Account & CLI
25. You can open the model picker and check usage during a reply, then switch models once the reply finishes or you stop it. Fixed idle chats showing a reply in progress after switching conversations in OpenCode, Codex, or DeepSeek Harness
26. Antigravity now refreshes its model list and quotas on account switch, clears stale quotas on sign-out, lets you retry sign-in cleanly after canceling the browser prompt, and adds an optional Disable AGY telemetry uploads setting for metered connections
27. If you skipped Linux setup during onboarding, Antigravity chat now offers to install the bootstrap. On devices without local setup support, it offers a shortcut to Connect to PC
28. The floating pet now comes back after Android closes AntiGem or you swipe the app out of Recents, and opens the floating chat properly. With Always enabled, it also returns after a reboot; choosing Exit hides it until you reopen AntiGem
29. Fixed a startup crash and an issue that prevented agents from starting when you opened AntiGem through a floating chat
30. Fixed crashes that could happen when AntiGem ran out of memory while loading long Antigravity chats, displaying large images or using the browser
31. Chats now load smaller image previews in the background so scrolling stays responsive. Antigravity shows previews of long notices and task results and frees memory when a reply finishes
32. Agent Memory now skips unchanged history and saves only new exchanges. Fixed duplicate saves and cases where an older copy could overwrite newer messages
33. Fixed missing prompts in OpenCode and brief flashes of the previous conversation when starting a new chat
34. MCP servers using an outdated device ID now show a warning, and editing and saving the server updates it to this phone's current device ID
35. Menus and dialogs now follow the layout direction of your chosen app language even when your phone uses a different direction. Fixed crashes in cloud previews and mini apps in some languages
36. Fixed Android foreground service startup crashes affecting the terminal, ADB, Jarvis, Network Interceptor, and voice calls, as well as startup crashes on some Android WebView versions, during beta update initialization, and when the Teams database fails to open (with a new Retry button on the Teams page)
37. Added file picker fallbacks for chat attachments, browser uploads, and imports (with a message if no picker can open), and fixed crashes when installing or updating AntiGem plugins from ZIP files on devices without a file picker
38. Fixed an error when the connection to the agent bridge closed while a request was finishing
39. Security hardening: prevented git argument injection and diff path traversal in the bridge, added size limits and staged extraction for archive installs and conversation restores, and updated the bridge and netcap Go toolchain to 1.26.12
