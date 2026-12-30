# AgentX changelog

Concise summary of the current AgentX release per channel. Full history stays on [GitHub Releases](https://github.com/krishna000627-pixel/agentx/releases).

## 3.0.0-beta.36 (beta) · 2026-12-30

1. Renamed Jump to Bottom Button to Floating chat controls with 3 non-fighting presets (Balanced, Left Dock, Right Focus) coordinating the jump button, live plan pill, and task timer ball
2. Fixed the task timer ball floating upward when the Live Plan card opens by anchoring the bottom controls to BottomCenter (and automatically stacking controls cleanly so they never overlap)
3. Fixed the 2-line blank gap at the end of sent user messages left behind when empty hidden expansion notes are stripped
4. Tracked user Stop-button clicks across all agents so unfinished plans show the red cross Stopped state when you tap Stop (instead of yellow Paused), while keeping yellow Paused for normal reply endings and clearing Stopped on the next message
