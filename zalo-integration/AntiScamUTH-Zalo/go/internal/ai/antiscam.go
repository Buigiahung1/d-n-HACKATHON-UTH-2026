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

func LocalAntiScamBot(bot store.Row) bool {
	value := jsonx.AsString(bot["antiscam_enabled"])
	return jsonx.AsString(bot["platform"]) == "zalo" && (value == "1" || value == "true")
}

func LocalAntiScamChat(bot, conversation store.Row) bool {
	id := jsonx.AsString(bot["id"])
	return LocalAntiScamBot(bot) && id != "" &&
		jsonx.AsString(conversation["bot_id"]) == id &&
		jsonx.AsString(conversation["platform"]) == "zalo" &&
		jsonx.AsString(conversation["thread_type"]) != "group"
}

// Saved bot settings take precedence over the local demo launcher.
func (b *Brain) antiScamSelected(bot store.Row) bool {
	if value := bot["antiscam_enabled"]; value != nil {
		return jsonx.AsString(value) == "1"
	}
	botID := jsonx.AsString(bot["id"])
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
	engine := "antiscam-v4.1"
	if jsonx.AsString(msg["content_type"]) == "text" && strings.TrimSpace(jsonx.AsString(msg["body"])) != "" {
		py := os.Getenv("ANTISCAM_PYTHON")
		if py == "" {
			py = "python"
		}
		ctx, cancel := context.WithTimeout(ctx, 30*time.Second)
		defer cancel()
		cmd := exec.CommandContext(ctx, py, filepath.Join(b.Root, "antiscam", "check.py"))
		raw, err := json.Marshal(map[string]string{"text": jsonx.AsString(msg["body"])})
		if err != nil {
			return nil, err
		}
		cmd.Stdin = bytes.NewReader(raw)
		result, err := cmd.Output()
		if err != nil {
			return nil, fmt.Errorf("AntiScam: không chạy được mô hình cục bộ; kiểm tra ANTISCAM_PYTHON và dữ liệu mô hình")
		}
		var scored struct{ Reply, Engine string }
		if json.Unmarshal(result, &scored) != nil || strings.TrimSpace(scored.Reply) == "" {
			return nil, fmt.Errorf("AntiScam: phản hồi mô hình không hợp lệ")
		}
		reply = scored.Reply
		if scored.Engine == "zalo-chat-char-lr-v2" {
			engine = scored.Engine
		}
	}
	return &ReplyResult{OK: true, Status: 200, Provider: engine, Result: map[string]any{
		"replies": []any{map[string]any{"body": reply, "content_type": "text"}},
		"state":   "replied", "language": "Vietnamese", "provider": engine,
	}}, nil
}
