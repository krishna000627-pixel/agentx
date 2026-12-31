# AgentX changelog

Concise summary of the current AgentX release per channel. Full history stays on [GitHub Releases](https://github.com/krishna000627-pixel/agentx/releases).

## 3.0.0-beta.49 (beta) · 2026-12-31

1. Fixed UI Playground showing as a duplicate regular chat row in Today by hiding it from the normal chat list and highlighting the pinned UI Playground row at the top of the drawer when active
2. Locked the UI Playground chat title to 'UI Playground' across daemon summary sync, cloud sync, renames, cascade creation, and ChatAutoTitle, and removed the agentx-title hint from its hidden note
3. Added verified pinned jsDelivr CDN fallback (strictly host-scoped to cdn.jsdelivr.net with zero network when the offline bundle is installed) for SmilesDrawer, function-plot, JSXGraph, and Matter.js, and unlocked their Settings toggles online
4. Updated the SMILES preview sample to a benzene ring (c1ccccc1), fixed Mermaid's offline bundle check, added sha256sum fallback to build_render_bundle.sh, and updated BUNDLE_SHA256 to match the published render-v1 GitHub release (fixing HTTP 404)
