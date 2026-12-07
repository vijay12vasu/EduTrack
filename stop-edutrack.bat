@echo off
setlocal
set "BASE_DIR=%~dp0"
if "%BASE_DIR:~-1%"=="\" set "BASE_DIR=%BASE_DIR:~0,-1%"

powershell -NoProfile -ExecutionPolicy Bypass -File "%BASE_DIR%\scripts\stop-all.ps1"
pause
