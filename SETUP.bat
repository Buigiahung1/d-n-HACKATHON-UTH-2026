@echo off
cd /d "%~dp0"
setlocal
set "TEMP=%CD%\research\audio-cache"
set "TMP=%TEMP%"
set "PIP_CACHE_DIR=%TEMP%\pip"
set "HF_HOME=%TEMP%\hf"
if not exist "%TEMP%" mkdir "%TEMP%"
powershell.exe -NoProfile -File research\setup-v2.ps1
