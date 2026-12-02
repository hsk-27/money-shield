#!/usr/bin/env bash
# ============================================================================
# MONEY-SHIELD 1-CLICK LAUNCH SCRIPT (LINUX / MACOS)
# Starts Python Risk Microservice (:5050) & Java 23 Backend (:8080)
# ============================================================================

set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PYTHON_BIN="${PYTHON_BIN:-python3}"

cleanup() {
  if [[ -n "${PYTHON_PID:-}" ]] && kill -0 "$PYTHON_PID" 2>/dev/null; then
    echo ""
    echo "Stopping Python Risk Microservice (PID: $PYTHON_PID)..."
    kill "$PYTHON_PID" 2>/dev/null || true
  fi
}
trap cleanup EXIT INT TERM

echo "============================================================================"
echo "   STARTING MONEY-SHIELD INTELLIGENT FRAUD ENGINE"
echo "============================================================================"

echo ""
echo "[1/3] Launching Python Risk Microservice on port 5050..."
"$PYTHON_BIN" "$ROOT_DIR/python-risk-engine/engine.py" &
PYTHON_PID=$!
echo "  Python Microservice PID: $PYTHON_PID"

if [[ ! -d "$ROOT_DIR/java-backend/target/classes" ]]; then
  echo ""
  echo "[2/3] Compiling Java 23 Backend with Maven..."
  (cd "$ROOT_DIR/java-backend" && mvn clean compile -q)
else
  echo ""
  echo "[2/3] Java Backend classes verified."
fi

echo ""
echo "[3/3] Starting Java 23 Backend Server on http://localhost:8080 ..."
cd "$ROOT_DIR/java-backend"
mvn exec:java -Dexec.mainClass="com.moneyshield.MoneyShieldApplication"
