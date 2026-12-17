package ai

import (
	"bytes"
	"context"
	"encoding/json"
	"fmt"
	"os"
	"os/exec"
	"path/filepath"
	"strings"
	"time"

	"botcontrolplane/internal/jsonx"
	"botcontrolplane/internal/store"
)

// The local demo launcher atomically writes one selected ID after bot creation.
func (b *Brain) antiScamSelected(botID string) bool {
	if botID == "" {
		return false
	}
	if id := strings.TrimSpace(os.Getenv("ANTISCAM_ZALO_BOT_ID")); id != "" {
		return id == botID
	}
	raw, err := os.ReadFile(filepath.Join(b.Root, "antiscam", "local-bot.txt"))
	return err == nil && strings.TrimSpace(string(raw)) == botID
}

// Each forwarded sample is its own case. The submitting contact may forward
// messages from unrelated senders, so their previous samples are not context.
func (b *Brain) antiScamReply(ctx context.Context, conversationID, messageID string) (*ReplyResult, error) {
	msg, err := b.DB.GetMessageRaw(messageID)
	if err != nil {
		return nil, err
	}
	if msg == nil || jsonx.AsString(msg["conversation_id"]) != conversationID ||
		jsonx.AsString(msg["direction"]) != "inbound" {
		return nil, fmt.Errorf("AntiScam: tin đến không hợp lệ")
	}
	reply := "Hãy sao chép phần văn bản đáng ngờ và gửi một tin riêng cho bot."
	if jsonx.AsString(msg["content_type"]) == "text" && strings.TrimSpace(jsonx.AsString(msg["body"])) != "" {
		py := os.Getenv("ANTISCAM_PYTHON")
		if py == "" {
			py = "python"
		}
		ctx, cancel := context.WithTimeout(ctx, 30*time.Second)
		defer cancel()
		cmd := exec.CommandContext(ctx, py, filepath.Join(b.Root, "antiscam", "check.py"))
		if store.CompetitionMode() {
			root := filepath.Clean(filepath.Join(b.Root, "..", ".."))
			if os.Getenv("ANTISCAM_PYTHON") == "" {
				py = filepath.Join(root, ".venv", "Scripts", "python.exe")
			}
			cmd = exec.CommandContext(ctx, py, "-m", "api.local_reply")
			cmd.Dir = root
		}
		raw, err := json.Marshal(map[string]string{"text": jsonx.AsString(msg["body"])})
		if err != nil {
			return nil, err
		}
		cmd.Stdin = bytes.NewReader(raw)
		result, err := cmd.Output()
		if err != nil {
			return nil, fmt.Errorf("AntiScam: không chạy được Python V4.1; kiểm tra ANTISCAM_PYTHON và thư viện")
		}
		var scored struct{ Reply string }
		if json.Unmarshal(result, &scored) != nil || strings.TrimSpace(scored.Reply) == "" {
			return nil, fmt.Errorf("AntiScam: phản hồi mô hình không hợp lệ")
		}
		reply = scored.Reply
	}
	return &ReplyResult{OK: true, Status: 200, Provider: "antiscam-v4.1", Result: map[string]any{
		"replies": []any{map[string]any{"body": reply, "content_type": "text"}},
		"state":   "replied", "language": "Vietnamese", "provider": "antiscam-v4.1",
	}}, nil
}
