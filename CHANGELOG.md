# AgentX changelog

Concise summary of the current AgentX release per channel. Full history stays on [GitHub Releases](https://github.com/krishna000627-pixel/agentx/releases).

## 3.0.0-beta.27 (beta) · 2026-12-30

1. Added strict Plan-First & Live Per-Step Update rule to built-in Global Context (automatically sent on the next message to both old and new chats via fingerprint update)
2. Removed the unused Legacy AgentX preset from Settings → Data & Recovery → Backups
3. Fixed Reconnect when the local server is stopped: tapping Reconnect now automatically starts the local server before reconnecting streams
4. Updated the stopped-server card on Home / New Chat to remove the outdated header-dot hint and added direct 1-tap Start and Server logs buttons
