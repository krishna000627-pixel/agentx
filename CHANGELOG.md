# AgentX changelog

Concise summary of the current AgentX release per channel. Full history stays on [GitHub Releases](https://github.com/krishna000627-pixel/agentx/releases).

## 3.0.0-beta.50 (beta) · 2026-12-31

1. Updated smiles molecules to render flat, borderless, transparent, snug auto-fit height (via SVG getBBox() cropping) matched to the active chat theme colors — tap any molecule for fullscreen, zoom, Code tab, and copy
2. Fixed Review Changes showing 'No inline diff recorded for this edit' by automatically requesting pending ToolDetailRequests diffs on open, refreshing live from rowMessages with a loading indicator, and skipping fully-loaded empty edit entries
3. Fixed black glass slabs near mini-app/WebView blocks by replacing opaque drawRect(surface) overlap fallback with a soft translucent tint and preventing inline LazyColumn glass cards (AgentToolCallCard, ReplyChangesPill, PushActionsRow, ChatTitleChip) from self-sampling LocalChatPage
4. Locked down UI Playground and Plan Mode tool configs (force_disable on run_command, view_file, grep, find, list_dir, mcp, search_web, read_url_content, generate_image, notebook_edit, invoke_subagent, schedule, command_status), explicit permission_config deny grants, AUTO_INTERACTION_BEHAVIOR_DENY_ALL in UI Playground, and propagated the lock config into startCascade, CustomAgentSpec, BuiltinAgentConfig, and AgentConfig
