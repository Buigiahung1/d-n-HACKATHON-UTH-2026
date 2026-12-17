param([switch]$Research)
$ErrorActionPreference = 'Stop'
Set-Location (Split-Path -Parent $PSScriptRoot)
if (!(Test-Path .venv/Scripts/python.exe)) {
    py -3.11 -m venv .venv
    if ($LASTEXITCODE) { throw 'Python 3.11 required' }
}
$python = '.venv/Scripts/python.exe'
if ($Research) {
    & $python -m pip install torch==2.8.0 torchaudio==2.8.0 --index-url https://download.pytorch.org/whl/cu128
    if ($LASTEXITCODE) { throw 'CUDA packages failed' }
}
$packages = Get-Content research/requirements-win311.lock | Where-Object { $_ -notmatch '^torch(audio)?==' }
& $python -m pip install --disable-pip-version-check @packages
if ($LASTEXITCODE) { throw 'Dependency install failed' }
$cache = 'research/audio-cache'
New-Item -ItemType Directory -Force $cache | Out-Null
if (!(Test-Path "$cache/vie.traineddata")) {
    curl.exe -fsSL https://raw.githubusercontent.com/tesseract-ocr/tessdata_fast/main/vie.traineddata -o "$cache/vie.traineddata"
}
if ((Get-FileHash "$cache/vie.traineddata").Hash -ne '79DF64CAF7BCFB2A27DF5042ECB6121E196EADA34DA774956995747636D5BFA1') { throw 'OCR checksum mismatch' }
if (!(Test-Path "$cache/whisper/model.bin")) {
    & $python -c "from huggingface_hub import snapshot_download; snapshot_download('Systran/faster-whisper-tiny',revision='d90ca5fe260221311c53c58e660288d3deb8d356',local_dir='research/audio-cache/whisper',allow_patterns=['config.json','tokenizer.json','vocabulary.txt','model.bin'])"
}
if ((Get-FileHash "$cache/whisper/model.bin").Hash -ne 'DCB76C6586FC06CBDAC6DD21F14CFD129CC4CDD9DCE19BF4FFA62E59CBE6E6D1') { throw 'Whisper checksum mismatch' }
& $python -m pip check
if ($LASTEXITCODE) { throw 'Dependency conflict' }
