# AgentX changelog

Concise summary of the current AgentX release per channel. Full history stays on [GitHub Releases](https://github.com/krishna000627-pixel/agentx/releases).

## 3.0.0-beta.32 (beta)

1. Added an auto-detected, compact, expandable GitHub Actions CI status row directly under finished `git push` tool cards (live `Queued → Building → Passed/Failed`, job list, Open run button, and refresh — zero header badge or model tag needed)
2. Added flexible in-app intent links (`agentx://...`) so AI replies can turn any label text into a clickable jump straight to Settings pages, agent subpages, or tabs (with fuzzy page matching and strict in-app allowlisting)
3. Added smarter auto chat-title updates: a lightweight hidden check every 6 user turns (immediately on generic titles) plus a manual rename lock so custom titles stay locked
4. Updated built-in Global Context instructions to document `agentx://` in-app links

## 3.0.0-beta.31 (beta) · 2026-12-30

1. Docked the Live Plan pill low right beside the scroll-to-bottom button (removed the 48dp floating gap), kept the scroll button hidden when the card opens, made the card fully opaque so chat text doesn't bleed through, and shortened its height when the keyboard is open
2. Added a clean red circle with a black cross (Stopped) state on the Live Plan pill, card header, progress bar, and active step when the agent stops mid-plan
3. Enforced read-only Plan Mode by overriding auto-execution to OFF per request while Plan Mode is on (leaving saved Turbo/Default settings untouched), auto-rejecting waiting write/mutating tool calls, and tightening the mutating command filter
4. Added a lightweight hidden reminder when sending a follow-up message with an unfinished active plan so the agent remembers to update or close it
