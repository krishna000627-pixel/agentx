# AgentX changelog

Concise summary of the current AgentX release per channel. Full history stays on [GitHub Releases](https://github.com/krishna000627-pixel/agentx/releases).

## 3.0.0-beta.43 (beta)

1. Matched the **Live runner phases** slide-up sheet glass opacity (`AppColors.card` at `0.92f`) to the **Live Plan pill**, and hid the plan pill, task ball, and jump button while the sheet is open
2. Simplified the CI card subtitle to clean status text (`Starting` / `Queued` / `Running` / `Failed`) instead of `tap for live phases · 3s poll`
3. Added a compact **Failure log** box with 1-tap **Copy** inside the sheet when a build fails (auto-loads `gh run view --log-failed` error lines)

## 3.0.0-beta.42 (beta) · 2026-12-31

1. Sealed completed CI cards to the last reply that showed them (`ownerMsgId` persisted in `agentx_ci_cache`): any reply can display an active CI build, but once it completes, no later reply can create another card for that run ID

## 3.0.0-beta.41 (beta) · 2026-12-31

1. Fixed the CI tracker stuck on Waiting for runner and broken Cancel/Re-run buttons by calling GitHubManager.init(context) inside GitHubActionsPushWatcher.init(context) and surfacing real gh errors instead of swallowing them
2. Restored the frosted glass effect (chatGlass) on both the Live Plan pill and the expanded Floating Live Plan card while keeping crisp readability
3. Styled the Live runner phases slide-up sheet with near-glass translucency, added an active-step fallback row while loading, and hid the chat input box while the sheet is open so nothing fights for UI
4. Slimmed down the glassy end-of-reply GitHub Actions CI card (tighter padding, smaller ring/bar, sleeker corners) and removed the inline cross/dismiss icon
