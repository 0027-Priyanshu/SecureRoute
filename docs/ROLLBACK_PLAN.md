# SecureRoute — Production Rollback Plan

## 1. Rollback Principles

1. **Immutable Releases:** Every production deployment corresponds to an exact Git commit SHA and container build artifact (`railway.toml` + `.github/workflows/cd-deploy.yml`).
2. **Health-Gated Traffic Switch:** Railway checks `GET /actuator/health` (`healthcheckTimeout = 120`) before routing production traffic to a new container revision. Failed startups or failing healthchecks keep the previous healthy deployment serving traffic.
3. **Zero Destructive Down-Migrations:** Flyway migrations follow **expand-and-contract** discipline. Production databases are **never** rolled back via `flyway:clean` or destructive `DROP COLUMN`/`DROP TABLE` scripts after live writes occur.

---

## 2. Application Rollback Procedure (Code / Container Regression)

1. **Immediate Provider Rollback (Railway Dashboard / CLI):**
   - Open Railway project -> `secureroute-backend` -> **Deployments** -> select the last known-healthy deployment -> **Rollback** (re-activates the previous built image without rebuilding).
2. **Git + CD Rollback (Deterministic Re-Deploy):**
   ```bash
   git revert <bad_commit_sha>
   git push origin main
   ```
   Then re-run `.github/workflows/cd-deploy.yml` (`workflow_dispatch`) and confirm `GET /actuator/health` returns `{"status":"UP"}`.

---

## 3. Database Rollback Procedure (Schema or Data Incident)

- **Case A — Backward-Compatible Schema Issue:**
  - Leave additive columns/tables in place, roll back the application container to the previous healthy version, and ship a **forward-fix Flyway migration (`V{N+1}__fix.sql`)** after testing against a restored copy.
- **Case B — Corrupted Data / Unrecoverable Migration Failure:**
  1. Put backend service into maintenance / scale replicas to `0` so no split-brain writes occur.
  2. Restore the latest verified pre-deployment `.dump` backup via `pg_restore` (`infra/db/restore_verify.sh`) into a clean database instance.
  3. Re-apply `infra/db/init-least-privilege-role.sql` to enforce `secureroute_app` permissions.
  4. Point `SECUREROUTE_DB_URL` / `DATABASE_URL` to the restored database, start the previous healthy backend revision, and verify:
     - `GET /actuator/health` -> `UP`
     - `GET /api/admin/audit-events/verify` -> `"valid": true`

---

## 4. Android Client Rollback Procedure

- Android APKs cannot be silently downgraded on user devices (`versionCode` monotonically increases).
- If a released APK has a client defect:
  1. Halt staged rollout in Google Play Console / distribution channel immediately.
  2. Cut a hotfix release (`versionCode + 1`, e.g. `versionCode = 2`) from the last known-good commit and publish forward.
  3. Preserve backward API compatibility on the backend for any active client `versionCode` in the field.
