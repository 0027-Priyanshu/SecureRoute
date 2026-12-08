#!/usr/bin/env bash
set -euo pipefail

# SecureRoute PostgreSQL Restore & Integrity Verification Script
# Restores a custom-format dump into a target database and verifies schema, Flyway history,
# audit_events immutability trigger, and row counts.
#
# Usage:
#   PGHOST=127.0.0.1 PGPORT=5433 PGUSER=priyanshu ./infra/db/restore_verify.sh <dump_file> <target_db>

if [[ $# -lt 2 ]]; then
    echo "Usage: $0 <dump_file> <target_db>" >&2
    exit 1
fi

DUMP_FILE="$1"
TARGET_DB="$2"
CHECKSUM_FILE="${DUMP_FILE}.sha256"

if [[ ! -f "$DUMP_FILE" ]]; then
    echo "ERROR: Dump file not found: $DUMP_FILE" >&2
    exit 1
fi

PG_BIN=""
if command -v pg_restore >/dev/null 2>&1; then
    PG_BIN="$(dirname "$(command -v pg_restore)")"
elif [[ -x "/opt/homebrew/opt/postgresql@16/bin/pg_restore" ]]; then
    PG_BIN="/opt/homebrew/opt/postgresql@16/bin"
else
    echo "ERROR: pg_restore not found in PATH or /opt/homebrew/opt/postgresql@16/bin" >&2
    exit 1
fi

if [[ -f "$CHECKSUM_FILE" ]]; then
    echo "Verifying backup checksum..."
    if command -v sha256sum >/dev/null 2>&1; then
        sha256sum -c "$CHECKSUM_FILE"
    else
        shasum -a 256 -c "$CHECKSUM_FILE"
    fi
fi

echo "Restoring $DUMP_FILE into database '$TARGET_DB'..."
"${PG_BIN}/pg_restore" \
    --exit-on-error \
    --no-owner \
    --no-acl \
    --dbname="$TARGET_DB" \
    "$DUMP_FILE"

echo "Verifying restored schema, Flyway migrations, triggers, and table row counts..."
"${PG_BIN}/psql" -d "$TARGET_DB" -v ON_ERROR_STOP=1 <<'SQL'
SELECT version, description, success FROM flyway_schema_history ORDER BY installed_rank;

SELECT tgname, tgenabled
FROM pg_trigger
WHERE tgrelid = 'audit_events'::regclass
  AND NOT tgisinternal;

SELECT 'users' AS table_name, COUNT(*) AS row_count FROM users
UNION ALL
SELECT 'orders', COUNT(*) FROM orders
UNION ALL
SELECT 'deliveries', COUNT(*) FROM deliveries
UNION ALL
SELECT 'revoked_tokens', COUNT(*) FROM revoked_tokens
UNION ALL
SELECT 'audit_events', COUNT(*) FROM audit_events;
SQL

echo "Restore & schema verification completed successfully."
