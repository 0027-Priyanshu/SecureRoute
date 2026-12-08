#!/usr/bin/env bash
set -euo pipefail

# SecureRoute PostgreSQL Logical Backup Script (Custom compressed format + SHA-256 checksum)
# Usage:
#   DATABASE_URL="postgresql://user:pass@host:5432/secureroute" ./infra/db/backup.sh [output_dir]
#   or pass PGHOST, PGPORT, PGUSER, PGPASSWORD, PGDATABASE in environment.

PG_BIN=""
if command -v pg_dump >/dev/null 2>&1; then
    PG_BIN="$(dirname "$(command -v pg_dump)")"
elif [[ -x "/opt/homebrew/opt/postgresql@16/bin/pg_dump" ]]; then
    PG_BIN="/opt/homebrew/opt/postgresql@16/bin"
else
    echo "ERROR: pg_dump not found in PATH or /opt/homebrew/opt/postgresql@16/bin" >&2
    exit 1
fi

OUTPUT_DIR="${1:-./backups}"
mkdir -p "$OUTPUT_DIR"
chmod 700 "$OUTPUT_DIR"

TIMESTAMP="$(date -u +%Y%m%dT%H%M%SZ)"
DUMP_FILE="${OUTPUT_DIR}/secureroute_${TIMESTAMP}.dump"
CHECKSUM_FILE="${DUMP_FILE}.sha256"

if [[ -n "${DATABASE_URL:-}" ]]; then
    "${PG_BIN}/pg_dump" --format=custom --no-owner --no-acl --file="$DUMP_FILE" "$DATABASE_URL"
else
    "${PG_BIN}/pg_dump" --format=custom --no-owner --no-acl --file="$DUMP_FILE"
fi

if command -v sha256sum >/dev/null 2>&1; then
    sha256sum "$DUMP_FILE" > "$CHECKSUM_FILE"
else
    shasum -a 256 "$DUMP_FILE" > "$CHECKSUM_FILE"
fi

chmod 600 "$DUMP_FILE" "$CHECKSUM_FILE"
echo "Backup created: $DUMP_FILE"
echo "Checksum written: $CHECKSUM_FILE"
cat "$CHECKSUM_FILE"
