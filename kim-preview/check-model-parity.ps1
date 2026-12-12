param(
    [Parameter(Mandatory = $true)][string]$JdkBin,
    [Parameter(Mandatory = $true)][string]$KotlinBin,
    [Parameter(Mandatory = $true)][string]$JsonJar
)

$ErrorActionPreference = 'Stop'
$env:Path = "$JdkBin;$KotlinBin;$env:Path"
$java = (Get-Command java.exe -CommandType Application).Source
$kotlinc = (Get-Command kotlinc.bat -CommandType Application).Source
$repo = Split-Path -Parent $PSScriptRoot
$main = Join-Path $repo 'kim-preview/src/main/kotlin'
$shared = Join-Path $repo 'shared/src/commonMain/kotlin'
$sharedJvm = Join-Path $repo 'shared/src/jvmMain/kotlin'
$test = Join-Path $repo 'kim-preview/src/test/kotlin/uth/antiscam/ModelParityChecks.kt'
$scorer = Join-Path $repo 'app/src/main/java/com/uth/smsguard/kim/AndroidSmsScorer.kt'
$weights = Join-Path $repo 'app/src/main/assets/android_weights.json.gz'
$fixtures = Join-Path $repo 'app/src/test/resources/android_fixtures.json'
$jar = Join-Path ([IO.Path]::GetTempPath()) ('anti-scam-parity-' + [guid]::NewGuid() + '.jar')

try {
    & $kotlinc $shared $sharedJvm $main $scorer $test -cp $JsonJar -include-runtime -d $jar
    if ($LASTEXITCODE -ne 0) { throw "Kotlin compilation failed ($LASTEXITCODE)." }
    & $java -cp "$jar;$JsonJar" uth.antiscam.ModelParityChecksKt $weights $fixtures
    if ($LASTEXITCODE -ne 0) { throw "Model parity check failed ($LASTEXITCODE)." }
} finally {
    if (Test-Path -LiteralPath $jar) { Remove-Item -LiteralPath $jar }
}
