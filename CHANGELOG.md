# AgentX changelog

Concise summary of the current AgentX release per channel. Full history stays on [GitHub Releases](https://github.com/krishna000627-pixel/agentx/releases).

## 3.0.0-beta.31 (beta)

1. Docked the Live Plan pill low beside the scroll-to-bottom button (removed the 48dp gap), kept the scroll button hidden when open, made the card fully opaque, and shortened its height with the keyboard open
2. Added a red circle with black cross (`Stopped`) state on the Live Plan pill, card header, progress bar, and active step when the agent stops mid-plan
3. Enforced read-only Plan Mode by forcing `autoExecutionPolicy = OFF` per request while Plan Mode is on, auto-rejecting waiting write/mutating calls, and tightening the mutating command check
4. Added a hidden reminder on outgoing messages whenever an unfinished plan is still active so the agent updates or closes it

## 3.0.0-beta.30 (beta) · 2026-12-30

1. Upgraded all 20 bundled AgentX pets (Apex, Bleep, ByteFox, Chrono, Crit, Ember, Glacier, Glyph, Halo, Ink, Kuro, Mono, Orbit, Prism, Tempo, VoltX, Wisp, Zappy, Zenith, Zephyr) to studio-quality 256×256 3D illustrated miniature companion art with crisp transparent cutouts, smooth 60fps native breathing/bob/shadow motion, and animated state overlays (no baked gray bars)
2. Auto-refreshes built-in pets from v1 to v2 on first launch while leaving user-imported custom pets untouched
3. Fixed Live Plan card UI glitches: scroll-to-bottom button no longer overlaps the open plan card (and hides while expanded), duplicate/restarted streamed plan steps are deduplicated cleanly, the card now uses a crisp solid surface with border so chat text doesn't bleed through, and its height adjusts automatically when the keyboard is open
4. Removed the unused Jump to card button from the floating Live Plan card
