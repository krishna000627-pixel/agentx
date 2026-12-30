# AgentX changelog

Concise summary of the current AgentX release per channel. Full history stays on [GitHub Releases](https://github.com/krishna000627-pixel/agentx/releases).

## 3.0.0-beta.31 (beta) · 2026-12-30

1. Docked the Live Plan pill low right beside the scroll-to-bottom button (removed the 48dp floating gap), kept the scroll button hidden when the card opens, made the card fully opaque so chat text doesn't bleed through, and shortened its height when the keyboard is open
2. Added a clean red circle with a black cross (Stopped) state on the Live Plan pill, card header, progress bar, and active step when the agent stops mid-plan
3. Enforced read-only Plan Mode by overriding auto-execution to OFF per request while Plan Mode is on (leaving saved Turbo/Default settings untouched), auto-rejecting waiting write/mutating tool calls, and tightening the mutating command filter
4. Added a lightweight hidden reminder when sending a follow-up message with an unfinished active plan so the agent remembers to update or close it
