# SecureRoute — Phase 3 Production Architecture & Provider Selection

**Status:** Designed & Verified Locally (Cloud Live Provisioning: `BLOCKED` pending external provider account/token & custom domain)  
**Baseline Commit:** `a8e7cc6` (`main`)  
**Scope:** Backend (`:backend`, Java 21 + Spring Boot 4.2.0), PostgreSQL 16, CI/CD (GitHub Actions), Android Release Client (`:app`, Java 11)

---

## 1. Executive Summary

SecureRoute is a security-hardened last-mile logistics and delivery management platform consisting of:
1. A stateless Spring Boot 4.2.0 REST API (`:backend`) enforcing JWT (`HS256`) authentication with database-backed `jti` revocation, live RBAC evaluation (`CUSTOMER`, `DISPATCHER`, `DELIVERY_AGENT`, `ADMIN`), per-endpoint rate limiting, optimistic locking (`@Version`), and a SHA-256 hash-chained append-only `audit_events` ledger.
2. A PostgreSQL 16 relational database managed by Flyway migrations (`V1__initial_schema.sql`, `V2__audit_and_hardening.sql`) and protected by an immutability trigger (`trg_audit_events_immutable`).
3. An Android Java client (`:app`) using `AndroidKeyStore` AES-256-GCM token encryption (`TokenManager`) and release HTTPS-only network security configuration (`network_security_config.xml`).

Phase 3 transitions this codebase from local/test execution to a reproducible, cloud-ready production architecture with environment isolation, least-privilege database access, automated CI/CD gates, structured JSON observability, verified `pg_dump`/`pg_restore` disaster recovery, and deterministic rollback procedures.

---

## 2. Hosting Provider Comparison & Selection (2026 Verified)

Three modern PaaS providers supporting Dockerized Spring Boot + Managed PostgreSQL + automatic HTTPS edge termination were evaluated against actual 2026 documentation and pricing:

| Criterion | **Railway (Recommended Primary)** | **Render** | **Fly.io** |
| :--- | :--- | :--- | :--- |
| **Free / Zero-Card Tier** | **Permanent Free Plan ($5/mo usage credit, NO credit card required)** as of Dec 2026 update. Up to 3 services per project, 0.5 GB RAM/service, 0.5 GB volume. Sleeps after ~5–10 min inactivity and wakes on request. | Free Web Service ($0/mo, 512 MB RAM, sleeps after 15 min idle, 5 GB/mo bandwidth cap as of Apr 2026). **Free PostgreSQL expires after 30 days** (+14-day grace period) and lacks automated backups. | Free Plan ($5/mo credit) **requires a credit card**; without a card, limited to $1 for 7 days. **No hard spend cap** — exceeding $5 bills from $0.00. |
| **Paid Entry Tier (Always-On)** | **Hobby Plan ($5/mo minimum spend)** (~$8–$16/mo typical for always-on Spring Boot + Postgres): removes sleep, unlocks 5 GB live-resizable volumes and HA Postgres. | Web Starter ($7/mo) + Starter Postgres ($6/mo + $0.30/GB) = **~$13.30/mo** before bandwidth overages. | Dedicated/Shared MicroVMs + Managed Postgres Developer ($4/mo, capped at 20 connections, auto-pauses after 15 min idle). |
| **PostgreSQL Persistence & Backups** | Persistent volume on Free & Hobby plans; manual `pg_dump` over private/proxy TCP or scheduled snapshots on paid tiers. Does **not** auto-expire after 30 days. | Free Postgres **deleted after 30 days** unless upgraded; automated backups/PITR require paid Postgres. | Managed Postgres requires paid plan for HA/automated snapshots; Developer plan pauses after 15 min idle. |
| **TLS & Custom Domains** | Automatic managed HTTPS (`*.up.railway.app`) + custom CNAME TLS via Let's Encrypt. | Automatic managed HTTPS (`*.onrender.com`) + custom domain TLS. | Automatic Anycast HTTPS (`*.fly.dev`) + custom certificate provisioning. |
| **Internal Service Networking** | Built-in private IPv6/DNS networking (`*.railway.internal`) with zero internal egress fees. | Private networking included on paid web services. | WireGuard 6PN private network (`*.internal`). |
| **Spring Boot 21 + Docker Support** | Native `Dockerfile` & `railway.toml` deployment; passes `PORT` and `DATABASE_URL` directly. | Native `Dockerfile` & `render.yaml` Blueprint support. | Native `Dockerfile` & `fly.toml`; requires explicit memory tuning (`-Xmx`) for small VMs. |

### Provider Decision: **Railway**
**Railway** is selected as SecureRoute's primary production hosting target because:
1. It is the only evaluated platform in 2026 whose **free tier does not expire the PostgreSQL database after 30 days** and **does not require a credit card or risk uncapped overage charges**.
2. Its **Hobby tier ($5/mo minimum)** scales smoothly to always-on production workloads with persistent volumes, private DB networking, and health-check-gated zero-downtime rollouts (`railway.toml`).
3. Standard OCI `Dockerfile` packaging keeps SecureRoute portable: if migrating later to Render, Fly.io, AWS ECS, or Google Cloud Run, only provider orchestration config changes while the container image, Flyway migrations, and PostgreSQL schema remain identical.

### Honest External Boundary Status
No live cloud provider account, `RAILWAY_TOKEN`, billing profile, or registered public TLS domain exists in this local environment. Per engineering integrity rules:
- **No fabricated deployment URLs or synthetic cloud test passes** are claimed.
- Live cloud provisioning (`railway up`, live DNS CNAME, live remote `/actuator/health` URL) is explicitly recorded as **`BLOCKED`** on external account/credentials, while every deployable artifact (`Dockerfile`, `railway.toml`, `application-prod.yml`, least-privilege DB SQL, CI/CD workflows, backup/restore scripts, and Android release build) is built and verified locally against real PostgreSQL 16.

---

## 3. Target Production System Architecture

```mermaid
flowchart LR
    Android["Android Release App<br/>(HTTPS-only, KeyStore AES-256-GCM)"] -->|"TLS 1.2 / 1.3 (HTTPS)<br/>JWT Bearer + X-Request-Id"| Edge["Railway Edge Proxy<br/>(TLS Termination & Routing)"]
    Edge -->|"HTTP :8080 (Private)"| Backend["secureroute-backend Container<br/>(Non-root UID, Eclipse Temurin JRE 21)"]
    Backend -->|"Private Network TLS/TCP<br/>Role: secureroute_app<br/>(No UPDATE/DELETE on audit_events)"| PG[("PostgreSQL 16<br/>Persistent Volume")]
    Migrator["Release / Admin Migration Step<br/>(Role: secureroute_migrator / Owner)"] -->|"Flyway V1..Vn"| PG
    Ops["Backup Runner / GitHub Actions<br/>(pg_dump -Fc)"] -->|"Encrypted Artifact / Off-Host Storage"| Backup[("Off-Host Backup Storage")]
    GH["GitHub Actions CI/CD<br/>(Pinned SHAs + OSV Scanner)"] -->|"Verified Image / Railway CLI"| Edge
```

---

## 4. Network, TLS & Transport Security

1. **Public Edge TLS:** Clients connect exclusively via HTTPS (`443`) terminated at Railway's edge proxy (`*.up.railway.app` or a custom domain such as `https://api.secureroute.example`).
2. **Android Client Enforcement:**
   - Release builds use `app/src/main/res/xml/network_security_config.xml` (`cleartextTrafficPermitted="false"` globally).
   - Debug cleartext exceptions (`10.0.2.2`, `127.0.0.1`, `localhost`) exist strictly in `app/src/debug/res/xml/network_security_config.xml` and are excluded from release APKs.
   - `app/build.gradle.kts` validates at configuration/build time that release `API_BASE_URL` uses `https://`.
3. **Database Network Isolation:**
   - In Railway, PostgreSQL communicates with `secureroute-backend` over the private internal network (`postgres.railway.internal:5432`) without exposing database ports on the public internet during normal API traffic.
   - External TLS (`sslmode=require` or `verify-full`) is supported via `SECUREROUTE_DB_URL` / `PGSSLMODE` whenever connecting over a TCP proxy for backups or external managed Postgres (e.g., Neon/RDS/Render).
4. **HTTP Security Headers & CORS:**
   - `SecurityConfig` enforces `Content-Security-Policy: default-src 'none'; frame-ancestors 'none'`, `X-Frame-Options: DENY`, `X-Content-Type-Options: nosniff`, `Referrer-Policy: no-referrer`, and explicit origin allowlisting via `CORS_ALLOWED_ORIGINS` (empty by default in `prod`, blocking arbitrary browser cross-origin calls).

---

## 5. Environment Separation & Secrets Flow

| Environment | Spring Profile | Data Seeding | JWT Secret Policy | DB Credentials |
| :--- | :--- | :--- | :--- | :--- |
| **Local Dev** | `dev` (default) | `DevDataSeeder` enabled (`secureroute.seed.enabled=true`) | Local dev fallback allowed | Local PostgreSQL `127.0.0.1:5433/secureroute` |
| **CI / Integration Test** | `test` | Disabled (`false`) | Dedicated CI test secret (`>= 32` bytes) | Ephemeral CI PostgreSQL 16 service container |
| **Production** | `prod` (mandatory) | **Strictly disabled** (enforced by `ProductionSafetyValidator`) | Mandatory env var `JWT_SECRET` (`>= 32` bytes, dev prefixes/placeholders rejected) | Mandatory env vars (`SECUREROUTE_DB_URL` or `DATABASE_URL`, `SECUREROUTE_DB_USERNAME`, `SECUREROUTE_DB_PASSWORD`) |

- Secrets are **never committed to Git** (`.env`, `*.jks`, `*.keystore`, `*.p12`, `*.pem`, `*.key`, `backups/` ignored in `.gitignore`).
- Secrets reside in **GitHub Environment Secrets (`production`)** for CI/CD and **Railway Service Variables** for runtime.
- `ProductionSafetyValidator` fails application startup fast if `prod` runs with weak/default JWT secrets, empty DB password, `show-sql=true`, or `secureroute.seed.enabled=true`.

---

## 6. Database Architecture & Least-Privilege Separation

Phase 2 identified a residual risk (`docs/PHASE_2_FINAL_VERIFICATION.md`): a backend running as the PostgreSQL schema owner/superuser could theoretically execute `ALTER TABLE audit_events DISABLE TRIGGER trg_audit_events_immutable`. Phase 3 eliminates that privilege at runtime:
- **`secureroute_migrator` (or platform admin role):** Owns tables and executes Flyway schema migrations (`V1`, `V2`, future `V3+`).
- **`secureroute_app` (runtime application role):** Created by `infra/db/init-least-privilege-role.sql`. Granted:
  - `CONNECT` on database and `USAGE` on schema `public` (no `CREATE` on schema `public`).
  - `SELECT, INSERT, UPDATE, DELETE` on `users`, `orders`, `deliveries`, `revoked_tokens`.
  - `SELECT` on `flyway_schema_history`.
  - **`SELECT, INSERT` ONLY on `audit_events`** (no `UPDATE`, `DELETE`, `TRUNCATE`, or `ALTER` ownership privilege).
  - `USAGE, SELECT` on `audit_events_sequence_number_seq`.
- Because `secureroute_app` is neither `SUPERUSER` nor table owner of `audit_events`, it **cannot** disable `trg_audit_events_immutable` or mutate/delete historical audit rows even if the application container were compromised.

---

## 7. CI/CD, Observability, Backup & Rollback Overview

- **CI/CD (`.github/workflows/`):** Three workflows (`backend-ci.yml`, `android-ci.yml`, `cd-deploy.yml`) with **every third-party GitHub Action pinned to an immutable 40-character commit SHA**, `permissions: contents: read` least privilege, `osv-scanner` vulnerability gating, secret-leak checks, and gated `production` environment deployment.
- **Observability:** Correlation IDs (`CorrelationIdFilter`, `X-Request-Id`), structured JSON console logging in `prod`, sanitized HTTP access logs (`HttpAccessLogFilter` logging method/path/status/latency/correlationId with zero headers or PII), and Spring Boot Actuator `/actuator/health` liveness/readiness probes (`show-details: never`).
- **Backup & Recovery:** `infra/db/backup.sh` (`pg_dump -Fc`) and `infra/db/restore_verify.sh` (`pg_restore` into a clean target DB + schema/trigger/row-count verification), tested locally against PostgreSQL 16.
- **Rollback:** Railway immutable deployment rollback + Docker tag pinning + expand-and-contract Flyway forward-fix policy (`docs/ROLLBACK_PLAN.md`).

---

## 8. Residual Single-Instance Limitations

1. **In-Memory Rate Limiting:** `RateLimitService` stores sliding-window counters in local JVM memory. While single-replica Railway deployment protects `/api/auth/login` and `/api/auth/register` deterministically, horizontal scaling to `>= 2` backend replicas requires migrating `RateLimitService` to shared Redis or PostgreSQL.
2. **Free-Tier Cold Starts:** On Railway's zero-cost Free plan, containers sleep after inactivity and incur a brief cold-start delay on the next request; upgrading to Hobby ($5/mo minimum) eliminates sleep.
3. **External Audit Anchor:** Even with `secureroute_app` least-privilege separation, a compromised DB superuser outside the app could still alter database state unless chain tips (`event_hash`) are periodically exported to external WORM/SIEM storage.
