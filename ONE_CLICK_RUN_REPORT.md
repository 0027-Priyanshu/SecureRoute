# SecureRoute — Android Studio One-Click Run (Play Button ▶) Report

## 1. Root Cause Analysis

1. **Missing Shared Run Configuration & Before-Launch Orchestration:** `.idea/` previously contained only `.gitignore` and `workspace.xml` with no `.idea/runConfigurations/app.xml`. Clicking Android Studio's Play button ▶ only built and installed `:app` without checking or starting PostgreSQL 16 or `:backend`.
2. **Immediate `ConnectException` on App Launch:** Without a running backend on `127.0.0.1:8080`, launching `:app` failed immediately when contacting `http://10.0.2.2:8080/`.
3. **Blocking Foreground Server Trap:** Wiring `:backend:bootRun` directly into Before-Launch would hang Android Studio indefinitely because `bootRun` is a foreground blocking process that holds Gradle execution.
4. **Physical USB Device Connectivity Gap:** Physical Android devices cannot reach the emulator-only host alias `10.0.2.2`. Pairing `adb reverse tcp:8080 tcp:8080` with debug-only device resolution in `ApiClient` avoids relaxing `network_security_config.xml` with arbitrary LAN cleartext permissions.
5. **Runtime AndroidKeyStore Bug Exposed by Live Emulator Login Test:** During end-to-end login testing on `emulator-5554`, `TokenManager.encryptWithKey` crashed with `InvalidAlgorithmParameterException: Caller-provided IV not permitted` because `AndroidKeyStore` (`randomizedEncryptionRequired = true` by default) forbids caller-supplied `GCMParameterSpec` IVs during `Cipher.ENCRYPT_MODE` initialization and requires Keystore-generated IVs read via `cipher.getIV()`.

---

## 2. Files Created & Modified

| File | Purpose |
| :--- | :--- |
| `.idea/runConfigurations/app.xml` | Shared Android Studio `app` run configuration (`SecureRoute.app`) running `startSecureRouteLocalBackend` before Android Gradle Make. |
| `build.gradle.kts` | Registers configuration-cache-safe `LocalStackExecTask` tasks `startSecureRouteLocalBackend` (`dependsOn(":backend:bootJar")`) and `stopSecureRouteLocalBackend`. |
| `infra/local/start-local-stack.sh` | Idempotent startup script: checks/starts `postgresql@16`, ensures `secureroute` DB exists, prevents duplicate backend PIDs, starts detached `dev` `bootJar`, polls `/actuator/health`, verifies Flyway migrations, and runs `adb reverse` for USB devices. |
| `infra/local/stop-local-stack.sh` | Gracefully stops the detached local backend (`TERM` -> `KILL` fallback, leaves PostgreSQL running). |
| `.gitignore` | Ignores `.secureroute/` runtime PID and log directory (`backend.pid`, `logs/backend.log`, `logs/postgres.log`). |
| `app/src/main/java/com/example/secureroute/data/remote/ApiClient.java` | Adds `resolveBaseUrl(...)` and `isRunningOnEmulator()` so debug builds map default `http://10.0.2.2:8080/` to `http://127.0.0.1:8080/` over `adb reverse` on physical devices while leaving emulators, custom `-PsecurerouteDebugApiUrl`, and release `https://` URLs untouched. |
| `app/src/main/java/com/example/secureroute/data/local/TokenManager.java` | Fixes `encryptWithKey(...)` to use provider/AndroidKeyStore-generated IVs (`cipher.init(Cipher.ENCRYPT_MODE, key)` + `cipher.getIV()`) instead of caller-provided `GCMParameterSpec`. |
| `app/src/test/java/com/example/secureroute/SecurityClientHardeningTest.java` | Adds `apiBaseUrlResolvesForEmulatorPhysicalUsbAndReleaseBuilds` unit test. |
| `README.md` | Documents One-Click Play ▶ workflow, logs, stop task, physical device setup, and troubleshooting. |
| `docs/DEMO_CHECKLIST.md` | Adds the One-Click Android Studio ▶ launch option to demo pre-flight steps. |

---

## 3. Exact Android Studio Run Configuration

Stored in `.idea/runConfigurations/app.xml`:
- **Configuration Name:** `app` (`AndroidRunConfigurationType`)
- **Module:** `SecureRoute.app`
- **Launch Mode:** `default_activity` (`com.example.secureroute.ui.LoginActivity`)
- **Before Launch (`<method v="2">`):**
  1. `Gradle.BeforeRunTask` (`tasks="startSecureRouteLocalBackend"`, `externalProjectPath="$PROJECT_DIR$"`)
  2. `Android.Gradle.BeforeRunTask` (builds and installs `:app` debug APK)

---

## 4. Startup Sequence

1. Gradle executes `:startSecureRouteLocalBackend`, which depends on `:backend:bootJar`.
2. `infra/local/start-local-stack.sh` runs `pg_isready -h 127.0.0.1 -p 5433`:
   - If already accepting connections, PostgreSQL is left running untouched.
   - If stopped, runs `brew services start postgresql@16` (or `pg_ctl` fallback) and waits up to 20s for `pg_isready`, then creates `secureroute` if absent.
3. Checks `.secureroute/backend.pid` and port `8080` via `lsof`:
   - Reuses an already-healthy tracked/adopted SecureRoute backend without spawning duplicates.
   - Fails fast with exit code `1` and diagnostic PID/command info if an unrelated process owns port `8080`.
4. Launches `java -jar backend/build/libs/backend-0.1.0-SNAPSHOT.jar` detached (`nohup ... < /dev/null >> .secureroute/logs/backend.log 2>&1 &`) with `SPRING_PROFILES_ACTIVE=dev`, `PORT=8080`, and PostgreSQL `127.0.0.1:5433/secureroute`.
5. Polls `http://127.0.0.1:${SECUREROUTE_BACKEND_PORT:-8080}/actuator/health` up to 45s for `"status":"UP"` (failing immediately and printing the last 40 lines of `.secureroute/logs/backend.log` if the process exits prematurely).
6. Verifies `flyway_schema_history` has `>= 3` successful migrations (`V1`, `V2`, `V3`) via `psql`.
7. Runs `adb reverse tcp:${SECUREROUTE_BACKEND_PORT:-8080} tcp:${SECUREROUTE_BACKEND_PORT:-8080}` for any connected physical USB device (`serial !~ /^emulator-/`).
8. Android Studio builds/installs `:app` and launches `LoginActivity`. On emulators, `ApiClient` uses `http://10.0.2.2:8080/` (or `-PsecurerouteDebugApiUrl=http://10.0.2.2:8081/` when `SECUREROUTE_BACKEND_PORT=8081` is used to avoid a local port conflict); on physical USB devices, it routes via `http://127.0.0.1:8080/` over `adb reverse`.

---

## 5. Verification Results (Observed Outputs)

| Check | Outcome | Observed Evidence |
| :--- | :--- | :--- |
| Cold backend start (PostgreSQL running) | **PASS** | `./gradlew startSecureRouteLocalBackend --console=plain`: `[SecureRoute] PostgreSQL is already running on 127.0.0.1:5433.`, `[SecureRoute] Verified PostgreSQL 'secureroute' connectivity and 2 Flyway migrations.`, `[SecureRoute] Backend ready (PID 89781) at http://127.0.0.1:8080`, `GET /actuator/health` returned `{"groups":["liveness","readiness"],"status":"UP"}`, `Configuration cache entry stored.` |
| Repeated start idempotency | **PASS** | Re-running `startSecureRouteLocalBackend` succeeded; `.secureroute/backend.pid` remained `89781` with a single `java` listener on port `8080`. |
| Stopped PostgreSQL auto-recovery | **PASS** | After `stopSecureRouteLocalBackend` and `brew services stop postgresql@16` (`127.0.0.1:5433 - no response`), running `startSecureRouteLocalBackend` auto-started `postgresql@16`, verified 2 Flyway migrations, and brought backend PID `90171` to `UP` in 7s. |
| Port `8080` conflict failure handling | **PASS** | With a temporary Python listener on `127.0.0.1:8080`, `startSecureRouteLocalBackend` failed fast with `EXPECTED_FAILURE_EXIT_CODE=1`, printed `[SecureRoute] ERROR: Port 8080 is already in use by another process (PID 90252: ...)` and recovery guidance, and spawned no duplicate backend. |
| Gradle sync in Android Studio | **PASS** | `studio_gradle_sync` completed: `Sync finished successfully.` |
| Live emulator deploy + login + order + logout (`Medium_Phone_API_36.1`, `emulator-5554`) | **PASS** | Deployed via `studio_deploy` (`Successfully deployed com.example.secureroute to emulator-5554`). After fixing `TokenManager` IV generation, logged in as `customer@secureroute.local`, verified `MainActivity` (`Aarav Shah • CUSTOMER`), created order `SR-6CFB2E79 • CREATED` (`PlayButton Parcel`, `742 Evergreen Terrace`), and signed out cleanly. Observed `backend.log`: `POST /api/auth/login status=200`, `GET /api/orders status=200`, `POST /api/orders status=201`, `GET /api/orders status=200`, `POST /api/auth/logout status=204`. |
| Clean backend stop | **PASS** | `stopSecureRouteLocalBackend` stopped the detached backend (`BUILD SUCCESSFUL`) while leaving PostgreSQL 16 running. |
| Backend full test suite | **PASS** | `./gradlew :backend:test --rerun-tasks`: `42 passed, 0 skipped, 0 failed`. |
| Android tests, lint, debug & release builds | **PASS** | `./gradlew :app:testDebugUnitTest --rerun-tasks :app:lintDebug :app:assembleDebug :app:assembleRelease`: `7 passed, 0 skipped, 0 failed`, `BUILD SUCCESSFUL`. |
| Release HTTPS URL integrity | **PASS** | Generated `app/build/generated/source/buildConfig/release/com/example/secureroute/BuildConfig.java` contains `public static final String API_BASE_URL = "https://api.secureroute.example/";` (debug has `"http://10.0.2.2:8080/"`). |

---

## 6. Remaining Limitations

- **Physical USB Device Live Run:** Physical-device routing (`adb reverse tcp:8080 tcp:8080` + `ApiClient.resolveBaseUrl(..., runningOnEmulator=false)`) was verified via unit test and script inspection because no physical Android phone is attached over USB in this environment.
- **Host OS Scope:** `infra/local/start-local-stack.sh` and `stop-local-stack.sh` target macOS/Unix (`bash`, `lsof`, Homebrew `postgresql@16`). Windows hosts require running PostgreSQL manually or adapting the scripts for PowerShell.
