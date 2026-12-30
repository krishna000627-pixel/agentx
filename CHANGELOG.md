# AgentX changelog

Concise summary of the current AgentX release per channel. Full history stays on [GitHub Releases](https://github.com/krishna000627-pixel/agentx/releases).

## 3.0.0-beta.44 (beta)

1. Replaced `ModalBottomSheet` on **Live runner phases** with an **in-window frosted glass sheet** inside `ChatScreen`, giving it the exact same real `uiGlassPanel` backdrop blur and specular rim as the **Floating Live Plan card**
2. Moved **Close** / **Cancel run** / **Re-run failed** inside the scrollable steps list so they only appear at the end
3. Added a local-only **UI Sandbox** (`agentx://sandbox`) to preview all mock CI states (including **Failed** with sample failure log + **Copy**), Live Plan states, and intent links with zero API calls

## 3.0.0-beta.43 (beta) · 2026-12-31

1. Matched the Live runner phases sheet glass opacity and base color directly to the Live Plan pill (AppColors.card at 0.92f) and hid the plan pill, task ball, and jump button while the sheet is open
2. Simplified the inline CI card subtitle to clean status words (Starting / Queued / Running / Failed) instead of tap for live phases / 3s poll
3. Added a built-in Failure log viewer with a 1-tap Copy button inside the Live runner phases sheet whenever a GitHub Actions build fails (auto-loads --log-failed error lines)
4. Sealed completed CI cards to the last reply that showed them (persisted as ownerMsgId in agentx_ci_cache): any reply can show a running CI build, but once it finishes, later replies referencing that same run ID will not create duplicate CI cards
