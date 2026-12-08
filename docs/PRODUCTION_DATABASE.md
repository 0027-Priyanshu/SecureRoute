# SecureRoute — Production PostgreSQL Strategy & Verification

**Database Engine:** PostgreSQL 16 (`16.16` verified locally)  
**Migration Tool:** Flyway (`classpath:db/migration`)  
**Least-Privilege Setup Script:** `infra/db/init-least-privilege-role.sql`

---

## 1. Schema Migration & Upgrade Safety

1. **Migrations Tracked:**
   - `V1__initial_schema.sql` — Creates `users`, `orders`, `deliveries`, and baseline indexes.
   - `V2__audit_and_hardening.sql` — Adds optimistic locking `@Version` columns (`version`), `revoked_tokens`, `audit_events`, and immutability trigger `trg_audit_events_immutable` (`prevent_audit_events_mutation()`).
2. **Production JPA Setting:** `spring.jpa.hibernate.ddl-auto=validate` and `spring.flyway.validate-on-migrate=true`. Hibernate never modifies production schemas; all schema changes must ship as versioned, immutable Flyway SQL files.
3. **Role Separation (`secureroute_migrator` vs. `secureroute_app`):**
   - **Migration step (deploy / admin role):** Executes Flyway migrations as database owner / `secureroute_migrator`, then applies `infra/db/init-least-privilege-role.sql` idempotently.
   - **Runtime backend (`secureroute_app`):** Connects as a non-superuser, non-owner role with **no `CREATE` privilege on `public`** and **strictly `SELECT, INSERT`** on `audit_events`.
   - `flyway_schema_history` is granted `SELECT`-only to `secureroute_app`, allowing `spring.flyway.enabled=true` startup validation to pass once migrations are applied by `secureroute_migrator`.

---

## 2. Local PostgreSQL 16 Verification Results

### A. Empty-to-Current Flyway Initialization (`secureroute_prod_sim`)
- Booted `backend-0.1.0-SNAPSHOT.jar` under `SPRING_PROFILES_ACTIVE=prod` as `secureroute_migrator` against empty database `secureroute_prod_sim`.
- `flyway_schema_history` confirmed:
  - `1 | initial schema | t`
  - `2 | audit and hardening | t`

### B. Schema Upgrade Path With Pre-Existing Data (`V1 -> V2`)
- Applied `V1__initial_schema.sql` to `secureroute_upgrade_sim`, inserted user `upgrade@test.local`, then applied `V2__audit_and_hardening.sql`.
- Verified non-breaking backfill (`email = upgrade@test.local`, `version = 0`) and creation of `revoked_tokens`, `audit_events`, and `trg_audit_events_immutable`.

### C. Least-Privilege `secureroute_app` Enforcement Proofs
Applied `infra/db/init-least-privilege-role.sql` and executed direct SQL attempts as `secureroute_app`:

| Statement Executed as `secureroute_app` | Observed PostgreSQL 16 Response |
| :--- | :--- |
| `UPDATE audit_events SET action = 'TAMPERED';` | `ERROR:  permission denied for table audit_events` |
| `DELETE FROM audit_events;` | `ERROR:  permission denied for table audit_events` |
| `TRUNCATE TABLE audit_events;` | `ERROR:  permission denied for table audit_events` |
| `ALTER TABLE audit_events DISABLE TRIGGER trg_audit_events_immutable;` | `ERROR:  must be owner of table audit_events` |
| `CREATE TABLE rogue_table (id INT);` | `ERROR:  permission denied for schema public` |

### D. Live Runtime Compatibility Under `secureroute_app`
- Verified `POST /api/auth/register` (`200`), `POST /api/orders` (`201`, exercising `pg_advisory_xact_lock` + `audit_events` `INSERT`), `GET /api/admin/audit-events` (`403`), and `POST /api/auth/logout` (`204`, `revoked_tokens` `INSERT`) with `secureroute_app` credentials.
