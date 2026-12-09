#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
RUNTIME_DIR="${ROOT_DIR}/.secureroute"
LOG_DIR="${RUNTIME_DIR}/logs"
PID_FILE="${RUNTIME_DIR}/backend.pid"
LOG_FILE="${LOG_DIR}/backend.log"
PG_LOG_FILE="${LOG_DIR}/postgres.log"
JAR_FILE="${ROOT_DIR}/backend/build/libs/backend-0.1.0-SNAPSHOT.jar"

DB_HOST="${SECUREROUTE_DB_HOST:-127.0.0.1}"
DB_PORT="${SECUREROUTE_DB_PORT:-5433}"
DB_NAME="${SECUREROUTE_DB_NAME:-secureroute}"
DB_USER="${SECUREROUTE_DB_USERNAME:-priyanshu}"
BACKEND_PORT="${SECUREROUTE_BACKEND_PORT:-8080}"
HEALTH_URL="http://127.0.0.1:${BACKEND_PORT}/actuator/health"

mkdir -p "${LOG_DIR}"
chmod 700 "${RUNTIME_DIR}" "${LOG_DIR}"

find_pg_bin() {
    if command -v pg_isready >/dev/null 2>&1 && command -v psql >/dev/null 2>&1; then
        dirname "$(command -v pg_isready)"
        return 0
    fi
    for candidate in \
        "/opt/homebrew/opt/postgresql@16/bin" \
        "/usr/local/opt/postgresql@16/bin" \
        "/opt/homebrew/bin" \
        "/usr/local/bin"; do
        if [[ -x "${candidate}/pg_isready" && -x "${candidate}/psql" ]]; then
            echo "${candidate}"
            return 0
        fi
    done
    return 1
}

find_java_bin() {
    if [[ -n "${JAVA_HOME:-}" && -x "${JAVA_HOME}/bin/java" ]]; then
        echo "${JAVA_HOME}/bin/java"
        return 0
    fi
    if [[ -x "/opt/homebrew/opt/openjdk@21/bin/java" ]]; then
        echo "/opt/homebrew/opt/openjdk@21/bin/java"
        return 0
    fi
    if command -v java >/dev/null 2>&1; then
        command -v java
        return 0
    fi
    return 1
}

find_adb_bin() {
    if command -v adb >/dev/null 2>&1; then
        command -v adb
        return 0
    fi
    if [[ -x "${HOME}/Library/Android/sdk/platform-tools/adb" ]]; then
        echo "${HOME}/Library/Android/sdk/platform-tools/adb"
        return 0
    fi
    return 1
}

setup_adb_reverse_for_physical_devices() {
    local adb_bin
    if ! adb_bin="$(find_adb_bin)"; then
        return 0
    fi
    local serials
    serials="$("$adb_bin" devices | awk 'NR>1 && $2=="device" && $1 !~ /^emulator-/ {print $1}')"
    if [[ -n "$serials" ]]; then
        while IFS= read -r serial; do
            [[ -z "$serial" ]] && continue
            if "$adb_bin" -s "$serial" reverse "tcp:${BACKEND_PORT}" "tcp:${BACKEND_PORT}" >/dev/null 2>&1; then
                echo "[SecureRoute] Configured adb reverse tcp:${BACKEND_PORT} -> tcp:${BACKEND_PORT} for physical device ${serial}"
            fi
        done <<< "$serials"
    fi
}

verify_flyway_and_db() {
    local pg_bin="$1"
    local applied_count
    applied_count="$("${pg_bin}/psql" -h "$DB_HOST" -p "$DB_PORT" -U "$DB_USER" -d "$DB_NAME" -tAc \
        "SELECT COUNT(*) FROM flyway_schema_history WHERE success = true;" 2>/dev/null || echo "0")"
    if [[ "${applied_count:-0}" -lt 2 ]]; then
        echo "[SecureRoute] ERROR: Flyway migrations are incomplete in database '${DB_NAME}' (applied=${applied_count})." >&2
        echo "[SecureRoute] Inspect backend log: ${LOG_FILE}" >&2
        return 1
    fi
    echo "[SecureRoute] Verified PostgreSQL '${DB_NAME}' connectivity and ${applied_count} Flyway migrations."
}

print_failure_logs() {
    echo "[SecureRoute] --- Last 40 lines of ${LOG_FILE} ---" >&2
    if [[ -f "${LOG_FILE}" ]]; then
        tail -n 40 "${LOG_FILE}" >&2 || true
    else
        echo "(log file not yet created)" >&2
    fi
    echo "[SecureRoute] ------------------------------------------" >&2
    echo "[SecureRoute] Recovery: check ${LOG_FILE}, ensure PostgreSQL 16 is running on ${DB_HOST}:${DB_PORT}, or run ./infra/local/stop-local-stack.sh and retry." >&2
}

if ! PG_BIN="$(find_pg_bin)"; then
    echo "[SecureRoute] ERROR: PostgreSQL 16 client tools (pg_isready, psql) not found." >&2
    echo "[SecureRoute] Recovery: install PostgreSQL 16 via Homebrew (brew install postgresql@16) and start it." >&2
    exit 1
fi

# 1. Start PostgreSQL only if not already accepting connections
if "${PG_BIN}/pg_isready" -h "$DB_HOST" -p "$DB_PORT" >/dev/null 2>&1; then
    echo "[SecureRoute] PostgreSQL is already running on ${DB_HOST}:${DB_PORT}."
else
    echo "[SecureRoute] PostgreSQL is not running on ${DB_HOST}:${DB_PORT}; starting postgresql@16..."
    if command -v brew >/dev/null 2>&1 && brew list postgresql@16 >/dev/null 2>&1; then
        brew services start postgresql@16 >/dev/null
    elif [[ -x "${PG_BIN}/pg_ctl" && -d "/opt/homebrew/var/postgresql@16" ]]; then
        "${PG_BIN}/pg_ctl" -D "/opt/homebrew/var/postgresql@16" -l "${PG_LOG_FILE}" start >/dev/null
    else
        echo "[SecureRoute] ERROR: Unable to auto-start PostgreSQL 16 (no Homebrew postgresql@16 service found)." >&2
        echo "[SecureRoute] Recovery: start PostgreSQL on ${DB_HOST}:${DB_PORT} manually and re-run." >&2
        exit 1
    fi

    pg_ready=false
    for _ in $(seq 1 20); do
        if "${PG_BIN}/pg_isready" -h "$DB_HOST" -p "$DB_PORT" >/dev/null 2>&1; then
            pg_ready=true
            break
        fi
        sleep 1
    done
    if [[ "$pg_ready" != "true" ]]; then
        echo "[SecureRoute] ERROR: PostgreSQL failed to accept connections on ${DB_HOST}:${DB_PORT} within 20s." >&2
        echo "[SecureRoute] Recovery: run 'brew services restart postgresql@16' and check logs." >&2
        exit 1
    fi
    echo "[SecureRoute] PostgreSQL started and accepting connections on ${DB_HOST}:${DB_PORT}."
fi

# Ensure target dev database exists
if ! "${PG_BIN}/psql" -h "$DB_HOST" -p "$DB_PORT" -U "$DB_USER" -d postgres -tAc \
    "SELECT 1 FROM pg_database WHERE datname='${DB_NAME}';" | grep -q "1"; then
    echo "[SecureRoute] Creating missing local database '${DB_NAME}'..."
    "${PG_BIN}/createdb" -h "$DB_HOST" -p "$DB_PORT" -U "$DB_USER" "$DB_NAME"
fi

# 2. Prevent duplicate backend processes
if [[ -f "${PID_FILE}" ]]; then
    existing_pid="$(cat "${PID_FILE}" 2>/dev/null || true)"
    if [[ -n "$existing_pid" ]] && kill -0 "$existing_pid" 2>/dev/null; then
        if curl -fsS "${HEALTH_URL}" 2>/dev/null | grep -q '"status":"UP"'; then
            echo "[SecureRoute] Backend is already running (PID ${existing_pid}) and healthy at ${HEALTH_URL}."
            verify_flyway_and_db "${PG_BIN}"
            setup_adb_reverse_for_physical_devices
            exit 0
        else
            echo "[SecureRoute] Found tracked PID ${existing_pid} without healthy actuator response; stopping stale process..."
            kill -TERM "$existing_pid" 2>/dev/null || true
            sleep 2
            kill -KILL "$existing_pid" 2>/dev/null || true
        fi
    fi
    rm -f "${PID_FILE}"
fi

# Check if port is already bound by an untracked process
port_pid="$(lsof -tiTCP:${BACKEND_PORT} -sTCP:LISTEN 2>/dev/null | head -n 1 || true)"
if [[ -n "$port_pid" ]]; then
    port_cmd="$(ps -p "$port_pid" -o command= 2>/dev/null || true)"
    if [[ "$port_cmd" == *"backend-0.1.0-SNAPSHOT.jar"* || "$port_cmd" == *"com.secureroute.backend"* ]] \
        && curl -fsS "${HEALTH_URL}" 2>/dev/null | grep -q '"status":"UP"'; then
        echo "$port_pid" > "${PID_FILE}"
        echo "[SecureRoute] Adopted healthy SecureRoute backend already listening on port ${BACKEND_PORT} (PID ${port_pid})."
        verify_flyway_and_db "${PG_BIN}"
        setup_adb_reverse_for_physical_devices
        exit 0
    fi
    echo "[SecureRoute] ERROR: Port ${BACKEND_PORT} is already in use by another process (PID ${port_pid}: ${port_cmd})." >&2
    echo "[SecureRoute] Recovery: stop PID ${port_pid} or free port ${BACKEND_PORT} before launching SecureRoute." >&2
    exit 1
fi

# 3. Verify bootJar artifact and start detached backend
if [[ ! -f "${JAR_FILE}" ]]; then
    echo "[SecureRoute] ERROR: Backend JAR not found at ${JAR_FILE}. Run './gradlew :backend:bootJar' first." >&2
    exit 1
fi

if ! JAVA_BIN="$(find_java_bin)"; then
    echo "[SecureRoute] ERROR: Java 21 runtime not found." >&2
    exit 1
fi

echo "[SecureRoute] Starting Spring Boot backend (dev profile) in background..."
echo "[SecureRoute] Logs: ${LOG_FILE}"

SPRING_PROFILES_ACTIVE=dev \
PORT="${BACKEND_PORT}" \
SECUREROUTE_DB_URL="jdbc:postgresql://${DB_HOST}:${DB_PORT}/${DB_NAME}" \
SECUREROUTE_DB_USERNAME="${DB_USER}" \
nohup "${JAVA_BIN}" -jar "${JAR_FILE}" < /dev/null >> "${LOG_FILE}" 2>&1 &
NEW_PID=$!
echo "${NEW_PID}" > "${PID_FILE}"

# 4. Wait for real /actuator/health UP and early-exit detection
healthy=false
for _ in $(seq 1 45); do
    if ! kill -0 "${NEW_PID}" 2>/dev/null; then
        echo "[SecureRoute] ERROR: Backend process (PID ${NEW_PID}) exited unexpectedly during startup." >&2
        rm -f "${PID_FILE}"
        print_failure_logs
        exit 1
    fi
    if curl -fsS "${HEALTH_URL}" 2>/dev/null | grep -q '"status":"UP"'; then
        healthy=true
        break
    fi
    sleep 1
done

if [[ "$healthy" != "true" ]]; then
    echo "[SecureRoute] ERROR: Backend did not report healthy at ${HEALTH_URL} within 45 seconds." >&2
    kill -TERM "${NEW_PID}" 2>/dev/null || true
    rm -f "${PID_FILE}"
    print_failure_logs
    exit 1
fi

verify_flyway_and_db "${PG_BIN}"
setup_adb_reverse_for_physical_devices
echo "[SecureRoute] Backend ready (PID ${NEW_PID}) at http://127.0.0.1:${BACKEND_PORT}"
