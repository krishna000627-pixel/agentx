# AgentX changelog

Concise summary of the current AgentX release per channel. Full history stays on [GitHub Releases](https://github.com/krishna000627-pixel/agentx/releases).

## 3.0.0-beta.26 (beta) · 2026-12-30

1. Redesigned Projects Backup & Restore dialog with clean AgentX Eta UI: full-width rounded card dialog, 1-line segmented pill toggles (Backup/Restore, Git-Aware/Full Archive, Backup .bak/Overwrite), compact ~/ paths instead of raw package paths, grouped selectable project cards with proper spacing, pinned header/footer, and clean search bar
2. Added Antigravity + Agent-style live plan shower: unified LivePlanOverlay reads Antigravity update_steps/update_focus, Claude TodoWrite/ExitPlanMode, and inline plan blocks across all agents and backed-up chats
3. Upgraded the docked plan pill above the input bar with a live progress ring, step count, active step/focus label, and tap-to-open floating glass card (with Jump to card and Approve & Build buttons)
4. Added AgentX's unified .agentxbackup system (manifest.json + SHA-256 check, selective checkboxes for Chats/Logins/Settings/Memories/Pets/Projects with size previews, rotating daily auto-backup with keep count 3/5/7/10, restore preview dialog with automatic pre-restore undo rollback, 1-tap Share, and optional AES-256-GCM passphrase encryption)
