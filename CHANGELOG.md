# AgentX changelog

Concise summary of the current AgentX release per channel. Full history stays on [GitHub Releases](https://github.com/krishna000627-pixel/agentx/releases).

## 3.0.0-beta.67 (beta) · 2027-01-01

1. Fixed Gallery 90° photo rotation clipping: measures each photo's real aspect ratio inside BoxWithConstraints and smoothly animates the exact fit scale so tall screenshots and wide landscape photos fit cleanly with zero cropping at 0°/90°/180°/270°
2. Fixed SwarKatha Player button contrast: switched the Play/Pause button (and any matching primary controls) from hardcoded white-on-accent to MaterialTheme.colorScheme.primary / onPrimary so the icon is sharp across every theme
