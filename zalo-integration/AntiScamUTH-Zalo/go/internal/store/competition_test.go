package store

import (
	"path/filepath"
	"testing"
)

func TestCompetitionBilling(t *testing.T) {
	db, err := Open(filepath.Join(t.TempDir(), "fixture.db"))
	if err != nil {
		t.Fatal(err)
	}
	defer db.Close()
	t.Setenv("COMPETITION_JUDGE_IDS", "judge")
	for _, id := range []string{"judge", "user", "admin"} {
		role := "user"
		if id == "admin" {
			role = "admin"
		}
		_, err = db.CreateUser(CreateUserParams{ID: id, Username: id + "xyz", DisplayName: id, PasswordHash: "x", Role: role, Status: "active"})
		if err != nil {
			t.Fatal(err)
		}
		before, err := db.TokenBalance(id)
		if err != nil {
			t.Fatal(err)
		}
		for _, mode := range []string{"true", "false", ""} {
			t.Setenv("COMPETITION_MODE", mode)
			charge, err := db.ConsumeTokens(id, id+":"+mode, 1, "ai_reply")
			if id == "user" {
				before--
			}
			actual, balanceErr := db.TokenBalance(id)
			if err != nil || balanceErr != nil || actual != before {
				t.Fatalf("%s %q got %+v err=%v want %v", id, mode, charge, err, before)
			}
			u, _ := db.GetUser(id)
			if u["role"] != role {
				t.Fatal("role changed")
			}
		}
	}
	// A free analysis must still work with no accessible billing table.
	if _, err := db.Exec("ALTER TABLE billing_accounts RENAME TO inaccessible_accounts"); err != nil {
		t.Fatal(err)
	}
	for _, mode := range []string{"true", "false", ""} {
		t.Setenv("COMPETITION_MODE", mode)
		for _, id := range []string{"admin", "judge"} {
			if _, err := db.ConsumeTokens(id, "free:"+mode+id, 1, "ai_reply"); err != nil {
				t.Fatal(err)
			}
		}
		if db.AnalysisFree("user") || CompetitionAccess(Row{"id": "user", "role": "user", "status": "active", "competition_access": true}) {
			t.Fatal("client role escalation")
		}
	}
}
