# AgentX changelog

Concise summary of the current AgentX release per channel. Full history stays on [GitHub Releases](https://github.com/krishna000627-pixel/agentx/releases).

## 3.0.0-beta.40 (beta) · 2026-12-31

1. Slimmed down the glassy end-of-reply GitHub Actions CI card (tighter padding, smaller ring/bar, sleeker corners) and removed the inline cross/dismiss icon
2. Switched live CI polling to every 3 seconds and added an inactive workflow check (shows Not active workflow when no workflow is active)
3. Redesigned the end-of-reply GitHub Actions CI card with frosted glassy UI: live mm:ss timer, current phase, and sleek bottom progress bar — with no inline Open run or Refresh clutter
4. Added a glassy Live runner phases bottom sheet when tapping the CI card showing every runner step (success / active amber highlight / failed / pending), plus Close, Cancel run (when active), Re-run failed (when failed), and a subtle GitHub link icon
