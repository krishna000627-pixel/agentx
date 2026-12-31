# AgentX changelog

Concise summary of the current AgentX release per channel. Full history stays on [GitHub Releases](https://github.com/krishna000627-pixel/agentx/releases).

## 3.0.0-beta.54 (beta) · 2026-12-31

1. Fixed nested \ce{...} / \pu{...} inside reaction arrow labels (e.g. ->[anhyd. \ce{AlCl3}], ->[conc. \ce{H2SO4}]) in ChemNotation.kt so display chemical equations render natively instead of falling back to raw clipped text
2. Fixed tall/squished benzene and toluene rings on SmilesDrawer molecules by clearing SmilesDrawer's inline style.width/style.height, enforcing preserveAspectRatio="xMidYMid meet", and applying matching attributes and CSS sizes
