# SecureRoute — Academic & Engineering Retrospective

## 1. Original Problem & Objectives
Last-mile logistics platforms coordinate sensitive customer delivery addresses, order lifecycles, dispatchers, drivers, and administrative controls. Without strong server-side authorization, state integrity, and tamper-evident auditability, attackers can read/cancel arbitrary shipments (BOLA/IDOR), manipulate delivery states, or erase evidence of malicious changes. SecureRoute set out to build a complete end-to-end platform from scratch and systematically harden it across four engineering phases.

## 2. Architecture & Technology Choices
- **Spring Boot (`4.2.0`) + Java 21 (`:backend`):** Provided mature Spring Security filter chains, declarative `@Transactional` boundaries, Bean Validation, JPA optimistic locking, Flyway integration, and native ECS structured logging.
- **PostgreSQL 16:** Chosen over in-memory/NoSQL stores for strict ACID transactions, `JSONB` audit snapshots, `pg_advisory_xact_lock` serialization, PL/pgSQL immutability triggers, and granular role privileges (`secureroute_app`).
- **Android Java 11 (`:app`):** Native Material 3 Views + Retrofit 3 + OkHttp 5 + `AndroidKeyStore` AES-256-GCM satisfied the Android Java client requirement while enforcing platform transport and at-rest security.

## 3. Initial Assessment Findings (Phase 1)
Dynamic testing and `osv-scanner` inspection against the initial baseline uncovered **7 genuine vulnerabilities** (`F-01`–`F-07`):
- Critical cross-customer and cross-agent BOLA/IDOR (`F-01`)
- Wildcard CORS with credentials, missing security headers, verbose 500 stack traces, `show-sql`, and exposed `/actuator/health` metadata (`F-02`)
- Weak 6-char passwords, no brute-force throttling, fallback JWT secret risk, and no token revocation (`F-03`)
- 29 dependency CVEs across Spring Boot `3.5.16` / Tomcat / Jackson / PostgreSQL / Android test tooling (`F-04`)
- Plaintext `SharedPreferences`, unconditional `Level.BODY` HTTP logging, `allowBackup="true"`, and global cleartext traffic on Android (`F-05`)
- Arbitrary/reversible delivery state transitions and missing optimistic concurrency (`F-06`)
- Absence of any persistent business audit trail (`F-07`)

## 4. Security Remediations (Phase 2)
All 7 findings were remediated without dropping functional features: ownership/assignment enforcement and scoped queries fixed BOLA; `SecurityConfig` and `GlobalExceptionHandler` locked down CORS/headers/errors; `ProductionSafetyValidator`, `RateLimitService`, `BCrypt(12)`, and DB-backed `revoked_tokens` hardened auth; Spring Boot `4.2.0` / Retrofit `3.0.0` / OkHttp `5.5.1` eliminated all 23 backend CVEs; `TokenManager` and `ApiClient` secured the Android client; and `DeliveryService.ALLOWED_TRANSITIONS` + `@Version` enforced state-machine integrity.

## 5. Audit Trail Design
Business mutations execute `AuditService` (`Propagation.MANDATORY`) inside the exact same PostgreSQL transaction as entity changes, serialized by `pg_advisory_xact_lock`, computing SHA-256 `event_hash` over canonicalized JSONB `previous_value` and `new_value` snapshots plus `prev_hash`. Database trigger `trg_audit_events_immutable` prevents `UPDATE` and `DELETE`. Failed logins and rate-limit events persist via `Propagation.REQUIRES_NEW` so security alerts survive failed HTTP requests.

## 6. Concurrency & Transactional Integrity
Simultaneous requests are governed by JPA `@Version` (`409 Conflict` on stale updates) and PostgreSQL transaction-scoped advisory locks for linear hash-chain ordering. Rolled-back transactions (including optimistic locking failures) automatically roll back their `audit_events` rows, preventing phantom audit records.

## 7. Android Security
`TokenManager` encrypts tokens and profile data with an `AndroidKeyStore` 256-bit `AES/GCM/NoPadding` key (`ENC1:` framing) and clears legacy plaintext prefs. `ApiClient` removes `HttpLoggingInterceptor` from release builds, `AndroidManifest.xml` disables backups, `network_security_config.xml` blocks cleartext in release, and `MainActivity` clears session tokens upon `401` across all role dashboards.

## 8. CI/CD & Deployment Preparation (Phase 3)
Separated `dev`, `test`, and `prod` profiles; added multi-stage non-root `Dockerfile`, `railway.toml`, and `init-least-privilege-role.sql` (`secureroute_app`); and created three SHA-pinned GitHub Actions workflows with SHA-256 verified `osv-scanner` gates.

## 9. Monitoring & Recovery
Added `HttpAccessLogFilter` paired with `CorrelationIdFilter` and Spring Boot `4.2.0` ECS JSON console logging. Implemented `backup.sh` (`pg_dump -Fc` + SHA-256) and `restore_verify.sh` (`pg_restore` + schema/trigger/row verification), verified live by restoring a backup and running `GET /api/admin/audit-events/verify`.

## 10. Challenges Encountered
1. **Gradle Lockfiles & AGP 9 Tooling:** AGP `9.5.3` bundles older `androidLintTool` dependencies (`guava`, `bouncycastle`, `httpclient`, `commons-lang3`) inside `app/gradle.lockfile` even though `releaseRuntimeClasspath` is clean; CI scanning had to exclude `=androidLintTool$` while keeping full transparency.
2. **Docker Backend Isolation:** Root `settings.gradle.kts` includes `:app`, which requires Android SDK if evaluated directly. Solved cleanly via `infra/docker/settings.backend.gradle.kts` inside the container build stage.
3. **OSV-Scanner Filename Inference:** Discovered during testing that `osv-scanner` requires `-L gradle.lockfile:<path>` when scanning a filtered temporary lockfile.

## 11. Defects Discovered During Verification
- **Phase 2 Adversarial Review:** Fixed missing address/recipient fields in `OrderService.snapshot`, missing `@Size(max=500)` on delivery completion/failure DTOs, un-synced order status on `DELIVERY_CANCELLED` via `/status`, release `API_BASE_URL` pointing to `10.0.2.2`, and strict `HS256`/`jti` checks in JWT parsing.
- **Phase 4 Final Audit:** Fixed missing `401` session cleanup on Admin, Dispatcher, and Delivery Agent calls in `MainActivity.java`, created missing root `README.md`, and aligned `OWASP_ASSESSMENT.md` lockfile scope wording.

## 12. Testing Strategy
Combined fast unit tests (`JwtServiceTest`, `ProductionSafetyValidatorTest`, `HttpAccessLogFilterTest`, `SecurityClientHardeningTest`), full `SpringBootTest` integration + concurrency + tamper-simulation tests against real PostgreSQL 16 (`42` backend + `6` Android tests), live `prod`-profile `bootJar` execution against least-privilege DB roles, and real `pg_dump`/`pg_restore` verification.

## 13. What Went Well
- Treating security controls as testable invariants (`48` automated tests) caught real edge cases before final delivery.
- Separating `secureroute_migrator` from runtime `secureroute_app` eliminated table-owner trigger bypass from the running app.

## 14. What Could Be Improved
- Adding Android instrumented UI/Espresso tests on an emulator against a containerized test backend.
- Implementing a shared Redis store for `RateLimitService` before horizontal scaling.

## 15. Remaining Honest Limitations
1. **Single-JVM Rate Limiting:** `RateLimitService` uses an in-memory `ConcurrentHashMap`; multiple backend replicas would not share login/register rate-limit counters.
2. **Privileged DB Operator Threat:** A PostgreSQL superuser or table owner outside the app could still disable `trg_audit_events_immutable` and recompute hashes unless chain tips are anchored to external WORM/SIEM storage.
3. **Pending External Provisioning:** GitHub remote push/Actions execution, Railway cloud provisioning/live TLS URL, and release Android keystore signing are incomplete because no external cloud account, payment method, or production keystore exists in this environment.

## 16. Future Improvements
- Provision Railway + custom domain + GitHub Actions `production` CD and smoke-test signed release APKs end-to-end.
- Replace in-memory `RateLimitService` with Redis sliding-window counters.
- Export periodic `audit_events` hash-chain checkpoints to immutable cloud object storage (WORM) or an external SIEM.
