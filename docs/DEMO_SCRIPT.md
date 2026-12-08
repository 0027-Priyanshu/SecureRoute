# SecureRoute — Five-Minute Academic Demonstration Script

**Target Duration:** `5:00`

**Demo Mode:** Verified Local Environment (`127.0.0.1:8080` Spring Boot `dev` backend + PostgreSQL 16 `127.0.0.1:5433/secureroute` + Android Emulator debug build + terminal `curl`/`psql`)
*(Note: Live Railway cloud deployment is pending external provider setup, so all demonstrations use actual locally executed services.)*

---

### 0:00–0:30 — Introduction
- **Narration:** "SecureRoute is a security-hardened last-mile logistics platform built in four phases: baseline delivery workflows, OWASP Top 10 security remediation and cryptographic audit trail, productionisation/CI/CD/recovery, and final verification."
- **Visual:** Show `README.md` architecture diagram and explain the 4 roles (`CUSTOMER`, `DISPATCHER`, `DELIVERY_AGENT`, `ADMIN`).

### 0:30–1:15 — System Architecture
- **Narration:** "The system has three layers: an Android Java client encrypting tokens in `AndroidKeyStore`, a stateless Java 21 Spring Boot API enforcing RBAC and optimistic locking, and PostgreSQL 16 storing business entities plus an append-only SHA-256 hash-chained `audit_events` ledger."
- **Visual:** Briefly open:
  - `app/.../TokenManager.java` & `ApiClient.java`
  - `backend/.../SecurityConfig.java` & `AuditService.java`
  - `V2__audit_and_hardening.sql` (`trg_audit_events_immutable`)

### 1:15–2:15 — Core Logistics Workflow (Android + API)
- **Step 1 (Customer on Android Emulator):** Sign in as `customer@secureroute.local`, create an order (`New Order` dialog), confirm the `CREATED` card appears.
- **Step 2 (Dispatcher via `curl` / Android):** Sign in as `dispatcher@secureroute.local`, create delivery for that order (`POST /api/deliveries`) and assign to `agent1@secureroute.local` (`POST /api/deliveries/{id}/assign`).
- **Step 3 (Delivery Agent on Android Emulator):** Sign in as `agent1@secureroute.local`, refresh, tap `Mark In Transit` (`IN_TRANSIT`), then tap `Complete` (`DELIVERED`), showing the order automatically synchronizes to `DELIVERED`.

### 2:15–3:15 — Security Controls Demonstration
Run prepared terminal commands (using temporary local session tokens in memory, never printing production secrets):
1. **Unauthenticated / Tampered JWT Rejection (`401`):** `curl -i http://127.0.0.1:8080/api/orders` -> `401` with `X-Request-Id`.
2. **Customer BOLA / IDOR Rejection (`403`):** Register/login Customer 2 and request Customer 1's order (`GET /api/orders/{cust1OrderId}`) -> `403 Access denied`.
3. **RBAC Enforcement (`403`):** Customer calls `GET /api/admin/audit-events` -> `403 Access denied`.
4. **Invalid State Transition (`409`):** Attempt `POST /api/deliveries/{deliveredId}/complete` a second time -> `409 Conflict`.
5. **Logout Token Revocation (`401`):** Call `POST /api/auth/logout`, then replay the same JWT -> `401 Authentication required`.

### 3:15–4:15 — Tamper-Evident Audit Trail
1. **Query Audit Log as `ADMIN`:** Call `GET /api/admin/audit-events?entityType=ORDER&size=5` using `admin@secureroute.local` token -> show `actorId`, `actorRole`, `eventTimestamp`, `previousValue`, `newValue`, `correlationId`, `prevHash`, `eventHash`.
2. **Verify Hash Chain Integrity:** Call `GET /api/admin/audit-events/verify` -> `{"valid":true,"totalEvents":...,"message":"All audit events verified"}`.
3. **Database Immutability Trigger Proof (`psql`):** Run `UPDATE audit_events SET action = 'FORGED' WHERE sequence_number = 1;` -> PostgreSQL rejects with `ERROR: audit_events is append-only; UPDATE and DELETE are prohibited`.

### 4:15–5:00 — Engineering Quality & Honest Status
- **Show Terminal / Docs:**
  - `./gradlew :backend:test` (`42/42` passed) & `:app:testDebugUnitTest` (`6/6` passed) in `docs/FINAL_VERIFICATION_REPORT.md`.
  - `osv-scanner` (`0` backend vulnerabilities, `0` shipping Android vulnerabilities).
  - `.github/workflows/{backend-ci,android-ci,cd-deploy}.yml` (SHA-pinned CI/CD) & `infra/db/{backup.sh,restore_verify.sh}` verified against PostgreSQL 16.
  - Honest close (`docs/DEPLOYMENT_STATUS.md`): Local production profile and backup/restore are verified; live Railway deployment, remote GitHub Actions execution, and release APK signing remain pending external account/keystore setup.
