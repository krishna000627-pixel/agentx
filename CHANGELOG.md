# AgentX changelog

Concise summary of the current AgentX release per channel. Full history stays on [GitHub Releases](https://github.com/krishna000627-pixel/agentx/releases).

## 3.0.0-beta.49 (beta) · 2026-12-31

1. Fixed UI Playground showing as a duplicate regular chat row in Today by hiding it from the normal chat list and highlighting the pinned UI Playground row at the top of the drawer when active
2. Locked the UI Playground chat title to 'UI Playground' across daemon summary sync, cloud sync, renames, cascade creation, and ChatAutoTitle, and removed the agentx-title hint from its hidden note
3. Added verified pinned jsDelivr CDN fallback (strictly host-scoped to cdn.jsdelivr.net with zero network when the offline bundle is installed) for SmilesDrawer, function-plot, JSXGraph, and Matter.js, and unlocked their Settings toggles online
4. Updated the SMILES preview sample to a benzene ring (c1ccccc1), fixed Mermaid's offline bundle check, added sha256sum fallback to build_render_bundle.sh, and updated BUNDLE_SHA256 to match the published render-v1 GitHub release (fixing HTTP 404)

## 3.0.0-beta.48 (beta) · 2026-12-31

1. Fixed Review Changes diff sheet to count every +/− across the full file, fold unchanged lines to 3 lines of context around each edit, auto-generate real @@ -old,n +new,m @@ hunk headers for Antigravity whole-file diffs, render NEW file contents in green, and use the exact AppColors.editor* diff palette
2. Applied real-blur frosted glass to all expanded tool output boxes (Read, Ran command, Edited, Created, Search, Grep, MCP, etc.) while leaving Thought untouched, and renamed the toggle in Settings → Appearance → Glass & motion to 'Tool output box glass'
3. Renamed UI Sandbox to 'UI Playground', persisted its single chat ID so opening it always reopens the same chat (never creates duplicates), and added automatic deletion after 3 days
4. Locked UI Playground at the Antigravity core proto level (force_disable_tool_calling = true, disable_simple_research_tools = true, code & write_to_file force-disabled, auto_execution_policy OFF, READ_ONLY + research_only) plus backup approval auto-reject so nothing can bypass zero read/write/command permissions
