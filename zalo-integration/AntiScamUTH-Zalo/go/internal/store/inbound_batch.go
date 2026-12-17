package store

import (
	"database/sql"
	"errors"
	"time"
)

// Both phases still wait for a synchronous FULL commit. Only writes already
// authorised by their caller can join a batch; media preparation stays outside.
type inboundWrite struct {
	apply    func(*sql.Tx) error
	err      error
	finished bool // protected by inboundMu
}

func (db *DB) writeInbound(apply func(*sql.Tx) error) error {
	op := &inboundWrite{apply: apply}
	db.inboundInit.Do(func() { db.inboundQueue = make(chan *inboundWrite, 32) })
	db.inboundQueue <- op
	db.inboundMu.Lock()
	defer db.inboundMu.Unlock()
	for !op.finished {
		batch := []*inboundWrite{<-db.inboundQueue}
		// At low load trade a small, bounded delay for one shared WAL flush.
		select {
		case next := <-db.inboundQueue:
			batch = append(batch, next)
		case <-time.After(2 * time.Millisecond):
		}
		for len(batch) < 8 && len(db.inboundQueue) > 0 {
			batch = append(batch, <-db.inboundQueue)
		}
		db.commitInboundBatch(batch)
		for _, write := range batch {
			write.finished = true
		}
	}
	return op.err
}

func (db *DB) commitInboundBatch(batch []*inboundWrite) {
	err := db.runInboundBatch(batch)
	if err != nil {
		for _, write := range batch {
			write.err = err
		}
	}
}

func (db *DB) runInboundBatch(batch []*inboundWrite) (err error) {
	// A callback runs on behalf of other goroutines too. Roll back the entire
	// transaction on panic and return an error to every waiting caller.
	defer func() {
		if recover() != nil {
			err = errors.New("inbound transaction aborted unexpectedly")
		}
	}()
	tx, err := db.Begin()
	if err != nil {
		return err
	}
	defer tx.Rollback()
	for _, write := range batch {
		if len(batch) == 1 {
			if err := write.apply(tx); err != nil {
				return err
			}
			break
		}
		if _, err := tx.Exec("SAVEPOINT inbound_item"); err != nil {
			return err
		}
		write.err = write.apply(tx)
		if write.err != nil {
			if _, err := tx.Exec("ROLLBACK TO inbound_item"); err != nil {
				return err
			}
		}
		if _, err := tx.Exec("RELEASE inbound_item"); err != nil {
			return err
		}
	}
	return tx.Commit()
}
