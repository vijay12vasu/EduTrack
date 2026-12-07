[CmdletBinding()]
param(
    [switch]$OpenBrowser
)

$ErrorActionPreference = "Stop"
. (Join-Path $PSScriptRoot "_common.ps1")

$repoRoot = Get-RepoRoot
$envValues = Import-EduTrackEnv -RepoRoot $repoRoot

Write-Host "==================================================" -ForegroundColor Cyan
Write-Host " EduTrack Platform Launcher" -ForegroundColor Cyan
Write-Host "==================================================" -ForegroundColor Cyan

# Validate JWT_SECRET and MongoDB before starting any service
if (-not (Test-JwtSecretValid -Secret $envValues["JWT_SECRET"])) {
    throw "Invalid JWT_SECRET in .env. Run .\scripts\setup.ps1 or configure a secret >= 32 chars."
}
$mongoUri = if ($envValues["MONGODB_URI"]) { $envValues["MONGODB_URI"] } else { "mongodb://localhost:27017/edutrack" }
if (-not (Test-MongoEndpoint -MongoUri $mongoUri)) {
    throw "MongoDB is not reachable at '$mongoUri'. Start MongoDB before launching EduTrack."
}

$mlPort = if ($envValues["ML_SERVICE_PORT"]) { [int]$envValues["ML_SERVICE_PORT"] } else { 8000 }
$eurekaPort = if ($envValues["EUREKA_PORT"]) { [int]$envValues["EUREKA_PORT"] } else { 8761 }
$userPort = if ($envValues["USER_SERVICE_PORT"]) { [int]$envValues["USER_SERVICE_PORT"] } else { 8081 }
$activityPort = if ($envValues["ACTIVITY_SERVICE_PORT"]) { [int]$envValues["ACTIVITY_SERVICE_PORT"] } else { 8082 }
$gwPort = if ($envValues["GATEWAY_PORT"]) { [int]$envValues["GATEWAY_PORT"] } else { 8080 }
$fePort = if ($envValues["FRONTEND_PORT"]) { [int]$envValues["FRONTEND_PORT"] } else { 5173 }

$venvPython = Join-Path $repoRoot "backend\ml-service\.venv\Scripts\python.exe"
if (-not (Test-Path $venvPython)) {
    throw "ML virtual environment missing at '$venvPython'. Run .\scripts\setup.ps1 first."
}

$logsDir = Join-Path $repoRoot "logs"
New-Item -ItemType Directory -Force -Path $logsDir | Out-Null
$pidFile = Join-Path $logsDir "pids.json"

if (Test-Path $pidFile) {
    $existing = Get-Content $pidFile -Raw | ConvertFrom-Json
    $stillRunning = $existing | Where-Object {
        try { $null = Get-Process -Id $_.pid -ErrorAction Stop; $true } catch { $false }
    }
    if ($stillRunning) {
        throw "EduTrack processes appear to be running already. Run .\scripts\stop-all.ps1 first."
    }
    Remove-Item $pidFile -Force -ErrorAction SilentlyContinue
}

foreach ($p in @($mlPort, $eurekaPort, $userPort, $activityPort, $gwPort, $fePort)) {
    if (Test-PortInUse -Port $p) {
        throw "Port $p is already in use. Stop the conflicting process or run .\scripts\stop-all.ps1."
    }
}

$trackedPids = New-Object System.Collections.ArrayList

function Start-TrackedService {
    param(
        [string]$Name,
        [string]$FilePath,
        [string[]]$ArgumentList,
        [string]$WorkingDirectory,
        [string]$LogName
    )
    $outLog = Join-Path $logsDir "$LogName.log"
    $errLog = Join-Path $logsDir "$LogName.err.log"
    Remove-Item $outLog, $errLog -Force -ErrorAction SilentlyContinue

    $proc = Start-Process -FilePath $FilePath -ArgumentList $ArgumentList -WorkingDirectory $WorkingDirectory `
        -WindowStyle Hidden -RedirectStandardOutput $outLog -RedirectStandardError $errLog -PassThru

    [void]$trackedPids.Add(@{
        name = $Name
        pid  = $proc.Id
        log  = $outLog
    })
    return $proc
}

try {
    # 1. FastAPI ML Service
    Write-Host "[1/5] Starting FastAPI ML Service (:$mlPort)..." -ForegroundColor Yellow
    $mlDir = Join-Path $repoRoot "backend\ml-service"
    $mlProc = Start-TrackedService -Name "ml-service" -FilePath $venvPython `
        -ArgumentList @("-m", "uvicorn", "main:app", "--host", "127.0.0.1", "--port", "$mlPort") `
        -WorkingDirectory $mlDir -LogName "ml-service"
    Wait-ServiceHttp -Name "ML Service" -Url "http://127.0.0.1:$mlPort/health" -TimeoutSeconds 60 -Process $mlProc -LogFile (Join-Path $logsDir "ml-service.log") | Out-Null
    Write-Host "  [UP] ML Service" -ForegroundColor Green

    # 2. Eureka Server
    Write-Host "[2/5] Starting Eureka Server (:$eurekaPort)..." -ForegroundColor Yellow
    $eurekaDir = Join-Path $repoRoot "backend\eureka-server"
    $eurekaProc = Start-TrackedService -Name "eureka-server" -FilePath "cmd.exe" `
        -ArgumentList @("/c", "mvnw.cmd -q spring-boot:run") `
        -WorkingDirectory $eurekaDir -LogName "eureka-server"
    Wait-ServiceHttp -Name "Eureka Server" -Url "http://127.0.0.1:$eurekaPort/actuator/health" -TimeoutSeconds 120 -Process $eurekaProc -LogFile (Join-Path $logsDir "eureka-server.log") | Out-Null
    Write-Host "  [UP] Eureka Server" -ForegroundColor Green

    # 3. User Service & Activity Service
    Write-Host "[3/5] Starting User (:$userPort) & Activity (:$activityPort) Services..." -ForegroundColor Yellow
    $userDir = Join-Path $repoRoot "backend\user-service"
    $activityDir = Join-Path $repoRoot "backend\activity-service"

    $userProc = Start-TrackedService -Name "user-service" -FilePath "cmd.exe" `
        -ArgumentList @("/c", "mvnw.cmd -q spring-boot:run") `
        -WorkingDirectory $userDir -LogName "user-service"
    $activityProc = Start-TrackedService -Name "activity-service" -FilePath "cmd.exe" `
        -ArgumentList @("/c", "mvnw.cmd -q spring-boot:run") `
        -WorkingDirectory $activityDir -LogName "activity-service"

    Wait-ServiceHttp -Name "User Service" -Url "http://127.0.0.1:$userPort/actuator/health" -TimeoutSeconds 150 -Process $userProc -LogFile (Join-Path $logsDir "user-service.log") | Out-Null
    Wait-ServiceHttp -Name "Activity Service" -Url "http://127.0.0.1:$activityPort/actuator/health" -TimeoutSeconds 150 -Process $activityProc -LogFile (Join-Path $logsDir "activity-service.log") | Out-Null

    # Ensure both microservices are registered in Eureka before Gateway routes traffic
    $regDeadline = (Get-Date).AddSeconds(60)
    $registered = $false
    while ((Get-Date) -lt $regDeadline) {
        try {
            $appsXml = (Invoke-WebRequest -Uri "http://127.0.0.1:$eurekaPort/eureka/apps" -UseBasicParsing -TimeoutSec 3).Content
            if ($appsXml -match "USER-SERVICE" -and $appsXml -match "ACTIVITY-SERVICE") {
                $registered = $true
                break
            }
        }
        catch { }
        Start-Sleep -Milliseconds 1500
    }
    if (-not $registered) {
        Write-Warning "Services are healthy but still completing Eureka registration; continuing startup."
    }
    Write-Host "  [UP] User & Activity Services" -ForegroundColor Green

    # 4. API Gateway
    Write-Host "[4/5] Starting API Gateway (:$gwPort)..." -ForegroundColor Yellow
    $gwDir = Join-Path $repoRoot "backend\api-gateway"
    $gwProc = Start-TrackedService -Name "api-gateway" -FilePath "cmd.exe" `
        -ArgumentList @("/c", "mvnw.cmd -q spring-boot:run") `
        -WorkingDirectory $gwDir -LogName "api-gateway"
    Wait-ServiceHttp -Name "API Gateway" -Url "http://127.0.0.1:$gwPort/actuator/health" -TimeoutSeconds 120 -Process $gwProc -LogFile (Join-Path $logsDir "api-gateway.log") | Out-Null

    # Wait until Gateway discovery cache routes requests to User/Activity (returns 405/401 instead of 503)
    $routeDeadline = (Get-Date).AddSeconds(45)
    while ((Get-Date) -lt $routeDeadline) {
        try {
            Invoke-WebRequest -Uri "http://127.0.0.1:$gwPort/api/auth/login" -UseBasicParsing -TimeoutSec 3 -ErrorAction Stop | Out-Null
            break
        }
        catch {
            $status = $null
            if ($_.Exception.Response) {
                $status = [int]$_.Exception.Response.StatusCode
            }
            if ($status -and $status -ne 503 -and $status -ne 502) {
                break
            }
            Start-Sleep -Milliseconds 1200
        }
    }
    Write-Host "  [UP] API Gateway" -ForegroundColor Green

    # 5. Frontend
    $feDir = Join-Path $repoRoot "frontend\edutrack-react-app"
    $hasHashInPath = $repoRoot.Contains("#")
    $feCmd = "npm run dev -- --port $fePort --host 127.0.0.1"
    if ($hasHashInPath) {
        Write-Host "[5/5] Detected '#' in workspace path; starting Frontend via Vite preview (:$fePort)..." -ForegroundColor Yellow
        if (-not (Test-Path (Join-Path $feDir "dist"))) {
            Write-Host "  Building dist/ before starting preview..."
            Push-Location $feDir
            try { cmd /c "npm run build" | Out-Null } finally { Pop-Location }
        }
        $feCmd = "npm run preview -- --port $fePort --host 127.0.0.1"
    }
    else {
        Write-Host "[5/5] Starting React Frontend (:$fePort)..." -ForegroundColor Yellow
    }

    $feProc = Start-TrackedService -Name "frontend" -FilePath "cmd.exe" `
        -ArgumentList @("/c", $feCmd) `
        -WorkingDirectory $feDir -LogName "frontend"
    Wait-ServiceHttp -Name "Frontend" -Url "http://localhost:$fePort" -TimeoutSeconds 60 -Process $feProc -LogFile (Join-Path $logsDir "frontend.log") | Out-Null
    Write-Host "  [UP] Frontend" -ForegroundColor Green

    $trackedPids | ConvertTo-Json | Set-Content -Path $pidFile -Encoding UTF8

    Write-Host "`n==================================================" -ForegroundColor Cyan
    Write-Host " EduTrack is UP and running!" -ForegroundColor Green
    Write-Host "   Frontend    : http://localhost:$fePort" -ForegroundColor White
    Write-Host "   API Gateway : http://localhost:$gwPort" -ForegroundColor White
    Write-Host "   Eureka      : http://localhost:$eurekaPort" -ForegroundColor White
    Write-Host "   ML Health   : http://127.0.0.1:$mlPort/health" -ForegroundColor White
    Write-Host "   Logs        : logs\" -ForegroundColor Gray
    Write-Host "   Stop all    : .\scripts\stop-all.ps1" -ForegroundColor Gray
    Write-Host "==================================================" -ForegroundColor Cyan

    if ($OpenBrowser) {
        Start-Process "http://localhost:$fePort" | Out-Null
    }
}
catch {
    Write-Host "`n[ERROR] Startup failed: $($_.Exception.Message)" -ForegroundColor Red
    Write-Host "Stopping any partially started EduTrack services..." -ForegroundColor Yellow
    $trackedPids | ConvertTo-Json | Set-Content -Path $pidFile -Encoding UTF8
    & (Join-Path $PSScriptRoot "stop-all.ps1")
    throw
}
