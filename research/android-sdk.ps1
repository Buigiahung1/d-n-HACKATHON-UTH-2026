param([string]$SdkRoot = (Join-Path (Split-Path -Parent $PSScriptRoot) 'tools/android-sdk'), [switch]$CheckOnly)
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$env:GRADLE_USER_HOME = Join-Path $root '.gradle-local'
$env:ANDROID_USER_HOME = Join-Path $env:GRADLE_USER_HOME 'android'
$env:TEMP = $env:TMP = Join-Path $env:GRADLE_USER_HOME '.tmp'
$env:ANDROID_HOME = $env:ANDROID_SDK_ROOT = $SdkRoot
# An unmatched quote in Windows PATH breaks Gradle's test JVM -Djava.library.path.
$env:Path = (($env:Path -split ';' | ForEach-Object { $_.Trim('"') }) -join ';')
if ($CheckOnly) {
    Get-Command java, javac | Select-Object Name, Source
    $missing = @()
    foreach ($item in 'cmdline-tools/latest/bin/sdkmanager.bat','platforms/android-35/android.jar','platform-tools/adb.exe','build-tools/34.0.0/aapt2.exe','build-tools/35.0.0/apksigner.bat','licenses/android-sdk-license') {
        if (!(Test-Path (Join-Path $SdkRoot $item))) { $missing += $item }
    }
    if ($missing) { throw "Missing under $SdkRoot : $($missing -join ', ')" }
    Write-Host 'SDK prerequisites present; build not yet verified.'
    return
}
New-Item -ItemType Directory -Force -Path $env:TEMP,$env:ANDROID_USER_HOME | Out-Null
# For interactive use only: review the official Android SDK terms at the prompt.
$manager = Join-Path $SdkRoot 'cmdline-tools/latest/bin/sdkmanager.bat'
if (!(Test-Path -LiteralPath $manager)) {
    [xml]$index=(Invoke-WebRequest -UseBasicParsing 'https://dl.google.com/android/repository/repository2-1.xml').Content
    $package=$index.SelectSingleNode("//*[local-name()='remotePackage' and @path='cmdline-tools;latest']")
    if (!$package) { throw 'Download command-line tools from https://developer.android.com/studio' }
    $archive=$package.SelectSingleNode(".//*[local-name()='archive'][*[local-name()='host-os']='windows']/*[local-name()='complete']")
    $name=[string]$archive.url
    if ($name -notmatch '^commandlinetools-win-[0-9]+_latest\.zip$') { throw 'Unexpected SDK package' }
    $temp=Join-Path $SdkRoot ('.bootstrap-' + [guid]::NewGuid().ToString())
    New-Item -ItemType Directory -Path $temp | Out-Null
    $file=Join-Path $temp $name
    Invoke-WebRequest -UseBasicParsing ("https://dl.google.com/android/repository/"+$name) -OutFile $file
    $sum=$archive.SelectSingleNode("*[local-name()='checksum']").InnerText.Trim()
    $algorithm=if ($sum.Length -eq 64) {'SHA256'} else {'SHA1'}
    if ((Get-FileHash -LiteralPath $file -Algorithm $algorithm).Hash -ne $sum) { throw 'SDK checksum mismatch' }
    Expand-Archive -LiteralPath $file -DestinationPath $temp
    $parent=Join-Path $SdkRoot 'cmdline-tools'
    New-Item -ItemType Directory -Force $parent | Out-Null
    $dest=Join-Path $parent 'latest'
    if (Test-Path -LiteralPath $dest) { throw 'Incomplete SDK already present; choose a different SdkRoot' }
    Move-Item -LiteralPath (Join-Path $temp 'cmdline-tools') -Destination $dest
}
$env:ANDROID_HOME=$SdkRoot
if (!(Test-Path "$SdkRoot/licenses/android-sdk-license")) {
    & $manager "--sdk_root=$SdkRoot" --licenses
    if ($LASTEXITCODE) { throw 'Review license prompts before continuing' }
}
$packages = @{'platform-tools'='platform-tools/adb.exe'; 'platforms;android-35'='platforms/android-35/android.jar'; 'build-tools;34.0.0'='build-tools/34.0.0/aapt2.exe'; 'build-tools;35.0.0'='build-tools/35.0.0/apksigner.bat'}
foreach ($package in $packages.Keys) {
    if (Test-Path (Join-Path $SdkRoot $packages[$package])) { continue }
    & $manager "--sdk_root=$SdkRoot" $package
    if ($LASTEXITCODE) { throw "Missing package: $package" }
}
Set-Location (Split-Path -Parent $PSScriptRoot)
$env:GRADLE_USER_HOME=Join-Path $PWD '.gradle-local'
& .\gradlew.bat --no-daemon :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleDemo :app:assembleRelease
if ($LASTEXITCODE) { throw 'Build failed' }
Get-ChildItem app/build/outputs/apk -Recurse -Filter '*.apk' | Get-FileHash -Algorithm SHA256
