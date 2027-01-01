# AgentX changelog

Concise summary of the current AgentX release per channel. Full history stays on [GitHub Releases](https://github.com/krishna000627-pixel/agentx/releases).

## 3.0.0-beta.61 (beta) · 2027-01-01

1. Unified Bucket List per chat (hiding older inline boxes except the latest), fixed 0-of-N unchecked bug when new items arrive via known_ids, polished the sheet header with a master Select all / Clear all toggle, and mounted PlanBucketSheet at ChatScreen level so the floating Bucket pill always opens
2. Hid all floating pills and dock items (Bucket, Plan, CI, Task, fake command circle) whenever a file is attached or the keyboard is open, bringing them back automatically afterward
3. Separated Ideas (```agentx-ideas / lightbulb icon / 'Use selected (N)') from Bucket List (concrete /plan build checklist) and updated the 'Brainstorm ideas' starter chip to emit Ideas
4. Fixed /btw side questions: passes open-chat context & running status, strips <!-- tool_call:N --> markers and renders full Markdown, stops the progress bar on IDLE as well as fully_idle, and suppresses 'Finished in 2s' notifications via AttentionHub.suppress
5. Defaulted new Antigravity and OpenCode chats to the Master folder ($HOME/projects) instead of /projects/agentx, and updated <agentx-expansion> so the first reply asks whether to create or pick a project folder as primary
6. Added fake Termux command circle toggle (```agentx-mock-cmd) and Ideas/Bucket/Plan/Enter Plan Mode//btw previews to UI Playground, started Changelog/About history from v3.0.0-beta.10 (code 181), and expanded sandboxSummary() so UI Playground sees all AgentX releases
