@echo off
setlocal
cd /d "%~dp0"
if not exist ".venv\Scripts\python.exe" (
  echo Missing project Python. Run SETUP.bat before installing Android.
  exit /b 1
)
set "PYTHONDONTWRITEBYTECODE=1"
set "TEMP=%CD%\.gradle-local\.tmp"
set "TMP=%TEMP%"
set "ANDROID_USER_HOME=%CD%\.gradle-local\android"
if not exist "%TEMP%" mkdir "%TEMP%"
if not exist "%ANDROID_USER_HOME%" mkdir "%ANDROID_USER_HOME%"
if /i "%~1"=="--check-only" (
  ".venv\Scripts\python.exe" -B -m research.android_install --check-only
) else (
  ".venv\Scripts\python.exe" -B -m research.android_install
)
exit /b %ERRORLEVEL%
