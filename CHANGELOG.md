# AgentX changelog

Concise summary of the current AgentX release per channel. Full history stays on [GitHub Releases](https://github.com/krishna000627-pixel/agentx/releases).

## 3.0.0-beta.46 (beta) · 2026-12-31

1. Fixed the 'lstat ... No such file or directory' Open file error and inflated file/+/− counts in the Changes pill/sheet by using ToolCall.filePath (strict absolute paths only) and exact edit tool matching with unified diff parsing
2. Redesigned the Changes slide-up sheet to match Review Changes: top summary bar (N files changed +X −Y), file cards with MODIFIED/NEW badges and middle-truncated paths, and a line-numbered unified diff viewer with green/red row highlights and @@ hunk strips inside real-blur frosted glass
3. Moved the Edited & created badge glass toggle in AgentToolCallCard from the collapsed work summary row onto the expanded output/diff container box so collapsed rows stay flat and clean
4. Polished ChatTitleChip with a circular accent icon badge, subtle rim border, and cleaner 'Title' event chip typography
5. Made UI Sandbox open its own real AI-powered 'UI Sandbox' conversation (drawer shortcut, Settings → Appearance → UI Sandbox → Open UI Sandbox, or agentx://sandbox) while keeping the Offline preview sheet as a secondary button in Settings

## 3.0.0-beta.45 (beta) · 2026-12-31

1. Added Glass surfaces toggles in Settings → Appearance → Glass & motion (independent real-blur glass switches for Live Plan, CI Tracker, Changes diff, Chat title chips, and Edited/Created badges)
2. Added frosted glass look to Chat title change chips and Edited/Created file tool rows
3. Added a real-blur Changes diff pill and in-window frosted-glass slide-up sheet at the end of replies that edited/created files (expandable colored +/− diffs, new badge, Open file link, and scroll-end Close)
4. Kept actively running CI builds visible in a slim floating frosted-glass chip even when sending a new message or while the AI starts replying (clears once finished and stays sealed to its reply)
