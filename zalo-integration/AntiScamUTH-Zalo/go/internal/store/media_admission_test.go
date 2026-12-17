package store

import (
	"sync"
	"testing"
)

func TestMediaAdmissionCommitsExactlyOnce(t *testing.T) {
	db := newIntakeBot(t)
	for i := 0; i < 2; i++ {
		ticket, decision, err := db.ReserveMediaAttempt("b1", "contact-1", "", "image")
		if err != nil || ticket == nil || decision.Status != InboundSpamAllowed {
			t.Fatalf("reserve: %v %v", decision, err)
		}
		params := intakeParams("m-media", "platform-1")
		params.Admission = ticket
		result, err := db.IngestInboundAtomic(params)
		if err != nil {
			t.Fatal(err)
		}
		if result.Status != []string{"stored", "duplicate"}[i] {
			t.Fatal(result.Status)
		}
		if err := ticket.Finish(); err != nil {
			t.Fatal(err)
		}
	}
	row, err := db.GetInboundSpamBlock("b1", "contact-1")
	if err != nil || asInt(row["window_count"]) != 2 {
		t.Fatal("lost or double-counted media attempt")
	}
}

func TestMediaAdmissionFailureStillCounts(t *testing.T) {
	db := newIntakeBot(t)
	ticket, _, err := db.ReserveMediaAttempt("b1", "contact-1", "repeat", "image")
	if err != nil {
		t.Fatal(err)
	}
	params := intakeParams("m-bad", "invalid")
	params.Admission = ticket
	params.JobPayload = make(chan int)
	if _, err := db.IngestInboundAtomic(params); err == nil {
		t.Fatal("accepted invalid job")
	}
	if err := ticket.Finish(); err != nil {
		t.Fatal(err)
	}
	ticket, decision, err := db.ReserveMediaAttempt("b1", "contact-1", "repeat", "image")
	if err != nil || ticket != nil || decision.Status != InboundSpamDuplicateIgnored {
		t.Fatalf("retry should not spool: %v %v", decision, err)
	}
}

func TestMediaAdmissionConcurrentSameContact(t *testing.T) {
	db := newIntakeBot(t)
	var wg sync.WaitGroup
	for i := 0; i < 8; i++ {
		wg.Add(1)
		go func() {
			defer wg.Done()
			ticket, _, err := db.ReserveMediaAttempt("b1", "contact-1", "", "image")
			if err != nil || ticket == nil {
				t.Errorf("reserve failed: %v", err)
				return
			}
			if err := ticket.Finish(); err != nil {
				t.Error(err)
			}
		}()
	}
	wg.Wait()
	row, err := db.GetInboundSpamBlock("b1", "contact-1")
	if err != nil || asInt(row["window_count"]) != 8 {
		t.Fatal("lost media attempts")
	}
}
