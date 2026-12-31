# AgentX changelog

Concise summary of the current AgentX release per channel. Full history stays on [GitHub Releases](https://github.com/krishna000627-pixel/agentx/releases).

## 3.0.0-beta.57 (beta) · 2027-01-01

1. Added shared Bucket List for Plan Mode across Antigravity and OpenCode: plans save into a compact 'Bucket List' box that opens a native interactive checklist sheet with grouped Select all/Clear toggles and 'Start building (N)' to switch back to Write/Build mode and build only checked items
2. Made /plan automatically turn Plan Mode ON (read-only lock in Antigravity, built-in plan agent in OpenCode), added a /bucket shortcut to reopen the sheet, and added AI 'Switch to Plan Mode?' suggestion cards
3. Added a safe Bucket List Preview inside UI Playground's offline preview sheet and ```agentx-mock-bucket AI mock support (controlled by the existing aiMockBlocks toggle)
4. Added /btw read-only side-question bottom sheet for Antigravity and a 'Send all' button on queued Antigravity messages when multiple messages are waiting (SendAllQueuedMessages)
5. Added Antigravity service-layer support for GetTrajectoryFileDiffs, MCP OAuth (CompleteMcpOAuth / DisconnectMcpOAuth), live SubscribeToMcpServerStates, pinned/starred/tags annotations, forkConversationAtStep, rewindToStep, activeHookLabel, Remote Control (GetRemoteControlInfo + CLI), and v1.6.7 hidden conversation cleanup
