# SecureRoute — Evaluator / Viva Questions & Answers

1. **Why SecureRoute?**
   Last-mile logistics apps handle home addresses, recipient contacts, and delivery custody handoffs. A single access-control or state-integrity flaw lets attackers cancel shipments, forge deliveries, or erase tracks. SecureRoute demonstrates building the product *and* hardening it end-to-end with verifiable evidence.

2. **Why Spring Boot?**
   Spring Boot 4.2 provides Spring Security filter chains, clean `@Transactional` rollback boundaries, Bean Validation, JPA optimistic locking, Flyway migration support, and native ECS structured logging with strong Java 21 typing.

3. **Why PostgreSQL?**
   PostgreSQL gives us strict ACID transactions, `JSONB` columns for structured before/after snapshots, `pg_advisory_xact_lock` for serializing hash-chain writes, `BEFORE UPDATE OR DELETE` triggers, and role-level privilege separation (`secureroute_app`).

4. **Why Android Java?**
   It fulfills the native Java Android client requirement while letting us cleanly enforce platform controls like `AndroidKeyStore` encryption, `network_security_config.xml`, R8 shrinking, and Retrofit/OkHttp interceptors.

5. **Explain JWT.**
   A JSON Web Token is a signed, compact bearer token (`header.payload.signature`). After login, the server signs claims (`sub`, `uid`, `jti`, `iat`, `exp`) with `HS256` so subsequent stateless API calls can verify who the user is without hitting a session store for session state—though we still check DB revocation (`jti`) and live user status.

6. **Explain authentication vs. authorization.**
   *Authentication* proves **who** you are (validating email/password or JWT signature and active status -> `401` if invalid). *Authorization* decides **what** you are allowed to touch (checking role and object ownership -> `403` if forbidden).

7. **Explain RBAC.**
   Role-Based Access Control assigns permissions to roles (`CUSTOMER`, `DISPATCHER`, `DELIVERY_AGENT`, `ADMIN`) instead of individual endpoints ad hoc. For example, only `ADMIN` can call `/api/admin/**`, and only `DISPATCHER`/`ADMIN` can assign deliveries.

8. **What is BOLA / IDOR?**
   Broken Object-Level Authorization (or Insecure Direct Object Reference) happens when an API checks *role* ("is this user a customer?") but forgets *ownership* ("does this customer own order X?"). In Phase 1, Customer 2 could read and cancel Customer 1's order; Phase 2 fixed this in `OrderService` and `DeliveryService`.

9. **What is the OWASP Top 10?**
   A standard awareness baseline listing the ten most critical web/application security risk categories (such as Broken Access Control, Security Misconfiguration, Supply Chain Failures, Cryptographic Failures, Injection, and Logging Failures). We assessed SecureRoute against all 10 categories in `security/OWASP_ASSESSMENT.md`.

10. **What vulnerabilities were found in Phase 1?**
    Seven genuine issues (`F-01`–`F-07`): BOLA/IDOR on orders & deliveries, wildcard CORS + missing headers + verbose 500s + actuator exposure, weak passwords + missing rate limit + no JWT revocation, 29 CVEs in older dependencies, plaintext Android prefs + body logging + global cleartext, missing delivery state-machine/optimistic locking, and no audit trail.

11. **How were they fixed?**
    Object-level ownership checks and scoped list queries, explicit CORS allowlist + CSP/security headers + `correlationId` error sanitization, `ProductionSafetyValidator` + 10-char password policy + `RateLimitService` + `revoked_tokens`, upgrading to Spring Boot 4.2 / Retrofit 3 / OkHttp 5.5, `AndroidKeyStore` AES-GCM + release logging removal + HTTPS-only release config, transition matrix + `@Version`, and hash-chained `audit_events`.

12. **Why use password hashing (`BCrypt`)?**
    Even if a database backup or table is leaked, attackers cannot recover plaintext passwords. `BCryptPasswordEncoder(12)` adds a unique per-user salt and an intentionally slow work factor (`2^12` rounds) to resist offline brute-force cracking.

13. **Why use token revocation (`revoked_tokens`)?**
    Because JWTs are self-contained until `exp` expires, logging out on the client alone leaves a stolen JWT usable. Storing the token's `jti` in `revoked_tokens` on `/api/auth/logout` and checking it in `JwtAuthenticationFilter` invalidates logged-out tokens immediately.

14. **Why is server-side validation necessary if the Android app validates inputs?**
    Attackers don't have to use the Android UI—they can send raw `curl` or scripted HTTP requests directly to the REST API, bypassing client checks or attempting mass assignment (`"role": "ADMIN"`). The server is the only trusted enforcement boundary.

15. **Explain optimistic locking.**
    Instead of locking database rows across HTTP calls, each mutable row carries a `version` counter. An update succeeds only if the `version` in the database still matches what the transaction read (`WHERE id = ? AND version = ?`), and increments `version` atomically.

16. **Explain `@Version`.**
    In JPA (`User`, `Order`, `Delivery`), annotating a `Long version` field with `@Version` makes Hibernate automatically include the version predicate in `UPDATE` SQL and throw `ObjectOptimisticLockingFailureException` if another transaction modified the row first.

17. **What happens during concurrent updates?**
    When two agents try to complete the same delivery simultaneously, the first transaction commits (`200 OK`) and bumps `version` from `0` to `1`; the second fails Hibernate's version check, rolls back cleanly (writing zero orphan audit rows), and `GlobalExceptionHandler` returns `409 Conflict`.

18. **Why is audit logging mandatory?**
    Application logs rotate and lack structured business diffs. Compliance and forensic investigations require a durable, queryable record of **who** changed **what** business entity, **when**, and **from which state to which state**.

19. **What are previous and new values?**
    JSON snapshots captured right before and right after a mutation (e.g., `status: "ASSIGNED"` -> `"IN_TRANSIT"`, or updated pickup/delivery addresses), excluding secrets like password hashes or JWTs.

20. **Why use `JSONB`?**
    PostgreSQL `JSONB` stores structured snapshots in binary parsed form so every entity type (`ORDER`, `DELIVERY`, `USER`, `AUTH_SESSION`) fits cleanly into one uniform `audit_events` table without needing brittle per-entity audit tables.

21. **Explain SHA-256 hash chaining.**
    Every `audit_events` row stores `prev_hash` (the previous row's `event_hash`) and computes `event_hash = SHA-256(canonical fields + prev_hash)` under `pg_advisory_xact_lock`. Changing, deleting, inserting, or reordering any past row breaks downstream hashes, which `GET /api/admin/audit-events/verify` detects immediately.

22. **What does the audit trigger prevent?**
    `trg_audit_events_immutable` (`BEFORE UPDATE OR DELETE ON audit_events`) raises a PostgreSQL exception if any SQL `UPDATE` or `DELETE` targets `audit_events`, making the table append-only for normal operations.

23. **What can a PostgreSQL superuser still do?**
    A superuser (or table owner) can run `ALTER TABLE audit_events DISABLE TRIGGER ...` and recompute hashes across subsequent rows. We mitigated runtime exposure by using non-owner `secureroute_app` (`SELECT, INSERT` only), while noting that full defense against a rogue DBA requires external WORM/SIEM hash-tip anchoring.

24. **Why use transactions for business changes and audit events?**
    Using `@Transactional` with `Propagation.MANDATORY` guarantees all-or-nothing atomicity: a business change cannot succeed without an audit row, and a failed/rolled-back business change never leaves a false orphan audit event.

25. **How does `AndroidKeyStore` protect tokens?**
    `TokenManager` generates a 256-bit AES-GCM key inside the Android hardware/system keystore so the raw key material is never stored in `SharedPreferences`. Encrypted values (`ENC1:<iv+ciphertext>`) also fail GCM authentication if tampered with on disk.

26. **Why disable cleartext traffic?**
    Plain `HTTP` leaks JWTs and delivery PII to anyone on the same Wi-Fi or network path. Setting `cleartextTrafficPermitted="false"` in release `network_security_config.xml` plus a Gradle build check ensures release builds only talk over HTTPS.

27. **How are secrets managed?**
    No real secrets live in Git (`.env`, `*.jks`, `*.key` are gitignored and checked in CI). `prod` requires `JWT_SECRET` and DB credentials via environment variables (Railway Variables / GitHub Environment secrets), validated fail-fast by `ProductionSafetyValidator`.

28. **What does CI/CD do?**
    On PRs/pushes, `backend-ci.yml` and `android-ci.yml` check secret hygiene, run automated tests against real PostgreSQL 16, build artifacts, and fail on CVEs via `osv-scanner`. `cd-deploy.yml` gates production deploys behind `production` environment approvals and post-deploy `/actuator/health` checks.

29. **Why pin GitHub Actions to commit SHAs?**
    Mutable tags like `@v4` can be moved if an upstream maintainer account or action repo is compromised (supply-chain attack). Pinning to an immutable 40-character Git commit SHA guarantees CI executes the exact audited action revision.

30. **How does backup/restore work?**
    `infra/db/backup.sh` runs `pg_dump --format=custom` and writes a `.sha256` checksum. `infra/db/restore_verify.sh` verifies the checksum, runs `pg_restore --exit-on-error`, checks Flyway history and `trg_audit_events_immutable`, and we verified `GET /api/admin/audit-events/verify` returns `valid: true` on the restored DB.

31. **What is the rollback strategy?**
    Use Railway's immutable deployment rollback (or `git revert` + CD re-run) for code regressions; follow backward-compatible expand-and-contract Flyway forward fixes for schemas; or restore the pre-deploy `pg_dump` backup + re-apply `init-least-privilege-role.sql` if data corruption occurs.

32. **What remains incomplete?**
    Remote GitHub runner execution (no `git remote` attached yet), live Railway cloud deployment & public HTTPS URL (no provider token/account provisioned locally), signed Play-ready Android APK (no operator release keystore created), and distributed Redis rate limiting for multi-replica scaling.
