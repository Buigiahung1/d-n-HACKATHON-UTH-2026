@echo off
setlocal
cd /d "%~dp0"
set "TEMP=%CD%\research\audio-cache"
set "TMP=%TEMP%"
set "HF_HUB_OFFLINE=1"
set "TRANSFORMERS_OFFLINE=1"
set "PYTHONDONTWRITEBYTECODE=1"
if not exist ".venv\Scripts\python.exe" (echo Missing project environment & exit /b 1)
".venv\Scripts\python.exe" -B -m research.product_check "%~1"
if "%ERRORLEVEL%"=="10" exit /b 0
if errorlevel 1 exit /b 1
if /i "%~1"=="--check" goto checkmodels
set "UTH_OPEN_SOC=1"
if /i "%~1"=="--no-browser" set "UTH_OPEN_SOC=0"
call START_DEMO.bat
exit /b %ERRORLEVEL%
:checkmodels
powershell.exe -NoProfile -File CHECK_MODELS.ps1
exit /b %ERRORLEVEL%
