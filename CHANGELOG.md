# AgentX changelog

Concise summary of the current AgentX release per channel. Full history stays on [GitHub Releases](https://github.com/krishna000627-pixel/agentx/releases).

## 3.0.0-beta.36 (beta)

1. Renamed **Jump to Bottom Button** to **Floating chat controls** with 3 non-fighting presets (**Balanced**, **Left Dock**, **Right Focus**) coordinating the jump button, live plan pill, and task timer ball
2. Fixed the task timer ball jumping upward when the Live Plan card opens (`BottomCenter` anchor + automatic stacking so controls never overlap)
3. Fixed the 2-line trailing blank gap in sent user messages after empty hidden notes are stripped

## 3.0.0-beta.35 (beta) · 2026-12-30

1. Tracked user **Stop** clicks across all agents so unfinished plans show red `×` **Stopped** when you stop output (yellow **Paused** stays for normal reply endings, clears on next message)
2. Fixed post-push CI tracker to wait for the exact pushed commit SHA (no flashing older runs), scope `--dry-run`/`-n`/`--help`/`-h` checks only to the `git push` segment, and support force-push (`...`) + commit SHA fallback
3. Upgraded the expandable CI status row with a live 1-second timer, exact active/failing step names, and a **Re-run failed** button

## 3.0.0-beta.34 (beta) · 2026-12-30

1. Hardened read-only Plan Mode at the protobuf layer: sends write_to_file.force_disable = true, code.force_disable = true (apply_edits = false), and executor_config.research_only = true whenever Plan Mode is enabled
2. Fixed Live Plan pill overlapping the centered scroll-to-bottom button by nudging the centered jump button cleanly to the right edge while the plan pill is visible
3. Added a calm yellow Paused state (amber circle with pause icon) on the Live Plan pill, card header, progress bar, and active step when a reply finishes normally mid-plan, reserving the red cross Stopped state for errors or failures
4. Included a simple one-line plan reminder on every outgoing message (update the active plan if one is unfinished, or create one if the task needs multiple steps)
