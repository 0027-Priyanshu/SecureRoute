# SecureRoute — Reproducible Backend Deployment

## 1. Container & PaaS Artifacts

- `Dockerfile` — Multi-stage build (`eclipse-temurin:21-jdk-noble` builder -> `eclipse-temurin:21-jre-noble` minimal runtime), non-root `secureroute` OS user, `curl` healthcheck on `/actuator/health`.
- `.dockerignore` — Excludes `.git`, `app/`, `.env*`, keystores, and local build outputs from the Docker build context.
- `infra/docker/settings.backend.gradle.kts` — Isolates `:backend` inside the Docker builder stage so no Android SDK is required to package the backend JAR.
- `infra/docker/entrypoint.sh` — Maps Railway/PaaS `DATABASE_URL` into `SECUREROUTE_DB_URL` when unset while preserving explicit least-privilege `secureroute_app` credentials, sets container-aware JVM memory bounds (`-XX:MaxRAMPercentage=75.0`), and uses `exec java` for proper `SIGTERM` graceful shutdown.
- `railway.toml` — Configures Railway Dockerfile builder, `/actuator/health` readiness gate (`120s` timeout), and `ON_FAILURE` restart policy.

---

## 2. Cloud Deployment Status: **BLOCKED (External Provider Account/Token Required)**

- **Local Tooling Status:** `docker`, `railway`, `render`, and `flyctl` CLIs are **not installed** on this workstation, and no Railway account, `RAILWAY_TOKEN`, or public domain is provisioned.
- **Verified Locally:**
  - `./gradlew :backend:bootJar` built `backend/build/libs/backend-0.1.0-SNAPSHOT.jar` successfully.
  - Executed `backend-0.1.0-SNAPSHOT.jar` live under `SPRING_PROFILES_ACTIVE=prod` against PostgreSQL 16 (`secureroute_prod_sim`) with least-privilege `secureroute_app`:
    - `GET /actuator/health` -> `200` `{"groups":["liveness","readiness"],"status":"UP"}` (`show-details: never`)
    - `POST /api/auth/register` -> `200`
    - `POST /api/orders` -> `201` (verified `pg_advisory_xact_lock` + `audit_events` `INSERT`)
    - `GET /api/admin/audit-events` (customer) -> `403` (`{"status":403,"error":"Access denied","correlationId":"prod-verify-admin-1"}`)
    - `POST /api/auth/logout` -> `204`, followed by `GET /api/orders` -> `401` (`{"status":401,"error":"Authentication required","correlationId":"prod-verify-reuse-1"}`)
    - `SIGTERM` shutdown cleanly drained JPA `EntityManagerFactory` and `HikariPool-1`.
    - Console output emitted structured ECS JSON (`"ecs":{"version":"8.11"}`).
- **Blocked Until Provisioned:**
  - `docker build` image compilation on a Docker daemon / GitHub Actions runner.
  - `railway up` deployment to a live `https://<service>.up.railway.app` URL.

---

## 3. Exact Cloud Deployment Runbook (Railway)

1. Provision a Railway project with a **PostgreSQL 16** service and a **Docker Web Service** linked to this Git repository.
2. Run Flyway migrations (once under migrator credentials) and initialize `secureroute_app`:
   ```bash
   psql "$RAILWAY_TCP_POSTGRES_URL" -v app_password='<STRONG_APP_PASSWORD>' -f infra/db/init-least-privilege-role.sql
   ```
3. Configure Railway Service Variables on `secureroute-backend`:
   - `SPRING_PROFILES_ACTIVE=prod`
   - `JWT_SECRET=<openssl rand -base64 48>`
   - `JWT_EXPIRATION_MS=900000`
   - `SECUREROUTE_SEED_ENABLED=false`
   - `SECUREROUTE_DB_USERNAME=secureroute_app`
   - `SECUREROUTE_DB_PASSWORD=<STRONG_APP_PASSWORD>`
   - Link `DATABASE_URL` from the Railway PostgreSQL service.
4. Configure GitHub Environment `production` with `RAILWAY_TOKEN` and `PRODUCTION_API_URL`, then trigger `.github/workflows/cd-deploy.yml`.
