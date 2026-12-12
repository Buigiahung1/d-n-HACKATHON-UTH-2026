param(
 [Parameter(Mandatory=$true)][ValidateSet('check','setup','assets','smoke','train','setup-zalo','bot','evaluate')][string]$Action,
 [ValidateSet('scenario','sms')][string]$Task='scenario',
 [ValidateRange(1,4)][int]$BatchSize=2,
 [string]$TextArchive='',
 [string]$EvaluationCsv='',
 [int]$Port=8004,
 [switch]$EnableAutoReply,
 [switch]$ReplyUnverified,
 [switch]$WithPhoBERT
)
$ErrorActionPreference='Stop'
$base=$PSScriptRoot
$root=Split-Path -Parent $base
$py=Join-Path $root '.venv-dl\Scripts\python.exe'
if (-not (Test-Path -LiteralPath $py)) {
  if ($Action -in @('bot','setup-zalo')) {
    $systemPython=Get-Command python -ErrorAction SilentlyContinue
    if (-not $systemPython) {throw 'Python 3 is required to start the Zalo bot'}
    $py=$systemPython.Source
  } else {throw 'Create .venv-dl before running model training or evaluation'}
}
$env:PYTHONUTF8='1'
$assets=Join-Path $base 'local_assets'
$runs=Join-Path $base 'local_runs'
$proof=Join-Path $base 'local_evidence'
function Run-Py { param([string[]]$Arguments) Write-Host ('Python step: ' + $Arguments[0]); & $py @Arguments; if ($LASTEXITCODE -ne 0) { throw 'Python step failed; see output above' } }
function Check-Java { Write-Host 'Checking Java (required by RDRSegmenter)...'; if (-not (Get-Command java -ErrorAction SilentlyContinue)) {throw 'Java missing. Install JDK 17, reopen PowerShell, then repeat.'}; & java -version; if ($LASTEXITCODE -ne 0) {throw 'Java failed'} }
Write-Host ('AntiScamUTH V3 action: '+$Action)
switch ($Action) {
 'check' {
  New-Item -ItemType Directory -Path $proof -Force | Out-Null
  Run-Py @('-m','pip','check')
  Run-Py @('-u',(Join-Path $base 'verify_local.py'))
 }
 'setup' {
  Check-Java
  Write-Host 'Installing only into .venv-dl; existing torch is not in requirements.'
  Run-Py @('-m','pip','install','--no-cache-dir','--progress-bar','on','-r',(Join-Path $base 'requirements-phobert.txt'))
  Run-Py @('-m','pip','check')
  Run-Py @('-c',"import torch, transformers, py_vncorenlp; print('CUDA:',torch.cuda.is_available(),'Transformers:',transformers.__version__)")
 }
 'assets' { Check-Java; Run-Py @('-u',(Join-Path $base 'phobert_assets.py'),'--folder',$assets) }
 'smoke' {
  Check-Java; New-Item -ItemType Directory -Path $runs -Force | Out-Null
  $arg=@('-u',(Join-Path $base 'phobert_train.py'),'--root',$root,'--assets',$assets,'--out',(Join-Path $runs ('smoke-'+$Task+'-'+(Get-Date -Format 'yyyyMMdd-HHmmss'))),'--task',$Task,'--batch-size',[string]$BatchSize,'--smoke')
  if ($TextArchive) {$arg+=@('--archive',$TextArchive)}; Run-Py $arg
 }
 'train' {
  Check-Java; New-Item -ItemType Directory -Path $runs -Force | Out-Null
  $out=Join-Path $runs ('phobert-'+$Task)
  if (Test-Path -LiteralPath $out) {throw 'Training run already exists. Preserve it and choose another output manually.'}
  $arg=@('-u',(Join-Path $base 'phobert_train.py'),'--root',$root,'--assets',$assets,'--out',$out,'--task',$Task,'--batch-size',[string]$BatchSize)
  if ($TextArchive) {$arg+=@('--archive',$TextArchive)}
  Run-Py $arg
 }
 'setup-zalo' {
  if (Test-Path -LiteralPath (Join-Path $root 'zalo-service\node_modules\zca-js\package.json')) {Write-Host 'Existing SDK found; no install needed.'}
  else { & npm.cmd install --prefix (Join-Path $base 'connector') --no-audit --no-fund; if ($LASTEXITCODE -ne 0) {throw 'SDK installation failed'} }
 }
 'bot' {
  $arg=@('-u',(Join-Path $base 'launch_bot.py'),'--root',$root,'--port',[string]$Port)
  if ($EnableAutoReply) {$arg+='--auto-test'}
  if ($ReplyUnverified) {$arg+='--reply-unverified'}
  if ($WithPhoBERT) {$arg+=@('--phobert-run',(Join-Path $runs ('phobert-'+$Task)),'--phobert-assets',$assets)}
  Run-Py $arg
 }
 'evaluate' {
  if (-not $EvaluationCsv) {throw 'Provide -EvaluationCsv path to reviewed consented real Zalo CSV'}
  $arg=@('-u',(Join-Path $base 'evaluate_zalo.py'),'--root',$root,'--csv',$EvaluationCsv)
  if ($TextArchive) {$arg+=@('--archive',$TextArchive)}
  if ($WithPhoBERT) {$arg+=@('--phobert-run',(Join-Path $runs ('phobert-'+$Task)),'--phobert-assets',$assets)}
  Run-Py $arg
 }
}
