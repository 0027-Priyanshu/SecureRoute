# SecureRoute — Security Findings Report (Phase 1 Baseline)

---

### F-01: Broken Object-Level Authorization (IDOR / BOLA) on Orders and Deliveries
- **OWASP Category:** A01 — Broken Access Control (OWASP API1:2023)
- **Severity:** **Critical** (CVSS v3.1: `8.6` — `AV:N/AC:L/PR:L/UI:N/S:U/C:H/I:H/A:N`)
- **Affected Component:** `backend` (`OrderController`, `OrderService`, `DeliveryController`, `DeliveryService`)
- **Affected Files / Endpoints:**
  - `backend/src/main/java/com/secureroute/backend/service/OrderService.java` (`listOrders`, `getOrder`, `updateOrder`, `cancelOrder`)
  - `backend/src/main/java/com/secureroute/backend/service/DeliveryService.java` (`listDeliveries`, `getDelivery`, `updateStatus`, `completeDelivery`, `failDelivery`)
- **Technical Explanation:** Endpoints restrict access only by role (`@PreAuthorize("hasAnyRole('CUSTOMER',...)")`), never verifying whether the authenticated customer owns the order or whether the authenticated delivery agent is assigned to the delivery. `GET /api/orders` and `GET /api/deliveries` also return all records across all customers/agents.
- **Supporting Evidence (Reproduced Locally):**
  - Authenticated as newly registered Customer 2 (`cust2`), `GET /api/orders/{customer1OrderId}` returned `HTTP 200` and `POST /api/orders/{customer1OrderId}/cancel` cancelled Customer 1's order (`HTTP 200`).
  - Authenticated as `agent2@secureroute.local`, `POST /api/deliveries/{deliveryIdAssignedToAgent1}/complete` returned `HTTP 200` and marked Agent 1's delivery `DELIVERED`.
- **Business Impact:** Any customer can read PII/addresses and cancel any other customer's shipments; any delivery agent can spoof delivery completions for deliveries assigned to other agents.
- **Recommended Remediation:** Enforce server-side ownership checks in `OrderService` and `DeliveryService` using `UserPrincipal`, scope list endpoints to the caller's owned/assigned records for `CUSTOMER` and `DELIVERY_AGENT`, and return `403 Forbidden` on unauthorized cross-user access.
- **Priority:** Immediate (P0)

---

### F-02: Security Misconfiguration (Wildcard CORS, Missing Security Headers, Verbose Error & Actuator Exposure)
- **OWASP Category:** A02 — Security Misconfiguration / A10 — Mishandling of Exceptional Conditions
- **Severity:** **High** (CVSS v3.1: `7.5` — `AV:N/AC:L/PR:N/UI:N/S:U/C:H/I:N/A:N`)
- **Affected Component:** `backend`
- **Affected Files / Endpoints:**
  - `backend/src/main/java/com/secureroute/backend/config/SecurityConfig.java` (`corsConfigurationSource`, `securityFilterChain`)
  - `backend/src/main/java/com/secureroute/backend/controller/GlobalExceptionHandler.java`
  - `backend/src/main/resources/application.yml` (`server.error.include-message`, `spring.jpa.show-sql`, `management.endpoint.health.show-details`)
- **Technical Explanation:** `SecurityConfig` configures `allowedOriginPatterns("*")` with `allowCredentials(true)`. Security headers omit explicit `Content-Security-Policy`, `Referrer-Policy`, and `Permissions-Policy`. `GlobalExceptionHandler` leaks `ex.getClass().getSimpleName() + ": " + ex.getMessage()` on 500s, `application.yml` enables `show-sql: true`, and `/actuator/health` exposes database and disk path metadata without authentication.
- **Supporting Evidence (Reproduced Locally):**
  - `GET /actuator/health` with `Origin: https://evil.example.com` returned `HTTP 200` with `Access-Control-Allow-Origin: https://evil.example.com`, `Access-Control-Allow-Credentials: true`, `CSP: None`, `Referrer-Policy: None`, and disclosed `"path": "/Users/priyanshu/AndroidStudioProjects/SecureRoute/backend/."` and `"database": "PostgreSQL"`.
- **Recommended Remediation:** Restrict CORS origins via explicit allowlist configuration, configure strict security headers, sanitize error responses via opaque correlation IDs, restrict `/actuator/health` details (`when-authorized`), and disable `show-sql` in non-dev profiles.
- **Priority:** High (P1)

---

### F-03: Authentication & Session Hardening Gaps (Fallback JWT Secret, No Brute-Force Protection, Weak Password Policy, No Revocation)
- **OWASP Category:** A07 — Authentication Failures / A04 — Cryptographic Failures
- **Severity:** **High** (CVSS v3.1: `7.5` — `AV:N/AC:L/PR:N/UI:N/S:U/C:H/I:N/A:N`)
- **Affected Component:** `backend`
- **Affected Files / Endpoints:**
  - `backend/src/main/resources/application.yml` (`secureroute.jwt.secret`)
  - `backend/src/main/java/com/secureroute/backend/dto/AuthDtos.java` (`@Size(min = 6)`)
  - `backend/src/main/java/com/secureroute/backend/controller/AuthController.java` (`/api/auth/login`, `/api/auth/register`)
  - `backend/src/main/java/com/secureroute/backend/security/JwtService.java`
- **Technical Explanation:** `application.yml` provides a hardcoded default JWT HMAC secret fallback (`secureroute-local-dev-jwt-secret-key-2026-change-me`). `POST /api/auth/login` has no rate limiting or brute-force lockout, `POST /api/auth/register` accepts weak 6-character numeric passwords (`123456`), JWTs lack `jti` / algorithm-pinning checks and have a 24-hour TTL with no server-side revocation (`logout`).
- **Supporting Evidence (Reproduced Locally):**
  - `POST /api/auth/register` with `"password": "123456"` succeeded with `HTTP 201`.
  - 8 consecutive failed `POST /api/auth/login` attempts returned `[401, 401, 401, 401, 401, 401, 401, 401]` without throttling (`429`).
- **Recommended Remediation:** Enforce strong secret validation outside dev/test profiles, enforce strong password complexity (`>= 10` chars with upper/lower/digit/special), add login/registration rate limiting (`429`), shorten access token TTL, and add `jti`-based token revocation on logout/account deactivation.
- **Priority:** High (P1)

---

### F-04: Vulnerable Backend & Build/Test Dependencies (Supply Chain)
- **OWASP Category:** A03 — Software Supply Chain Failures
- **Severity:** **Critical / High** (CVSS v3.1 up to `9.8`)
- **Affected Component:** `:backend` (`backend/build.gradle.kts`, `backend/gradle.lockfile`) and `:app` test/tooling (`app/gradle.lockfile`)
- **Technical Explanation:** `osv-scanner 2.7.1` scanned 298 packages and identified **29 vulnerabilities across 12 packages** (8 Critical, 9 High, 12 Medium), including `org.springframework:spring-webmvc:6.2.19` (`CVE-2026-47890`, `CVE-2026-47884`), `org.apache.tomcat.embed:tomcat-embed-core:10.1.55` (`CVE-2026-65905`, `CVE-2026-65637`, `CVE-2026-65182`, `CVE-2026-68525`, `CVE-2026-55276`), `org.postgresql:postgresql:42.7.11` (`CVE-2026-54291`), `com.fasterxml.jackson.core:jackson-core/databind:2.21.4`, and `org.apache.logging.log4j:log4j-api:2.24.3`.
- **Supporting Evidence:** Saved in `security/DEPENDENCY_SCAN_BEFORE.md` and `security/raw-osv-before.json`.
- **Recommended Remediation:** Upgrade `:backend` to patched Spring Boot / Spring Framework / Tomcat / PostgreSQL / Jackson / Log4j versions and re-verify via `osv-scanner`.
- **Priority:** High (P1)

---

### F-05: Android Client Security Weaknesses (Plaintext JWT Storage, Full Body HTTP Logging, Global Cleartext & Backup Enabled)
- **OWASP Category:** A04 — Cryptographic Failures / A02 — Security Misconfiguration / A09 — Security Logging Failures
- **Severity:** **High** (CVSS v3.1: `7.1` — `AV:L/AC:L/PR:N/UI:N/S:U/C:H/I:L/A:N`)
- **Affected Component:** `:app`
- **Affected Files:**
  - `app/src/main/java/com/example/secureroute/data/local/TokenManager.java`
  - `app/src/main/java/com/example/secureroute/data/remote/ApiClient.java`
  - `app/src/main/AndroidManifest.xml`
- **Technical Explanation:**
  1. `TokenManager` stores the JWT token, email, and role in unencrypted `SharedPreferences` (`secureroute_prefs`).
  2. `ApiClient` sets `HttpLoggingInterceptor.Level.BODY` unconditionally (including release builds), writing `Authorization: Bearer <jwt>` headers and recipient PII to Logcat.
  3. `AndroidManifest.xml` enables `android:allowBackup="true"` and `android:usesCleartextTraffic="true"` globally for all domains.
- **Supporting Evidence:** Directly observable in `TokenManager.java:18`, `ApiClient.java:19-20`, and `AndroidManifest.xml:7-12`.
- **Recommended Remediation:** Encrypt session tokens at rest using `AndroidKeyStore` AES-256-GCM, gate HTTP logging to `BuildConfig.DEBUG` at `Level.BASIC` (redacting `Authorization`), set `android:allowBackup="false"`, and replace global `usesCleartextTraffic="true"` with a scoped `network_security_config.xml` permitting localhost/emulator cleartext in debug builds only.
- **Priority:** High (P1)

---

### F-06: Missing Delivery State-Machine Validation, Idempotency & Optimistic Concurrency Control
- **OWASP Category:** A06 — Insecure Design / A08 — Software and Data Integrity Failures
- **Severity:** **Medium** (CVSS v3.1: `6.5` — `AV:N/AC:L/PR:L/UI:N/S:U/C:N/I:H/A:N`)
- **Affected Component:** `backend` (`Order`, `Delivery`, `DeliveryService`, `OrderService`)
- **Affected Files / Endpoints:**
  - `backend/src/main/java/com/secureroute/backend/service/DeliveryService.java` (`updateStatus`, `completeDelivery`, `failDelivery`)
  - `backend/src/main/java/com/secureroute/backend/domain/Order.java`, `Delivery.java`
- **Technical Explanation:** `DeliveryService.updateStatus` permits arbitrary status transitions (including reverting `DELIVERED` to `PENDING_ASSIGNMENT`). `completeDelivery` can be invoked repeatedly on an already-delivered shipment. Entities lack JPA `@Version` optimistic locking, risking lost updates under concurrent requests.
- **Supporting Evidence (Reproduced Locally):**
  - After completing a delivery (`DELIVERED`), a second `POST /api/deliveries/{id}/complete` returned `HTTP 200` and overwrote `completedAt`/`proofOfDelivery`; `PATCH /api/deliveries/{id}/status` with `{"status": "PENDING_ASSIGNMENT"}` returned `HTTP 200` and reverted the completed delivery.
- **Recommended Remediation:** Enforce an explicit state-transition matrix, prevent duplicate terminal operations (`409 Conflict`), add `@Version` optimistic locking on `User`, `Order`, and `Delivery`, and enforce bounded pagination on list endpoints.
- **Priority:** Medium (P2)

---

### F-07: Absence of Persistent Business Audit Trail & Unbounded Unfiltered List Exposure
- **OWASP Category:** A09 — Security Logging and Alerting Failures
- **Severity:** **Medium** (CVSS v3.1: `5.3` — `AV:N/AC:L/PR:L/UI:N/S:U/C:L/I:N/A:N`)
- **Affected Component:** `backend`
- **Affected Files:** `V1__initial_schema.sql`, all service classes (`OrderService`, `DeliveryService`, `UserAdminService`, `AuthService`).
- **Technical Explanation:** No `audit_events` table or tamper-evident audit logging exists for user creation/status/role changes, order creation/update/cancellation, or delivery creation/assignment/reassignment/status/completion/failure. Unbounded `findAllByOrderByCreatedAtDesc()` queries also return unpaginated datasets containing customer emails and recipient phones.
- **Supporting Evidence:** Inspected `V1__initial_schema.sql` (only `users`, `orders`, `deliveries`) and all service classes (zero audit persistence).
- **Recommended Remediation:** Implement transactional PostgreSQL JSONB `audit_events` with backend-derived actor identity, SHA-256 hash chaining, DB-level append-only triggers/permissions, and admin-only filtered/paginated `GET /api/admin/audit-events`.
- **Priority:** Medium (P2 — Mandatory Client Requirement)
