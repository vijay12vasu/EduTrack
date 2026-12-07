@echo off
setlocal
set "BASE_DIR=%~dp0"
if "%BASE_DIR:~-1%"=="\" set "BASE_DIR=%BASE_DIR:~0,-1%"

if not exist "%BASE_DIR%\.env" (
    echo [INFO] First-time run detected: executing scripts\setup.ps1...
    powershell -NoProfile -ExecutionPolicy Bypass -File "%BASE_DIR%\scripts\setup.ps1"
    if errorlevel 1 (
        echo [ERROR] Setup failed. Resolve the error above and retry.
        pause
        exit /b 1
    )
    echo.
    echo [IMPORTANT] Create your first Admin user before logging in as Admin by running:
    echo   powershell -ExecutionPolicy Bypass -File scripts\create-admin.ps1
    echo.
)

powershell -NoProfile -ExecutionPolicy Bypass -File "%BASE_DIR%\scripts\start-all.ps1" -OpenBrowser
if errorlevel 1 (
    echo [ERROR] Startup failed. Check logs\ for details.
    pause
    exit /b 1
)
exit /b 0
