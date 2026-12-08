# SecureRoute — CI/CD Pipeline Design

## 1. Overview & Pipeline Inventory

SecureRoute separates Continuous Integration (untrusted PRs and `main` commits) from Continuous Delivery (protected `production` environment deployments) across three GitHub Actions workflows:

| Workflow | File | Triggers | Purpose |
| :--- | :--- | :--- | :--- |
| **Backend CI** | `.github/workflows/backend-ci.yml` | `push` / `pull_request` on `main` (`backend/**`, `infra/db/**`, Gradle config) | Secret hygiene check, PostgreSQL 16 integration + Flyway tests, `bootJar` build, `osv-scanner` gate, artifact upload |
| **Android CI** | `.github/workflows/android-ci.yml` | `push` / `pull_request` on `main` (`app/**`, Gradle config) | Keystore leak check, `:app:testDebugUnitTest`, `:app:lintDebug`, `:app:assembleDebug`, `:app:assembleRelease`, shipping dependency scan, artifact upload |
| **Production CD** | `.github/workflows/cd-deploy.yml` | `workflow_dispatch` (manual release promotion) | Re-runs backend verification & CVE gate, requires GitHub `production` environment approval + `RAILWAY_TOKEN`, deploys container, probes `/actuator/health` |

---

## 2. Supply-Chain & Secrets Controls

1. **Immutable Commit-SHA Pinning:** Every third-party action is pinned to an exact 40-character Git commit SHA rather than mutable tags (`@v4`):
   - `actions/checkout@11d5960a326750d5838078e36cf38b85af677262` (`v4`)
   - `actions/setup-java@cf277c60eb25467037889841efdb72551f06f6c3` (`v4`)
   - `actions/upload-artifact@ea165f8d65b6e75b540449e92b4886f43607fa02` (`v4`)
   - `gradle/actions@48b5f213c81028ace310571dc5ec0fbbca0b2947` (`v4`)
   - `android-actions/setup-android@9fc6c4e9069bf8d3d10b2204b1fb8f6ef7065407` (`v3`)
2. **Binary Checksum Verification:** `osv-scanner` `v2.7.1` (`osv-scanner_linux_amd64`) is verified against its official SHA-256 digest (`fb7dab19a8bd9bbe5c3189f09d4b7ee1820c9553a23bac202648a56efd2f6ee8`) before executing.
3. **Least-Privilege `GITHUB_TOKEN`:** All workflows declare top-level `permissions: contents: read`.
4. **Pull Request Isolation:**
   - `backend-ci.yml` and `android-ci.yml` require **zero production secrets**.
   - Production signing keystores and `RAILWAY_TOKEN` live solely inside protected GitHub Environment (`production`) secrets and are never accessible to PR builds.
5. **Android Lockfile Filtering Rationale:** As established in Phase 2 (`docs/PHASE_2_FINAL_VERIFICATION.md`), `app/gradle.lockfile` contains 5 build-only `androidLintTool` packages bundled inside AGP `9.5.3` that never enter `releaseRuntimeClasspath` or the APK. `android-ci.yml` excludes `=androidLintTool$` lines before scanning so any shipping or test dependency CVE immediately fails the build without false positives from AGP internals.

---

## 3. Required GitHub Repository & Environment Setup (When Connecting Remote)

1. Create protected GitHub Environment **`production`** with required reviewers.
2. Add Environment Secret `RAILWAY_TOKEN` (Railway project/environment deploy token).
3. Add Environment Variable `PRODUCTION_API_URL` (e.g., `https://secureroute-backend.up.railway.app`).
4. Optionally add Repository Variable `SECUREROUTE_API_URL` (HTTPS backend base URL with trailing slash) for release APK builds.
5. For signed release APK distribution outside CI PRs, configure `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, and `ANDROID_KEY_PASSWORD` in a protected release environment.
