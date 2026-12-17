# Windows PowerShell. DPAPI CurrentUser; never print or put credentials in command lines.
$ErrorActionPreference = 'Stop'
Set-Location (Split-Path -Parent $PSScriptRoot)
$keyPath = Join-Path $PSScriptRoot 'local-key.dpapi'
if (!$env:UTH_KEY_HEX) {
    if (!(Test-Path $keyPath)) {
        if (Test-Path research/incidents.sqlite) { throw 'Restore original UTH_KEY_HEX before opening this vault' }
        $key = & .venv/Scripts/python.exe -c "import secrets;print(secrets.token_hex(32))"
        if ($LASTEXITCODE) { throw 'Key generation failed' }
        ConvertTo-SecureString $key -AsPlainText -Force | ConvertFrom-SecureString | Set-Content -Encoding ascii $keyPath
        Clear-Variable key
    }
    $secret = Get-Content $keyPath | ConvertTo-SecureString
    $env:UTH_KEY_HEX = [System.Net.NetworkCredential]::new('', $secret).Password
}
if (!$env:UTH_OWNER) { $env:UTH_OWNER = [guid]::NewGuid().ToString('N') }
if (!$env:UTH_JUDGE) { $env:UTH_JUDGE = [guid]::NewGuid().ToString('N') }
foreach ($role in 'OWNER','JUDGE') {
    $name = "UTH_${role}_PASSWORD"
    if (![Environment]::GetEnvironmentVariable($name)) {
        $secret = Read-Host "$role login password (12+ characters, distinct)" -AsSecureString
        $password = [System.Net.NetworkCredential]::new('', $secret).Password
        if ($password.Length -lt 12) { throw 'Login password too short' }
        [Environment]::SetEnvironmentVariable($name,$password,'Process')
        Clear-Variable password
    }
}
try {
    Write-Host 'Mini SOC: http://127.0.0.1:8091/  (Ctrl+C to stop)'
    & .venv/Scripts/python.exe -m api.secure
    if ($LASTEXITCODE) { throw 'Local API stopped unexpectedly' }
} finally {
    Remove-Item Env:UTH_OWNER,Env:UTH_KEY_HEX,Env:UTH_JUDGE,Env:UTH_OWNER_PASSWORD,Env:UTH_JUDGE_PASSWORD -ErrorAction SilentlyContinue
}
