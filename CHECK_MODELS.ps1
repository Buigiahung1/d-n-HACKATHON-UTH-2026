$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
$lock = Get-Content research/external-lock.json -Raw | ConvertFrom-Json
foreach ($model in 'matched-lfcc','lfcc-v1') {
    if ((Get-FileHash "research/$model.json").Hash -ne $lock.$model[0]) { throw "Changed: $model" }
}
if ((Get-FileHash research/audio-cache/whisper/model.bin).Hash -ne 'DCB76C6586FC06CBDAC6DD21F14CFD129CC4CDD9DCE19BF4FFA62E59CBE6E6D1') { throw 'Whisper checksum mismatch' }
& .venv/Scripts/python.exe -B -m unittest api.test_voice api.test_v2
if ($LASTEXITCODE) { throw 'Model smoke test failed' }
