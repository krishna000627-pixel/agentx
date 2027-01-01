package dev.agentx

/**
 * Top-level window pane destinations.
 *
 * Persisted state and deep links MUST serialize [name] strings only — never [ordinal].
 * Desktop permanently excludes [BROWSER] (external browser extension only).
 */
enum class AppViewMode {
    CHAT,
    IDE,
    TERMINAL,
    BROWSER,
    NOTES,
    FILES,
    /** The Run screen: a folder's commands and their live output (runs keep going on other screens) */
    RUN,
    /** Private Space: passwords, API keys, 2FA and private notes, encrypted; composed only while shown */
    PRIVATE_SPACE,
    /** The Network Interceptor: capture apps' traffic, inspect, edit and resend (kept once opened, like Run) */
    NETWORK,
    /** Tasks: live background tasks, wakeup timers, runs, and terminal sessions */
    TEAMS,
    /** Built-in Hindi multi-voice offline audiobook player (Android-only; stays alive in background) */
    SWARKATHA,
    /** Lightweight low-RAM photo & screenshot browser for reading assignment images (Android-only) */
    GALLERY,
}
