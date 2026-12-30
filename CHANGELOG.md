# AgentX changelog

Concise summary of the current AgentX release per channel. Full history stays on [GitHub Releases](https://github.com/krishna000627-pixel/agentx/releases).

## 3.0.0-beta.34 (beta) · 2026-12-30

1. Hardened read-only Plan Mode at the protobuf layer: sends write_to_file.force_disable = true, code.force_disable = true (apply_edits = false), and executor_config.research_only = true whenever Plan Mode is enabled
2. Fixed Live Plan pill overlapping the centered scroll-to-bottom button by nudging the centered jump button cleanly to the right edge while the plan pill is visible
3. Added a calm yellow Paused state (amber circle with pause icon) on the Live Plan pill, card header, progress bar, and active step when a reply finishes normally mid-plan, reserving the red cross Stopped state for errors or failures
4. Included a simple one-line plan reminder on every outgoing message (update the active plan if one is unfinished, or create one if the task needs multiple steps)
