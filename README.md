# AgentX

A standalone AI coding workspace for Android (`dev.agentx`). Run Antigravity, Claude Code, OpenCode, Codex, DeepSeek Harness, and local models alongside a built-in Linux terminal, file explorer, browser, and live command inspector.

## Download

Get the latest signed release APK (`arm64-v8a`) from [GitHub Releases](https://github.com/krishna000627-pixel/agentx/releases).

## Key Features

- **Multi-agent chat** — Antigravity, Claude Code, OpenCode, Codex, DeepSeek Harness, and local models in one native Material 3 / Eta interface.
- **Live command & timer circle** — floating badge in chat shows active command counts, live schedule countdown seconds, or both together. Tap any running command to jump straight to a live Terminal tab (`tail -n 200 -f` on its output log, reusing existing tabs) or inspect buffered `stdout`/`stderr`.
- **AI-only Inline Plan Cards** — fenced ```` ```plan ```` Markdown blocks render as read-only checklist cards controlled solely by the AI (`[ ]` pending, `[/]` in progress, `[x]` done). AgentX automatically keeps only the latest card per title and shows a compact progress chip until all steps finish.
- **Native Antigravity Plan Mode** — switch between `Default` and `Plan` right from the chat controls while keeping voice calling working.
- **AgentX Modes** — choose between `Builder`, `Deep Plan`, `Unkillable`, `Beginner`, and `Focus` in **Settings → Agents → AgentX mode**.
- **Built-in Linux environment** — Termux-based shell, SSH/server connections, Git integration, and file browser with automatic legacy path remapping.
- **Background reliability** — CPU + Wi-Fi WakeLocks, ongoing notification with live task count and next wakeup countdown, and WorkManager daily rotating backups.
- **Floating Pet & MCP tools** — customizable floating pet companion with `pet_mcp` (including `pet_whip`).
- **Self-updating** — checks and installs signed updates directly from `krishna000627-pixel/agentx`.

## Package & Ports

- **Package ID:** `dev.agentx` (10 ASCII characters for Termux relocation)
- **Local ports:** `1240` / `1241` / `8769`

## Building

Signed release APKs are built automatically on push to `main` via GitHub Actions (`.github/workflows/release.yml`) using repository release secrets:

- `RELEASE_KEYSTORE_BASE64`
- `RELEASE_KEYSTORE_PASSWORD`
- `RELEASE_KEY_ALIAS`
- `RELEASE_KEY_PASSWORD`

Output: `AgentX-v<version>.apk` (minified `arm64-v8a` release APK).

## Migrating Existing Data

AgentX runs standalone (`~/.agentx`, `~/.agentx_bridge`, `Download/AgentX`). One-time compatibility helpers remain in place solely to remap legacy paths and read older backed-up chat/memory tags during transfer.

## License

GNU General Public License v3.0 — see [LICENSE](LICENSE).
