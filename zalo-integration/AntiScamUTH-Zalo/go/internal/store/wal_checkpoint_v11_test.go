package store

import (
	"context"
	"os"
	"path/filepath"
	"testing"
	"time"
)

func TestWALCheckpointConnections(t *testing.T) {
	for _, tc := range []struct {
		name, value string
		want        int
	}{{"unset", "", 1000}, {"baseline", "1000", 1000}, {"opt_in", "2000", 2000}} {
		t.Run(tc.name, func(t *testing.T) {
			t.Setenv("UTH_WAL_CHECKPOINT_PAGES", tc.value)
			if tc.name == "unset" {
				if err := os.Unsetenv("UTH_WAL_CHECKPOINT_PAGES"); err != nil {
					t.Fatal(err)
				}
			}
			db, err := Open(filepath.Join(t.TempDir(), "test.db"))
			if err != nil {
				t.Fatal(err)
			}
			defer db.Close()
			ctx, cancel := context.WithTimeout(context.Background(), 20*time.Second)
			defer cancel()
			// Pin the complete pool so each inspection observes a separate physical connection.
			for i := 0; i < 4; i++ {
				conn, err := db.Conn(ctx)
				if err != nil {
					t.Fatal(err)
				}
				defer conn.Close()
				var mode string
				if err := conn.QueryRowContext(ctx, "PRAGMA journal_mode").Scan(&mode); err != nil || mode != "wal" {
					t.Fatalf("connection %d: journal=%s err=%v", i, mode, err)
				}
				for pragma, want := range map[string]int{"synchronous": 2, "foreign_keys": 1, "wal_autocheckpoint": tc.want} {
					var got int
					if err := conn.QueryRowContext(ctx, "PRAGMA "+pragma).Scan(&got); err != nil || got != want {
						t.Fatalf("connection %d: %s=%d want %d err=%v", i, pragma, got, want, err)
					}
				}
			}
		})
	}
}

func TestWALCheckpointInvalid(t *testing.T) {
	for _, value := range []string{"", "0", "-1", " 2000", "1001", "2000&_pragma=synchronous(OFF)"} {
		t.Setenv("UTH_WAL_CHECKPOINT_PAGES", value)
		target := filepath.Join(t.TempDir(), "new", "test.db")
		db, err := Open(target)
		if db != nil {
			db.Close()
		}
		if err == nil {
			t.Fatal("invalid checkpoint configuration accepted")
		}
		if _, err := os.Stat(filepath.Dir(target)); !os.IsNotExist(err) {
			t.Fatal("invalid configuration must not create a database directory")
		}
	}
}
