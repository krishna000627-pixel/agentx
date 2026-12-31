# AgentX changelog

Concise summary of the current AgentX release per channel. Full history stays on [GitHub Releases](https://github.com/krishna000627-pixel/agentx/releases).

## 3.0.0-beta.55 (beta) · 2026-12-31

1. Always send explicit custom_agent_spec and permission_config on local startCascade calls (including Default/Write mode) so new and restarted cascades explicitly start with clear deny rules and the user's auto-execution policy
2. Fixed 'Send now' on queued messages to also force CASCADE_COMMANDS_AUTO_EXECUTION_OFF while Plan Mode is ON
3. Persisted Plan -> Write re-sync tracking across restarts, kept the one-shot 'WRITE MODE RE-ENABLED' hidden AI note until a prompt actually succeeds, and added a one-time toast warning if the server restarts in Write Mode after Plan Mode was used in that chat
