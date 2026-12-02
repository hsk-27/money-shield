# ============================================================================
# MONERO-SHEILD 1-CLICK LAUNCH SCRIPT (POWERSHELL)
# Starts Python Risk Microservice (:5050) & Java 23 Backend (:8080)
# ============================================================================

Write-Host "============================================================================" -ForegroundColor Cyan
Write-Host "   STARTING MONERO-SHEILD INTELLIGENT FRAUD ENGINE" -ForegroundColor Green
Write-Host "============================================================================" -ForegroundColor Cyan

$CurrentDir = Split-Path -Parent $MyInvocation.MyCommand.Path

# 1. Start Python AI Risk Microservice in Background
Write-Host "`n[1/3] Launching Python Risk Microservice on port 5050..." -ForegroundColor Yellow
$PythonProcess = Start-Process python -ArgumentList "$CurrentDir\python-risk-engine\engine.py" -PassThru -WindowStyle Hidden
Write-Host "  ✓ Python Microservice Process ID: $($PythonProcess.Id)" -ForegroundColor Green

# 2. Compile Java Backend if target is missing
if (-not (Test-Path "$CurrentDir\java-backend\target\classes")) {
    Write-Host "`n[2/3] Compiling Java 23 Backend with Maven..." -ForegroundColor Yellow
    Push-Location "$CurrentDir\java-backend"
    mvn clean compile -q
    Pop-Location
} else {
    Write-Host "`n[2/3] Java Backend classes verified." -ForegroundColor Green
}

# 3. Open Dashboard in Default Browser
Start-Process "http://localhost:8080"

# 4. Start Java 23 Backend
Write-Host "`n[3/3] Starting Java 23 Backend Server..." -ForegroundColor Yellow
Push-Location "$CurrentDir\java-backend"
mvn exec:java -Dexec.mainClass="com.monerosheild.MoneroSheildApplication"
Pop-Location

# Cleanup on exit
if ($PythonProcess -and -not $PythonProcess.HasExited) {
    Stop-Process -Id $PythonProcess.Id -Force
}
