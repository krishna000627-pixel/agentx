# AgentX changelog

Concise summary of the current AgentX release per channel. Full history stays on [GitHub Releases](https://github.com/krishna000627-pixel/agentx/releases).

## 3.0.0-beta.41 (beta)

1. Fixed the CI tracker stuck on `Waiting for runner`, missing full step list, and broken **Cancel run** / **Re-run failed** buttons (`GitHubManager.init(context)` is now called inside `GitHubActionsPushWatcher.init(context)` + real error surfacing)
2. Restored the frosted glass (`chatGlass`) look on both the **Live Plan pill** and **expanded Floating Live Plan card**
3. Styled the **Live runner phases** slide-up sheet with near-glass translucency, added an active-step fallback row while loading, and hid the chat input box while the sheet is open so both never fight for space

## 3.0.0-beta.40 (beta) · 2026-12-30

1. Slimmed down the glassy end-of-reply GitHub Actions CI card and removed the inline cross/dismiss icon
2. Includes 3s live CI polling and **Not active workflow** detection

## 3.0.0-beta.39 (beta) · 2026-12-30

1. Redesigned the end-of-reply GitHub Actions CI card with frosted glassy UI: live mm:ss timer, current phase, dismiss button, and sleek bottom progress bar — with no inline Open run or Refresh clutter
2. Added a glassy Live runner phases bottom sheet when tapping the CI card showing every runner step (success / active amber highlight / failed / pending), plus Close, Cancel run (when active), Re-run failed (when failed), and a subtle GitHub link icon
3. Persisted full step lists inside agentx_ci_cache so tapping completed cached runs opens their phases instantly with zero API calls
4. Fixed the CI tracker re-checking already completed GitHub Actions runs: completed runs (Passed/Failed/Cancelled) are now persisted in SharedPreferences (agentx_ci_cache), completed gh run watch snapshots stop immediately with zero API calls, and stale replies (>1h old) no longer auto-poll on open/restart
