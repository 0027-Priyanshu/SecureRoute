# syntax=docker/dockerfile:1

FROM eclipse-temurin:21-jdk-noble AS builder
WORKDIR /workspace

COPY gradlew gradle.properties ./
COPY gradle/ ./gradle/
COPY infra/docker/settings.backend.gradle.kts ./settings.gradle.kts
COPY backend/build.gradle.kts backend/gradle.lockfile ./backend/
COPY backend/src ./backend/src

RUN chmod +x ./gradlew \
    && ./gradlew :backend:bootJar --no-daemon -x test

FROM eclipse-temurin:21-jre-noble AS runtime
WORKDIR /app

RUN apt-get update \
    && apt-get install -y --no-install-recommends curl ca-certificates \
    && rm -rf /var/lib/apt/lists/* \
    && groupadd --system secureroute \
    && useradd --system --gid secureroute --no-create-home secureroute

COPY --from=builder /workspace/backend/build/libs/*.jar /app/app.jar
COPY infra/docker/entrypoint.sh /app/entrypoint.sh

RUN chmod 755 /app/entrypoint.sh \
    && chown -R secureroute:secureroute /app

USER secureroute

EXPOSE 8080

HEALTHCHECK --interval=30s --timeout=5s --start-period=45s --retries=3 \
    CMD curl -fsS "http://127.0.0.1:${PORT:-8080}/actuator/health" | grep -q '"status":"UP"' || exit 1

ENTRYPOINT ["/app/entrypoint.sh"]
