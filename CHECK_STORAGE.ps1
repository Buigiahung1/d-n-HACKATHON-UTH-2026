$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
Get-Item research/VoiceSpoof-VN.zip,research/audio-cache/ASV2019-LA.zip,research/audio-cache/*.sqlite |
    Select-Object FullName,Length
Get-PSDrive -Name (Get-Item $PSScriptRoot).PSDrive.Name | Select-Object Name,Free
