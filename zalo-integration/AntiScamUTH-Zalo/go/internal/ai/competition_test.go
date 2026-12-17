package ai

import (
	"context"
	"testing"
)

func TestCompetitionBlocksPaidGateway(t *testing.T) {
	for _, mode := range []string{"false", "true", ""} {
		t.Setenv("COMPETITION_MODE", mode)
		t.Setenv("PAID_AI_API_ENABLED", "true")
		_, err := (&Gateway{}).CreateResponse(context.Background(), []Provider{{BaseURL: "https://paid.invalid"}}, ResponsesRequest{}, "")
		if err == nil || err.Error() != "remote AI disabled" {
			t.Fatalf("unexpected result: %v", err)
		}
	}
}
