# AgentX changelog

Concise summary of the current AgentX release per channel. Full history stays on [GitHub Releases](https://github.com/krishna000627-pixel/agentx/releases).

## 3.0.0-beta.32 (beta) · 2026-12-30

1. Added an auto-detected, compact, expandable GitHub Actions CI status row directly under finished git push tool cards (matches Thought/Edit accordion style, polls live from Queued to Building to Passed/Failed with job durations, Open run link, and refresh button — no header badge or model tag needed)
2. Added flexible in-app intent links (agentx://...) so AI replies can use any friendly label to jump straight to AgentX Settings pages, agent subpages, or tabs (e.g. [open pets](agentx://settings/pets) or [fun](agentx://settings/themes)) with fuzzy page matching and strict in-app allowlisting
3. Added smarter auto chat-title updates: a lightweight hidden title check every 6 user turns (and immediately for generic titles) plus a manual rename lock so your custom titles are never overwritten
4. Updated built-in Global Context instructions to teach agents the new agentx:// in-app link format
