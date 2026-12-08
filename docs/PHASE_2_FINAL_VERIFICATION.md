# SecureRoute — Phase 2 Final Adversarial Verification Report

**Verifier Role:** Independent Adversarial Security Engineer  
**Verification Date:** 2026-12-08  
**Scope:** Independent source, SQL migration, configuration, dependency lockfile, and adversarial test verification prior to Phase 3.

---

## 1. Verification Area Verdicts

| Area | Verdict | Summary |
| :--- | :--- | :--- |
| 1. Audit Trail Verification | **PASS** *(with documented DB superuser limitation)* | Every persistent business-state mutation records an atomic `audit_events` row (`Propagation.MANDATORY`), serialized via `pg_advisory_xact_lock`, SHA-256 hash-chained, and protected by `trg_audit_events_immutable`. Fixed missing mutable fields in `OrderService.snapshot` during verification. |
| 2. Authentication & Authorization | **PASS** | Forged, expired, `alg=none`, `HS384`, missing-`jti`, revoked (`logout`), and deactivated-user JWTs are rejected (`401`). Role demotions take effect immediately (`403`). Cross-customer BOLA, unassigned-agent delivery access, and non-admin admin/audit access are blocked (`403`). |
| 3. Concurrency & Rate Limiting | **PASS** *(single-instance rate limit documented)* | Simultaneous delivery completions & order updates enforce `@Version` optimistic locking (`409 Conflict`), preserve valid SHA-256 hash chains with zero phantom audit events, and concurrent failed logins enforce exact `5/min` rate-limit thresholds (`429`). |
| 4. Android Security | **PASS** | `TokenManager` encrypts tokens/PII via `AndroidKeyStore` AES-256-GCM; `ApiClient` omits HTTP logging in release and redacts `Authorization`/`Cookie` at `Level.BASIC` in debug; `AndroidManifest.xml` sets `allowBackup="false"`, exports only `LoginActivity` (`LAUNCHER`), and enforces HTTPS-only in release vs. localhost-only cleartext in debug. Fixed release `API_BASE_URL` & 401 redirect during verification. |
| 5. Dependency Verification | **PASS** | `osv-scanner 2.7.1` confirms **0** vulnerabilities in `backend/gradle.lockfile` (`147` packages) and **0** vulnerabilities in `:app` `releaseRuntimeClasspath`. All 6 remaining findings in `app/gradle.lockfile` (`185` packages) are confined solely to `androidLintTool`. |

---

## 2. Detailed Inspection & Evidence

### Area 1 — Audit Trail Verification
- **Files & Methods Inspected:**
  - `backend/src/main/resources/db/migration/V2__audit_and_hardening.sql` (`audit_events`, `prevent_audit_events_mutation()`, `trg_audit_events_immutable`)
  - `backend/src/main/java/com/secureroute/backend/audit/AuditService.java` (`recordAuthenticated`, `recordActor`, `recordSystem`, `recordSecurityEvent`, `recordInternal`, `queryEvents`, `verifyChain`, `canonicalize`, `computeHash`)
  - `backend/src/main/java/com/secureroute/backend/controller/AuditController.java` (`listAuditEvents`, `verifyChain`)
  - `backend/src/main/java/com/secureroute/backend/service/AuthService.java`, `OrderService.java`, `DeliveryService.java`, `UserAdminService.java`, `SystemReconciliationService.java`
- **Verification Findings & Fixes Applied:**
  - *Defect Fixed:* `OrderService.snapshot(Order)` previously omitted `pickupAddress`, `deliveryAddress`, `recipientName`, `recipientPhone`, and `packageDescription`, causing `ORDER_UPDATED` events to miss address/recipient changes in `previous_value`/`new_value`. Updated `OrderService.snapshot` to record all mutable business fields and verified via `AuditTrailIntegrationTest#test2_orderModificationRecordsPreviousAndNewValues`.
  - *Defect Fixed:* `DeliveryDtos.CompleteDeliveryRequest` and `FailDeliveryRequest` lacked `@Size(max = 500)`, risking `500` DB truncation errors; `DeliveryService.updateStatus` allowed `CANCELLED` via `/status` without syncing `Order.status`. Both were fixed and covered by `SecurityRegressionTest`.
  - *Adversarial Tamper Testing (`AuditTrailIntegrationTest#test14_verifyChainDetectsAlteredDeletedInsertedAndReorderedAuditRows`):* Verified inside rolled-back PostgreSQL transactions (`ALTER TABLE audit_events DISABLE TRIGGER trg_audit_events_immutable`) that `verifyChain()` detects: (a) altered row fields (`Hash mismatch detected`), (b) deleted middle rows (`Broken prev_hash linkage`), (c) reordered `sequence_number` values, and (d) forged out-of-chain insertions. Also verified via `test8` and `test10` that normal SQL `UPDATE`/`DELETE` raises a PostgreSQL trigger exception and rolled-back business transactions leave zero orphan audit rows.
- **Honest Limitation (Privileged DB Operator):**
  - Because `audit_events` currently has **no external cryptographic anchor** (such as an external HMAC key, KMS signature, or off-host WORM/SIEM replication), a PostgreSQL superuser or schema owner who disables `trg_audit_events_immutable` and knows `AuditService.computeHash` could rewrite rows from sequence `1..N` and recompute valid `prev_hash`/`event_hash` values across the entire chain. Mitigations for Phase 3+/production: execute the backend datasource under a non-owner least-privilege DB role (`SELECT, INSERT` only on `audit_events`) and stream/anchor chain tips externally.

### Area 2 — Authentication & Authorization
- **Files & Methods Inspected:** `JwtService.java` (`generateToken`, `parseClaims`), `JwtAuthenticationFilter.java` (`doFilterInternal`), `SecurityConfig.java`, `CustomUserDetailsService.java`, `UserPrincipal.java`, `AuthService.java`, `OrderService.java`, `DeliveryService.java`, `AdminUserController.java`.
- **Verification Findings & Fixes Applied:**
  - *Hardening Applied:* Tightened `JwtService.ALLOWED_ALGS` strictly to `Set.of("HS256")` (matching `generateToken`), and updated `JwtAuthenticationFilter.doFilterInternal` to reject tokens missing a non-blank `jti` claim (`401`).
  - *Role-Change Behavior Verified (`SecurityRegressionTest#roleDemotionTakesEffectImmediatelyOnExistingJwt`):* Because `JwtAuthenticationFilter` loads live authorities from `CustomUserDetailsService` on every request rather than trusting the JWT `role` claim, demoting an `ADMIN` to `CUSTOMER` revokes `/api/admin/**` and `/api/admin/audit-events` access (`403`) on the already-issued JWT immediately.
  - *Tests Executed:* Expired, signature-tampered, `alg=none`, `HS384`, missing-`jti`, missing-header, post-logout (`POST /api/auth/logout`), and deactivated-user tokens all returned `401`. Cross-customer `GET`/`PUT`/`POST /cancel`, unassigned-agent `GET`/`PATCH /status`/`POST /complete`/`POST /fail`, and non-admin `/api/admin/**` all returned `403`.

### Area 3 — Concurrency & Rate Limiting
- **Files & Methods Inspected:** `User.java`, `Order.java`, `Delivery.java` (`@Version`), `GlobalExceptionHandler.java` (`handleOptimisticLock`), `RateLimitService.java` (`allowLoginAttempt`, `allowRegisterAttempt`, `resetLoginAttempts`), `AuditService.java` (`pg_advisory_xact_lock`).
- **Tests Executed:**
  - `SecurityRegressionTest#simultaneousDeliveryCompletionAndOrderUpdatesPreserveConsistentAudit`: 4 concurrent `POST /complete` calls returned strictly `1 x 200` and `3 x 409 Conflict` with `1` `DELIVERY_COMPLETED` audit event; 4 concurrent `PUT /api/orders/{id}` calls returned strictly `200` or `409` with exact matching `ORDER_UPDATED` count and valid hash chain.
  - `SecurityRegressionTest#optimisticLockingRejectsStaleConcurrentOrderUpdate` and `AuditTrailIntegrationTest#test11_concurrentStateUpdatesPreserveHashChainAndDetectVersionConflict`: verified `@Version` conflict detection and serialized advisory-locked hash chaining.
  - `SecurityRegressionTest#concurrentRateLimitRequestsEnforceExactThreshold`: 10 simultaneous failed login requests produced exactly `5 x 401` and `5 x 429`.
- **Honest Limitation (Rate Limiting Scope):**
  - `RateLimitService` uses an in-memory `ConcurrentHashMap<String, Deque<Long>>`. It is **local to a single JVM instance**: restarting the backend resets counters, and horizontally scaled multi-instance deployments do not share rate-limit state (unless backed by Redis/PostgreSQL in Phase 3+).

### Area 4 — Android Security
- **Files Inspected:** `app/build.gradle.kts`, `app/src/main/AndroidManifest.xml`, `app/src/main/res/xml/network_security_config.xml`, `app/src/debug/res/xml/network_security_config.xml`, `TokenManager.java`, `ApiClient.java`, `MainActivity.java`, `LoginActivity.java`.
- **Verification Findings & Fixes Applied:**
  - *Defect Fixed:* `app/build.gradle.kts` previously defined `API_BASE_URL = "http://10.0.2.2:8080/"` in `defaultConfig` for both debug and release. Moved cleartext `http://10.0.2.2:8080/` strictly to `buildTypes.debug` and configured `buildTypes.release` with `https://api.secureroute.example/`.
  - *Hardening Applied:* Added `401` auto-logout handling in `MainActivity` to clear `TokenManager` and return to `LoginActivity` if a session token is revoked or deactivated server-side.
  - *Confirmed Controls:* `AndroidKeyStore` 256-bit `AES/GCM/NoPadding` encryption with `ENC1:` framing (`TokenManager`, clearing legacy plaintext prefs on init); `ApiClient` attaches `HttpLoggingInterceptor` (`Level.BASIC`, redacting `Authorization`/`Cookie`) only when `BuildConfig.DEBUG` is true; `AndroidManifest.xml` sets `android:allowBackup="false"`, exports only `LoginActivity`, and separates release (`cleartextTrafficPermitted="false"`) from debug (`10.0.2.2`/`127.0.0.1`/`localhost` cleartext).
- **Honest Verification Boundary:**
  - JVM unit tests (`SecurityClientHardeningTest`) verify pure-Java `AES/GCM/NoPadding` encryption/tamper-rejection and `OkHttpClient` release/debug logging configuration; `AndroidKeyStore` hardware execution and `network_security_config` enforcement on a physical/emulator Android device were not executed via instrumentation tests in Phase 2.

### Area 5 — Dependency Verification
- **Commands Executed:**
  - `osv-scanner --version` (`2.7.1`)
  - `osv-scanner scan source -L backend/gradle.lockfile -L app/gradle.lockfile --all-packages --format table`
  - `./gradlew :app:dependencies --configuration releaseRuntimeClasspath`
  - Lockfile inspection of `app/gradle.lockfile`
- **Actual Results:**
  - `backend/gradle.lockfile` (`147` packages): **`0` vulnerabilities**.
  - `:app` `releaseRuntimeClasspath`: **`0` vulnerabilities** (uses `retrofit:3.0.0`, `okhttp:5.5.1`, `listenablefuture:1.0`).
  - `app/gradle.lockfile` (`185` packages): **`6` vulnerabilities across `5` packages** (`com.google.guava:guava:33.4.0-jre`, `org.apache.commons:commons-lang3:3.16.0`, `org.apache.httpcomponents:httpclient:4.5.6`, `org.bouncycastle:bcpkix-jdk18on:1.80.2`, `org.bouncycastle:bcprov-jdk18on:1.80.2`). Lockfile inspection proves all 5 are bound **exclusively to `androidLintTool`** (build-time AGP `9.5.3` lint tooling) and do not ship in the APK. *(Updated `security/DEPENDENCY_SCAN_AFTER.md` to reflect `androidLintTool` accurately.)*

---

## 3. Commands & Test Summary Executed After Final Verification Edits

| Command | Result |
| :--- | :--- |
| `./gradlew :backend:test --rerun-tasks` | **37 passed, 0 skipped, 0 failed** |
| `./gradlew :app:testDebugUnitTest` | **4 passed, 0 skipped, 0 failed** |
| `./gradlew :app:assembleDebug :app:assembleRelease :app:lintDebug` | **Build finished successfully** |
| `osv-scanner scan source -L backend/gradle.lockfile -L app/gradle.lockfile --all-packages` | **0 backend vulns; 0 release APK vulns; 6 `androidLintTool`-only vulns** |

---

## Final Phase 2 Readiness Verdict

**PASS** — All five verification areas passed adversarial inspection, all discovered defects were fixed and covered by automated regression tests (`41/41` passing), residual risks are honestly documented, and no unresolved critical or high-severity issues remain. Ready to proceed to Phase 3 when authorized.
