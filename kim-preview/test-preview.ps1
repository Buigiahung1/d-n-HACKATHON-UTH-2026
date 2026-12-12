param(
    [string]$JdkBin,
    [string]$KotlinBin
)

$ErrorActionPreference = 'Stop'
if ($JdkBin) { $env:Path = "$JdkBin;$env:Path" }
if ($KotlinBin) { $env:Path = "$KotlinBin;$env:Path" }

$java = Get-Command java.exe -CommandType Application -ErrorAction SilentlyContinue
$kotlinc = Get-Command kotlinc.bat -CommandType Application -ErrorAction SilentlyContinue
if (-not $java -or -not $kotlinc) {
    throw 'Install a JDK and the Kotlin command-line compiler, then add java and kotlinc to PATH.'
}

$mainSources = Join-Path $PSScriptRoot 'src/main/kotlin'
$sharedSources = Join-Path $PSScriptRoot '../shared/src/commonMain/kotlin'
$testSource = Join-Path $PSScriptRoot 'src/test/kotlin/uth/antiscam/PreviewChecks.kt'
$jar = Join-Path ([IO.Path]::GetTempPath()) ('kim-preview-' + [guid]::NewGuid() + '.jar')

try {
    & $kotlinc.Source $sharedSources $mainSources $testSource -include-runtime -d $jar
    if ($LASTEXITCODE -ne 0) { throw "Kotlin compilation failed ($LASTEXITCODE)." }

    & $java.Source -cp $jar uth.antiscam.PreviewChecksKt
    if ($LASTEXITCODE -ne 0) { throw "Preview checks failed ($LASTEXITCODE)." }
} finally {
    if (Test-Path -LiteralPath $jar) { Remove-Item -LiteralPath $jar }
}
