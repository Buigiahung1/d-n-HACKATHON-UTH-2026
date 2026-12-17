package store

import (
	"os"
	"strings"
)

func CompetitionMode() bool {
	return strings.EqualFold(strings.TrimSpace(os.Getenv("COMPETITION_MODE")), "true")
}

// A judge remains a regular account. Only IDs provisioned on the server qualify.
func CompetitionAccess(user Row) bool {
	if user == nil || asString(user["status"]) != "active" || asString(user["deleted_at"]) != "" {
		return false
	}
	if asString(user["role"]) == "admin" {
		return true
	}
	id := asString(user["id"])
	if id == "" || asString(user["role"]) != "user" {
		return false
	}
	for _, allowed := range strings.Split(os.Getenv("COMPETITION_JUDGE_IDS"), ",") {
		if strings.TrimSpace(allowed) == id {
			return true
		}
	}
	return false
}

func (db *DB) AnalysisFree(id string) bool {
	user, err := db.GetUserRaw(id)
	return err == nil && CompetitionAccess(user)
}
