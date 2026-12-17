& "$PSScriptRoot/RUN_TESTS.ps1" -Benchmark
Set-Location $PSScriptRoot
& .venv/Scripts/python.exe -B -m api.evaluate_v2
if ($LASTEXITCODE) { throw 'SMS benchmark failed' }
$env:OMP_NUM_THREADS = $env:OPENBLAS_NUM_THREADS = $env:MKL_NUM_THREADS = '1'
& .venv/Scripts/python.exe -B -m research.latency_v3
if ($LASTEXITCODE) { throw 'Local latency benchmark failed' }
