@echo off
cd /d "%~dp0"
.venv\Scripts\python.exe -B -m api.zalo_probe --poll
