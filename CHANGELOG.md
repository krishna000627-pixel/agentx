# AgentX changelog

Concise summary of the current AgentX release per channel. Full history stays on [GitHub Releases](https://github.com/krishna000627-pixel/agentx/releases).

## 3.0.0-beta.39 (beta)

1. Redesigned the end-of-reply GitHub Actions CI card with frosted glassy UI: live `mm:ss` timer, current phase, dismiss `×`, and bottom progress bar (removed inline Open run / Refresh buttons)
2. Added a glassy **Live runner phases** bottom sheet showing all runner steps (`success`, amber `active`, `failed`, `pending`) with **Close**, **Cancel run**, **Re-run failed**, and a subtle header link icon
3. Cached step lists inside `agentx_ci_cache` so completed runs open their phase list instantly with zero network calls

## 3.0.0-beta.38 (beta) · 2026-12-30

1. Fixed the CI tracker re-checking already completed GitHub Actions runs: caches final results permanently on disk (`agentx_ci_cache`, capped at 120 runs), stops immediately on completed `gh run watch` snapshots with zero extra API calls, and skips auto-polling stale replies (>1h old)

## 3.0.0-beta.37 (beta) · 2026-12-30

1. Moved the GitHub Actions CI tracker card to the end of the reply (right above the footer) so it stays visible even when tool groups collapse
2. Added direct gh run watch output parsing and exact run-ID tracking (triggers from gh run watch, GitHub Actions URLs in the reply/output, or git push fallback) with live active step, ticking timer, job breakdown, Open run, and Re-run failed
3. Renamed Jump to Bottom Button to Floating chat controls with 3 non-fighting presets (Balanced, Left Dock, Right Focus) coordinating the jump button, live plan pill, and task timer ball
4. Fixed the task timer ball floating upward when the Live Plan card opens by anchoring the bottom controls to BottomCenter (and automatically stacking controls cleanly so they never overlap)
