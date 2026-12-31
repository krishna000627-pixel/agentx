# AgentX changelog

Concise summary of the current AgentX release per channel. Full history stays on [GitHub Releases](https://github.com/krishna000627-pixel/agentx/releases).

## 3.0.0-beta.51 (beta) · 2026-12-31

1. Trimmed version.json beta.changelog from 145 stacked old entries down to only the current release's own changes
2. Updated GenerateChangelogTask to deduplicate What's new entries oldest → newest across git history, strip carried-over duplicates, and skip legacy AntiGem entries (code < 180)
3. Updated AppUpdateDialog to filter out changelog lines already present in your installed version's history so the update popup only shows what's new
4. Added automatic changelog deduplication against prior releases in release_version.py, changelog_history.py, and publish_updates.py so GitHub release notes and published.json never repeat old changes

## 3.0.0-beta.50 (beta) · 2026-12-31

1. Updated `smiles` molecules to render flat, borderless, transparent, snug auto-fit height (via SVG `getBBox()` cropping) matched to the active chat theme colors — tap any molecule for fullscreen, zoom, Code tab, and copy
2. Fixed Review Changes showing 'No inline diff recorded for this edit' by automatically requesting pending `ToolDetailRequests` diffs on open, refreshing live from `rowMessages` with a loading indicator, and skipping fully-loaded empty edit entries
3. Fixed black glass slabs near mini-app/WebView blocks by replacing opaque `drawRect(surface)` overlap fallback with a soft translucent tint and preventing inline `LazyColumn` glass cards (`AgentToolCallCard`, `ReplyChangesPill`, `PushActionsRow`, `ChatTitleChip`) from self-sampling `LocalChatPage`
4. Locked down UI Playground and Plan Mode tool configs (`force_disable` on `run_command`, `view_file`, `grep`, `find`, `list_dir`, `mcp`, `search_web`, `read_url_content`, `generate_image`, `notebook_edit`, `invoke_subagent`, `schedule`, `command_status`), explicit `permission_config` deny grants (`command(*)`, `read_file(*)`, `write_file(*)`, `mcp(*)`), `AUTO_INTERACTION_BEHAVIOR_DENY_ALL` in UI Playground, and propagated the lock config into `startCascade`, `CustomAgentSpec`, `BuiltinAgentConfig`, and `AgentConfig`

## 3.0.0-beta.49 (beta) · 2026-12-31

1. Fixed UI Playground showing as a duplicate regular chat row in Today by hiding it from the normal chat list and highlighting the pinned UI Playground row at the top of the drawer when active
2. Locked the UI Playground chat title to 'UI Playground' across daemon summary sync, cloud sync, renames, cascade creation, and ChatAutoTitle, and removed the agentx-title hint from its hidden note
3. Added verified pinned jsDelivr CDN fallback (strictly host-scoped to cdn.jsdelivr.net with zero network when the offline bundle is installed) for SmilesDrawer, function-plot, JSXGraph, and Matter.js, and unlocked their Settings toggles online
4. Updated the SMILES preview sample to a benzene ring (c1ccccc1), fixed Mermaid's offline bundle check, added sha256sum fallback to build_render_bundle.sh, and updated BUNDLE_SHA256 to match the published render-v1 GitHub release (fixing HTTP 404)
