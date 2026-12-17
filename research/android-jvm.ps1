# Offline JVM subset only. This does not replace Android lint, builds or device tests.
$ErrorActionPreference = 'Stop'
Set-Location (Split-Path -Parent $PSScriptRoot)
$cache = Join-Path $PWD '.gradle-local'
$lib = Get-ChildItem "$cache/wrapper/dists/gradle-8.7-bin/*/gradle-8.7/lib" -Directory |
    Where-Object { Test-Path (Join-Path $_.FullName 'kotlin-compiler-embeddable-1.9.22.jar') } |
    Select-Object -First 1 -ExpandProperty FullName
if (!$lib) { throw 'Gradle 8.7 distribution missing in local cache' }
$env:TEMP = $env:TMP = Join-Path $cache '.tmp'
$out = Join-Path $env:TEMP ('android-jvm-' + [guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $out | Out-Null
$main = 'app/src/main/java/com/uth/smsguard'
$tests = 'app/src/test/java/com/uth/smsguard'
& javac -encoding UTF-8 -d $out "$main/OfflineAdvice.java" "$tests/OfflineAdviceCheck.java"
if ($LASTEXITCODE) { throw 'javac failed' }
& java -cp $out com.uth.smsguard.OfflineAdviceCheck
if ($LASTEXITCODE) { throw 'Offline advice checks failed' }
$cp = "$lib/kotlin-stdlib-1.9.22.jar;$lib/junit-4.13.2.jar;$lib/hamcrest-core-1.3.jar"
$units = 'inbox/OfficialSources','permissions/ProtectionState','sms/GsmConcatHeader','sms/SmsAssembler'
$sources = foreach ($unit in $units) {
    "$main/platform/$unit.kt"
    "$tests/platform/${unit}Test.kt"
}
& java "-Djava.io.tmpdir=$out" -cp "$lib/*" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -classpath $cp -d $out "$main/platform/sms/SmsIngestion.kt" @sources
if ($LASTEXITCODE) { throw 'Kotlin JVM compilation failed' }
$classes = foreach ($unit in $units) { 'com.uth.smsguard.platform.' + $unit.Replace('/','.') + 'Test' }
& java -cp "$out;$cp" org.junit.runner.JUnitCore @classes
if ($LASTEXITCODE) { throw 'JVM tests failed' }
