# AgentX changelog

Concise summary of the current AgentX release per channel. Full history stays on [GitHub Releases](https://github.com/krishna000627-pixel/agentx/releases).

## 3.0.0-beta.64 (beta) · 2027-01-01

1. Added SwarKatha as a built-in native Kotlin Android Tool (AppViewMode.SWARKATHA) — keeps Swar Katha's exact multi-voice TTS engine (Narrator/Male/Female, 'Test 3'), BGM moods, SoundPool SFX cues, chapter ZIP/JSON import, glossary, backup/restore, and lock-screen notification panel controls while restyled to AgentX's Material 3 / Eta theme
2. Added a lightweight native Kotlin Gallery tool (AppViewMode.GALLERY) optimized for low-RAM devices (Moto G35 4 GB): album filter chips, downsampled Coil thumbnails, swipeable pinch-to-zoom viewer, Share, and one-tap Attach to chat
3. Mutual keep-alive & split screen: added explicit android:resizeableActivity="true" on MainActivity; switching between Chat, SwarKatha, and Gallery keeps Chat streams/drafts alive and SwarKatha's audio running in the background (with lazy UI mounting for low RAM)
4. Redesigned Mission Hall with a Dribbble-inspired Dark Bento & Liquid Glass UI: ambient radial glow, 2-column Bento hero grid (glowing progress ring, streak, Level/XP, freezes/badges), 7-day heatmap strip, glowing Surprise spotlight, 20 dp glass mission cards, floating frosted bottom pill tabs, visual Work -> Reward connector on Detail, and 5 Unlockable Badges
5. Restored & polished chat tray glass: translucent frosted glass with vertical light rim on the slide-out history tray when Glass effects are enabled, crisp fallback glass rim on the composer tray and floating dock pills, and !showMissionHall in ChatWindow pageVisible
