# AgentX changelog

Concise summary of the current AgentX release per channel. Full history stays on [GitHub Releases](https://github.com/krishna000627-pixel/agentx/releases).

## 3.0.0-beta.44 (beta) · 2026-12-31

1. Upgraded the Live runner phases slide-up sheet to an in-window real-blur frosted glass sheet inside ChatScreen (matching the exact uiGlassPanel blur and specular rim of the Floating Live Plan card instead of ModalBottomSheet's unblurred dialog window)
2. Moved the Close / Cancel run / Re-run failed button row cleanly to the end of the scrollable steps list so it only shows at the bottom
3. Added an interactive local-only UI Sandbox (open anytime via agentx://sandbox) to preview mock CI states (Starting / Queued / Running / Passed / Failed with sample Failure log + Copy / Inactive / Cancelled), Live Plan states, and intent links with zero GitHub calls
4. Matched the Live runner phases sheet glass opacity and base color directly to the Live Plan pill (AppColors.card at 0.92f) and hid the plan pill, task ball, and jump button while the sheet is open
