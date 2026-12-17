package sender

import (
	"path/filepath"
	"testing"
	"time"

	"botcontrolplane/internal/queue"
	"botcontrolplane/internal/store"
)

func newReplyPartGapFixture(t *testing.T, age time.Duration) (*store.DB, *Sender) {
	t.Helper()
	db, err := store.Open(filepath.Join(t.TempDir(), "multi-send-gap.db"))
	if err != nil {
		t.Fatal(err)
	}
	t.Cleanup(func() { _ = db.Close() })
	now := store.Now()
	frozen := `[{"MessageID":"m1","Body":"một","ContentType":"text","DelaySeconds":0,` +
		`"MediaRef":"","MediaPreview":""},{"MessageID":"m2","Body":"hai","ContentType":"text",` +
		`"DelaySeconds":2,"MediaRef":"","MediaPreview":""}]`
	if _, err := db.Exec("INSERT INTO reply_plans (plan_id, bot_id, conversation_id, source_generation, "+
		"plan_kind, consumed_ids_json, frozen_parts_json, config_revision, plan_hash, created_at_ms) "+
		"VALUES ('pl1', 'b1', 'c1', 1, 'reply', '[]', ?, '', 'hash', ?)", frozen, time.Now().UnixMilli()); err != nil {
		t.Fatal(err)
	}
	finishedAtMS := time.Now().Add(-age).UnixMilli()
	if _, err := db.Exec("INSERT INTO outbound_actions (action_key, message_id, bot_id, conversation_id, "+
		"part_index, action_type, status, request_hash, attempt, started_at_ms, finished_at_ms, created_at, updated_at) "+
		"VALUES ('send:m1', 'm1', 'b1', 'c1', 0, 'send', 'succeeded', 'hash', 1, ?, ?, ?, ?)",
		finishedAtMS, finishedAtMS, now, now); err != nil {
		t.Fatal(err)
	}
	return db, &Sender{DB: db}
}

func TestReplyPartGapUsesPreviousPartFinish(t *testing.T) {
	_, sender := newReplyPartGapFixture(t, time.Second)
	first := sender.replyPartGap(&queue.Job{BotID: "b1", ConversationID: "c1", MessageID: "m1"})
	if first != 0 {
		t.Fatalf("first part gap = %v, want 0", first)
	}
	missing := sender.replyPartGap(&queue.Job{BotID: "b1", ConversationID: "c1", MessageID: "missing"})
	if missing != 0 {
		t.Fatalf("unknown part gap = %v, want 0", missing)
	}
	gap := sender.replyPartGap(&queue.Job{BotID: "b1", ConversationID: "c1", MessageID: "m2"})
	if gap < 700*time.Millisecond || gap > 1300*time.Millisecond {
		t.Fatalf("second part gap = %v, want about 1s", gap)
	}
}

func TestReplyPartGapSkipsElapsedDelay(t *testing.T) {
	_, sender := newReplyPartGapFixture(t, 3*time.Second)
	if gap := sender.replyPartGap(&queue.Job{BotID: "b1", ConversationID: "c1", MessageID: "m2"}); gap > 0 {
		t.Fatalf("elapsed gap = %v, want no wait", gap)
	}
}

func TestWaitReplyPartGapBlocksUntilDelayElapsed(t *testing.T) {
	db, sender := newReplyPartGapFixture(t, time.Second)
	var finishedAtMS int64
	if err := db.QueryRow("SELECT finished_at_ms FROM outbound_actions WHERE action_key = 'send:m1'").Scan(&finishedAtMS); err != nil {
		t.Fatal(err)
	}
	deadline := time.UnixMilli(finishedAtMS).Add(2 * time.Second)
	started := time.Now()
	if !started.Before(deadline) {
		t.Fatal("fixture delay elapsed before the wait")
	}
	if !sender.waitReplyPartGap(&queue.Job{BotID: "b1", ConversationID: "c1", MessageID: "m2"}) {
		t.Fatal("wait returned false")
	}
	if early := time.Until(deadline); early > time.Millisecond {
		t.Fatalf("wait returned %v before the previous part's delay elapsed", early)
	}
}
