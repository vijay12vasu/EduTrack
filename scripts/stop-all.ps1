[CmdletBinding()]
param()

$ErrorActionPreference = "Stop"
. (Join-Path $PSScriptRoot "_common.ps1")

$repoRoot = Get-RepoRoot
$pidFile = Join-Path $repoRoot "logs\pids.json"

Write-Host "==================================================" -ForegroundColor Cyan
Write-Host " EduTrack Safe Shutdown" -ForegroundColor Cyan
Write-Host "==================================================" -ForegroundColor Cyan

if (-not (Test-Path $pidFile)) {
    Write-Host "No active PID registry found at '$pidFile'. Nothing to stop." -ForegroundColor Yellow
    return
}

$entries = Get-Content $pidFile -Raw | ConvertFrom-Json
if ($entries -isnot [System.Array]) {
    $entries = @($entries)
}

foreach ($entry in $entries) {
    $procId = [int]$entry.pid
    $name = $entry.name
    $proc = Get-Process -Id $procId -ErrorAction SilentlyContinue
    if ($proc) {
        # /T terminates child Java/Node/Python processes launched via cmd.exe /mvnw cleanly
        cmd /c "taskkill /PID $procId /T /F >nul 2>&1"
        Write-Host "  [STOPPED] $name (PID $procId)" -ForegroundColor Green
    }
    else {
        Write-Host "  [ALREADY EXITED] $name (PID $procId)" -ForegroundColor Gray
    }
}

Remove-Item $pidFile -Force -ErrorAction SilentlyContinue
Write-Host "`nAll EduTrack services stopped. MongoDB was left untouched." -ForegroundColor Cyan
