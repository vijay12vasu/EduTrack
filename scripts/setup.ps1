[CmdletBinding()]
param()

$ErrorActionPreference = "Stop"
. (Join-Path $PSScriptRoot "_common.ps1")

$repoRoot = Get-RepoRoot
Write-Host "==================================================" -ForegroundColor Cyan
Write-Host " EduTrack Setup & Build Verification" -ForegroundColor Cyan
Write-Host "==================================================" -ForegroundColor Cyan

# 1. Prerequisite Checks
Write-Host "`n[1/5] Checking prerequisites..." -ForegroundColor Yellow

# Java 21+
$javaCmd = Get-Command java -ErrorAction SilentlyContinue
if (-not $javaCmd) {
    throw "Java is not installed or not in PATH. Please install JDK 21+ (e.g., Eclipse Temurin 21)."
}
$javaVerOut = (cmd /c "java -version 2>&1") -join "`n"
if ($javaVerOut -match 'version "(\d+)(?:\.(\d+))?') {
    $javaMajor = if ([int]$Matches[1] -eq 1 -and $Matches[2]) { [int]$Matches[2] } else { [int]$Matches[1] }
    if ($javaMajor -lt 21) {
        throw "Java 21+ is required, but detected Java $javaMajor.`n$javaVerOut"
    }
    Write-Host "  [OK] Java $javaMajor detected" -ForegroundColor Green
}
else {
    throw "Unable to parse Java version output:`n$javaVerOut"
}

# Node.js 18+ and npm
$nodeCmd = Get-Command node -ErrorAction SilentlyContinue
$npmCmd = Get-Command npm -ErrorAction SilentlyContinue
if (-not $nodeCmd -or -not $npmCmd) {
    throw "Node.js (18+) and npm are required. Please install Node.js LTS."
}
$nodeVer = (node -v).Trim()
if ($nodeVer -match '^v(\d+)\.') {
    $nodeMajor = [int]$Matches[1]
    if ($nodeMajor -lt 18) {
        throw "Node.js 18+ is required, but found $nodeVer."
    }
}
$npmVer = (npm -v).Trim()
Write-Host "  [OK] Node.js $nodeVer / npm $npmVer" -ForegroundColor Green

# Python 3.10+
$pythonExe = $null
foreach ($candidate in @("python", "python3")) {
    $cmd = Get-Command $candidate -ErrorAction SilentlyContinue
    if ($cmd) {
        $pyVerOut = (cmd /c "$candidate --version 2>&1") -join " "
        if ($pyVerOut -match 'Python (\d+)\.(\d+)\.(\d+)') {
            $pyMaj = [int]$Matches[1]
            $pyMin = [int]$Matches[2]
            if ($pyMaj -eq 3 -and $pyMin -ge 10) {
                $pythonExe = $candidate
                Write-Host "  [OK] $pyVerOut" -ForegroundColor Green
                break
            }
        }
    }
}
if (-not $pythonExe) {
    throw "Python 3.10+ is required and must be available on PATH."
}

# 2. Configure .env
Write-Host "`n[2/5] Configuring environment (.env)..." -ForegroundColor Yellow
$envExamplePath = Join-Path $repoRoot ".env.example"
$envPath = Join-Path $repoRoot ".env"

if (-not (Test-Path $envExamplePath)) {
    throw "Missing .env.example at '$envExamplePath'."
}

if (-not (Test-Path $envPath)) {
    $bytes = New-Object byte[] 32
    $rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
    try {
        $rng.GetBytes($bytes)
    }
    finally {
        $rng.Dispose()
    }
    $generatedSecret = ([System.BitConverter]::ToString($bytes) -replace "-", "").ToLowerInvariant()

    $templateContent = [System.IO.File]::ReadAllText($envExamplePath)
    $newEnvContent = $templateContent -replace "JWT_SECRET=.*", "JWT_SECRET=$generatedSecret"
    [System.IO.File]::WriteAllText($envPath, $newEnvContent, [System.Text.UTF8Encoding]::new($false))
    Write-Host "  [OK] Created .env from .env.example with a fresh 64-char random JWT_SECRET." -ForegroundColor Green
}
else {
    Write-Host "  [OK] Existing .env preserved." -ForegroundColor Green
}

$envValues = Import-EduTrackEnv -RepoRoot $repoRoot
if (-not (Test-JwtSecretValid -Secret $envValues["JWT_SECRET"])) {
    throw "JWT_SECRET in .env is missing, still set to a placeholder, or shorter than 32 characters."
}

$mongoUri = if ($envValues["MONGODB_URI"]) { $envValues["MONGODB_URI"] } else { "mongodb://localhost:27017/edutrack" }
if (-not (Test-MongoEndpoint -MongoUri $mongoUri)) {
    throw "MongoDB is not reachable for URI '$mongoUri'. Start your MongoDB service first (e.g. 'net start MongoDB' as Administrator) and re-run setup."
}
Write-Host "  [OK] MongoDB reachable ($mongoUri)" -ForegroundColor Green

# 3. Python ML Service Virtualenv & Model
Write-Host "`n[3/5] Setting up Python ML service (.venv + model)..." -ForegroundColor Yellow
$mlDir = Join-Path $repoRoot "backend\ml-service"
$venvDir = Join-Path $mlDir ".venv"
$venvPython = Join-Path $venvDir "Scripts\python.exe"

if (-not (Test-Path $venvPython)) {
    Write-Host "  Creating virtual environment at backend\ml-service\.venv..."
    & $pythonExe -m venv $venvDir
    if ($LASTEXITCODE -ne 0) {
        throw "Failed to create Python virtual environment."
    }
}

& $venvPython -m pip install --upgrade pip --quiet
if ($LASTEXITCODE -ne 0) { throw "Failed to upgrade pip in ML venv." }

& $venvPython -m pip install -r (Join-Path $mlDir "requirements.txt") --quiet
if ($LASTEXITCODE -ne 0) { throw "Failed to install ML service requirements." }

# Install lightweight MongoDB + bcrypt drivers for scripts/create-admin.ps1
& $venvPython -m pip install "pymongo>=4.6.0" "bcrypt>=4.1.0" --quiet
if ($LASTEXITCODE -ne 0) { throw "Failed to install admin bootstrap helper packages (pymongo, bcrypt)." }

Push-Location $mlDir
try {
    $modelCheckCode = @'
import os, warnings, joblib
from sklearn.exceptions import InconsistentVersionWarning
from train import train_model

model_path = os.path.join("models", "score_predictor.joblib")
retrain = not os.path.exists(model_path)
if not retrain:
    try:
        with warnings.catch_warnings():
            warnings.simplefilter("error", InconsistentVersionWarning)
            model = joblib.load(model_path)
        print("Verified existing ML model:", type(model).__name__)
    except Exception as exc:
        print("Retraining ML model cleanly:", exc)
        retrain = True
if retrain:
    model = train_model()
    print("Trained fresh ML model:", type(model).__name__)
'@
    $modelCheckCode | & $venvPython -
    if ($LASTEXITCODE -ne 0) { throw "Failed to verify or train ML score predictor model." }
}
finally {
    Pop-Location
}
Write-Host "  [OK] ML service environment and RandomForestRegressor model ready." -ForegroundColor Green

# 4. Frontend Dependencies & Production Build
Write-Host "`n[4/5] Installing frontend dependencies and building..." -ForegroundColor Yellow
$frontendDir = Join-Path $repoRoot "frontend\edutrack-react-app"
Push-Location $frontendDir
try {
    cmd /c "npm install"
    if ($LASTEXITCODE -ne 0) { throw "npm install failed." }
    cmd /c "npm run build"
    if ($LASTEXITCODE -ne 0) { throw "Frontend production build failed." }
}
finally {
    Pop-Location
}
Write-Host "  [OK] Frontend dependencies installed and built." -ForegroundColor Green

# 5. Pre-compile Backend Spring Boot Services
Write-Host "`n[5/5] Pre-compiling backend microservices (Maven)..." -ForegroundColor Yellow
$services = @("eureka-server", "api-gateway", "user-service", "activity-service")
foreach ($svc in $services) {
    $svcDir = Join-Path $repoRoot "backend\$svc"
    Write-Host "  Compiling $svc..."
    Push-Location $svcDir
    try {
        cmd /c ".\mvnw.cmd -q -DskipTests compile test-compile"
        if ($LASTEXITCODE -ne 0) { throw "Maven compile failed for $svc." }
    }
    finally {
        Pop-Location
    }
}
Write-Host "  [OK] All 4 Java microservices compiled cleanly." -ForegroundColor Green

Write-Host "`n==================================================" -ForegroundColor Cyan
Write-Host " Setup Complete!" -ForegroundColor Green
Write-Host " Next Steps:" -ForegroundColor Cyan
Write-Host "   1. Create your first Admin account (once per database):" -ForegroundColor White
Write-Host "        .\scripts\create-admin.ps1" -ForegroundColor Gray
Write-Host "   2. Start the full EduTrack platform:" -ForegroundColor White
Write-Host "        .\scripts\start-all.ps1" -ForegroundColor Gray
Write-Host "==================================================" -ForegroundColor Cyan
