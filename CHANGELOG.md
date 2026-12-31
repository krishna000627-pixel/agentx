# AgentX changelog

Concise summary of the current AgentX release per channel. Full history stays on [GitHub Releases](https://github.com/krishna000627-pixel/agentx/releases).

## 3.0.0-beta.46 (beta) · 2026-12-31

1. Fixed the 'lstat ... No such file or directory' Open file error and inflated file/+/− counts in the Changes pill/sheet by using ToolCall.filePath (strict absolute paths only) and exact edit tool matching with unified diff parsing
2. Redesigned the Changes slide-up sheet to match Review Changes: top summary bar (N files changed +X −Y), file cards with MODIFIED/NEW badges and middle-truncated paths, and a line-numbered unified diff viewer with green/red row highlights and @@ hunk strips inside real-blur frosted glass
3. Moved the Edited & created badge glass toggle in AgentToolCallCard from the collapsed work summary row onto the expanded output/diff container box so collapsed rows stay flat and clean
4. Polished ChatTitleChip with a circular accent icon badge, subtle rim border, and cleaner 'Title' event chip typography
