# AgentX changelog

Concise summary of the current AgentX release per channel. Full history stays on [GitHub Releases](https://github.com/krishna000627-pixel/agentx/releases).

## 3.0.0-beta.40 (beta)

1. Slimmed down the glassy end-of-reply GitHub Actions CI card and removed the inline cross/dismiss icon
2. Includes 3s live CI polling and **Not active workflow** detection

## 3.0.0-beta.39 (beta) · 2026-12-30

1. Redesigned the end-of-reply GitHub Actions CI card with frosted glassy UI: live mm:ss timer, current phase, dismiss button, and sleek bottom progress bar — with no inline Open run or Refresh clutter
2. Added a glassy Live runner phases bottom sheet when tapping the CI card showing every runner step (success / active amber highlight / failed / pending), plus Close, Cancel run (when active), Re-run failed (when failed), and a subtle GitHub link icon
3. Persisted full step lists inside agentx_ci_cache so tapping completed cached runs opens their phases instantly with zero API calls
4. Fixed the CI tracker re-checking already completed GitHub Actions runs: completed runs (Passed/Failed/Cancelled) are now persisted in SharedPreferences (agentx_ci_cache), completed gh run watch snapshots stop immediately with zero API calls, and stale replies (>1h old) no longer auto-poll on open/restart
