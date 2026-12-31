# AgentX changelog

Concise summary of the current AgentX release per channel. Full history stays on [GitHub Releases](https://github.com/krishna000627-pixel/agentx/releases).

## 3.0.0-beta.45 (beta)

1. Added **Glass surfaces** toggles in **Settings → Appearance → Glass & motion** (Live Plan, CI Tracker, Changes diff, Chat title chips, Edited/Created badges)
2. Added frosted glass styling to **Chat title chips** and **Edited/Created** file rows
3. Added a real-blur **Changes** diff pill and slide-up sheet at the end of replies with colored `+`/`−` diffs, `new` badge, and scroll-end **Close**
4. Kept actively running CI builds visible in a slim floating chip while new messages/replies stream (seals once completed)
5. Grounded the **chat input box** with cleaner frosted readability over wallpapers
6. Added a dedicated **UI Sandbox** Settings page (**Settings → Appearance → UI Sandbox**), pinned shortcut at the top of **Today** in the drawer, and AI-authored ```` ```agentx-mock-ci ```` / ```` ```agentx-mock-diff ```` previews

## 3.0.0-beta.44 (beta) · 2026-12-31

1. Upgraded the Live runner phases slide-up sheet to an in-window real-blur frosted glass sheet inside ChatScreen (matching the exact uiGlassPanel blur and specular rim of the Floating Live Plan card instead of ModalBottomSheet's unblurred dialog window)
2. Moved the Close / Cancel run / Re-run failed button row cleanly to the end of the scrollable steps list so it only shows at the bottom
3. Added an interactive local-only UI Sandbox (open anytime via agentx://sandbox) to preview mock CI states (Starting / Queued / Running / Passed / Failed with sample Failure log + Copy / Inactive / Cancelled), Live Plan states, and intent links with zero GitHub calls
4. Matched the Live runner phases sheet glass opacity and base color directly to the Live Plan pill (AppColors.card at 0.92f) and hid the plan pill, task ball, and jump button while the sheet is open
