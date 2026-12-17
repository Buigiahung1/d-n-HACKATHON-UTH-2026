param([switch]$Benchmark)
$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
$cache = Join-Path $PSScriptRoot 'research/audio-cache'
$env:TEMP = $env:TMP = $cache
$env:HF_HUB_OFFLINE = '1'
$env:GOCACHE = "$cache/gocache"
$env:GOPATH = "$cache/gopath"
$env:GOPROXY = 'off'
$env:GOTOOLCHAIN = 'local'
$env:OMP_NUM_THREADS = $env:OPENBLAS_NUM_THREADS = '1'
if (!$Benchmark) {
    foreach ($suite in 'api','model/tests','research') {
        & .venv/Scripts/python.exe -B -m unittest discover -s $suite -p 'test_*.py'
        if ($LASTEXITCODE) { throw "Failed: $suite" }
    }
}
Push-Location zalo-integration/AntiScamUTH-Zalo/go
try {
    if ($Benchmark) {
        & "$cache/go/bin/go.exe" test ./internal/webhooks -count=3 -v -run '^TestWebhookMediaPathP95Under100ms$'
    } else {
        & "$cache/go/bin/go.exe" test -p 1 -timeout 30m -count=1 ./...
    }
    if ($LASTEXITCODE) { throw 'Go tests failed' }
} finally { Pop-Location }
