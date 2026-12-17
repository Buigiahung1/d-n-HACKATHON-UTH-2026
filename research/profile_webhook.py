"""Instrument copies with Go -overlay: no write to service source or fixture assertions."""
import argparse
import json
import os
from pathlib import Path
import subprocess
import tempfile

ROOT = Path(__file__).resolve().parents[1]
GO = ROOT/"zalo-integration/AntiScamUTH-Zalo/go"
CACHE = ROOT/"research/audio-cache"


def run():
    parser = argparse.ArgumentParser()
    parser.add_argument("--fixture-crypto", action="store_true",
                        help="Test overlay only: ephemeral AES-GCM when sandbox DPAPI is unavailable")
    parser.add_argument("--count", type=int, choices=range(1, 11), default=1)
    parser.add_argument("--verify", action="store_true")
    parser.add_argument("--sustained", action="store_true",
                        help="Separate 300-request stress fixture, 30 contacts to preserve ten messages/contact")
    parser.add_argument("--checkpoint-pages", type=int, choices=(1000, 2000), default=1000,
                        help="Fresh fixture only. Compare 4 MiB and 8 MiB WAL checkpoint triggers.")
    args = parser.parse_args()
    env = dict(os.environ, TEMP=str(CACHE), TMP=str(CACHE), GOCACHE=str(CACHE/"gocache"),
               GOPATH=str(CACHE/"gopath"), GOPROXY="off", GOTOOLCHAIN="local", UTH_LOCAL_LOAD="1")
    with tempfile.TemporaryDirectory(dir=CACHE) as folder:
        overlay = {}
        if args.fixture_crypto:
            print("Test fixture only: ephemeral AES-GCM, not DPAPI. Signed webhook auth unchanged.", flush=True)
            cipher = Path(folder)/"fixture.go"
            cipher.write_text("""package secrets
import ("crypto/aes"; "crypto/cipher"; "crypto/rand"; "encoding/base64"; "errors")
func isWindows() bool { return true }
var fixtureAEAD = func() cipher.AEAD {
    key:=make([]byte,32)
    if _,err:=rand.Read(key);err!=nil {panic(err)}
    block,err:=aes.NewCipher(key); if err!=nil {panic(err)}
    a,err:=cipher.NewGCM(block); if err!=nil {panic(err)}
    return a
}()
func Protect(v string) (string,error) {
    n:=make([]byte,fixtureAEAD.NonceSize())
    if _,err:=rand.Read(n);err!=nil {return "",err}
    return base64.StdEncoding.EncodeToString(fixtureAEAD.Seal(n,n,[]byte(v),nil)),nil
}
func Unprotect(v string) (string,error) {
    b,err:=base64.StdEncoding.DecodeString(v)
    k:=fixtureAEAD.NonceSize()
    if err!=nil || len(b)<k {return "",errors.New("invalid fixture ciphertext")}
    decoded,err:=fixtureAEAD.Open(nil,b[:k],b[k:],nil)
    return string(decoded),err
}
""",encoding="utf-8")
            overlay[str(GO/"internal/secrets/dpapi_windows.go")] = str(cipher)
        def instrument(filename, changes):
            source = GO/"internal"/filename
            content = source.read_text(encoding="utf-8")
            for needle,replacement in changes:
                if needle not in content:
                    raise ValueError("Source changed: "+filename)
                content = content.replace(needle,replacement,1)
            dest = Path(folder)/source.name
            dest.write_text(content,encoding="utf-8")
            overlay[str(source)] = str(dest)

        print(f"Requested WAL checkpoint pages {args.checkpoint_pages}", flush=True)
        db_changes = [("type DB struct {","type DB struct {\n Observe func(string,time.Duration)")]
        if args.checkpoint_pages != 1000:
            db_changes.append(("&_pragma=journal_mode(WAL)",
                f"&_pragma=journal_mode(WAL)&_pragma=wal_autocheckpoint({args.checkpoint_pages})"))
        instrument("store/db.go", db_changes)
        instrument("store/inbound_batch.go",[
            ("db.inboundQueue <- op", "queued := time.Now()\n db.inboundQueue <- op"),
            ("for !op.finished {", 'if db.Observe!=nil { db.Observe("wait_writer",time.Since(queued)) }\n for !op.finished {'),
            ("tx, err := db.Begin()", "writing := time.Now()\n tx, err := db.Begin()"),
            ("return tx.Commit()", """if db.Observe!=nil {db.Observe("batch_sql",time.Since(writing))}
                committing := time.Now()
                err=tx.Commit()
                if db.Observe!=nil {
                    elapsed:=time.Since(committing)
                    db.Observe("batch_commit",elapsed)
                    if len(batch)>1 {db.Observe("shared_commit",elapsed)} else {db.Observe("single_commit",elapsed)}
                }
                return err""")])
        instrument("webhooks/service.go",[("if source, mimeType, kind, original, spoolErr :=",
            "spooling := time.Now()\n if source, mimeType, kind, original, spoolErr :="),
            ("s.spoolGenericMediaPath(mediaPath, instanceID); spoolErr == nil {",
             's.spoolGenericMediaPath(mediaPath, instanceID); spoolErr == nil {\n if s.DB.Observe!=nil { s.DB.Observe("spool",time.Since(spooling)) }')])
        instrument("webhooks/load_local_test.go", [('import (','import (\n "sync"'),
            ("const n = 100", """const n = 100
            var journal string
            var syncMode, pages, checkpoint int
            if f.db.QueryRow("PRAGMA journal_mode").Scan(&journal)!=nil ||
                f.db.QueryRow("PRAGMA synchronous").Scan(&syncMode)!=nil ||
                f.db.QueryRow("PRAGMA page_size").Scan(&pages)!=nil ||
                f.db.QueryRow("PRAGMA wal_autocheckpoint").Scan(&checkpoint)!=nil ||
                journal!="wal" || syncMode!=2 || pages!=4096 || checkpoint!=EXPECTED_CHECKPOINT {t.Fatal("unexpected database settings")}
            t.Logf("journal=%s synchronous=%d page_size=%d wal_autocheckpoint=%d", journal,syncMode,pages,checkpoint)
            stages := map[string][]time.Duration{}
            var mu sync.Mutex
            f.db.Observe = func(name string, d time.Duration){
                mu.Lock()
                stages[name] = append(stages[name],d)
                mu.Unlock()
            }""".replace("EXPECTED_CHECKPOINT", str(args.checkpoint_pages))),
            ("var jobs int", """// Local media now commits spam accounting and intake together.
            for _, stage := range []string{"spool","wait_writer","batch_sql","batch_commit"} {
                if len(stages[stage])==0 {t.Fatalf("missing stage: %s",stage)}
            }
            if len(stages["batch_commit"])!=len(stages["batch_sql"]) {t.Fatal("unmatched commits")}
            for name, samples := range stages {
                sort.Slice(samples,func(i,j int)bool{return samples[i]<samples[j]})
                count := len(samples)
                if (name=="spool" || name=="wait_writer") && count!=n {t.Fatalf("stage %s missing observations: %d",name,count)}
                t.Logf("%s count=%d p50=%s p95=%s p99=%s max=%s", name, count,samples[(count-1)/2], samples[(count*95+99)/100-1],samples[(count*99+99)/100-1],samples[count-1])
            }
            // Outside the timed region, verify one durable job per distinct input,
            // not just a total that could mask duplicates and missing messages.
            var matched int
            if err:=f.db.QueryRow(`SELECT COUNT(DISTINCT m.platform_message_id)
                FROM outbox o JOIN messages m ON o.dedupe_key='media:'||m.id
                WHERE o.topic='media.ingest' AND json_extract(o.payload_json,'$.message_id')=m.id
                AND m.platform_message_id GLOB 'load-*.png'`).Scan(&matched); err!=nil || matched!=n {
                t.Fatalf("message/job mismatch: %d %v",matched,err)
            }
            info,statErr:=os.Stat(f.db.Path+"-wal")
            if statErr!=nil {t.Fatal(statErr)}
            t.Logf("distinct_message_jobs=%d wal_bytes_after=%d", matched,info.Size())
            var jobs int""")])
        if args.sustained:
            print("Separate sustained workload, n=300, 30 contacts, 10 requests/contact",flush=True)
            fixture = Path(folder)/"load_local_test.go"
            source = fixture.read_text(encoding="utf-8")
            for before, after in (("const n = 100","const n = 300"), ("i%10","i%30"),
                                  ("errors=%d/100","errors=%d/300"),
                                  ("d[49], d[94], d[98]","d[149], d[284], d[296]"),
                                  ("TestLocalMediaLoad(", "TestSustainedMediaLoad(")):
                if source.count(before) != 1:
                    raise RuntimeError("Unexpected workload source: " + before)
                source = source.replace(before, after)
            fixture.write_text(source, encoding="utf-8")
        config=Path(folder)/"overlay.json"
        config.write_text(json.dumps({"Replace":overlay}))
        if args.verify:
            subprocess.run([CACHE/"go/bin/go.exe","test","-overlay",config,"-count=1","-v","-p=1",
                            "-run","^Test(InboundBatch.*|ConcurrentInboundAttemptsAreCounted|MessengerAppWebhookRejectsBadSignature|MediaRecoveryRollbackRetryAndDuplicate|WebhookMediaPathP95Under100ms)$",
                            "./internal/store","./internal/webhooks"],cwd=GO,env=env,check=True)
        subprocess.run([CACHE/"go/bin/go.exe","test","-overlay",config,f"-count={args.count}","-v",
                        "-run","^TestSustainedMediaLoad$" if args.sustained else "^TestLocalMediaLoad$",
                        "./internal/webhooks"],cwd=GO,env=env,check=True)


if __name__=="__main__":
    run()
