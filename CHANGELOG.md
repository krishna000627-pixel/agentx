# AgentX changelog

Concise summary of the current AgentX release per channel. Full history stays on [GitHub Releases](https://github.com/krishna000627-pixel/agentx/releases).

## 3.0.0-beta.51 (beta) · 2026-12-31

1. Trimmed version.json beta.changelog from 145 stacked old entries down to only the current release's own changes
2. Updated GenerateChangelogTask to deduplicate What's new entries oldest → newest across git history, strip carried-over duplicates, and skip legacy AntiGem entries (code < 180)
3. Updated AppUpdateDialog to filter out changelog lines already present in your installed version's history so the update popup only shows what's new
4. Added automatic changelog deduplication against prior releases in release_version.py, changelog_history.py, and publish_updates.py so GitHub release notes and published.json never repeat old changes
