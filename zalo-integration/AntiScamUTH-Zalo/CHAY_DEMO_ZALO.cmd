@echo off
setlocal
cd /d "%~dp0"
if not exist ".venv\Scripts\python.exe" (
  py -3.12 -m venv .venv
  if errorlevel 1 goto :fail
)
".venv\Scripts\python.exe" -c "import torch, numpy" >nul 2>&1
if errorlevel 1 (
  echo Dang cai PyTorch CPU va NumPy cho lan chay dau...
  ".venv\Scripts\python.exe" -m pip install torch --index-url https://download.pytorch.org/whl/cpu
  if errorlevel 1 goto :fail
  ".venv\Scripts\python.exe" -m pip install numpy
  if errorlevel 1 goto :fail
)
".venv\Scripts\python.exe" DEMO_ZALO.py
if errorlevel 1 goto :fail
pause
exit /b 0
:fail
echo Kiem tra Python 3.12, ket noi mang va dong loi phia tren.
pause
exit /b 1
