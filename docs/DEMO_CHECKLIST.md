# SecureRoute — Demo Pre-Flight Checklist

- [ ] **One-Click Option (Recommended):** Select the `app` configuration and target emulator/device in Android Studio and press **Run ▶** (automatically starts PostgreSQL 16 if stopped, starts detached `:backend` `dev` server, waits for `/actuator/health` `UP`, configures `adb reverse` for physical USB devices, and installs/launches `:app`).
- [ ] **Manual Option:** Verify PostgreSQL 16 is running on `127.0.0.1:5433` with `secureroute` initialized, and start backend with `./gradlew startSecureRouteLocalBackend` (logs in `.secureroute/logs/backend.log`, stop with `./gradlew stopSecureRouteLocalBackend`) or `./gradlew :backend:bootRun`.
- [ ] Confirm `GET http://127.0.0.1:8080/actuator/health` returns `{"status":"UP"}`.
- [ ] Android Emulator (`API 24+`) or USB device with debugging enabled running `:app` debug build.
- [ ] Terminal: Pre-verify `curl` and `psql` commands work without typos; ensure no production tokens or passwords are displayed in terminal prompts.
- [ ] Browser / IDE tabs pre-opened on `README.md`, `ONE_CLICK_RUN_REPORT.md`, `docs/FINAL_VERIFICATION_REPORT.md`, `docs/DEPLOYMENT_STATUS.md`, and `.github/workflows/backend-ci.yml`.
- [ ] Reset or clear any stale test orders before recording/presenting if a clean list is desired.
