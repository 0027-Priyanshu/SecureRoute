# SecureRoute — Five-Minute Academic Demonstration Script

**Target Duration:** `5:00`

**Demo Mode:** Verified Local Environment (`127.0.0.1:8080` Spring Boot `dev` backend — or `SECUREROUTE_BACKEND_PORT=8081` if port `8080` is occupied — + PostgreSQL 16 `127.0.0.1:5433/secureroute` + Android Emulator debug build + terminal `curl`/`psql`)
*(Note: Live Railway cloud deployment is pending external provider setup, so all demonstrations use actual locally executed services.)*

---

### 0:00–0:30 — Introduction
- **Narration:** "SecureRoute is a security-hardened last-mile logistics platform built with a Java 21 Spring Boot 4.2.0 backend, PostgreSQL 16 with Flyway V1–V3 and a SHA-256 hash-chained audit ledger, and a native Material 3 Android Java client covering all four operational roles."
- **Visual:** Show `README.md` architecture diagram and `LoginActivity` (`01_login.png`) with the 4 role demo quick-fill chips (`CUSTOMER`, `DISPATCHER`, `DELIVERY_AGENT`, `ADMIN`).

### 0:30–1:15 — System Architecture
- **Narration:** "The Android app encrypts JWT tokens in `AndroidKeyStore` AES-256-GCM, routes each role to dedicated Fragments and Detail screens via `BottomNavigationView`, and calls Spring Boot APIs protected by RBAC, BOLA checks, rate limiting, `@Version` optimistic locking, and an append-only `audit_events` trigger."
- **Visual:** Briefly open `TokenManager.java`, `SecurityConfig.java`, `AuditService.java`, and `V2__audit_and_hardening.sql` (`trg_audit_events_immutable`).

### 1:15–2:30 — Complete End-to-End Logistics Workflow (100% Inside Android App)
- **Step 1 (Customer):** Sign in as `customer@secureroute.local`, view KPIs (`CustomerDashboardFragment`), tap **New Order** -> fill structured form in `CreateOrderActivity` -> submit -> open order in `OrderDetailActivity`, edit delivery notes, and view the live timeline.
- **Step 2 (Dispatcher):** Sign in as `dispatcher@secureroute.local`, open **Queue** (`DispatcherQueueFragment`), tap **Create & Assign** on the new order -> pick an active agent (`AgentPickerDialog` backed by `GET /api/deliveries/agents`) -> confirm assignment -> check **Deliveries** tab.
- **Step 3 (Delivery Agent):** Sign in as `agent1@secureroute.local`, open the assigned delivery in `DeliveryDetailActivity`, tap **Mark Picked Up** -> **Mark In Transit** -> **Complete Delivery** with recipient proof text -> confirm status updates to `Delivered` with full timestamps.

### 2:30–3:30 — Admin Oversight & Cryptographic Audit Trail (Android App + DB)
1. **Verify Hash Chain in Android UI:** Sign in as `admin@secureroute.local`, tap **Verify Audit Hash Chain** on `AdminDashboardFragment` -> `"VERIFIED • N events checked: All audit events verified"`.
2. **User & Operations Management:** Inspect **Users** (`AdminUsersFragment`) and **Operations** (`AdminOperationsFragment` -> `All Orders` / `All Deliveries`).
3. **Immutable Audit Ledger Inspection:** Open **Audit Log** (`AdminAuditFragment`), filter by entity/action, and tap an event card (`ORDER_DELIVERED`) to show formatted `Previous Value` / `New Value` JSON snapshots, `correlationId`, `prevHash`, and `eventHash`.
4. **PostgreSQL Immutability Trigger Proof (`psql`):** Attempt `UPDATE audit_events SET action = 'FORGED' WHERE sequence_number = 1;` -> PostgreSQL rejects with `ERROR: audit_events is append-only; UPDATE and DELETE are prohibited`.

### 3:30–4:30 — Security Controls Spot-Check (`curl`)
1. Unauthenticated `GET /api/orders` -> `401` with `X-Request-Id`.
2. Customer BOLA/IDOR attempt on another customer's order -> `403 Access denied`.
3. Non-admin `GET /api/admin/audit-events` -> `403 Access denied`.
4. Logout `POST /api/auth/logout` + JWT replay -> `401 Authentication required`.

### 4:30–5:00 — Verification Evidence & Honest Status
- Highlight `./gradlew :backend:test` (`45/45` passed), `./gradlew :app:testDebugUnitTest` (`11/11` passed), `osv-scanner` (`0` backend and `0` shipping Android vulnerabilities), and `FINAL_KNOWN_LIMITATIONS.md` (cloud Railway deploy & keystore signing remain pending external provisioning).
