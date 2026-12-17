@echo off
setlocal
cd /d "%~dp0"
set "TEMP=%CD%\research\audio-cache"
set "TMP=%TEMP%"
set "TRANSFORMERS_OFFLINE=1"
set "HF_HUB_OFFLINE=1"
set "OPENBLAS_NUM_THREADS=1"
set "OMP_NUM_THREADS=1"
set "PYTHONUTF8=1"
set "PYTHONPATH="
".venv\Scripts\python.exe" -B -m research.vivo_session --competition-local
if errorlevel 1 pause
