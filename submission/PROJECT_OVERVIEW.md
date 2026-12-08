# SecureRoute — Submission Project Overview

**Project Name:** SecureRoute (Security-Hardened Last-Mile Logistics & Delivery Platform)

**Repository Branch:** `main`

**Modules:**
- `:backend` — Java 21 + Spring Boot `4.2.0` REST API + PostgreSQL 16 + Flyway (`V1`, `V2`)
- `:app` — Java 11 Android Material 3 Client (`compileSdk 37`, `minSdk 24`, Retrofit `3.0.0`, OkHttp `5.5.1`)
- `infra/` & `.github/workflows/` — Production packaging, least-privilege DB scripts, backup/restore scripts, and SHA-pinned CI/CD workflows

---

## Phase Progression Summary

1. **Phase 1 (`fbe5355`) — Greenfield Application & Security Baseline:** Built the full logistics workflow (`CUSTOMER`, `DISPATCHER`, `DELIVERY_AGENT`, `ADMIN`), baseline tests (`4` backend + `2` Android), initial `osv-scanner` (`29` vulnerabilities), and OWASP Top 10 assessment identifying `F-01` through `F-07`.
2. **Phase 2 (`6b58323`, `a8e7cc6`) — Security Remediation & Cryptographic Audit Trail:** Remediated all 7 findings (`F-01`–`F-07`), added mandatory transactional SHA-256 hash-chained `audit_events` with PostgreSQL immutability trigger `trg_audit_events_immutable`, upgraded dependencies (`0` backend CVEs, `0` shipping Android CVEs), and passed adversarial verification (`41/41` tests).
3. **Phase 3 (`9a83d0c`) — Productionisation, Monitoring & Recovery:** Added `dev`/`prod` profile isolation, hardened `ProductionSafetyValidator`, non-root `Dockerfile`, `railway.toml`, least-privilege `secureroute_app` SQL, SHA-pinned GitHub Actions, `HttpAccessLogFilter` ECS JSON logging, and tested `pg_dump`/`pg_restore` disaster recovery (`47/47` tests).
4. **Phase 4 (Current) — Final Verification & Submission:** Completed full repository/doc audit, created `README.md`, resolved a role-consistency `401` session-cleanup gap in `MainActivity.java` (`48/48` tests), re-ran all test/scan/DB checks fresh, documented honest deployment boundaries, and assembled this `submission/` package.

---

## Honest External Boundaries

- **Live Cloud Hosting (Railway) & Remote GitHub Actions:** **BLOCKED / PENDING** external account, `RAILWAY_TOKEN`, Git remote connection, and public TLS domain. All container/DB/production-profile behaviors were verified locally against real PostgreSQL 16.
- **Android Release Signing:** Unsigned release APK (`app-release-unsigned.apk`) builds cleanly with HTTPS-only enforcement; signed Play-ready distribution awaits an operator-generated release keystore outside Git.
