# AgentX changelog

Concise summary of the current AgentX release per channel. Full history stays on [GitHub Releases](https://github.com/krishna000627-pixel/agentx/releases).

## 3.0.0-beta.58 (beta) · 2027-01-01

1. Connected Review Changes (ReplyChangesGlassSheet) to Antigravity's getTrajectoryFileDiffs() RPC for full server diffs, keeping step-based diffs as fallback
2. Added 'Fork from here' and 'Rewind to here' actions to user message bubbles, plus a compact live hook status pill above the dock when activeHookLabel is reported
3. Added a compact 'Bucket' pill in the floating dock (both combined dock and standalone) while Plan Mode is ON and a Bucket List exists, auto-greyed-out items already sent to build (labeled 'Sent', detected both when tapped and from prior build messages in chat), and fixed /plan typed without a space (e.g. /planmake ...)
4. Connected Settings → Extensions → Antigravity MCP to live subscribeToMcpServerStates streaming and added an OAuth dialog (Connect / Disconnect) on remote servers
5. Added Antigravity Pin sync, Star/Unstar, and an Edit tags dialog in the chat drawer menu
6. Added Remote Control status/Start/Stop and Clean hidden chats (Preview dry-run + confirmed Clean via v1.6.7 agy conversations clean --hidden) under Settings → Agents → Antigravity → Account & CLI, plus Plan & Write Mode re-sync under Commands & Permissions
