# SecureRoute — Live Deployment Status (Phase 4)

**Assessment Date:** 2026-12-08

**Local Repository Commit (Pre-Phase 4 Final Docs):** `9a83d0c` (`main`)

---

## 1. Deployment State Summary

| Component / Environment | Status | Details |
| :--- | :--- | :--- |
| **GitHub Remote & GitHub Actions CI/CD** | **`NOT EXECUTED` (No Git Remote)** | `.github/workflows/{backend-ci,android-ci,cd-deploy}.yml` are committed and locally validated (`YAML.safe_load`, SHA-pinned actions, SHA-256 verified `osv-scanner`), but `git remote -v` is empty so no code has been pushed or run on GitHub runners. |
| **Railway Cloud Backend & PostgreSQL** | **`BLOCKED / PENDING`** | No Railway account, `RAILWAY_TOKEN`, Docker daemon, or public domain exists in this local workspace. No live `https://...` cloud URL has been provisioned. |
| **Local `prod`-Profile Simulation** | **`PASS` (Verified Locally)** | `backend-0.1.0-SNAPSHOT.jar` booted with `SPRING_PROFILES_ACTIVE=prod` against PostgreSQL 16 under least-privilege `secureroute_app`, serving `/actuator/health` (`{"groups":["liveness","readiness"],"status":"UP"}`), auth/order/audit APIs, ECS structured JSON logs, and `backup.sh`/`restore_verify.sh` round-trip verification. |
| **Android Release APK** | **`UNSIGNED / NOT PLAY-READY`** | `:app:assembleRelease` produced `app-release-unsigned.apk` (`3.4 MB`) configured for HTTPS-only release traffic (`https://api.secureroute.example/` default fallback). **Not** signed with a production keystore and **not** ready for Google Play / public distribution. |

---

## 2. Detailed Verification & Evidence Boundaries

- **Verified URL:** *None (cloud deployment pending external provisioning).*
- **Container & PaaS Configuration Verified by Inspection:**
  - `Dockerfile` (multi-stage `eclipse-temurin:21-jdk-noble` -> `21-jre-noble`, non-root `secureroute` user, `/actuator/health` `HEALTHCHECK`)
  - `infra/docker/entrypoint.sh` (maps `DATABASE_URL` to `SECUREROUTE_DB_URL` while preserving explicit `secureroute_app` credentials; `exec java` for `SIGTERM` drain)
  - `railway.toml` (`DOCKERFILE` builder, `/actuator/health` check, `ON_FAILURE` restart policy)
  - `.dockerignore` (excludes `.git`, `.env*`, keystores, `app/`, `backups/`)
- **TLS Evidence:**
  - **Edge TLS:** Configured for Railway automatic HTTPS termination (`*.up.railway.app` / custom domain) once provisioned.
  - **Android Client Enforcement:** Verified `app/src/main/res/xml/network_security_config.xml` disables cleartext globally (`cleartextTrafficPermitted="false"`), `app/build.gradle.kts` rejects `http://` in release builds, and `app-release-unsigned.apk` embeds `https://api.secureroute.example/` with zero `10.0.2.2` references.

---

## 3. Outstanding Manual Steps Required for Live Go-Live

1. **Create & Push GitHub Remote:**
   ```bash
   gh repo create secureroute --private --source=. --remote=origin --push
   ```
   Confirm `Backend CI` and `Android CI` pass on `main`.
2. **Provision Railway Project & PostgreSQL 16:**
   - Create a Railway project with a PostgreSQL 16 service and a Docker service from the GitHub repo.
   - Apply Flyway migrations under migrator credentials, then run `infra/db/init-least-privilege-role.sql` to create `secureroute_app`.
   - Set Railway Variables: `SPRING_PROFILES_ACTIVE=prod`, `JWT_SECRET` (`openssl rand -base64 48`), `JWT_EXPIRATION_MS=900000`, `SECUREROUTE_SEED_ENABLED=false`, `SECUREROUTE_DB_USERNAME=secureroute_app`, `SECUREROUTE_DB_PASSWORD=<strong-password>`, and link `DATABASE_URL`.
3. **Enable GitHub Production CD:**
   - Create protected GitHub Environment `production` with `RAILWAY_TOKEN` (secret) and `PRODUCTION_API_URL` (variable).
   - Dispatch `.github/workflows/cd-deploy.yml` and verify `GET https://<live-domain>/actuator/health` returns `{"status":"UP"}`.
4. **Sign Production Android Release APK/AAB:**
   - Generate a release keystore outside the repo (`keytool -genkeypair ...`), export `SECUREROUTE_API_URL=https://<live-domain>/` and `ANDROID_KEYSTORE_*` env vars, and run `./gradlew :app:assembleRelease` (or `:app:bundleRelease`).
