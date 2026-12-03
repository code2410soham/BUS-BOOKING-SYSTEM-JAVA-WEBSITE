# Aeroline Travels — Dev Startup Script (PowerShell)
# Usage: .\start-dev.ps1
# Starts the Spring Boot backend and Vite frontend concurrently.

$ErrorActionPreference = "Stop"
$root = $PSScriptRoot

# ── 0. Clean up stale processes on ports 8080 & 5173 ───────────────────────────
$stalePids = (Get-NetTCPConnection -LocalPort 8080,5173 -ErrorAction SilentlyContinue).OwningProcess | Sort-Object -Unique
foreach ($p in $stalePids) {
    if ($p -gt 0) {
        Stop-Process -Id $p -Force -ErrorAction SilentlyContinue
        Write-Host "Stopped stale process PID $p" -ForegroundColor DarkYellow
    }
}

Write-Host ""
Write-Host "=====================================================" -ForegroundColor Cyan
Write-Host "  AEROLINE TRAVELS — Dev Server Startup" -ForegroundColor Cyan
Write-Host "=====================================================" -ForegroundColor Cyan
Write-Host ""

# ── 1. Backend ─────────────────────────────────────────────────────────────────
Write-Host "[1/2] Starting Spring Boot backend on http://localhost:8080 ..." -ForegroundColor Yellow

$mvn = "C:\Users\SOHAM BAHIRAT\.tools\apache-maven-3.9.9\bin\mvn.cmd"
if (-not (Test-Path $mvn)) {
    # Fall back to PATH
    $mvn = "mvn"
}

$backendJob = Start-Job -Name "AerolineBackend" -ScriptBlock {
    param($dir, $mvnCmd)
    Set-Location $dir
    & $mvnCmd spring-boot:run
} -ArgumentList "$root\backend", $mvn

Write-Host "   Backend job started (Job ID: $($backendJob.Id))" -ForegroundColor Green

# ── 2. Wait for backend readiness ──────────────────────────────────────────────
Write-Host "[…] Waiting for backend to be ready on port 8080..." -ForegroundColor DarkGray
$maxWait = 90          # seconds
$waited  = 0
$ready   = $false
while ($waited -lt $maxWait) {
    Start-Sleep 2
    $waited += 2
    try {
        $r = Invoke-WebRequest -Uri "http://localhost:8080/actuator/health" -UseBasicParsing -TimeoutSec 2 -ErrorAction SilentlyContinue
        if ($r.StatusCode -eq 200) { $ready = $true; break }
    } catch {}
    Write-Host "   Waiting… ($waited s)" -ForegroundColor DarkGray
}

if ($ready) {
    Write-Host "   Backend is UP." -ForegroundColor Green
} else {
    Write-Host "   WARNING: Backend did not respond within $maxWait s. It may still be starting." -ForegroundColor Yellow
}

# ── 3. Frontend ────────────────────────────────────────────────────────────────
Write-Host "[2/2] Starting Vite frontend on http://localhost:5173 ..." -ForegroundColor Yellow

$frontendJob = Start-Job -Name "AerolineFrontend" -ScriptBlock {
    param($dir)
    Set-Location $dir
    npm run dev
} -ArgumentList "$root\frontend"

Write-Host "   Frontend job started (Job ID: $($frontendJob.Id))" -ForegroundColor Green

# ── 4. Summary ─────────────────────────────────────────────────────────────────
Start-Sleep 3
Write-Host ""
Write-Host "=====================================================" -ForegroundColor Cyan
Write-Host "  Services are running:" -ForegroundColor Cyan
Write-Host "    Backend  -> http://localhost:8080" -ForegroundColor White
Write-Host "    Frontend -> http://localhost:5173" -ForegroundColor White
Write-Host "=====================================================" -ForegroundColor Cyan
Start-Process "http://localhost:5173"
Write-Host ""
Write-Host "  To view logs:" -ForegroundColor Cyan
Write-Host "    Receive-Job -Name AerolineBackend  -Keep" -ForegroundColor DarkGray
Write-Host "    Receive-Job -Name AerolineFrontend -Keep" -ForegroundColor DarkGray
Write-Host ""
Write-Host "  To stop both servers:" -ForegroundColor Cyan
Write-Host "    Stop-Job -Name AerolineBackend, AerolineFrontend" -ForegroundColor DarkGray
Write-Host "    Remove-Job -Name AerolineBackend, AerolineFrontend" -ForegroundColor DarkGray
Write-Host "=====================================================" -ForegroundColor Cyan
Write-Host ""

# Keep script alive so logs can be streamed if desired
# (Press Ctrl+C to exit — jobs will keep running in background)
Write-Host "Press Ctrl+C to exit this window. Background jobs continue running." -ForegroundColor DarkGray
Wait-Job -Name "AerolineBackend", "AerolineFrontend"
