#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
PID_FILE="${ROOT_DIR}/.secureroute/backend.pid"
BACKEND_PORT="${SECUREROUTE_BACKEND_PORT:-8080}"

stopped=false

if [[ -f "${PID_FILE}" ]]; then
    pid="$(cat "${PID_FILE}" 2>/dev/null || true)"
    if [[ -n "$pid" ]] && kill -0 "$pid" 2>/dev/null; then
        echo "[SecureRoute] Stopping local backend (PID ${pid})..."
        kill -TERM "$pid"
        for _ in $(seq 1 15); do
            if ! kill -0 "$pid" 2>/dev/null; then
                break
            fi
            sleep 1
        done
        if kill -0 "$pid" 2>/dev/null; then
            kill -KILL "$pid" 2>/dev/null || true
        fi
        stopped=true
    fi
    rm -f "${PID_FILE}"
fi

if [[ "$stopped" != "true" ]]; then
    port_pid="$(lsof -tiTCP:${BACKEND_PORT} -sTCP:LISTEN 2>/dev/null | head -n 1 || true)"
    if [[ -n "$port_pid" ]]; then
        port_cmd="$(ps -p "$port_pid" -o command= 2>/dev/null || true)"
        if [[ "$port_cmd" == *"backend-0.1.0-SNAPSHOT.jar"* || "$port_cmd" == *"com.secureroute.backend"* ]]; then
            echo "[SecureRoute] Stopping SecureRoute backend on port ${BACKEND_PORT} (PID ${port_pid})..."
            kill -TERM "$port_pid"
            stopped=true
        fi
    fi
fi

if [[ "$stopped" == "true" ]]; then
    echo "[SecureRoute] Local backend stopped. PostgreSQL service left running."
else
    echo "[SecureRoute] No running SecureRoute local backend found."
fi
