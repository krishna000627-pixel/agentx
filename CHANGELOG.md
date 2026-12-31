# AgentX changelog

Concise summary of the current AgentX release per channel. Full history stays on [GitHub Releases](https://github.com/krishna000627-pixel/agentx/releases).

## 3.0.0-beta.53 (beta) · 2026-12-31

1. Added on-screen toast notices when toggling Plan Mode ON ('Plan Mode ON · Read-only') and back to Write Mode ('Write Mode ON · Edits & commands re-enabled')
2. Added a one-shot hidden AI note when switching from Plan Mode back to Write Mode so the AI knows write, edit, create, delete, and command tools are turned back on

## 3.0.0-beta.52 (beta) · 2026-12-31

1. Fixed Android 15 Vulkan RenderThread crash (WebViewFunctor::drawVk SIGTRAP) when benzene rings/SMILES molecules appear by rendering SMILES WebViews on a software layer with a 2px height-change guard
2. Fixed black/missing glass blur near mini-apps and molecules by skipping native slot blocking for software-layered SMILES and keeping real blurred backdrop drawing enabled in ChatBackdrop
3. Fixed Plan Mode ↔ Default/Write switches requiring a model change first by explicitly sending empty permission_config grants and re-enabled tool configs when leaving Plan Mode, plus clearing stale blocked steps immediately on toggle
4. Hidden the Mode (Plan/Default) and Permissions switchers inside UI Playground chats, showing 'UI Playground' as the status label
5. Added strict per-message hidden read-only notes while Plan Mode is ON and tightened the UI Playground zero-tools note so the AI doesn't attempt forbidden tool calls

## 3.0.0-beta.51 (beta) · 2026-12-31

1. Trimmed version.json beta.changelog from 145 stacked old entries down to only the current release's own changes
2. Updated GenerateChangelogTask to deduplicate What's new entries oldest → newest across git history, strip carried-over duplicates, and skip legacy AntiGem entries (code < 180)
3. Updated AppUpdateDialog to filter out changelog lines already present in your installed version's history so the update popup only shows what's new
4. Added automatic changelog deduplication against prior releases in release_version.py, changelog_history.py, and publish_updates.py so GitHub release notes and published.json never repeat old changes
