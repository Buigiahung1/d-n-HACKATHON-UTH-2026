param(
    [string]$ToolRoot = "$env:TEMP\smsguard-tan-android-tools",
    [string]$DataDir,
    [string]$VerifyDir
)
$ErrorActionPreference = 'Stop'
$repoRoot = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '../..'))
if (!$DataDir) { $DataDir = Join-Path (Split-Path $repoRoot) 'phishvn-training-data' }
if (!$VerifyDir) { $VerifyDir = Join-Path $env:TEMP ('smsguard-url-verify-' + [guid]::NewGuid().ToString('N')) }
# Copy into a fresh ASCII path: Gradle worker classpath encoding fails under Vietnamese paths.
if (Test-Path -LiteralPath $VerifyDir) { throw 'VerifyDir must be a new directory.' }
if ($VerifyDir -match '[^\x00-\x7F]') { throw 'VerifyDir must contain only ASCII characters.' }
New-Item -ItemType Directory -Path $VerifyDir | Out-Null
foreach ($dir in @('app','kim-preview','gradle')) {
    & robocopy (Join-Path $repoRoot $dir) (Join-Path $VerifyDir $dir) /E /XD build .gradle __pycache__ /NFL /NDL /NJH /NJS /NP | Out-Null
    if ($LASTEXITCODE -ge 8) { throw "Copy failed: $dir" }
}
foreach ($name in @('settings.gradle.kts','build.gradle.kts','gradle.properties')) {
    Copy-Item -LiteralPath (Join-Path $repoRoot $name) -Destination $VerifyDir
}
Copy-Item -LiteralPath (Join-Path $DataDir 'parity-fixtures.json') -Destination $VerifyDir
$env:URL_PARITY_FIXTURES=Join-Path $VerifyDir 'parity-fixtures.json'
$env:JAVA_HOME=Join-Path $ToolRoot 'build-environment/jdk-17.0.21.1+2'
$env:ANDROID_HOME=Join-Path $ToolRoot 'android-sdk'
$env:GRADLE_USER_HOME=Join-Path $ToolRoot 'gradle-verified-home'
$report=Join-Path $repoRoot 'model/url_candidate_v1'
Push-Location $VerifyDir
try {
    & (Join-Path $ToolRoot 'build-environment/gradle-8.7/bin/gradle.bat') :app:testDebugUnitTest :app:assembleDebug :app:compileDebugAndroidTestKotlin --no-daemon --console=plain 2>&1 | Tee-Object -FilePath (Join-Path $report 'android-build.log')
    $buildExit=$LASTEXITCODE
    $outcome=@{exit_code=$buildExit; verify_directory=$VerifyDir; native_device_tests='not_run'; source='snapshot of current workspace'}
    $outcome | ConvertTo-Json | Set-Content -Encoding UTF8 (Join-Path $report 'android-build.json')
    if ($buildExit -ne 0) { throw "Android checks failed ($buildExit). See android-build.log" }
    Copy-Item -LiteralPath (Join-Path $VerifyDir 'app/build/outputs/apk/debug/app-debug.apk') -Destination (Join-Path $repoRoot 'app/build/outputs/apk/debug/app-debug.apk')
    $testReport=Join-Path $report 'android-tests'
    New-Item -ItemType Directory -Force -Path $testReport | Out-Null
    Get-ChildItem -LiteralPath (Join-Path $VerifyDir 'app/build/test-results/testDebugUnitTest') -Filter '*.xml' | Copy-Item -Destination $testReport
} finally { Pop-Location }
