# AgentX changelog

Concise summary of the current AgentX release per channel. Full history stays on [GitHub Releases](https://github.com/krishna000627-pixel/agentx/releases).

## 3.0.0-beta.43 (beta) · 2026-12-31

1. Matched the Live runner phases sheet glass opacity and base color directly to the Live Plan pill (AppColors.card at 0.92f) and hid the plan pill, task ball, and jump button while the sheet is open
2. Simplified the inline CI card subtitle to clean status words (Starting / Queued / Running / Failed) instead of tap for live phases / 3s poll
3. Added a built-in Failure log viewer with a 1-tap Copy button inside the Live runner phases sheet whenever a GitHub Actions build fails (auto-loads --log-failed error lines)
4. Sealed completed CI cards to the last reply that showed them (persisted as ownerMsgId in agentx_ci_cache): any reply can show a running CI build, but once it finishes, later replies referencing that same run ID will not create duplicate CI cards
