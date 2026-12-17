package store

import (
	"database/sql"
	"errors"
	"testing"
)

func TestInboundBatchIsolatesFailedWrite(t *testing.T) {
	db := newSpamTestDB(t)
	if _, err := db.Exec("CREATE TABLE probe (id INTEGER PRIMARY KEY)"); err != nil {
		t.Fatal(err)
	}
	expected := errors.New("simulated outbox failure")
	var writes []*inboundWrite
	for _, id := range []int{1, 2, 3} {
		writes = append(writes, &inboundWrite{apply: func(tx *sql.Tx) error {
			if _, err := tx.Exec("INSERT INTO probe VALUES (?)", id); err != nil {
				return err
			}
			if id == 2 {
				return expected
			}
			return nil
		}})
	}
	db.commitInboundBatch(writes)
	if writes[0].err != nil || writes[1].err != expected || writes[2].err != nil {
		t.Fatal("wrong per-operation results")
	}
	var ids string
	if err := db.QueryRow("SELECT group_concat(id) FROM (SELECT id FROM probe ORDER BY id)").Scan(&ids); err != nil || ids != "1,3" {
		t.Fatalf("ids=%q err=%v", ids, err)
	}
}

func TestInboundBatchDoesNotAckCommitFailure(t *testing.T) {
	db := newSpamTestDB(t)
	if _, err := db.Exec("CREATE TABLE parent (id INTEGER PRIMARY KEY); CREATE TABLE child (id INTEGER REFERENCES parent(id) DEFERRABLE INITIALLY DEFERRED)"); err != nil {
		t.Fatal(err)
	}
	writes := []*inboundWrite{
		{apply: func(tx *sql.Tx) error { _, err := tx.Exec("INSERT INTO parent VALUES (1)"); return err }},
		{apply: func(tx *sql.Tx) error { _, err := tx.Exec("INSERT INTO child VALUES (2)"); return err }},
	}
	db.commitInboundBatch(writes)
	if writes[0].err == nil || writes[1].err == nil {
		t.Fatal("acknowledged a failed commit")
	}
}

func TestInboundBatchPanicRollsBackAndReleasesWriter(t *testing.T) {
	db := newSpamTestDB(t)
	err := db.writeInbound(func(tx *sql.Tx) error {
		if _, err := tx.Exec("CREATE TABLE aborted (id INTEGER)"); err != nil {
			return err
		}
		panic("unexpected writer failure")
	})
	if err == nil {
		t.Fatal("acknowledged panic")
	}
	if err := db.writeInbound(func(tx *sql.Tx) error {
		_, err := tx.Exec("CREATE TABLE aborted (id INTEGER)")
		return err
	}); err != nil {
		t.Fatal(err)
	}
}
