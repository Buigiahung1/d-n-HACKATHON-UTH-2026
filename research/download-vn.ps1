$ErrorActionPreference = 'Stop'
$target = Join-Path $PSScriptRoot 'VoiceSpoof-VN.zip'
if (!(Test-Path -LiteralPath $target)) {
    curl.exe -fLsS --retry 2 --max-filesize 3812512893 -C - -o "$target.part" 'https://drive.usercontent.google.com/download?id=1zAfQzzxQjEDHGkgW2t3SIW1Ink09QroH&export=download&confirm=t'
    if ($LASTEXITCODE -or (Get-Item "$target.part").Length -ne 3812512893) { throw 'Download incomplete' }
    Move-Item -LiteralPath "$target.part" -Destination $target
}
Get-FileHash -Algorithm SHA256 -LiteralPath $target | Select-Object -ExpandProperty Hash
