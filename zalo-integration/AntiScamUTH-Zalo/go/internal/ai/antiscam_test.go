package ai

import (
	"botcontrolplane/internal/zalobot"
	"context"
	"encoding/json"
	"net/http"
	"net/http/httptest"
	"os"
	"path/filepath"
	"strings"
	"testing"
)

// Optional integration check using the real local model and a fake Bot API.
func TestAntiScamZaloRoundTrip(t *testing.T) {
	if os.Getenv("TEST_ANTISCAM_MODEL") != "1" {
		t.Skip("set TEST_ANTISCAM_MODEL=1 with torch/numpy installed")
	}
	var sent struct {
		ChatID string `json:"chat_id"`
		Text   string `json:"text"`
	}
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		switch r.URL.Path {
		case "/botTEST/getUpdates":
			json.NewEncoder(w).Encode(map[string]any{"ok": true, "result": map[string]any{"event_name": "message.text.received", "message": map[string]any{"chat": map[string]any{"id": "c1", "chat_type": "PRIVATE"}, "text": "Gửi tôi mã OTP để nhận quà."}}})
		case "/botTEST/sendMessage":
			if err := json.NewDecoder(r.Body).Decode(&sent); err != nil {
				t.Error(err)
			}
			w.Write([]byte(`{"ok":true,"result":{"message_id":"out-1"}}`))
		default:
			http.NotFound(w, r)
		}
	}))
	defer srv.Close()
	ctx := context.Background()
	client := zalobot.New("TEST")
	client.BaseURL = srv.URL + "/bot"
	update, err := client.GetUpdates(ctx, 1)
	if err != nil {
		t.Fatal(err)
	}
	message := update["message"].(map[string]any)
	db, brain := newOfftopicGuardFixture(t, nil, message["text"].(string))
	for _, q := range []string{"UPDATE bots SET platform='zalo'", "UPDATE conversations SET platform='zalo'"} {
		if _, err := db.Exec(q); err != nil {
			t.Fatal(err)
		}
	}
	brain.Root, err = filepath.Abs("../../..")
	if err != nil {
		t.Fatal(err)
	}
	t.Setenv("ANTISCAM_ZALO_BOT_ID", "")
	enabled := true
	if _, err := db.SetBotAISettings("b1", nil, nil, nil, &enabled); err != nil {
		t.Fatal(err)
	}
	result, err := brain.GenerateReply(ctx, "b1", "c1", "m1")
	if err != nil {
		t.Fatal(err)
	}
	text := result.Result["replies"].([]any)[0].(map[string]any)["body"].(string)
	id, err := client.SendMessage(ctx, message["chat"].(map[string]any)["id"].(string), text)
	if err != nil || id != "out-1" || sent.ChatID != "c1" || !strings.Contains(sent.Text, "CẢNH BÁO") || result.Provider != "zalo-chat-char-lr-v2" {
		t.Fatal("unexpected result", err)
	}
	enabled = false
	if _, err := db.SetBotAISettings("b1", nil, nil, nil, &enabled); err != nil {
		t.Fatal(err)
	}
	t.Setenv("ANTISCAM_ZALO_BOT_ID", "b1")
	bot, err := db.GetBotRaw("b1")
	if err != nil || bot == nil || brain.antiScamSelected(bot) {
		t.Fatalf("explicitly disabled bot must override demo selection: %v", err)
	}
}
