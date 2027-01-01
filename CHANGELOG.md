# AgentX changelog

Concise summary of the current AgentX release per channel. Full history stays on [GitHub Releases](https://github.com/krishna000627-pixel/agentx/releases).

## 3.0.0-beta.70 (beta) · 2027-01-02

1. Fixed chat-finished notifications, banners and the pet glance leaking raw plan or bucket blocks: they now show the reply's first readable line, or Plan ready / Bucket List ready when the reply was only a card
2. Added an AgentX update_plan tool for Claude Code and OpenCode (like Antigravity's steps tool): the live plan pill updates from tool calls and the reply keeps working after a plan update instead of stopping
3. Removed the Add item button and dialog from the Bucket List sheet; items already added before stay in your lists
