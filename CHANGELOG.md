# AgentX changelog

Concise summary of the current AgentX release per channel. Full history stays on [GitHub Releases](https://github.com/krishna000627-pixel/agentx/releases).

## 3.0.0-beta.72 (beta) · 2027-01-02

1. Fixed SwarKatha crash after restoring a backup (ClassCastException: Integer cannot be cast to Float) by always saving float settings such as global_speed, script_font_size_sp, reader settings, and voice rate/pitch as Float
2. Added safe auto-repair when reading SwarKatha preferences so already-restored backups recover automatically on launch without clearing app data or losing voice presets
