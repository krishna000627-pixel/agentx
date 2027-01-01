# AgentX changelog

Concise summary of the current AgentX release per channel. Full history stays on [GitHub Releases](https://github.com/krishna000627-pixel/agentx/releases).

## 3.0.0-beta.65 (beta) · 2027-01-01

1. Fixed Mission Hall Badges Bento card to open the Rewards tab (where Badges live) instead of Active, and simplified the floating bottom pill tabs to clean label-only 'Daily · Active · Rewards' without count badges
2. Fixed SwarKatha & Gallery previews inside the Pages overview by switching to lazy hasEverOpened state matching Files & Notes, and respected LocalBottomSpace.current so nothing overlaps the bottom navigation bar
3. Matched SwarKatha's visual style to Mission Hall's ambient Dark Bento & Liquid Glass look (soft radial glow backdrop and translucent rimmed glass cards synced to AgentX's live theme)
4. Fixed Gallery photo viewer: added single-tap to smoothly fade top bar and 'Attach to chat' controls in/out, fixed left/right photo swiping by letting single-finger horizontal drags pass through to HorizontalPager at 1x zoom, and replaced hardcoded top padding with statusBarsPadding()
