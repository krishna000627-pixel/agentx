# AgentX changelog

Concise summary of the current AgentX release per channel. Full history stays on [GitHub Releases](https://github.com/krishna000627-pixel/agentx/releases).

## 3.0.0-beta.68 (beta) · 2027-01-01

1. Kept SwarKatha TTS warm and silently preloaded the next chapter when leaving SwarKatha's UI (whenever playback or a sleep timer is active) so background listening stays smooth
2. Auto-unloaded SwarKatha when the sleep timer finishes (both countdown and end-of-chapter timers): pauses, saves position, clears preload and chapter caches, releases voice player, wake lock, audio focus, and idle TTS/BGM runtime, and stops the notification service
3. Unloaded Gallery completely when switching away so its photo list, viewer, and Coil requests are dropped immediately to free RAM on 4 GB devices
