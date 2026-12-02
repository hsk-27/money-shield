@echo off
title Monero-Sheild Transaction & Fraud Engine
echo ============================================================================
echo   STARTING MONERO-SHEILD INTELLIGENT FRAUD ENGINE
echo ============================================================================

REM 1. Start Python engine in background
echo [1/3] Starting Python Risk Engine on port 5050...
start /B python python-risk-engine\engine.py

REM 2. Launch browser to dashboard
timeout /t 2 /nobreak >nul
start http://localhost:8080

REM 3. Run Java backend
echo [2/3] Launching Java 23 Backend on port 8080...
cd java-backend
mvn exec:java -Dexec.mainClass="com.monerosheild.MoneroSheildApplication"
pause
