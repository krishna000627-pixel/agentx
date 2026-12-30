# AgentX changelog

Concise summary of the current AgentX release per channel. Full history stays on [GitHub Releases](https://github.com/krishna000627-pixel/agentx/releases).

## 3.0.0-beta.38 (beta) · 2026-12-30

1. Fixed the CI tracker re-checking already completed GitHub Actions runs: completed runs (Passed/Failed/Cancelled) are now persisted in SharedPreferences (agentx_ci_cache), completed gh run watch snapshots stop immediately with zero API calls, and stale replies (>1h old) no longer auto-poll on open/restart
2. Moved the GitHub Actions CI tracker card to the end of the reply (right above the footer) so it stays visible even when tool groups collapse
3. Added direct gh run watch output parsing and exact run-ID tracking (triggers from gh run watch, GitHub Actions URLs in the reply/output, or git push fallback) with live active step, ticking timer, job breakdown, Open run, and Re-run failed
4. Renamed Jump to Bottom Button to Floating chat controls with 3 non-fighting presets (Balanced, Left Dock, Right Focus) coordinating the jump button, live plan pill, and task timer ball
