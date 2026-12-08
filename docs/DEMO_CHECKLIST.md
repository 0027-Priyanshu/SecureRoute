# SecureRoute — Demo Pre-Flight Checklist

- [ ] PostgreSQL 16 running on `127.0.0.1:5433` with `secureroute` database initialized.
- [ ] Terminal 1: Start backend with `./gradlew :backend:bootRun` and confirm `GET http://127.0.0.1:8080/actuator/health` returns `{"status":"UP"}`.
- [ ] Android Emulator running (`API 24+`) with fresh debug APK installed (`./gradlew :app:installDebug`).
- [ ] Terminal 2: Pre-verify `curl` and `psql` commands work without typos; ensure no production tokens or passwords are displayed in terminal prompts.
- [ ] Browser / IDE tabs pre-opened on `README.md`, `docs/FINAL_VERIFICATION_REPORT.md`, `docs/DEPLOYMENT_STATUS.md`, and `.github/workflows/backend-ci.yml`.
- [ ] Reset or clear any stale test orders before recording/presenting if a clean list is desired.
