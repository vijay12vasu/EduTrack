Set-StrictMode -Version Latest

function Get-RepoRoot {
    return (Split-Path -Parent $PSScriptRoot)
}

function Import-EduTrackEnv {
    param(
        [string]$RepoRoot = (Get-RepoRoot)
    )

    $envPath = Join-Path $RepoRoot ".env"
    if (-not (Test-Path $envPath)) {
        throw ".env file not found at '$envPath'. Run .\scripts\setup.ps1 first."
    }

    $values = @{}
    foreach ($rawLine in [System.IO.File]::ReadAllLines($envPath)) {
        $line = $rawLine.Trim()
        if ([string]::IsNullOrWhiteSpace($line) -or $line.StartsWith("#")) {
            continue
        }
        $eqIdx = $line.IndexOf("=")
        if ($eqIdx -lt 1) {
            continue
        }
        $key = $line.Substring(0, $eqIdx).Trim()
        $val = $line.Substring($eqIdx + 1).Trim()
        if (($val.StartsWith('"') -and $val.EndsWith('"')) -or ($val.StartsWith("'") -and $val.EndsWith("'"))) {
            if ($val.Length -ge 2) {
                $val = $val.Substring(1, $val.Length - 2)
            }
        }
        [System.Environment]::SetEnvironmentVariable($key, $val, "Process")
        $values[$key] = $val
    }
    return $values
}

function Test-JwtSecretValid {
    param(
        [string]$Secret
    )
    if ([string]::IsNullOrWhiteSpace($Secret)) {
        return $false
    }
    if ($Secret -like "replace-with-*") {
        return $false
    }
    return ($Secret.Length -ge 32)
}

function Test-MongoEndpoint {
    param(
        [string]$MongoUri = "mongodb://localhost:27017/edutrack"
    )

    if ($MongoUri -match "^mongodb\+srv://") {
        return $true
    }

    $mongoHost = "localhost"
    $mongoPort = 27017
    if ($MongoUri -match "^mongodb://(?:[^@/]+@)?([^:/?,]+)(?::(\d+))?") {
        $mongoHost = $Matches[1]
        if ($Matches[2]) {
            $mongoPort = [int]$Matches[2]
        }
    }

    $client = $null
    try {
        $client = New-Object System.Net.Sockets.TcpClient
        $iar = $client.BeginConnect($mongoHost, $mongoPort, $null, $null)
        $connected = $iar.AsyncWaitHandle.WaitOne(2000, $false)
        if ($connected -and $client.Connected) {
            $client.EndConnect($iar)
            return $true
        }
        return $false
    }
    catch {
        return $false
    }
    finally {
        if ($client) {
            $client.Dispose()
        }
    }
}

function Test-PortInUse {
    param(
        [int]$Port
    )
    $client = $null
    try {
        $client = New-Object System.Net.Sockets.TcpClient
        $iar = $client.BeginConnect("127.0.0.1", $Port, $null, $null)
        $connected = $iar.AsyncWaitHandle.WaitOne(300, $false)
        if ($connected -and $client.Connected) {
            $client.EndConnect($iar)
            return $true
        }
        return $false
    }
    catch {
        return $false
    }
    finally {
        if ($client) {
            $client.Dispose()
        }
    }
}

function Wait-ServiceHttp {
    param(
        [Parameter(Mandatory = $true)][string]$Name,
        [Parameter(Mandatory = $true)][string]$Url,
        [int]$TimeoutSeconds = 120,
        [System.Diagnostics.Process]$Process = $null,
        [string]$LogFile = ""
    )

    $deadline = (Get-Date).AddSeconds($TimeoutSeconds)
    while ((Get-Date) -lt $deadline) {
        if ($Process -and $Process.HasExited) {
            $msg = "$Name exited unexpectedly with code $($Process.ExitCode)."
            if ($LogFile -and (Test-Path $LogFile)) {
                $tail = (Get-Content $LogFile -Tail 25 -ErrorAction SilentlyContinue) -join "`n"
                $msg += "`n--- Last lines of $LogFile ---`n$tail"
            }
            throw $msg
        }

        try {
            $resp = Invoke-WebRequest -Uri $Url -UseBasicParsing -TimeoutSec 3 -ErrorAction Stop
            if ($resp.StatusCode -ge 200 -and $resp.StatusCode -lt 300) {
                return $true
            }
        }
        catch {
            Start-Sleep -Milliseconds 1200
        }
    }

    $timeoutMsg = "Timed out waiting for $Name at $Url after ${TimeoutSeconds}s."
    if ($LogFile -and (Test-Path $LogFile)) {
        $tail = (Get-Content $LogFile -Tail 25 -ErrorAction SilentlyContinue) -join "`n"
        $timeoutMsg += "`n--- Last lines of $LogFile ---`n$tail"
    }
    throw $timeoutMsg
}
