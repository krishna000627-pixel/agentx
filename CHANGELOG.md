# AgentX changelog

Concise summary of the current AgentX release per channel. Full history stays on [GitHub Releases](https://github.com/krishna000627-pixel/agentx/releases).

## 3.0.0-beta.56 (beta) · 2026-12-31

1. Added Combined status dock (ON by default) in Settings → Chat & navigation → Floating chat controls to merge the Live Plan pill, CI timer, and running command/timer counter into one slim frosted pill opposite the solo jump button (turn OFF for the 4 separate pills)
2. Added Auto-collapse idle pills (ON by default) so paused, stopped, or finished plan labels shrink to a compact badge until active again or tapped — works both inside the combined dock and standalone
3. Renamed JumpButtonPage.kt to FloatingChatControlsPage.kt and updated the live preview to reflect Combined status dock, Auto-collapse idle pills, and all 3 layout presets
4. Fixed REA setup and proot-distro failing with '/data/data/ai.antigem/... permission denied' by exporting TERMUX_APP__PACKAGE_NAME, TERMUX__PREFIX, and TERMUX__HOME in LocalEnvironmentManager, LocalTerminalManager, and ReaManager
