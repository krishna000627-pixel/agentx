package claude

// The AgentX live-plan tool for ordinary Claude Code chats (pkg/planmcp): every session spawns with
// this bridge's own update_plan MCP server (--mcp-config, no --strict-mcp-config, so the user's own
// MCP servers still load; a crew setup keeps its own config handling on top). A plan update is then a
// tool call mid-turn — the model keeps working after it instead of ending its reply with a ```plan
// text block. The bridge reads the steps from the tool call in Claude's stream (attention.go).

import (
	"encoding/json"
	"os"
	"path/filepath"

	"agentx-bridge/pkg/planmcp"
)

// planToolName is Claude Code's name for the plan tool (mcp__<server>__<tool>).
const planToolName = "mcp__" + planmcp.ServerName + "__" + planmcp.ToolName

func containsTool(list []string, tool string) bool {
	for _, t := range list {
		if t == tool {
			return true
		}
	}
	return false
}

func (m *Manager) planDir(sessionID string) string {
	return filepath.Join(m.HomeDir, ".agentx_bridge", "plan", "claude", sessionID)
}

// planArgs writes the session's plan-tool MCP config and returns its CLI flag. It returns nil (the
// session simply has no plan tool) when the config cannot be written.
func (m *Manager) planArgs(sessionID string) []string {
	if !sessionIDRe.MatchString(sessionID) {
		return nil
	}
	dir := m.planDir(sessionID)
	if err := os.MkdirAll(dir, 0o700); err != nil {
		return nil
	}
	data, err := json.Marshal(map[string]interface{}{
		"mcpServers": map[string]interface{}{planmcp.ServerName: planmcp.ClaudeEntry()},
	})
	if err != nil {
		return nil
	}
	f := filepath.Join(dir, "mcp.json")
	if err := writeFilePrivate(f, data); err != nil {
		return nil
	}
	return []string{
		"--mcp-config", f,
		// The plan tool only records the user's visible checklist; it must never block on an approval.
		"--allowedTools", planToolName,
	}
}
