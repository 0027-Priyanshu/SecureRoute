#!/usr/bin/env bash
set -euo pipefail

# Map Railway / PaaS DATABASE_URL (postgres:// or postgresql://) to JDBC URL when SECUREROUTE_DB_URL is not explicitly set.
if [[ -z "${SECUREROUTE_DB_URL:-}" && -n "${DATABASE_URL:-}" ]]; then
    raw_url="${DATABASE_URL}"
    raw_url="${raw_url#postgresql://}"
    raw_url="${raw_url#postgres://}"

    creds_and_host="${raw_url%%/*}"
    db_and_query="${raw_url#*/}"

    if [[ "$creds_and_host" == *"@"* ]]; then
        creds="${creds_and_host%%@*}"
        host_port="${creds_and_host#*@}"
        url_user="${creds%%:*}"
        url_pass="${creds#*:}"
    else
        host_port="${creds_and_host}"
        url_user=""
        url_pass=""
    fi

    export SECUREROUTE_DB_URL="jdbc:postgresql://${host_port}/${db_and_query}"
    if [[ -z "${SECUREROUTE_DB_USERNAME:-}" && -n "$url_user" ]]; then
        export SECUREROUTE_DB_USERNAME="$url_user"
    fi
    if [[ -z "${SECUREROUTE_DB_PASSWORD:-}" && -n "$url_pass" ]]; then
        export SECUREROUTE_DB_PASSWORD="$url_pass"
    fi
fi

export SPRING_PROFILES_ACTIVE="${SPRING_PROFILES_ACTIVE:-prod}"

exec java \
    -XX:MaxRAMPercentage=75.0 \
    -XX:+ExitOnOutOfMemoryError \
    -Djava.security.egd=file:/dev/./urandom \
    ${JAVA_OPTS:-} \
    -jar /app/app.jar
