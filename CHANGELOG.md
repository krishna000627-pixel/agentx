# AgentX changelog

Concise summary of the current AgentX release per channel. Full history stays on [GitHub Releases](https://github.com/krishna000627-pixel/agentx/releases).

## 3.0.0-beta.59 (beta) · 2027-01-01

1. Made Plan Mode per-chat for both Antigravity (persisted plan_mode_chats per chat ID) and OpenCode (plan/build no longer overwrites the global default), so switching one chat to Plan Mode never affects other or new chats
2. Fixed the mini CI runner pill by tracking all active CI targets in GitHubActionsPushWatcher (activeRunningTargets + unseen recentFinishedTargets cleared on view/tap) and keeping the mini pill visible even while the keyboard is open
3. Added a one-tap 'Brainstorm ideas' chip on empty/new Antigravity and OpenCode chats that enters Plan Mode and requests a selectable Ideas Bucket List before building
4. Added live bundled feature history context (Changelog.sandboxSummary) to UI Playground's zero-tool sandbox AI, plus offline previews for Enter Plan Mode cards, /btw side-question sheet, and Bucket List Sent states inside UiSandboxSheet
