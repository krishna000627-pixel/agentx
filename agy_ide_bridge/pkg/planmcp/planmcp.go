// Package planmcp is AgentX's own live-plan tool, served over MCP stdio by this same bridge binary
// (`agy_ide_bridge agentx-plan-mcp`). Claude Code and OpenCode get it as the "agentx_plan" MCP server
// (one update_plan tool), the way Antigravity gets update_steps natively.
//
// Why a tool instead of the ```plan text block: a text block is the end of a reply, so a model that
// updates its plan in text stops there and the user must say "continue". A tool call returns a result
// and the same turn carries on with the next step. The tool is deliberately stateless — it only
// validates and acknowledges — because both CLIs stream every tool call (name + input) to the bridge,
// which is where the steps are read for the app's live plan pill and attention feed.
package planmcp

import (
	"bufio"
	"encoding/json"
	"fmt"
	"io"
	"os"
	"strings"
)

// ServerName is the MCP server's name in both CLIs' configs. Claude Code calls the tool
// mcp__agentx_plan__update_plan; OpenCode calls it agentx_plan_update_plan.
const ServerName = "agentx_plan"

// ToolName is the one tool this server offers.
const ToolName = "update_plan"

// Command is how a CLI starts this server: this bridge binary re-executes itself.
const subcommand = "agentx-plan-mcp"

// ExePath is this binary's path as the CLIs should spawn it.
func ExePath() string {
	exe, err := os.Executable()
	if err != nil || exe == "" {
		return "agy_ide_bridge"
	}
	return exe
}

// ClaudeEntry is this server's entry in a Claude Code --mcp-config file's "mcpServers" map.
func ClaudeEntry() map[string]interface{} {
	return map[string]interface{}{
		"type":    "stdio",
		"command": ExePath(),
		"args":    []string{subcommand},
	}
}

// OpenCodeEntry is this server's entry in OpenCode's "mcp" servers map (its "local" server form).
func OpenCodeEntry() json.RawMessage {
	raw, _ := json.Marshal(map[string]interface{}{
		"type":    "local",
		"command": []string{ExePath(), subcommand},
	})
	return raw
}

var toolSchema = map[string]interface{}{
	"type": "object",
	"properties": map[string]interface{}{
		"title": map[string]interface{}{
			"type":        "string",
			"description": "Short title of the whole task/plan.",
		},
		"steps": map[string]interface{}{
			"type":        "array",
			"description": "The full step list, every time (not just the change).",
			"items": map[string]interface{}{
				"type": "object",
				"properties": map[string]interface{}{
					"title": map[string]interface{}{
						"type":        "string",
						"description": "What this step does, in a few words.",
					},
					"status": map[string]interface{}{
						"type":        "string",
						"enum":        []string{"pending", "in_progress", "done", "skipped", "failed"},
						"description": "pending = not started, in_progress = the step being worked on now, done = finished.",
					},
				},
				"required": []string{"title", "status"},
			},
		},
	},
	"required": []string{"steps"},
}

const toolDescription = "Update the live task plan shown to the user (title + steps with statuses). " +
	"Call this BEFORE starting a multi-step task with the full plan (first step in_progress), and again after each step finishes: " +
	"mark it done, mark the next step in_progress. Pass the FULL step list every time. " +
	"Updating the plan does not end your reply: after calling it, keep working on the in-progress step in this same turn. " +
	"Never stop after a plan update alone."

// Main runs the MCP stdio server until stdin closes and returns the exit code.
func Main(args []string, stdin io.Reader, stdout, stderr io.Writer) int {
	_ = args
	sc := bufio.NewScanner(stdin)
	sc.Buffer(make([]byte, 64*1024), 8*1024*1024)
	out := bufio.NewWriter(stdout)
	defer out.Flush()
	for sc.Scan() {
		line := strings.TrimSpace(sc.Text())
		if line == "" {
			continue
		}
		if resp, ok := handle(line); ok {
			data, err := json.Marshal(resp)
			if err != nil {
				continue
			}
			out.Write(data)
			out.WriteByte('\n')
			out.Flush()
		}
	}
	return 0
}

type rpcRequest struct {
	ID     json.RawMessage `json:"id"`
	Method string          `json:"method"`
	Params json.RawMessage `json:"params"`
}

func handle(line string) (map[string]interface{}, bool) {
	var req rpcRequest
	if json.Unmarshal([]byte(line), &req) != nil || req.Method == "" {
		return nil, false
	}
	isNotification := len(req.ID) == 0
	result, rpcErr, handled := dispatch(req)
	if !handled || isNotification {
		return nil, false
	}
	resp := map[string]interface{}{"jsonrpc": "2.0", "id": json.RawMessage(req.ID)}
	if rpcErr != nil {
		resp["error"] = rpcErr
	} else {
		resp["result"] = result
	}
	return resp, true
}

func dispatch(req rpcRequest) (interface{}, map[string]interface{}, bool) {
	switch req.Method {
	case "initialize":
		return map[string]interface{}{
			"protocolVersion": clientVersion(req.Params),
			"capabilities":    map[string]interface{}{"tools": map[string]interface{}{}},
			"serverInfo":      map[string]interface{}{"name": ServerName, "version": "1.0.0"},
			"instructions":    "Use update_plan to keep the user-visible task plan current. It never ends your turn; keep working after calling it.",
		}, nil, true
	case "ping":
		return map[string]interface{}{}, nil, true
	case "tools/list":
		return map[string]interface{}{
			"tools": []map[string]interface{}{{
				"name":        ToolName,
				"description": toolDescription,
				"inputSchema": toolSchema,
			}},
		}, nil, true
	case "tools/call":
		return callTool(req.Params)
	default:
		return nil, map[string]interface{}{"code": -32601, "message": "method not found: " + req.Method}, true
	}
}

func clientVersion(params json.RawMessage) string {
	var p struct {
		ProtocolVersion string `json:"protocolVersion"`
	}
	_ = json.Unmarshal(params, &p)
	if v := strings.TrimSpace(p.ProtocolVersion); v != "" {
		return v
	}
	return "2024-11-05"
}

func callTool(params json.RawMessage) (interface{}, map[string]interface{}, bool) {
	var p struct {
		Name      string          `json:"name"`
		Arguments json.RawMessage `json:"arguments"`
	}
	if json.Unmarshal(params, &p) != nil {
		return toolError("could not read the tool call; send update_plan with steps: [{title, status}]."), nil, true
	}
	if p.Name != ToolName {
		return nil, map[string]interface{}{"code": -32602, "message": "unknown tool: " + p.Name}, true
	}
	var args struct {
		Title string `json:"title"`
		Steps []struct {
			Title  string `json:"title"`
			Status string `json:"status"`
		} `json:"steps"`
	}
	if json.Unmarshal(p.Arguments, &args) != nil || len(args.Steps) == 0 {
		return toolError("update_plan needs a non-empty steps list: [{title: \"...\", status: \"pending|in_progress|done\"}, ...]."), nil, true
	}
	done := 0
	now := ""
	for _, s := range args.Steps {
		if strings.TrimSpace(s.Title) == "" {
			return toolError("every step needs a title; resend the full plan with update_plan."), nil, true
		}
		switch strings.ToLower(strings.TrimSpace(s.Status)) {
		case "done", "completed", "complete":
			done++
		case "in_progress", "in progress", "active", "running":
			if now == "" {
				now = s.Title
			}
		}
	}
	text := fmt.Sprintf("Plan updated: %d of %d step(s) done.", done, len(args.Steps))
	if now != "" {
		text += " Now working on: " + now + "."
	}
	text += " Continue with the work in this same reply — just updating the plan is not a stopping point."
	return map[string]interface{}{
		"content": []map[string]interface{}{{"type": "text", "text": text}},
	}, nil, true
}

func toolError(text string) interface{} {
	return map[string]interface{}{
		"content": []map[string]interface{}{{"type": "text", "text": text}},
		"isError": true,
	}
}
