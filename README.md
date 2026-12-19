# SecureRoute

SecureRoute is a role-based last-mile logistics and delivery management platform built with a **Java 21 + Spring Boot 4.2.0** REST API, **PostgreSQL 16** with **Flyway** migrations and a SHA-256 hash-chained audit ledger, and a native **Android (Java 11)** client.

---

## 1. Project Overview

Last-mile delivery systems often suffer from fragmented shipment tracking, weak authorization boundaries between operational roles (Broken Object Level Authorization / BOLA), insecure client-side session storage, and unverified state histories.

SecureRoute addresses these gaps with a unified, security-focused workflow across four operational roles—**Customer**, **Dispatcher**, **Delivery Agent**, and **Administrator**—enforcing server-side ownership checks, explicit delivery state transitions, encrypted Android token persistence, and an append-only, hash-chained audit log for business and security events.

---

## 2. Key Features

### Customer
- **Account Access:** Self-service registration (`POST /api/auth/register`, assigns `CUSTOMER` role), sign-in (`POST /api/auth/login`), profile inspection (`GET /api/auth/me`), and server-side token revocation on sign-out (`POST /api/auth/logout`).
- **Order Creation & Management:** Create shipment orders (`POST /api/orders`) with pickup/delivery addresses, recipient name and phone, package description, weight (`0.1`–`5000.0` kg), and optional notes; edit orders while in `CREATED` or `CONFIRMED` status (`PUT /api/orders/{id}`); search, filter by status, and paginate own orders (`GET /api/orders/paged`); and view dashboard KPIs (`GET /api/orders/summary`).
- **Order Tracking & Delivery Timeline:** View auto-generated, copyable `SR-XXXXXXXX` tracking codes, current stage banners, assigned courier details, and a 6-step delivery timeline (`Order Created` → `Delivery Scheduled` → `Agent Assigned` → `Picked Up` → `In Transit` → `Delivered` / `Failed` / `Cancelled`).
- **Permitted Cancellation:** Cancel orders (`POST /api/orders/{id}/cancel` with an optional reason) when not yet `DELIVERED` or `CANCELLED`, automatically cancelling any non-terminal linked delivery.

### Dispatcher
- **Order Queue & Dashboard:** Monitor dispatch KPIs (`GET /api/orders/summary`) and inspect incoming unassigned `CREATED` orders (`GET /api/orders/paged?unassignedOnly=true`) with search and pagination.
- **Delivery Assignment & Reassignment:** Schedule a delivery from an incoming order (`POST /api/deliveries`, moving the order to `CONFIRMED` and creating a `PENDING_ASSIGNMENT` delivery), assign an active delivery agent (`POST /api/deliveries/{id}/assign`, advancing the order to `IN_DELIVERY`), or reassign non-terminal deliveries (`POST /api/deliveries/{id}/reassign`).
- **Live Agent Selection:** Select from active `DELIVERY_AGENT` accounts (`GET /api/deliveries/agents`) displaying each agent's current active delivery workload.
- **Delivery Monitoring:** Filter deliveries by status, search by tracking code, recipient, address, or agent name (`GET /api/deliveries/paged`), and inspect full delivery timelines.

### Delivery Agent
- **Assigned Deliveries:** View agent-scoped KPI counts (`GET /api/deliveries/summary`) and a searchable, status-filterable list restricted to deliveries assigned to the signed-in agent (`GET /api/deliveries/paged`).
- **Pickup & Transit Updates:** Advance assigned deliveries through validated state transitions (`PATCH /api/deliveries/{id}/status`) to `PICKED_UP` and `IN_TRANSIT`, recording `picked_up_at` and `in_transit_at` timestamps.
- **Completion with Proof:** Complete a delivery (`POST /api/deliveries/{id}/complete`) with a required proof-of-delivery note (`proofOfDelivery`), transitioning both the delivery and its parent order to `DELIVERED`.
- **Failed Delivery Reporting:** Report failed attempts (`POST /api/deliveries/{id}/fail`) from `PICKED_UP` or `IN_TRANSIT` with quick-select presets or a custom `failureReason`.

### Administrator
- **User & Account Management:** Browse, search, and filter all accounts by role (`GET /api/admin/users/paged`), create accounts with any role (`POST /api/admin/users`), update user roles (`PATCH /api/admin/users/{id}/role`), and activate or deactivate accounts (`PATCH /api/admin/users/{id}/status`).
- **Operational Monitoring:** View platform-wide user, order, delivery, and audit totals (`GET /api/admin/summary`) and inspect all orders and deliveries across the system.
- **Audit History:** Query the paginated `audit_events` ledger (`GET /api/admin/audit-events`) filtered by entity type, entity ID, actor, action, or timestamp range, and inspect full JSON before/after snapshots, correlation IDs, `prev_hash`, and `event_hash`.
- **Audit Integrity Verification:** Trigger full-chain SHA-256 verification (`GET /api/admin/audit-events/verify`) to validate genesis linkage, `prev_hash` continuity, and recomputed `event_hash` values across every recorded event.

---

## 3. Screenshots

### Authentication & Shared Profile

| Sign In / Register | User Profile |
| :---: | :---: |
| ![Login screen](docs/screenshots/01_login.png) | ![Profile screen](docs/screenshots/17_profile.png) |

### Customer

| Dashboard | Create Order | Orders List | Order Detail & Timeline |
| :---: | :---: | :---: | :---: |
| ![Customer dashboard](docs/screenshots/02_customer_dashboard.png) | ![Create order](docs/screenshots/03_create_order.png) | ![Customer orders](docs/screenshots/04_customer_orders.png) | ![Order detail](docs/screenshots/05_customer_order_detail.png) |

### Dispatcher

| Dashboard | Unassigned Queue | Deliveries Monitor |
| :---: | :---: | :---: |
| ![Dispatcher dashboard](docs/screenshots/06_dispatcher_dashboard.png) | ![Dispatcher queue](docs/screenshots/07_dispatcher_queue.png) | ![Dispatcher deliveries](docs/screenshots/08_dispatcher_deliveries.png) |

### Delivery Agent

| Dashboard | Delivery Detail & Actions | Completed Delivery | Failure Reason Dialog |
| :---: | :---: | :---: | :---: |
| ![Agent dashboard](docs/screenshots/09_agent_dashboard.png) | ![Agent delivery detail](docs/screenshots/10_agent_delivery_detail.png) | ![Completed delivery](docs/screenshots/11_delivery_completed.png) | ![Failure reason dialog](docs/screenshots/18_agent_delivery_fail_dialog.png) |

### Administrator

| Verified Dashboard | Users Management | Global Operations | Audit Log | Audit Event Detail |
| :---: | :---: | :---: | :---: | :---: |
| ![Admin dashboard verified](docs/screenshots/12_admin_dashboard_verified.png) | ![Admin users](docs/screenshots/13_admin_users.png) | ![Admin operations](docs/screenshots/14_admin_operations.png) | ![Admin audit log](docs/screenshots/15_admin_audit.png) | ![Admin audit detail](docs/screenshots/16_admin_audit_detail.png) |

---

## 4. Technology Stack

| Layer | Technologies & Versions |
| :--- | :--- |
| **Android Client (`:app`)** | Java 11, XML Views, Material Components `1.14.0`, AndroidX AppCompat `1.8.0`, Activity KTX `1.13.0`, ConstraintLayout `2.2.2`, RecyclerView `1.4.0`, SwipeRefreshLayout `1.2.0`, `compileSdk 37` / `targetSdk 37` / `minSdk 24` |
| **Android Networking & Client Crypto** | Retrofit `3.0.0` (`converter-gson`), OkHttp `5.5.1` (`logging-interceptor` in debug only), `AndroidKeyStore` AES-256-GCM |
| **Backend (`:backend`)** | Java 21, Spring Boot `4.2.0` (`spring-boot-starter-web`, `spring-boot-starter-data-jpa`, `spring-boot-starter-security`, `spring-boot-starter-validation`, `spring-boot-starter-actuator`, `spring-boot-starter-flyway`), JJWT `0.13.0` (`HS256`) |
| **Database** | PostgreSQL 16, Flyway (`flyway-database-postgresql`), HikariCP, `JSONB`, `pg_advisory_xact_lock`, PL/pgSQL triggers |
| **Build, Testing & Security Tooling** | Gradle `9.6.0` (with dependency locking), Android Gradle Plugin `9.5.3`, JUnit 5 + Spring Boot Test + Spring Security Test + WebMvcTest (`:backend`), JUnit `4.13.2` + AndroidX Test `1.3.0` + Espresso `3.7.0` (`:app`), OSV-Scanner `2.7.1` |
| **CI/CD & Containerization** | GitHub Actions, Docker (`eclipse-temurin:21-jdk-noble` / `21-jre-noble`), Railway (`railway.toml`) |

---

## 5. System Architecture

The Android client communicates over JSON/REST with the Spring Boot backend, where incoming requests pass through servlet observability and JWT authentication filters before reaching method-secured controllers, domain services, and PostgreSQL.

```mermaid
flowchart LR
    subgraph Client["Android Application (:app)"]
        UI["Activities & Role Fragments\n(Customer, Dispatcher, Agent, Admin)"]
        TM["TokenManager\n(AndroidKeyStore AES-256-GCM)"]
        RET["Retrofit 3.0 / OkHttp 5.5\n(Bearer JWT Interceptor)"]
        UI --> TM
        UI --> RET
        TM -. "Encrypt / Decrypt JWT" .-> RET
    end

    subgraph API["Spring Boot REST API (:backend)"]
        FIL["Filter Chain\nCorrelationIdFilter -> HttpAccessLogFilter\n-> JwtAuthenticationFilter (JJWT + Revocation)"]
        SEC["Spring Security RBAC\nStateless Session + @PreAuthorize"]
        SVC["Domain Services\nAuthService, OrderService,\nDeliveryService, UserAdminService"]
        RL["RateLimitService\n(Login & Register Sliding Window)"]
        AUD["AuditService\n(MANDATORY Tx + pg_advisory_xact_lock\n+ Canonical JSON SHA-256)"]

        FIL --> SEC
        SEC --> SVC
        SVC --> RL
        SVC --> AUD
    end

    subgraph DB["PostgreSQL 16 (Flyway V1-V3)"]
        OPS["Operational Tables\nusers, orders, deliveries, revoked_tokens"]
        LEDGER["Append-Only Ledger\naudit_events (JSONB + SHA-256 Chain\n+ BEFORE UPDATE/DELETE Trigger)"]
    end

    RET -- "HTTP (dev) / HTTPS (release)\nAuthorization: Bearer <JWT>" --> FIL
    SVC -- "JPA + @Version Optimistic Locking\n& Ownership Checks" --> OPS
    FIL -. "Check jti Revocation & Active User" .-> OPS
    AUD -- "Transactional INSERT\n(Least-Privilege Runtime Role)" --> LEDGER
```

---

## 6. Core Business Workflow

1. **Order Creation:** A `CUSTOMER` creates an order (`OrderStatus.CREATED`), generating a unique `SR-XXXXXXXX` tracking code and an `ORDER_CREATED` audit event.
2. **Delivery Scheduling & Assignment:** A `DISPATCHER` converts the order into a delivery (`OrderStatus.CONFIRMED`, `DeliveryStatus.PENDING_ASSIGNMENT`) and assigns an active `DELIVERY_AGENT` (`DeliveryStatus.ASSIGNED`, `OrderStatus.IN_DELIVERY`). Both `ORDER_*` and `DELIVERY_*` audit events are recorded in the same transaction.
3. **Pickup & Transit:** The assigned `DELIVERY_AGENT` advances the delivery to `PICKED_UP` and `IN_TRANSIT`, recording step timestamps (`picked_up_at`, `in_transit_at`) and `DELIVERY_STATUS_CHANGED` audit entries.
4. **Terminal Outcome:** The agent marks the delivery `DELIVERED` with proof of delivery (also updating the order to `DELIVERED`) or marks it `FAILED` with a failure reason. Permitted cancellations before delivery transition the order and any non-terminal delivery to `CANCELLED`.
5. **Customer Visibility & Audit Verification:** The customer sees real-time status and timeline updates on `OrderDetailActivity`, while an `ADMIN` can inspect and cryptographically verify the hash-chained `audit_events` history of every state change.

---

## 7. Security

- **JWT Authentication & Revocation:** Tokens are signed and verified strictly with `HS256` ([`JwtService`](backend/src/main/java/com/secureroute/backend/security/JwtService.java)), disallowing algorithm substitution. Each token embeds a unique `jti` checked against `revoked_tokens` on every request, and `POST /api/auth/logout` revokes the token immediately. [`JwtAuthenticationFilter`](backend/src/main/java/com/secureroute/backend/security/JwtAuthenticationFilter.java) also reloads the user's current `active` flag and authorities so deactivated or role-changed accounts take effect immediately.
- **Role-Based Access Control:** Stateless Spring Security (`SessionCreationPolicy.STATELESS`) combined with `@EnableMethodSecurity` (`@PreAuthorize`) enforces endpoint access across `CUSTOMER`, `DISPATCHER`, `DELIVERY_AGENT`, and `ADMIN`, locking `/api/admin/**` to `ADMIN`.
- **Ownership & Assignment Checks:** [`OrderService`](backend/src/main/java/com/secureroute/backend/service/OrderService.java) restricts customer reads, updates, and cancellations to `order.customer.id == caller.id`. [`DeliveryService`](backend/src/main/java/com/secureroute/backend/service/DeliveryService.java) restricts agent reads and status mutations to deliveries where `delivery.assignedAgent.id == caller.id`, validates that assigned users are active `DELIVERY_AGENT` accounts, and enforces an explicit transition matrix (`ALLOWED_TRANSITIONS`).
- **Request Validation & Concurrency:** DTOs use Jakarta Bean Validation (`@Valid`, length bounds, weight range `0.1`–`5000.0` kg). Entities use JPA `@Version` optimistic locking (`409 Conflict` on concurrent modification). [`GlobalExceptionHandler`](backend/src/main/java/com/secureroute/backend/controller/GlobalExceptionHandler.java) and `server.error.include-*=never` prevent stack-trace disclosure while attaching `correlationId`.
- **Rate Limiting:** [`RateLimitService`](backend/src/main/java/com/secureroute/backend/security/RateLimitService.java) enforces an in-memory per-instance sliding window on login (per IP + email, default `5`/min) and registration (per IP, `5`/min in `prod`, `10`/min base), returning `429 Too Many Requests` and writing `AUTH_RATE_LIMITED` / `AUTH_LOGIN_FAILED` audit records.
- **Password Security:** Passwords are hashed with `BCryptPasswordEncoder(12)` and validated on registration and admin user creation to require 10–100 characters containing uppercase, lowercase, numeric, and special characters.
- **Android Token Protection:** [`TokenManager`](app/src/main/java/com/example/secureroute/data/local/TokenManager.java) generates a non-exportable 256-bit AES key in `AndroidKeyStore` (`secureroute_session_aes_key`) and encrypts stored JWTs and session metadata using `AES/GCM/NoPadding`, clearing any legacy unencrypted preferences on startup. [`AndroidManifest.xml`](app/src/main/AndroidManifest.xml) sets `android:allowBackup="false"`, OkHttp HTTP logging is disabled in release builds (and redacts `Authorization`/`Cookie` in debug), and release builds enforce HTTPS via [`network_security_config.xml`](app/src/main/res/xml/network_security_config.xml) and a Gradle build-time HTTPS check.
- **Transactional SHA-256 Hash-Chained Audit Events:** [`AuditService`](backend/src/main/java/com/secureroute/backend/audit/AuditService.java) executes under `Propagation.MANDATORY` inside business transactions (and `REQUIRES_NEW` for authentication failure/rate-limit events), serializes concurrent appends via `pg_advisory_xact_lock`, canonicalizes JSON snapshots, and chains each event's SHA-256 `event_hash` to the prior row's `prev_hash`.
- **Database Audit Immutability Protection:** Flyway migration [`V2__audit_and_hardening.sql`](backend/src/main/resources/db/migration/V2__audit_and_hardening.sql) creates trigger `trg_audit_events_immutable` (`BEFORE UPDATE OR DELETE`) to reject mutations at the database level, and [`init-least-privilege-role.sql`](infra/db/init-least-privilege-role.sql) provisions the runtime role `secureroute_app` with `SELECT, INSERT` only on `audit_events`. *(Note: these controls protect against application-tier tampering and runtime-role writes; a PostgreSQL superuser or schema owner retains administrative database privileges.)*
- **Production Configuration Safeguards:** [`ProductionSafetyValidator`](backend/src/main/java/com/secureroute/backend/config/ProductionSafetyValidator.java) aborts startup if `JWT_SECRET` is under 32 bytes, lacks entropy (`< 12` distinct characters), or uses dev/placeholder strings, or if `secureroute.seed.enabled=true`, wildcard CORS (`*`), missing DB credentials, or `spring.jpa.show-sql=true` is detected in `prod`.

---

## 8. Database

PostgreSQL 16 is managed with Flyway (`spring.jpa.hibernate.ddl-auto=validate`) across three migrations:

- **Core Tables & Relationships:**
  - `users`: UUID primary key, unique `email`, `full_name`, `password_hash`, `role`, `active`, `version`, timestamps.
  - `orders`: UUID primary key, unique `tracking_code`, `customer_id -> users(id)`, pickup/delivery details, `weight_kg`, `status`, `notes`, `version`, timestamps.
  - `deliveries`: UUID primary key, unique `order_id -> orders(id)`, `assigned_agent_id -> users(id)`, `dispatcher_id -> users(id)`, `status`, `proof_of_delivery`, `failure_reason`, `assigned_at`, `picked_up_at`, `in_transit_at`, `completed_at`, `version`, timestamps.
  - `revoked_tokens`: `jti` primary key, `user_id -> users(id)`, `expires_at`, `revoked_at`.
  - `audit_events`: `sequence_number` (`BIGSERIAL`), `event_id` primary key, `actor_id`, `actor_role`, `event_timestamp`, `entity_type`, `entity_id`, `action`, `previous_value` (`JSONB`), `new_value` (`JSONB`), `correlation_id`, `prev_hash`, `event_hash`.
- **Migrations & Indexes:**
  - [`V1__initial_schema.sql`](backend/src/main/resources/db/migration/V1__initial_schema.sql): Base `users`, `orders`, and `deliveries` tables and lookup indexes.
  - [`V2__audit_and_hardening.sql`](backend/src/main/resources/db/migration/V2__audit_and_hardening.sql): Optimistic locking `version` columns, `revoked_tokens`, `audit_events`, and `trg_audit_events_immutable`.
  - [`V3__indexes_and_timeline.sql`](backend/src/main/resources/db/migration/V3__indexes_and_timeline.sql): Delivery `picked_up_at` and `in_transit_at` columns plus composite indexes (`orders(customer_id, created_at DESC)`, `deliveries(assigned_agent_id, created_at DESC)`, `users(role, active)`, `audit_events(action)`).
- **Operations Scripts:** [`init-least-privilege-role.sql`](infra/db/init-least-privilege-role.sql) configures `secureroute_app`, while [`backup.sh`](infra/db/backup.sh) and [`restore_verify.sh`](infra/db/restore_verify.sh) support compressed `pg_dump` backups with SHA-256 verification and post-restore Flyway/trigger checks.

---

## 9. Prerequisites

### Local Development
- **Java:** JDK 21 (required by `:backend` toolchain and Android Gradle Plugin `9.5.3`)
- **Android Studio & SDK:** Android Studio compatible with AGP `9.5.3` and Gradle `9.6.0`, with Android SDK Platform `37` (`compileSdk 37`, `minSdk 24`) and an emulator or USB-debugging device
- **PostgreSQL 16:** Local instance (configured for `127.0.0.1:5433` by default in `dev` and `test` profiles, overridable via environment variables)
- **macOS / Homebrew (if using automated local DB start):** `postgresql@16` and `openjdk@21` (`brew install postgresql@16 openjdk@21`)
- **Optional:** `osv-scanner` `2.7.1` for local lockfile vulnerability scans

### Production Deployment
- Java 21 runtime or Docker (`eclipse-temurin:21`)
- Managed PostgreSQL 16 database with separate migrator and `secureroute_app` runtime roles
- High-entropy `JWT_SECRET` (`>= 32` bytes), TLS/HTTPS termination, and external Android release keystore credentials

---

## 10. Local Setup and Running

### 1. Clone and Configure Environment

```bash
git clone https://github.com/0027-Priyanshu/SecureRoute.git
cd SecureRoute
```

Create the local development and test databases (default `dev`/`test` port is `5433` so local PostgreSQL `16` does not clash with other services on `5432`):

```bash
createdb -h 127.0.0.1 -p 5433 secureroute
createdb -h 127.0.0.1 -p 5433 secureroute_test
```

Set local database environment variables if your PostgreSQL host, port, role, or password differs from the `dev` defaults:

```bash
export SECUREROUTE_DB_HOST=127.0.0.1
export SECUREROUTE_DB_PORT=5433
export SECUREROUTE_DB_NAME=secureroute
export SECUREROUTE_DB_USERNAME=<your_postgres_role>
export SECUREROUTE_DB_PASSWORD=<your_postgres_password_if_required>
```

For production-style configuration templates, see [`.env.example`](.env.example). Never commit `.env` files or real credentials.

### 2. One-Click Run via Android Studio (Recommended)

The shared Android Studio run configuration ([`app.xml`](.idea/runConfigurations/app.xml)) triggers the Gradle task `:startSecureRouteLocalBackend` (defined in [`build.gradle.kts`](build.gradle.kts), executing [`start-local-stack.sh`](infra/local/start-local-stack.sh)) before installing and launching `:app`:

1. Checks PostgreSQL on `${SECUREROUTE_DB_HOST:-127.0.0.1}:${SECUREROUTE_DB_PORT:-5433}` via `pg_isready`, starts Homebrew `postgresql@16` only if stopped, and creates the `secureroute` database if missing.
2. Builds `:backend:bootJar` and starts `backend-0.1.0-SNAPSHOT.jar` detached under `SPRING_PROFILES_ACTIVE=dev` on dedicated port **`8081`** (leaving port `8080` untouched for other local projects), tracked via `.secureroute/backend.pid`.
3. Polls `http://127.0.0.1:8081/actuator/health` for `{"status":"UP"}` and verifies all 3 Flyway migrations.
4. Configures `adb reverse tcp:8081 tcp:8081` for any connected physical USB Android device. Debug builds automatically use `http://10.0.2.2:8081/` on emulators and `http://127.0.0.1:8081/` on physical USB devices via [`ApiClient`](app/src/main/java/com/example/secureroute/data/remote/ApiClient.java).

To override the local backend port if `8081` is busy:

```bash
./gradlew startSecureRouteLocalBackend -PsecurerouteBackendPort=8082
./gradlew :app:installDebug -PsecurerouteDebugApiUrl=http://10.0.2.2:8082/
```

To stop the detached local backend (leaves PostgreSQL running and only terminates a verified SecureRoute process):

```bash
./gradlew stopSecureRouteLocalBackend
```

### 3. Running the Backend Independently (CLI)

```bash
SECUREROUTE_DB_URL="jdbc:postgresql://127.0.0.1:5433/secureroute" \
SECUREROUTE_DB_USERNAME="<your_postgres_role>" \
./gradlew :backend:bootRun
```

When `SPRING_PROFILES_ACTIVE=dev` (the default profile) runs, [`DevDataSeeder`](backend/src/main/java/com/secureroute/backend/config/DevDataSeeder.java) seeds 5 local demo accounts (`admin@secureroute.local`, `dispatcher@secureroute.local`, `agent1@secureroute.local`, `agent2@secureroute.local`, `customer@secureroute.local`) and sample operational records when the orders table is empty. Inspect [`DevDataSeeder.java`](backend/src/main/java/com/secureroute/backend/config/DevDataSeeder.java) for those local-only sample credentials; seeding is disabled in `prod` and blocked by `ProductionSafetyValidator`.

---

## 11. Testing

All commands below were verified against the current project configuration:

```bash
# Backend unit + SpringBootTest + PostgreSQL 16 + Flyway integration tests (45 tests)
SECUREROUTE_TEST_DB_URL="jdbc:postgresql://127.0.0.1:5433/secureroute_test" \
SECUREROUTE_TEST_DB_USERNAME="<your_postgres_role>" \
./gradlew :backend:test --rerun-tasks

# Backend production executable JAR
./gradlew :backend:bootJar

# Android unit tests (14 tests), lint, debug APK, and release APK
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleRelease
```

Optional dependency vulnerability scan with `osv-scanner` `2.7.1`:

```bash
osv-scanner scan source -L backend/gradle.lockfile --format table
grep -v '=androidLintTool$' app/gradle.lockfile > /tmp/app-runtime-gradle.lockfile
osv-scanner scan source -L gradle.lockfile:/tmp/app-runtime-gradle.lockfile --format table
```

---

## 12. CI/CD

Three GitHub Actions workflows are defined in `.github/workflows/` with commit-SHA-pinned actions:

- **[`backend-ci.yml`](.github/workflows/backend-ci.yml):** Triggered on `main` pushes/PRs affecting backend, database, or Gradle files. Verifies no `.env` or secret patterns are tracked, provisions a PostgreSQL 16 service container, runs `:backend:test`, builds `:backend:bootJar`, scans `backend/gradle.lockfile` with `osv-scanner` `2.7.1`, and uploads test reports and JAR artifacts.
- **[`android-ci.yml`](.github/workflows/android-ci.yml):** Triggered on `main` pushes/PRs affecting `app/**` or Gradle files. Verifies no keystore/private-key files are tracked, sets up JDK 21 and the Android SDK, runs `:app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleRelease`, scans non-lint Android dependencies with `osv-scanner` `2.7.1`, and uploads lint/test reports and APKs.
- **[`cd-deploy.yml`](.github/workflows/cd-deploy.yml):** Manual `workflow_dispatch` workflow. Runs `pre-deploy-verify` (`:backend:test` + zero-CVE OSV gate) before `deploy-production` deploys the [`Dockerfile`](Dockerfile) container to Railway and verifies `${PRODUCTION_API_URL}/actuator/health`.

*Note: The public GitHub repository ([0027-Priyanshu/SecureRoute](https://github.com/0027-Priyanshu/SecureRoute)) is connected and GitHub Actions workflows are configured, but remote workflow execution has not yet been verified.*

---

## 13. Deployment and Release Status

- **Local Development:** Ready — one-click Android Studio launch, PostgreSQL 16 + Flyway `V1`–`V3`, 45 backend tests, 14 Android unit tests, Android lint, debug APK, and release APK builds all pass locally.
- **GitHub Repository & CI/CD:** Connected and published to the public GitHub repository ([0027-Priyanshu/SecureRoute](https://github.com/0027-Priyanshu/SecureRoute)). GitHub Actions workflows are configured, though remote workflow execution has not yet been verified.
- **Production Configuration:** Implemented in code ([`application-prod.yml`](backend/src/main/resources/application-prod.yml), [`Dockerfile`](Dockerfile), [`entrypoint.sh`](infra/docker/entrypoint.sh), [`railway.toml`](railway.toml), [`ProductionSafetyValidator`](backend/src/main/java/com/secureroute/backend/config/ProductionSafetyValidator.java), [`init-least-privilege-role.sql`](infra/db/init-least-privilege-role.sql), and release HTTPS enforcement).
- **Cloud Deployment (Railway):** **Not provisioned** — no Railway project, `RAILWAY_TOKEN`, or live HTTPS domain is provisioned.
- **Android Release Signing & Endpoint:** In [`app/build.gradle.kts`](app/build.gradle.kts), release `API_BASE_URL` defaults to **`https://api.secureroute.example/`**, which is a **placeholder URL (not a live endpoint)** until overridden via `-PsecurerouteApiUrl` or `SECUREROUTE_API_URL`. Running `:app:assembleRelease` produces an **unsigned** APK unless `ANDROID_KEYSTORE_PATH`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, and `ANDROID_KEY_PASSWORD` are supplied externally.

---

## 14. Known Limitations

- **No Live Cloud Environment:** Backend deployment and public HTTPS hosting are not provisioned; the default release URL (`https://api.secureroute.example/`) is a placeholder.
- **Unsigned Default Release Build:** Production APK signing requires external keystore environment variables; no keystore is stored in the repository.
- **In-Memory Rate Limiting:** `RateLimitService` tracks login/registration windows in memory per JVM process and is not shared across multiple horizontal backend replicas.
- **Text-Only Delivery Evidence:** Proof of delivery (`proofOfDelivery`) and failure reasons (`failureReason`) are validated strings (up to 500 characters); photo capture, signature upload, live GPS tracking, and push notifications are not implemented.
- **No Automated Token Refresh or Revocation Cleanup:** Expired JWTs require re-authentication (default TTL is `3600000` ms in `dev` and `900000` ms in `prod`), and expired entries in `revoked_tokens` are not automatically purged on a schedule.

---

## 15. Project Structure

```text
SecureRoute/
├── .github/workflows/          # Backend CI, Android CI, and manual Railway CD workflows
├── .idea/runConfigurations/    # Shared Android Studio one-click Run configuration (app.xml)
├── app/                        # Android Java 11 client (:app)
│   ├── build.gradle.kts        # Android app build config, HTTPS release check & dep locking
│   ├── gradle.lockfile
│   └── src/
│       ├── main/               # Activities, role Fragments, Retrofit/OkHttp, TokenManager
│       ├── debug/              # Localhost/emulator cleartext network security config
│       ├── test/               # JUnit unit tests (14 tests)
│       └── androidTest/        # Android instrumented test scaffold
├── backend/                    # Spring Boot 4.2.0 + Java 21 API (:backend)
│   ├── build.gradle.kts        # Spring Boot build config & dependency locking
│   ├── gradle.lockfile
│   └── src/
│       ├── main/java/          # Controllers, services, security, domain, DTOs, audit ledger
│       ├── main/resources/     # application*.yml and Flyway migrations (V1, V2, V3)
│       └── test/               # Unit & PostgreSQL integration tests (45 tests)
├── docs/screenshots/           # Application screenshots organized across all four roles
├── infra/
│   ├── db/                     # Least-privilege role SQL, pg_dump backup, restore verification
│   ├── docker/                 # Container entrypoint and backend-only Gradle settings
│   └── local/                  # One-click local stack startup & shutdown scripts (port 8081)
├── security/                   # Tracked raw OSV scan outputs (before/after JSON)
├── .env.example                # Environment variable template (no real secrets)
├── .gitignore
├── Dockerfile                  # Multi-stage Java 21 production container build
├── railway.toml                # Railway Dockerfile build & /actuator/health deploy config
├── build.gradle.kts            # Root Gradle tasks (startSecureRouteLocalBackend / stop...)
└── README.md                   # Repository documentation
```

---

## 16. Future Improvements

- Provision managed PostgreSQL 16, HTTPS backend hosting, and external Android release signing to enable end-to-end production CD.
- Replace in-memory `RateLimitService` buckets with distributed rate limiting (e.g., Redis) for multi-instance deployments.
- Add scheduled cleanup of expired rows in `revoked_tokens` and optional refresh-token rotation.
- Support image/signature uploads for proof of delivery, push notifications (FCM) for real-time order updates, and automated Espresso UI tests against a containerized backend.
