[CmdletBinding()]
param(
    [string]$Name,
    [string]$Email,
    [string]$Password
)

$ErrorActionPreference = "Stop"
. (Join-Path $PSScriptRoot "_common.ps1")

function ConvertFrom-SecureStringPlain {
    param([System.Security.SecureString]$Secure)
    $bstr = [System.Runtime.InteropServices.Marshal]::SecureStringToBSTR($Secure)
    try {
        return [System.Runtime.InteropServices.Marshal]::PtrToStringAuto($bstr)
    }
    finally {
        [System.Runtime.InteropServices.Marshal]::ZeroFreeBSTR($bstr)
    }
}

$repoRoot = Get-RepoRoot
$envValues = Import-EduTrackEnv -RepoRoot $repoRoot
$mongoUri = if ($envValues["MONGODB_URI"]) { $envValues["MONGODB_URI"] } else { "mongodb://localhost:27017/edutrack" }

$venvPython = Join-Path $repoRoot "backend\ml-service\.venv\Scripts\python.exe"
if (-not (Test-Path $venvPython)) {
    throw "Python virtual environment not found at '$venvPython'. Run .\scripts\setup.ps1 first."
}

if (-not (Test-MongoEndpoint -MongoUri $mongoUri)) {
    throw "MongoDB is not reachable at '$mongoUri'. Start MongoDB first."
}

Write-Host "==================================================" -ForegroundColor Cyan
Write-Host " EduTrack First-Admin Bootstrap" -ForegroundColor Cyan
Write-Host "==================================================" -ForegroundColor Cyan

if ([string]::IsNullOrWhiteSpace($Name)) {
    $Name = (Read-Host "Admin Full Name").Trim()
}
else {
    $Name = $Name.Trim()
}
if ([string]::IsNullOrWhiteSpace($Name)) {
    throw "Admin Full Name cannot be empty."
}

if ([string]::IsNullOrWhiteSpace($Email)) {
    $Email = (Read-Host "Admin Email").Trim().ToLowerInvariant()
}
else {
    $Email = $Email.Trim().ToLowerInvariant()
}
if ($Email -notmatch "^[^@\s]+@[^@\s]+\.[^@\s]+$") {
    throw "Invalid email address '$Email'."
}

if ([string]::IsNullOrWhiteSpace($Password)) {
    $sec1 = Read-Host "Admin Password (min 8 chars)" -AsSecureString
    $sec2 = Read-Host "Confirm Admin Password" -AsSecureString
    $p1 = ConvertFrom-SecureStringPlain -Secure $sec1
    $p2 = ConvertFrom-SecureStringPlain -Secure $sec2
    if ($p1 -cne $p2) {
        throw "Passwords do not match."
    }
    $Password = $p1
}
if ($Password.Length -lt 8) {
    throw "Password must be at least 8 characters."
}

$pyScript = @'
import os
import sys
from datetime import datetime, timezone
import bcrypt
from pymongo import MongoClient
from pymongo.errors import DuplicateKeyError

mongo_uri = os.environ["EDUTRACK_BOOT_MONGO_URI"]
full_name = os.environ["EDUTRACK_BOOT_NAME"].strip()
email = os.environ["EDUTRACK_BOOT_EMAIL"].strip().lower()
password = os.environ["EDUTRACK_BOOT_PASSWORD"]

client = MongoClient(mongo_uri, serverSelectionTimeoutMS=5000)
db = client.get_default_database(default="edutrack")
users = db["users"]

if users.find_one({"email": email}):
    print(f"ERROR: An account with email '{email}' already exists in database '{db.name}'.", file=sys.stderr)
    sys.exit(2)

# Generate $2a$10$ BCrypt hash compatible with Spring Security BCryptPasswordEncoder
password_hash = bcrypt.hashpw(
    password.encode("utf-8"),
    bcrypt.gensalt(rounds=10, prefix=b"2a")
).decode("utf-8")

now = datetime.now(timezone.utc)
doc = {
    "fullName": full_name,
    "email": email,
    "passwordHash": password_hash,
    "role": "ADMIN",
    "createdAt": now,
    "updatedAt": now,
    "_class": "com.edutrack.userservice.domain.User",
}

try:
    res = users.insert_one(doc)
except DuplicateKeyError:
    print(f"ERROR: An account with email '{email}' already exists.", file=sys.stderr)
    sys.exit(2)

print(f"Admin account created successfully:")
print(f"  Database : {db.name}")
print(f"  User ID  : {res.inserted_id}")
print(f"  Name     : {full_name}")
print(f"  Email    : {email}")
print(f"  Role     : ADMIN")
'@

[System.Environment]::SetEnvironmentVariable("EDUTRACK_BOOT_MONGO_URI", $mongoUri, "Process")
[System.Environment]::SetEnvironmentVariable("EDUTRACK_BOOT_NAME", $Name, "Process")
[System.Environment]::SetEnvironmentVariable("EDUTRACK_BOOT_EMAIL", $Email, "Process")
[System.Environment]::SetEnvironmentVariable("EDUTRACK_BOOT_PASSWORD", $Password, "Process")

try {
    $pyScript | & $venvPython -
    if ($LASTEXITCODE -ne 0) {
        throw "Failed to create Admin user (exit code $LASTEXITCODE)."
    }
}
finally {
    [System.Environment]::SetEnvironmentVariable("EDUTRACK_BOOT_MONGO_URI", $null, "Process")
    [System.Environment]::SetEnvironmentVariable("EDUTRACK_BOOT_NAME", $null, "Process")
    [System.Environment]::SetEnvironmentVariable("EDUTRACK_BOOT_EMAIL", $null, "Process")
    [System.Environment]::SetEnvironmentVariable("EDUTRACK_BOOT_PASSWORD", $null, "Process")
    $Password = $null
}
