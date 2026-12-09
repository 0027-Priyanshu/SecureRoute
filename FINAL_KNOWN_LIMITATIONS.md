# SecureRoute — Known Limitations & Environment Boundaries

**Date:** 2026-12-09

1. **No Live Cloud Deployment / Git Remote Provisioned Locally:**
   - GitHub remote (`git remote -v`), Railway account/`RAILWAY_TOKEN`, and a public HTTPS domain are not provisioned in this workspace. Consequently, `.github/workflows/{backend-ci,android-ci,cd-deploy}.yml` have not executed on GitHub runners and live cloud `https://` deployment remains pending external provisioning (see [docs/DEPLOYMENT_STATUS.md](docs/DEPLOYMENT_STATUS.md)).
2. **Docker CLI Not Installed on Host:**
   - `docker` is not installed in the local macOS environment (`command -v docker` returned not installed), so `backend/Dockerfile` container builds were not executed locally and await CI/cloud build execution.
3. **Release APK Signing Pending Operator Keystore:**
   - `:app:assembleRelease` builds `app-release-unsigned.apk` configured for HTTPS-only (`https://api.secureroute.example/` default placeholder). Generating a real upload keystore (`keytool`) and signing with a live HTTPS backend URL remains an external release step (see [docs/ANDROID_RELEASE_CONFIGURATION.md](docs/ANDROID_RELEASE_CONFIGURATION.md)).
4. **Android Instrumentation UI Suite (`androidTest`) Not Automated:**
   - Full 4-role Android UI verification was executed live against PostgreSQL 16 + Spring Boot on `Medium_Phone_API_36.1` (`emulator-5554`) and captured in `docs/screenshots/`, alongside `11` JVM unit tests. `app/src/androidTest/` retains the baseline template test rather than an automated Espresso suite.
5. **Physical USB Device Live Test:**
   - Physical-device `adb reverse` + `ApiClient` non-emulator URL routing was verified by unit test (`SecurityClientHardeningTest`) and script logic; no physical Android phone was connected via USB during local verification.
6. **Host Port `8080` Conflict Note & Residual Local DB E2E Data:**
   - During final live verification, host port `8080` was occupied by an unrelated local process (`FITNEXUS`), so live emulator testing ran on `SECUREROUTE_BACKEND_PORT=8081` (`-PsecurerouteDebugApiUrl=http://10.0.2.2:8081/`).
   - Default project configuration remains `8080` (`http://10.0.2.2:8080/`).
   - The local PostgreSQL `secureroute` database still retains the E2E test order `SR-EDC90369` (`DELIVERED`) alongside the 6 seeded demo orders unless reset (`dropdb` + `createdb`).
7. **Build-Time `androidLintTool` OSV Advisories:**
   - `osv-scanner` reports `0` vulnerabilities across `backend/gradle.lockfile` (`147` packages) and `0` vulnerabilities across Android shipping/test runtime dependencies (`126` packages), while `6` advisories (`bcprov`, `bcpkix`, `guava`, `commons-lang3`, `httpclient`) remain confined strictly to AGP `9.5.3`'s build-time `androidLintTool` configuration (never packaged into the APK).
