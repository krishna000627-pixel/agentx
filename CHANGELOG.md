# AgentX changelog

Concise summary of the current AgentX release per channel. Full history stays on [GitHub Releases](https://github.com/krishna000627-pixel/agentx/releases).

## 3.0.0-beta.71 (beta) · 2027-01-02

1. Live plan pill now shows plans from the new update_plan tool (OpenCode and Claude Code) — not just inline ```plan blocks — so plans mid-reply stay visible instead of disappearing
2. AgentX's plan tool goes through the transcript like todowrite, so its steps show as ☑/◐/☐ and the pill reads them back
3. Prompts now tell OpenCode and Claude Code to prefer update_plan over a plain-text ```plan block and keep working after updating it
4. All of beta.70's fixes stay: no more raw plan/bucket blocks in finished notifications, and no more Add item in the Bucket List sheet
