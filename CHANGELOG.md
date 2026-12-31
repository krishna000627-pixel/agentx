# AgentX changelog

Concise summary of the current AgentX release per channel. Full history stays on [GitHub Releases](https://github.com/krishna000627-pixel/agentx/releases).

## 3.0.0-beta.48 (beta) · 2026-12-31

1. Fixed Review Changes diff sheet to count every +/− across the full file, fold unchanged lines to 3 lines of context around each edit, auto-generate real @@ -old,n +new,m @@ hunk headers for Antigravity whole-file diffs, render NEW file contents in green, and use the exact AppColors.editor* diff palette
2. Applied real-blur frosted glass to all expanded tool output boxes (Read, Ran command, Edited, Created, Search, Grep, MCP, etc.) while leaving Thought untouched, and renamed the toggle in Settings → Appearance → Glass & motion to 'Tool output box glass'
3. Renamed UI Sandbox to 'UI Playground', persisted its single chat ID so opening it always reopens the same chat (never creates duplicates), and added automatic deletion after 3 days
4. Locked UI Playground at the Antigravity core proto level (force_disable_tool_calling = true, disable_simple_research_tools = true, code & write_to_file force-disabled, auto_execution_policy OFF, READ_ONLY + research_only) plus backup approval auto-reject so nothing can bypass zero read/write/command permissions

## 3.0.0-beta.47 (beta) · 2026-12-31

1. Replaced the duplicate full-width floating CI card with a tiny 1-line frosted-glass PushActionsMiniPill tucked cleanly right beside LivePlanPill in the same horizontal row (no extra vertical height or overlapping text)
2. Added VisibleInlineCiTracker so the floating CI pill is automatically hidden whenever that run's inline CI card is visible on screen — zero duplicate cards ever
3. Automatically hid the floating CI pill while the keyboard is open or the Plan card is expanded, and kept RunningCommandButton stacked cleanly above the pill row in LEFT_DOCK mode
4. Fixed the 'lstat ... No such file or directory' Open file error and inflated file/+/− counts in the Changes pill/sheet by using ToolCall.filePath (strict absolute paths only) and exact edit tool matching with unified diff parsing
