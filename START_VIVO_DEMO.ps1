$ErrorActionPreference = 'Stop'
Set-Location -LiteralPath $PSScriptRoot
$path = Join-Path $PSScriptRoot '.gradle-local/.tmp/vivo-owner.dpapi'
if (!(Test-Path -LiteralPath $path)) {
    $pin = Read-Host 'Ma Quan tri 5 so chi danh cho phien thu USB' -AsSecureString
} else {
    $pin = ConvertTo-SecureString (Get-Content -LiteralPath $path -Raw).Trim()
}
$env:TEMP = $env:TMP = Join-Path $PSScriptRoot "research/audio-cache"
$env:HF_HUB_OFFLINE = $env:TRANSFORMERS_OFFLINE = '1'
$env:OMP_NUM_THREADS = $env:OPENBLAS_NUM_THREADS = '1'
$env:PYTHONUTF8 = '1'
$env:PYTHONPATH = ''
try {
    $env:UTH_USB_DEMO_PIN = [System.Net.NetworkCredential]::new('', $pin).Password
    if ($env:UTH_USB_DEMO_PIN -notmatch '^[0-9]{5}$') { throw 'Chi nhap 5 chu so.' }
    if (!(Test-Path -LiteralPath $path)) {
        New-Item -ItemType Directory -Force -Path (Split-Path -Parent $path) | Out-Null
        ConvertFrom-SecureString $pin | Set-Content -LiteralPath $path -Encoding ASCII
    }
    Start-Process -FilePath (Join-Path $PSScriptRoot ".venv/Scripts/pythonw.exe") -ArgumentList '-B','-m','research.vivo_session' -WorkingDirectory $PSScriptRoot -WindowStyle Normal
} finally {
    $env:UTH_USB_DEMO_PIN = $null
    $pin.Dispose()
}
