# AgentX changelog

Concise summary of the current AgentX release per channel. Full history stays on [GitHub Releases](https://github.com/krishna000627-pixel/agentx/releases).

## 3.0.0-beta.34 (beta)

1. Hardened read-only Plan Mode at the protobuf layer (`write_to_file.force_disable = true`, `code.force_disable = true`, `apply_edits = false`, `executor_config.research_only = true`)
2. Fixed the Live Plan pill bumping into a centered scroll-to-bottom button by nudging `↓` to the right edge while the pill is showing
3. Added a yellow **Paused** state when a reply ends normally mid-plan, keeping the red `×` **Stopped** state for errors or failed steps
4. Added a simple one-line plan reminder on every outgoing message (update the active plan, or create one if needed)

## 3.0.0-beta.33 (beta) · 2026-12-30

1. Fixed a startup NullPointerException in AgyChatBackend when pendingApprovals collected synchronously on Main.immediate before _planMode was initialized
2. Added an auto-detected, compact, expandable GitHub Actions CI status row directly under finished git push tool cards (matches Thought/Edit accordion style, polls live from Queued to Building to Passed/Failed with job durations, Open run link, and refresh button — no header badge or model tag needed)
3. Added flexible in-app intent links (agentx://...) so AI replies can use any friendly label to jump straight to AgentX Settings pages, agent subpages, or tabs (e.g. [open pets](agentx://settings/pets) or [fun](agentx://settings/themes)) with fuzzy page matching and strict in-app allowlisting
4. Added smarter auto chat-title updates: a lightweight hidden title check every 6 user turns (and immediately for generic titles) plus a manual rename lock so your custom titles are never overwritten
