@echo off
setlocal
cd /d "%~dp0" || exit /b 1
powershell.exe -NoProfile -File "%~dp0START_VIVO_DEMO.ps1"
if errorlevel 1 pause
