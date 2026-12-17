@echo off
cd /d "%~dp0"
setlocal
set "TEMP=%CD%\research\audio-cache"
set "TMP=%TEMP%"
set "HF_HUB_OFFLINE=1"
if not exist ".venv\Scripts\python.exe" (echo Missing Python environment & exit /b 1)
powershell.exe -NoProfile -File CHECK_MODELS.ps1
if errorlevel 1 exit /b 1
set "ZALO_MODE=off"
if defined ZALO_BOT_TOKEN if defined ZALO_COMPETITION_IDS set "ZALO_MODE=poll"
if "%ZALO_MODE%"=="off" echo Zalo offline: private bot configuration missing.
call START_ANTISCAM.bat
