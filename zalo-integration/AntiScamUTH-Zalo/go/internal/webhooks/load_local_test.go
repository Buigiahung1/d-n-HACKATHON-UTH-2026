package webhooks_test

import (
	"crypto/hmac"
	"crypto/sha256"
	"encoding/hex"
	"encoding/json"
	"fmt"
	"os"
	"path/filepath"
	"sort"
	"testing"
	"time"
)

func TestLocalMediaLoad(t *testing.T) {
	if os.Getenv("UTH_LOCAL_LOAD") != "1" {
		t.Skip("opt-in local load")
	}
	for _, workers := range []int{1, 2} {
		t.Run(fmt.Sprint(workers), func(t *testing.T) {
			f := newMessengerFixture(t)
			const n = 100
			dir := filepath.Join(f.root, "data", "chat_media")
			if err := os.MkdirAll(dir, 0755); err != nil {
				t.Fatal(err)
			}
			names := make([]string, n)
			for i := range names {
				names[i] = fmt.Sprintf("load-%d.png", i)
				if err := os.WriteFile(filepath.Join(dir, names[i]), onePixelPNG, 0644); err != nil {
					t.Fatal(err)
				}
			}
			type sample struct {
				elapsed time.Duration
				ok      bool
			}
			results := make(chan sample, n)
			start := time.Now()
			for w := 0; w < workers; w++ {
				go func(index int) {
					for i := index; i < n; i += workers {
						p := map[string]any{"contact_id": fmt.Sprintf("%s-%d", messengerPSID, i%10), "platform_message_id": names[i], "content_type": "image/png", "media_path": "chat_media/" + names[i]}
						raw, _ := json.Marshal(p)
						mac := hmac.New(sha256.New, []byte(messengerSecret))
						mac.Write(raw)
						headers := map[string]string{"X-Hub-Signature-256": "sha256=" + hex.EncodeToString(mac.Sum(nil))}
						before := time.Now()
						r, e := f.service.Handle("messenger", messengerInstance, p, headers, "127.0.0.1:1", raw)
						results <- sample{time.Since(before), e == nil && r["status"] == "stored"}
					}
				}(w)
			}
			d := make([]time.Duration, n)
			failures := 0
			for i := range d {
				v := <-results
				d[i] = v.elapsed
				if !v.ok {
					failures++
				}
			}
			rate := n / time.Since(start).Seconds()
			sort.Slice(d, func(i, j int) bool { return d[i] < d[j] })
			var jobs int
			err := f.db.QueryRow("SELECT COUNT(*) FROM outbox WHERE topic = 'media.ingest'").Scan(&jobs)
			t.Logf("workers=%d p50=%s p95=%s p99=%s req/s=%.2f errors=%d/100 jobs=%d", workers, d[49], d[94], d[98], rate, failures, jobs)
			if err != nil || jobs != n || failures != 0 {
				t.Fatalf("persistence failure: %v", err)
			}
		})
	}
}
