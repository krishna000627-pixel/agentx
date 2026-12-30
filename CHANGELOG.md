# AgentX changelog

Concise summary of the current AgentX release per channel. Full history stays on [GitHub Releases](https://github.com/krishna000627-pixel/agentx/releases).

## 3.0.0-beta.29 (beta) · 2026-12-30

1. Fixed Live Plan card UI glitches: scroll-to-bottom button no longer overlaps the open plan card (and hides while expanded), duplicate/restarted streamed plan steps are deduplicated cleanly, the card now uses a crisp solid surface with border so chat text doesn't bleed through, and its height adjusts automatically when the keyboard is open
2. Removed the unused Jump to card button from the floating Live Plan card
3. Fixed the live plan pill overlapping the jump-to-bottom arrow by docking the plan pill cleanly on its own row above the jump/command buttons, and added smooth auto-scrolling + taller 310dp height inside the expanded plan card
4. Added a subtle haptic confirmation pulse whenever a task/reply or plan step finishes while the app is open
