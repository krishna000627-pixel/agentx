# AgentX changelog

Concise summary of the current AgentX release per channel. Full history stays on [GitHub Releases](https://github.com/krishna000627-pixel/agentx/releases).

## 3.0.0-beta.42 (beta) · 2026-12-31

1. Sealed completed CI cards to the last reply that showed them (persisted as ownerMsgId in agentx_ci_cache): any reply can show a running CI build, but once it finishes, later replies referencing that same run ID will not create duplicate CI cards
2. Fixed the CI tracker stuck on Waiting for runner and broken Cancel/Re-run buttons by calling GitHubManager.init(context) inside GitHubActionsPushWatcher.init(context) and surfacing real gh errors instead of swallowing them
3. Restored the frosted glass effect (chatGlass) on both the Live Plan pill and the expanded Floating Live Plan card while keeping crisp readability
4. Styled the Live runner phases slide-up sheet with near-glass translucency, added an active-step fallback row while loading, and hid the chat input box while the sheet is open so nothing fights for UI
