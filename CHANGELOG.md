# AgentX changelog

Concise summary of the current AgentX release per channel. Full history stays on [GitHub Releases](https://github.com/krishna000627-pixel/agentx/releases).

## 3.0.0-beta.24 (beta) · 2026-12-30

1. Added AgentX's unified .agentxbackup system (manifest.json + SHA-256 check, selective checkboxes for Chats/Logins/Settings/Memories/Pets/Projects with size previews, rotating daily auto-backup with keep count 3/5/7/10, restore preview dialog with automatic pre-restore undo rollback, 1-tap Share, and optional AES-256-GCM passphrase encryption)
2. Added a dedicated in-app AntiGem Migration card inside Settings → Data & Recovery → Backups to check status and run migration on demand
3. Fixed PluginRepositories default repo slug to match krishna000627-pixel/agentx_plugins (both agentx_plugins and agentx-pets forks are now fully rebranded with standalone AgentX READMEs)
4. Replaced the long CHANGELOG.md history with a compact AgentX-only release summary and removed unused .github/triage scripts
