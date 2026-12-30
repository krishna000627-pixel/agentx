# AgentX changelog

Concise summary of the current AgentX release per channel. Full history stays on [GitHub Releases](https://github.com/krishna000627-pixel/agentx/releases).

## 3.0.0-beta.37 (beta)

1. Moved the GitHub Actions CI tracker card to the end of the reply (right above the footer) so it stays visible even when tool groups collapse
2. Added direct `gh run watch` stdout parsing and exact run-ID polling (`gh run watch` → Actions URL → `git push` fallback) with live active step, 1s timer, job list, **Open run**, and **Re-run failed**

## 3.0.0-beta.35 (beta) · 2026-12-30

1. Tracked user Stop-button clicks across all agents so unfinished plans show the red cross Stopped state when you tap Stop (instead of yellow Paused), while keeping yellow Paused for normal reply endings and clearing Stopped on the next message
2. Fixed post-push GitHub Actions CI tracker: strictly waits for the pushed commit SHA (never flashes the previous run's result), checks --dry-run/-n/--help/-h only on the git push segment, and supports force-push (...) plus commit SHA fallback
3. Upgraded the expandable CI row under git push cards with a live 1-second elapsed timer, the exact active/failing step name while building or failed, and a Re-run failed button
4. Hardened read-only Plan Mode at the protobuf layer: sends write_to_file.force_disable = true, code.force_disable = true (apply_edits = false), and executor_config.research_only = true whenever Plan Mode is enabled
