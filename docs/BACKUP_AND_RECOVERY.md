# SecureRoute — Backup & Disaster Recovery Runbook

## 1. Recovery Objectives & Backup Schedule

- **Target RPO (Recovery Point Objective):** `<= 24 hours` with daily automated `pg_dump` (or `<= 15 minutes` if PostgreSQL WAL/PITR is enabled on a paid managed tier).
- **Target RTO (Recovery Time Objective):** `<= 30 minutes` for full database restore + backend container re-attachment.
- **Backup Format:** PostgreSQL custom compressed format (`pg_dump --format=custom --no-owner --no-acl`) accompanied by a SHA-256 checksum file (`*.dump.sha256`).
- **Storage Security:** Backups must be stored **outside** the application container/database host (e.g., encrypted S3/R2 bucket or encrypted off-host artifact storage) and are excluded from Git via `.gitignore` (`backups/`, `*.dump`).

---

## 2. Automated Scripts

1. **`infra/db/backup.sh`**
   - Creates `secureroute_<UTC_TIMESTAMP>.dump` using `pg_dump -Fc` with `0700` directory and `0600` file permissions.
   - Generates `<dump>.sha256` integrity manifest.
2. **`infra/db/restore_verify.sh`**
   - Verifies `<dump>.sha256` before restore.
   - Executes `pg_restore --exit-on-error --no-owner --no-acl`.
   - Verifies `flyway_schema_history`, `trg_audit_events_immutable` (`tgenabled = 'O'`), and table row counts (`users`, `orders`, `deliveries`, `revoked_tokens`, `audit_events`).

---

## 3. End-to-End Tested Backup & Restore Verification (2026-12-08)

Executed locally against PostgreSQL 16.16 using `secureroute_prod_sim` -> `secureroute_restore_verify`:

1. **Backup Execution (`./infra/db/backup.sh`):**
   - Created `secureroute_20261208T144354Z.dump` + SHA-256 `f84a66440c984f845ad09c780747b5ce4649c245a7129d5fcf1f55f1fa4cd95f`.
2. **Restore & Integrity Script (`./infra/db/restore_verify.sh`):**
   - Checksum verified: `OK`
   - `flyway_schema_history`: `1 | initial schema | t`, `2 | audit and hardening | t`
   - `pg_trigger`: `trg_audit_events_immutable | tgenabled = O`
   - Restored row counts: `users=1`, `orders=2`, `deliveries=0`, `revoked_tokens=1`, `audit_events=4`
3. **Live Application Verification Against Restored Database (`secureroute_app` role):**
   - Re-applied `infra/db/init-least-privilege-role.sql` to `secureroute_restore_verify`.
   - Started `backend-0.1.0-SNAPSHOT.jar` (`SPRING_PROFILES_ACTIVE=prod`) pointing to `secureroute_restore_verify`.
   - `GET /api/admin/audit-events/verify` returned:
     `{"valid":true,"totalEvents":4,"brokenAtSequence":null,"message":"All audit events verified"}`
   - `GET /api/orders` returned `Restored orders count=2`.
