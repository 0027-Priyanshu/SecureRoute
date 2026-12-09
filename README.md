# SecureRoute

**SecureRoute** is a security-hardened last-mile logistics and delivery management platform built with a **Java 21 + Spring Boot 4.2.0** backend, **PostgreSQL 16** with **Flyway** migrations and a cryptographic **SHA-256 hash-chained audit ledger**, and a native **Android (Java 11)** client.

---

## 1. Architecture Overview

```text
+-----------------------------------+        HTTPS / JWT Bearer         +------------------------------------------+
|   Android Client (:app, Java 11)  | --------------------------------> |  Spring Boot API (:backend, Java 21)     |
| - LoginActivity & MainActivity    |                                   |  - SecurityConfig & JwtAuthenticationFilter|
| - AndroidKeyStore AES-256-GCM     |                                   |  - Auth / Order / Delivery / Admin APIs  |
| - Retrofit 3.0.0 + OkHttp 5.5.1   |                                   |  - AuditService (SHA-256 + Advisory Lock)|
+-----------------------------------+                                   +------------------------------------------+
                                                                                           |
                                                                                           v
                                                                        +------------------------------------------+
                                                                        |  PostgreSQL 16 (Flyway V1, V2, V3)       |
                                                                        |  - users, orders, deliveries             |
                                                                        |  - revoked_tokens, audit_events (trigger)|
                                                                        |  - Runtime role: secureroute_app         |
                                                                        +------------------------------------------+
```

### User Roles & Full Android UI
- `CUSTOMER`: Role Dashboard KPIs, Create Order (`CreateOrderActivity`), Search/Filter Orders, Order Detail + 6-step Timeline + Edit/Cancel (`OrderDetailActivity`), Profile.
- `DISPATCHER`: Dispatch Dashboard KPIs, Unassigned Order Queue + Delivery Creation + Live Agent Picker (`AgentPickerDialog`), Deliveries Monitor + Reassignment (`DeliveryDetailActivity`), Profile.
- `DELIVERY_AGENT`: Agent Dashboard KPIs, Assigned Deliveries, Full State-Machine Actions (`Mark Picked Up`, `Mark In Transit`, `Complete w/ Proof`, `Report Failed w/ Reason`), Profile.
- `ADMIN`: Admin Dashboard + One-Tap Hash-Chain Verification, User Management (Create User, Role & Active Toggle), Global Operations (`All Orders` / `All Deliveries`), Immutable Audit Log & JSON Diff/Hash Inspector (`AdminAuditFragment`), Profile.

---

## 2. Technology Stack

| Layer | Technologies |
| :--- | :--- |
| **Backend (`:backend`)** | Java 21, Spring Boot `4.2.0`, Spring Security, JJWT `0.13.0`, Spring Data JPA (`@EntityGraph`, `JpaSpecificationExecutor`), Flyway (`V1..V3`), Spring Boot Actuator |
| **Database** | PostgreSQL 16 (`JSONB`, `pg_advisory_xact_lock`, `BEFORE UPDATE OR DELETE` immutability trigger, composite V3 indexes) |
| **Android (`:app`)** | Java 11, XML Views + Material 3, Fragments + `BottomNavigationView`, `ListAdapter`/`DiffUtil`, Retrofit `3.0.0`, OkHttp `5.5.1`, `AndroidKeyStore` AES-256-GCM |
| **Build & Security** | Gradle `9.6.0` (dependency locking enabled on both modules), `osv-scanner` `2.7.1`, GitHub Actions, Docker (`eclipse-temurin:21`), Railway |

---

## 3. Prerequisites

- **JDK 21** (for `:backend` and AGP 9 builds)
- **PostgreSQL 16** (local dev/test configured for `127.0.0.1:5433` by default; override via env vars)
- **Android SDK** (`compileSdk 37`, `minSdk 24`) for `:app`
- **OSV-Scanner `2.7.1`** (optional locally, for dependency vulnerability scans)

---

## 4. Local Setup & One-Click Run (Android Studio ▶)

### A. One-Click Android Studio Launch (Recommended)
Clicking **Run ▶** on the shared `app` run configuration (`.idea/runConfigurations/app.xml`) executes `:startSecureRouteLocalBackend` before installing and launching `:app`:
1. **PostgreSQL 16 Check / Auto-Start:** Checks `127.0.0.1:5433` with `pg_isready`; if stopped, automatically runs `brew services start postgresql@16` (or `pg_ctl` fallback) and creates database `secureroute` if missing. If already healthy, leaves PostgreSQL untouched.
2. **Backend Startup & Idempotency:** Builds `:backend:bootJar` if needed, prevents duplicate backend processes via `.secureroute/backend.pid` and port `${SECUREROUTE_BACKEND_PORT:-8080}` inspection, and launches `backend-0.1.0-SNAPSHOT.jar` detached under `SPRING_PROFILES_ACTIVE=dev`.
3. **Readiness & Migrations:** Polls `http://127.0.0.1:${SECUREROUTE_BACKEND_PORT:-8080}/actuator/health` for `{"status":"UP"}` (with early-exit crash detection) and verifies all 3 Flyway migrations in `flyway_schema_history`.
4. **Device Connectivity:**
   - **Android Emulator:** Debug builds target `http://10.0.2.2:8080/` via `app/src/debug/res/xml/network_security_config.xml`.
   - **Physical USB Device (`adb`):** `infra/local/start-local-stack.sh` automatically configures `adb reverse tcp:${SECUREROUTE_BACKEND_PORT:-8080} tcp:${SECUREROUTE_BACKEND_PORT:-8080}`, and `ApiClient` maps the default emulator URL to `http://127.0.0.1:8080/` on non-emulator debug devices. To use an alternate host port or LAN IP (for example if port `8080` is busy), run with `SECUREROUTE_BACKEND_PORT=8081` and `-PsecurerouteDebugApiUrl=http://10.0.2.2:8081/` (or `http://<HOST_IP>:8081/`).
5. **Logs & Stopping:** Backend logs stream to `.secureroute/logs/backend.log`. Stop the detached backend anytime with:
   ```bash
   ./gradlew stopSecureRouteLocalBackend
   ```

> **Troubleshooting One-Click Run:** If port `8080` is occupied by another process, `startSecureRouteLocalBackend` fails fast with the conflicting PID and recovery instructions (or start on an alternate port with `SECUREROUTE_BACKEND_PORT=8081 ./infra/local/start-local-stack.sh` and `-PsecurerouteDebugApiUrl=http://10.0.2.2:8081/`). For backend startup errors, inspect `.secureroute/logs/backend.log`. If PostgreSQL 16 is not installed via Homebrew on `127.0.0.1:5433`, override `SECUREROUTE_DB_HOST`, `SECUREROUTE_DB_PORT`, `SECUREROUTE_DB_NAME`, or `SECUREROUTE_DB_USERNAME` before starting Android Studio.

### B. Manual Setup (CLI Alternative)
Create the local development and test databases (default port `5433` in `application-dev.yml` and `application-test.yml`):

```bash
createdb -h 127.0.0.1 -p 5433 secureroute
createdb -h 127.0.0.1 -p 5433 secureroute_test
```

*(Override `SECUREROUTE_DB_URL`, `SECUREROUTE_DB_USERNAME`, `SECUREROUTE_DB_PASSWORD`, or `SECUREROUTE_TEST_DB_*` if your PostgreSQL runs on port `5432` or requires credentials.)*

Start the backend manually (`dev` profile, `http://127.0.0.1:8080`, applies Flyway `V1`, `V2`, and `V3`, and runs `DevDataSeeder` with 5 sample accounts `admin@secureroute.local`, `dispatcher@secureroute.local`, `agent1@secureroute.local`, `agent2@secureroute.local`, `customer@secureroute.local` plus 6 demo orders):
```bash
./gradlew :backend:bootRun
```

Or build/install the Android debug app manually:
```bash
./gradlew startSecureRouteLocalBackend :app:installDebug
```

---

## 5. Verification & Test Commands

```bash
# Backend unit + SpringBootTest + PostgreSQL 16 + Flyway integration tests (45 tests)
./gradlew :backend:test --rerun-tasks

# Backend production JAR
./gradlew :backend:bootJar

# Android unit tests (11 tests), lint, debug APK, and release APK
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleRelease

# Dependency vulnerability scan (backend + non-AGP-lint Android dependencies)
osv-scanner scan source -L backend/gradle.lockfile --format table
grep -v '=androidLintTool$' app/gradle.lockfile > /tmp/app-runtime-gradle.lockfile
osv-scanner scan source -L gradle.lockfile:/tmp/app-runtime-gradle.lockfile --format table
```

---

## 6. Key Security & Reliability Controls

- **Authorization & BOLA Prevention:** Strict caller ownership and assignment checks in `OrderService` and `DeliveryService`, scoped list queries, and server-side RBAC on `/api/admin/**`.
- **Authentication Hardening:** `BCryptPasswordEncoder(12)`, 10+ char password policy, sliding-window rate limiting (`429`), `HS256`-pinned JWTs with `jti` DB revocation (`POST /api/auth/logout`), and immediate deactivated/demoted-user rejection.
- **Tamper-Evident Audit Trail:** Synchronous `Propagation.MANDATORY` PostgreSQL JSONB `audit_events` serialized via `pg_advisory_xact_lock`, SHA-256 hash-chained, protected by `trg_audit_events_immutable` and least-privilege `secureroute_app` role (`SELECT, INSERT` only), and verifiable via `GET /api/admin/audit-events/verify`.
- **Concurrency & State Machine:** JPA `@Version` optimistic locking (`409 Conflict`) and explicit delivery transition matrix.
- **Android Client Hardening:** `AndroidKeyStore` AES-256-GCM encrypted `TokenManager`, zero HTTP logging in release, `android:allowBackup="false"`, and HTTPS-only release `network_security_config.xml` + build-time HTTPS URL check.
- **Production Operations:** Fail-fast `ProductionSafetyValidator`, ECS structured JSON logging (`HttpAccessLogFilter` + `CorrelationIdFilter`), `pg_dump`/`pg_restore` verification scripts, and pinned-SHA GitHub Actions CI/CD.

---

## 7. Current Deployment Status

- **Local Verification:** **PASS** (backend tests, Android tests/builds, OSV scans, least-privilege DB role, `prod`-profile `bootJar` execution, and backup/restore round trip all verified locally).
- **Live Cloud Deployment & Remote CI:** **`BLOCKED` / Pending External Setup** — No GitHub remote, Railway account/`RAILWAY_TOKEN`, public HTTPS domain, or Android release signing keystore is provisioned in this local workspace. See [DEPLOYMENT_STATUS.md](docs/DEPLOYMENT_STATUS.md).

---

## 8. Documentation Index

- **Phase 1 & 2 Security:** [PHASE_1_REVIEW.md](docs/PHASE_1_REVIEW.md) | [SECURITY_FINDINGS.md](security/SECURITY_FINDINGS.md) | [SECURITY_REMEDIATION.md](security/SECURITY_REMEDIATION.md) | [OWASP_ASSESSMENT.md](security/OWASP_ASSESSMENT.md) | [AUDIT_LOG_DESIGN.md](docs/AUDIT_LOG_DESIGN.md) | [PHASE_2_FINAL_VERIFICATION.md](docs/PHASE_2_FINAL_VERIFICATION.md)
- **Phase 3 Productionisation:** [PRODUCTION_ARCHITECTURE.md](docs/PRODUCTION_ARCHITECTURE.md) | [CI_CD_DESIGN.md](docs/CI_CD_DESIGN.md) | [ENVIRONMENT_AND_SECRETS.md](docs/ENVIRONMENT_AND_SECRETS.md) | [PRODUCTION_DATABASE.md](docs/PRODUCTION_DATABASE.md) | [BACKEND_DEPLOYMENT.md](docs/BACKEND_DEPLOYMENT.md) | [ANDROID_RELEASE_CONFIGURATION.md](docs/ANDROID_RELEASE_CONFIGURATION.md) | [MONITORING_AND_LOGGING.md](docs/MONITORING_AND_LOGGING.md) | [BACKUP_AND_RECOVERY.md](docs/BACKUP_AND_RECOVERY.md) | [ROLLBACK_PLAN.md](docs/ROLLBACK_PLAN.md)
- **Phase 4–12 Product, Optimization & Final Delivery:** [PRODUCT_COMPLETENESS_AUDIT.md](PRODUCT_COMPLETENESS_AUDIT.md) | [CODE_QUALITY_AND_OPTIMIZATION_REPORT.md](CODE_QUALITY_AND_OPTIMIZATION_REPORT.md) | [FINAL_IMPLEMENTATION_REPORT.md](FINAL_IMPLEMENTATION_REPORT.md) | [FINAL_TEST_REPORT.md](FINAL_TEST_REPORT.md) | [FINAL_KNOWN_LIMITATIONS.md](FINAL_KNOWN_LIMITATIONS.md) | [ONE_CLICK_RUN_REPORT.md](ONE_CLICK_RUN_REPORT.md) | [DEPLOYMENT_STATUS.md](docs/DEPLOYMENT_STATUS.md) | [DEMO_SCRIPT.md](docs/DEMO_SCRIPT.md)
