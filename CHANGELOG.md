# AgentX changelog

Concise summary of the current AgentX release per channel. Full history stays on [GitHub Releases](https://github.com/krishna000627-pixel/agentx/releases).

## 3.0.0-beta.47 (beta) · 2026-12-31

1. Replaced the duplicate full-width floating CI card with a tiny 1-line frosted-glass PushActionsMiniPill tucked cleanly right beside LivePlanPill in the same horizontal row (no extra vertical height or overlapping text)
2. Added VisibleInlineCiTracker so the floating CI pill is automatically hidden whenever that run's inline CI card is visible on screen — zero duplicate cards ever
3. Automatically hid the floating CI pill while the keyboard is open or the Plan card is expanded, and kept RunningCommandButton stacked cleanly above the pill row in LEFT_DOCK mode
4. Fixed the 'lstat ... No such file or directory' Open file error and inflated file/+/− counts in the Changes pill/sheet by using ToolCall.filePath (strict absolute paths only) and exact edit tool matching with unified diff parsing
