# AgentX changelog

Concise summary of the current AgentX release per channel. Full history stays on [GitHub Releases](https://github.com/krishna000627-pixel/agentx/releases).

## 3.0.0-beta.25 (beta) · 2026-12-30

1. Added Antigravity + Agent-style live plan shower: unified LivePlanOverlay reads Antigravity update_steps/update_focus, Claude TodoWrite/ExitPlanMode, and inline plan blocks across all agents and backed-up chats
2. Upgraded the docked plan pill above the input bar with a live progress ring, step count, active step/focus label, and tap-to-open floating glass card (with Jump to card and Approve & Build buttons)
3. Added AgentX's unified .agentxbackup system (manifest.json + SHA-256 check, selective checkboxes for Chats/Logins/Settings/Memories/Pets/Projects with size previews, rotating daily auto-backup with keep count 3/5/7/10, restore preview dialog with automatic pre-restore undo rollback, 1-tap Share, and optional AES-256-GCM passphrase encryption)
4. Added a dedicated in-app AntiGem Migration card inside Settings → Data & Recovery → Backups to check status and run migration on demand
