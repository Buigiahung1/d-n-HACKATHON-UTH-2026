package webhooks_test

import (
	"crypto/hmac"
	"crypto/sha256"
	"encoding/hex"
	"encoding/json"
	"os"
	"path/filepath"
	"testing"
)

func TestMediaRecoveryRollbackRetryAndDuplicate(t *testing.T) {
	f := newMessengerFixture(t)
	dir := filepath.Join(f.root, "data", "chat_media")
	if err := os.MkdirAll(dir, 0700); err != nil {
		t.Fatal(err)
	}
	target := filepath.Join(dir, "retry.png")
	write := func() {
		if err := os.WriteFile(target, onePixelPNG, 0600); err != nil {
			t.Fatal(err)
		}
	}
	checkSpool := func(want int) {
		entries, err := os.ReadDir(filepath.Join(f.root, "data", "media_spool"))
		if err != nil || len(entries) != want {
			t.Fatalf("spool: got %d, want %d, error %v", len(entries), want, err)
		}
	}
	p := map[string]any{"contact_id": messengerPSID, "platform_message_id": "retry-file", "content_type": "image/png", "media_path": "chat_media/retry.png"}
	raw, err := json.Marshal(p)
	if err != nil {
		t.Fatal(err)
	}
	mac := hmac.New(sha256.New, []byte(messengerSecret))
	mac.Write(raw)
	headers := map[string]string{"X-Hub-Signature-256": "sha256=" + hex.EncodeToString(mac.Sum(nil))}
	write()
	if _, err := f.db.Exec("CREATE TRIGGER test_rollback BEFORE INSERT ON outbox BEGIN SELECT RAISE(ABORT,'fixture'); END"); err != nil {
		t.Fatal(err)
	}
	if _, e := f.service.Handle("messenger", messengerInstance, p, headers, "127.0.0.1:1", raw); e == nil {
		t.Fatal("acknowledged failed write")
	}
	if _, err := os.Stat(target); err != nil {
		t.Fatal("lost original after rollback")
	}
	checkSpool(0)
	if _, err := f.db.Exec("DROP TRIGGER test_rollback"); err != nil {
		t.Fatal(err)
	}
	if r := f.deliver(t, p); r["status"] != "stored" {
		t.Fatal("missing retry")
	}
	checkSpool(1)
	write()
	if r := f.deliver(t, p); r["status"] != "duplicate" {
		t.Fatal("missed duplicate")
	}
	checkSpool(1)
	if _, err := os.Stat(target); !os.IsNotExist(err) {
		t.Fatal("duplicate temporary upload retained")
	}
}
