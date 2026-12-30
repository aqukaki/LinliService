@echo off
setlocal
echo Starting Linli... http://127.0.0.1:5173/login
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "%~dp0Start-Demo.ps1" -OpenBrowser
if errorlevel 1 (
    echo Startup failed. Check the message above and .local logs.
    pause
    exit /b 1
)

