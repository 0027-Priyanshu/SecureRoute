# SecureRoute — Phase 2 Security Remediation Report

**Project:** SecureRoute (`:backend` + `:app`)  
**Remediation Date:** 2026-12-08  
**Baseline Reference:** `security/SECURITY_FINDINGS.md` (`F-01` – `F-07`)

---

## Summary of Remediated Issues

All seven Phase 1 findings (`F-01` through `F-07`) were remediated across the Spring Boot backend, PostgreSQL schema, and Android client, with automated regression tests and post-remediation dependency verification.

| ID | Title | Severity | Remediation Status | Verification Tests |
| :--- | :--- | :--- | :--- | :--- |
| `F-01` | Broken Object-Level Authorization (IDOR/BOLA) on Orders & Deliveries | Critical | **Fixed** | `SecurityRegressionTest#customerOrderOwnershipAndScopedListEnforcedAgainstBolaIdor`, `#deliveryAgentOwnershipAndScopedListEnforcedAgainstBolaIdor`, `#nonAdminRolesCannotAccessAdminOrAuditEndpoints` |
| `F-02` | Security Misconfiguration (Wildcard CORS, Missing Headers, Verbose Errors & Actuator) | High | **Fixed** | `SecurityRegressionTest#securityHeadersCorsAllowlistAndActuatorHardeningVerified`, `#injectionMalformedInputAndErrorSanitizationAreEnforced` |
| `F-03` | Authentication & Session Hardening Gaps (Fallback Secret, Brute Force, Weak Password, No Revocation) | High | **Fixed** | `SecurityRegressionTest#unauthenticatedExpiredTamperedAndAlgNoneTokensAreRejected`, `#logoutRevokesJwtAndDeactivatedUserTokenIsRejected`, `#weakPasswordRejectedAndRoleMassAssignmentIgnoredOnRegister`, `#loginBruteForceTriggersRateLimit429`; `ProductionSafetyValidatorTest` |
| `F-04` | Vulnerable Backend & Build/Test Dependencies (Supply Chain) | Critical / High | **Fixed (`:backend`: 0 vulns; `:app` release APK: 0 vulns)** | `osv-scanner 2.7.1` (`security/DEPENDENCY_SCAN_AFTER.md`, `security/raw-osv-after.json`) |
| `F-05` | Android Client Security Weaknesses (Plaintext Prefs, Body Logging, Global Cleartext, Backup) | High | **Fixed** | `SecurityClientHardeningTest#aesGcmTokenEncryptionRoundTripAndTamperRejection`, `#okHttpClientDisablesLoggingInReleaseAndUsesBasicInDebug` |
| `F-06` | Missing Delivery State-Machine Validation, Idempotency & Optimistic Concurrency | Medium | **Fixed** | `SecurityRegressionTest#deliveryStateMachineRejectsInvalidTransitionsAndDuplicateCompletion`, `#optimisticLockingRejectsStaleConcurrentOrderUpdate` |
| `F-07` | Absence of Persistent Business Audit Trail & Unbounded List Exposure | Medium | **Fixed** | `AuditTrailIntegrationTest` (`test1` – `test13`), bounded pagination (`MAX_PAGE_SIZE = 50`) |

---

## Detailed Remediation Log

### `F-01`: Broken Object-Level Authorization (IDOR / BOLA)
- **Root Cause:** Phase 1 controllers checked only `@PreAuthorize` role membership; `OrderService` and `DeliveryService` returned all records on list endpoints and permitted cross-customer order reads/updates/cancellations and cross-agent delivery mutations.
- **Files Modified:**
  - `backend/src/main/java/com/secureroute/backend/service/OrderService.java`
  - `backend/src/main/java/com/secureroute/backend/service/DeliveryService.java`
  - `backend/src/main/java/com/secureroute/backend/repository/OrderRepository.java`
  - `backend/src/main/java/com/secureroute/backend/repository/DeliveryRepository.java`
- **Fix Implemented:**
  - Added `enforceOrderReadOrWriteAccess` allowing access only to `ADMIN`, `DISPATCHER`, or the owning `CUSTOMER` (`order.getCustomer().getId().equals(principal.getId())`), returning `403 Forbidden` otherwise.
  - Added `enforceDeliveryReadAccess` and `enforceDeliveryAgentOrAdminAccess` restricting delivery mutations to `ADMIN` or the currently assigned `DELIVERY_AGENT`.
  - Scoped `listOrders` (for `CUSTOMER`) and `listDeliveries` (for `DELIVERY_AGENT`) to caller-owned/assigned records via `Pageable` repository queries capped at `MAX_PAGE_SIZE = 50`.
- **Residual Risk:** None for covered endpoints; if new endpoints are added in future phases, ownership checks must be replicated explicitly.

### `F-02`: Security Misconfiguration & Verbose Error / Actuator Exposure
- **Root Cause:** Wildcard CORS (`*`) with `allowCredentials(true)`, omitted CSP/Referrer-Policy/Permissions-Policy headers, raw Java exception class/message in 500 responses, `show-sql: true`, and `show-details: always` on `/actuator/health`.
- **Files Modified:**
  - `backend/src/main/java/com/secureroute/backend/config/SecurityConfig.java`
  - `backend/src/main/java/com/secureroute/backend/config/SecurityHardeningProperties.java`
  - `backend/src/main/java/com/secureroute/backend/controller/GlobalExceptionHandler.java`
  - `backend/src/main/java/com/secureroute/backend/security/CorrelationIdFilter.java`
  - `backend/src/main/resources/application.yml` & `application-prod.yml`
- **Fix Implemented:**
  - Configured explicit origin allowlist (`secureroute.security.allowed-cors-origins`, empty by default in `prod`) with `allowCredentials(false)` and restricted headers/methods.
  - Configured `Content-Security-Policy: default-src 'none'; frame-ancestors 'none'`, `X-Frame-Options: DENY`, `X-Content-Type-Options: nosniff`, `Referrer-Policy: no-referrer`, `Permissions-Policy: geolocation=(), microphone=(), camera=()`, and `Cache-Control: no-store`.
  - Added `CorrelationIdFilter` (validated `X-Request-Id` / generated UUID in MDC) and sanitized `GlobalExceptionHandler` JSON responses (`correlationId` returned to caller; full stack trace logged server-side only).
  - Set `spring.jpa.show-sql: false`, `server.error.include-message: never`, and `management.endpoint.health.show-details: never`.

### `F-03`: Authentication, Password Policy, Brute-Force Protection & Token Revocation
- **Root Cause:** Hardcoded dev JWT secret fallback could silently run in prod; `register` accepted 6-char numeric passwords; `/api/auth/login` lacked throttling; tokens lacked `jti`, algorithm validation, and revocation.
- **Files Modified / Added:**
  - `backend/src/main/java/com/secureroute/backend/config/ProductionSafetyValidator.java`
  - `backend/src/main/java/com/secureroute/backend/dto/AuthDtos.java` & `AdminDtos.java`
  - `backend/src/main/java/com/secureroute/backend/security/RateLimitService.java`
  - `backend/src/main/java/com/secureroute/backend/security/JwtService.java`
  - `backend/src/main/java/com/secureroute/backend/security/JwtAuthenticationFilter.java`
  - `backend/src/main/java/com/secureroute/backend/domain/RevokedToken.java` & `RevokedTokenRepository.java`
  - `backend/src/main/java/com/secureroute/backend/service/AuthService.java` & `AuthController.java`
  - `backend/src/main/resources/db/migration/V2__audit_and_hardening.sql`
- **Fix Implemented:**
  - `ProductionSafetyValidator` fails startup (`IllegalStateException`) if `jwt.secret` is `< 32` bytes or if `prod` profile / `enforceStrongSecrets` runs with default dev secrets or `secureroute.seed.enabled=true`.
  - Enforced `PASSWORD_POLICY_REGEX` (`10-100` chars requiring upper, lower, digit, and special character) on registration and admin user creation, with `BCryptPasswordEncoder(12)`.
  - Added sliding-window `RateLimitService` (default 5 failed logins/minute per IP+email, 10 registrations/minute per IP) returning `429 Too Many Requests` and auditing `AUTH_RATE_LIMITED` / `AUTH_LOGIN_FAILED` events.
  - Added `jti` claims, HMAC algorithm allowlist (`HS256`/`HS384`/`HS512`) pinned to `HS256` signing, `POST /api/auth/logout` persisting `jti` to `revoked_tokens`, and `JwtAuthenticationFilter` checks for both revoked `jti` and deactivated accounts (`userDetails.isEnabled()`).
- **Residual Risk:** `RateLimitService` stores sliding-window counters in JVM memory; multi-instance horizontal scaling in Phase 3+ should replace it with a distributed Redis/PostgreSQL store.

### `F-04`: Supply Chain / Dependency Upgrades
- **Files Modified:** `backend/build.gradle.kts`, `backend/gradle.lockfile`, `gradle/libs.versions.toml`, `app/gradle.lockfile`.
- **Fix Implemented:**
  - Upgraded Spring Boot from `3.5.16` to `4.2.0` (updating Spring Framework to `7.0.x`, Tomcat Embed to `11.0.27`, Jackson to `3.x`, PostgreSQL JDBC driver, and Log4j API).
  - Upgraded Android client networking libraries to `retrofit:3.0.0` and `okhttp:5.5.1`.
  - Re-ran `osv-scanner 2.7.1`: `:backend` reduced from **23 vulnerabilities to 0**; `:app` release APK runtime classpath has **0 vulnerabilities** (see `security/DEPENDENCY_SCAN_AFTER.md` for remaining AGP/test-tooling dependencies).

### `F-05`: Android Client Storage, Logging & Transport Security
- **Files Modified / Added:**
  - `app/src/main/java/com/example/secureroute/data/local/TokenManager.java`
  - `app/src/main/java/com/example/secureroute/data/remote/ApiClient.java`
  - `app/src/main/java/com/example/secureroute/data/remote/ApiService.java`
  - `app/src/main/java/com/example/secureroute/MainActivity.java`
  - `app/src/main/AndroidManifest.xml`
  - `app/src/main/res/xml/network_security_config.xml` (release: `cleartextTrafficPermitted="false"`)
  - `app/src/debug/res/xml/network_security_config.xml` (debug-only localhost/emulator cleartext)
- **Fix Implemented:**
  - Replaced plaintext `SharedPreferences` with `AndroidKeyStore`-backed 256-bit `AES/GCM/NoPadding` encryption (`ENC1:` prefixed IV + ciphertext) and clears legacy plaintext prefs on init.
  - Removed `HttpLoggingInterceptor` completely from non-debug builds (`BuildConfig.DEBUG == false`); debug builds log `Level.BASIC` only with `Authorization` and `Cookie` headers redacted.
  - Set `android:allowBackup="false"`, removed global `usesCleartextTraffic="true"`, and configured release vs. debug `network_security_config.xml`.
  - Updated `MainActivity` logout to invoke `POST /api/auth/logout` before clearing local encrypted session state.

### `F-06` & `F-07`: State-Machine Integrity, Optimistic Concurrency & Mandatory Audit Trail
- **Files Modified / Added:** `V2__audit_and_hardening.sql`, `User.java`, `Order.java`, `Delivery.java`, `DeliveryService.java`, `OrderService.java`, `UserAdminService.java`, `SystemReconciliationService.java`, `AuditService.java`, `AuditController.java`, `AuditDtos.java`.
- **Fix Implemented:**
  - Enforced explicit `ALLOWED_TRANSITIONS` matrix in `DeliveryService` rejecting backward/duplicate terminal transitions with `409 Conflict`.
  - Added `@Version` optimistic locking on `User`, `Order`, and `Delivery` returning `409 Conflict` on concurrent stale writes.
  - Implemented transactional PostgreSQL JSONB `audit_events` with SHA-256 hash chaining, `pg_advisory_xact_lock`, append-only DB trigger, `SYSTEM` actor support, and admin-only filtered/paginated query & verification endpoints (`docs/AUDIT_LOG_DESIGN.md`).
