package store

import (
	"crypto/sha256"
	"database/sql"
	"errors"
	"sync"
)

// Fixed stripes bound memory even if every sender is new. Hold only a contact
// stripe during local file preparation, never the database writer lock.
func (db *DB) contactLock(botID, contactID string) *sync.Mutex {
	hash := sha256.Sum256([]byte(botID + "\x00" + contactID))
	return &db.contactLocks[hash[0]]
}

// MediaAttempt is single use and scoped to one call of the generic webhook.
// Finish must run even if file validation, spooling or the outbox fails.
type MediaAttempt struct {
	db                           *DB
	botID, contactID, body, kind string
	lock                         *sync.Mutex
	committed                    bool
	stored                       bool
}

// Stored reports a committed outbox job even if reading the response failed.
func (attempt *MediaAttempt) Stored() bool {
	return attempt != nil && attempt.stored
}

func (db *DB) ReserveMediaAttempt(botID, contactID, body, kind string) (*MediaAttempt, InboundSpamDecision, error) {
	lock := db.contactLock(botID, contactID)
	lock.Lock()
	row, err := db.GetInboundSpamBlock(botID, contactID)
	if err != nil {
		lock.Unlock()
		return nil, InboundSpamDecision{}, err
	}
	preview, _ := decideSpam(row, body, kind, nil)
	if preview.Status != InboundSpamAllowed {
		defer lock.Unlock()
		decision, err := db.recordAttempt(botID, contactID, body, kind)
		return nil, decision, err
	}
	return &MediaAttempt{db: db, botID: botID, contactID: contactID, body: body, kind: kind, lock: lock}, preview, nil
}

func (attempt *MediaAttempt) record(tx *sql.Tx, db *DB, botID, contactID string) error {
	if attempt.db != db || attempt.botID != botID || attempt.contactID != contactID || attempt.committed || attempt.lock == nil {
		return errors.New("invalid media admission")
	}
	// Re-read in the write transaction. A writer in a different process may
	// have changed the window since preflight. Never enqueue on disagreement.
	decision, err := evaluateSpamTx(tx, botID, contactID, attempt.body, attempt.kind)
	if err != nil {
		return err
	}
	if decision.Status != InboundSpamAllowed {
		return errors.New("media admission changed")
	}
	return nil
}

func (attempt *MediaAttempt) Finish() error {
	if attempt.lock == nil {
		return errors.New("media admission already finished")
	}
	defer attempt.lock.Unlock()
	attempt.lock = nil
	if attempt.committed {
		return nil
	}
	_, err := attempt.db.recordAttempt(attempt.botID, attempt.contactID, attempt.body, attempt.kind)
	return err
}
