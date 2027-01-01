# AgentX changelog

Concise summary of the current AgentX release per channel. Full history stays on [GitHub Releases](https://github.com/krishna000627-pixel/agentx/releases).

## 3.0.0-beta.60 (beta) · 2027-01-01

1. Registered /btw, /bucket, and /plan in the slash commands menu (SlashCommandsCache) so they always appear in autocomplete with descriptions and argument hints
2. Fixed /btw, /bucket, and /plan failing to trigger when AgentX prepends hidden <agentx-expansion> memory/context blocks by stripping them before matching leading slash commands
3. Removed the flashing live Hook status pill above the floating dock during sends and replies
4. Hid the dock Bucket pill automatically once every item in that chat's Bucket List is already marked Sent
