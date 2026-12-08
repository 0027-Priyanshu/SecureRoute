# SecureRoute — Phase 1 Baseline Test & Verification Report

**Date:** 2026-12-08  
**Environment:** macOS (arm64), Java 21.0.7 (`:backend`), Java 11 target (`:app`), PostgreSQL 16.16 (`127.0.0.1:5433`)

## 1. Automated Test Execution (Baseline)

| Module | Command | Result | Details |
| :--- | :--- | :--- | :--- |
| `:backend` | `./gradlew :backend:test` | **PASSED (4/4)** | `JwtServiceTest` (1/1), `SecureRouteBaselineIntegrationTest` (3/3 against PostgreSQL `secureroute_test` with Flyway `V1__initial_schema.sql`) |
| `:app` | `./gradlew :app:testDebugUnitTest` | **PASSED (2/2)** | `ExampleUnitTest` (1/1), `LogisticsModelTest` (1/1) |
| `:app` build | `./gradlew :app:assembleDebug` | **PASSED** | Debug APK built cleanly |
| `:app` lint | `./gradlew :app:lintDebug` | **PASSED** | Lint completed without build-blocking errors |

## 2. Live Application Startup & Database Verification
- Started `:backend:bootRun` locally on `http://127.0.0.1:8080`.
- Verified Flyway migration `V1__initial_schema.sql` applied cleanly to `jdbc:postgresql://127.0.0.1:5433/secureroute`.
- Verified `DevDataSeeder` populated 5 test accounts (`admin@secureroute.local`, `dispatcher@secureroute.local`, `agent1@secureroute.local`, `agent2@secureroute.local`, `customer@secureroute.local`).
- Verified `GET /actuator/health` returned `HTTP 200` (`{"status": "UP", ...}`).
- Verified end-to-end functional API calls: customer login, order creation, dispatcher delivery creation/assignment, and delivery completion.

## 3. Baseline Security Probe Summary
Dynamic probes executed against the running local server reproduced the following baseline security gaps (detailed in `security/SECURITY_FINDINGS.md`):
- `GET /api/orders/{id}` and `POST /api/orders/{id}/cancel` by a second customer returned `HTTP 200` (IDOR/BOLA).
- `POST /api/deliveries/{id}/complete` by an unassigned delivery agent returned `HTTP 200` (IDOR/BOLA).
- Repeated `POST /api/deliveries/{id}/complete` and reverting a `DELIVERED` delivery back to `PENDING_ASSIGNMENT` returned `HTTP 200`.
- `POST /api/auth/register` accepted a weak 6-character password (`"123456"`) with `HTTP 201`.
- 8 rapid failed `POST /api/auth/login` attempts returned `[401, 401, 401, 401, 401, 401, 401, 401]` (no rate limiting).
- Cross-origin request with `Origin: https://evil.example.com` returned `Access-Control-Allow-Origin: https://evil.example.com` and `Access-Control-Allow-Credentials: true`.
- Missing `Content-Security-Policy` and `Referrer-Policy` headers.
- `/actuator/health` returned full DB and filesystem path details unauthenticated.
