# AgentX changelog

Concise summary of the current AgentX release per channel. Full history stays on [GitHub Releases](https://github.com/krishna000627-pixel/agentx/releases).

## 3.0.0-beta.63 (beta) · 2027-01-01

1. Redesigned Mission Hall as full-screen pages (replacing the swipe-up sheet) with a dedicated Mission Detail page and clean Android Back flow (Detail → Hall → Chat)
2. Switched to native AgentX grouped cards (surfaceContainer / #1B1B1B on pure black, 16 dp corners, 0.5 dp hairlines, plain outline icons, 2-line rows), a single Daily · Active · Rewards tab bar, an animated circular daily progress ring with 7-day consistency dots, and a floating 'Reward ready · Claim' bar
3. Separated Work from Rewards (Locked → Ready to claim → Claimed): every mission now pairs a concrete build/action goal with a genuinely different reward (Launch Playbook, MVP Blueprint, Script Pack, bonus XP, streak freeze refill, or hidden feature unlock), plus cleaner everyday wording ('Start', 'Claim', 'Use reward')
4. Expanded the daily board to 10 core missions + 2 optional Surprise wildcard missions (12 total), added a 'Surprise me' picker and 'New surprise pitch' generator, a saved 'Show Surprise missions' toggle inside the top-bar menu, and an unlocked-feature On/Off toggle registry
5. Added automatic work detection: links each accepted mission to its chat ID and marks matching active missions Ready to claim on green CI builds, sent Bucket List batches, finished live plan checklists, or newly created/updated folders in $HOME/projects
