# AgentX changelog

Concise summary of the current AgentX release per channel. Full history stays on [GitHub Releases](https://github.com/krishna000627-pixel/agentx/releases).

## 3.0.0-beta.37 (beta) · 2026-12-30

1. Moved the GitHub Actions CI tracker card to the end of the reply (right above the footer) so it stays visible even when tool groups collapse
2. Added direct gh run watch output parsing and exact run-ID tracking (triggers from gh run watch, GitHub Actions URLs in the reply/output, or git push fallback) with live active step, ticking timer, job breakdown, Open run, and Re-run failed
3. Renamed Jump to Bottom Button to Floating chat controls with 3 non-fighting presets (Balanced, Left Dock, Right Focus) coordinating the jump button, live plan pill, and task timer ball
4. Fixed the task timer ball floating upward when the Live Plan card opens by anchoring the bottom controls to BottomCenter (and automatically stacking controls cleanly so they never overlap)
