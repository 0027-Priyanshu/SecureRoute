# SecureRoute — Android Release Configuration & Verification

## 1. Release Security & API Configuration

| Control | Implementation | Verification |
| :--- | :--- | :--- |
| **Release Base URL Injection** | `app/build.gradle.kts` reads `-PsecurerouteApiUrl` or `SECUREROUTE_API_URL` (default fallback `https://api.secureroute.example/` when unprovisioned) and auto-normalizes trailing `/`. | Verified build fails fast if non-HTTPS URL is supplied for `release`. |
| **Debug vs. Release Cleartext Split** | `app/src/main/res/xml/network_security_config.xml` sets `cleartextTrafficPermitted="false"` globally; `app/src/debug/res/xml/network_security_config.xml` scopes cleartext strictly to `10.0.2.2`, `127.0.0.1`, `localhost` in debug only. | Verified via manifest + XML inspection and `:app:lintDebug`. |
| **Release Signing Hygiene** | `app/build.gradle.kts` activates `signingConfigs.release` strictly when `ANDROID_KEYSTORE_PATH`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, and `ANDROID_KEY_PASSWORD` are supplied via environment variables. Zero keystores or passwords are stored in Git. | Unsigned release APK builds cleanly (`:app:assembleRelease`); signed release awaits real keystore generation outside Git. |
| **R8 Optimization & Gson DTO Preservation** | Release build enables R8 (`optimization.enable = true`) and `app/src/main/keepRules/rules.keep` preserves `com.example.secureroute.data.model.**` field names for Retrofit/Gson. | Verified via `:app:assembleRelease`. |
| **Token Storage & Logging** | `TokenManager` uses `AndroidKeyStore` AES-256-GCM; `ApiClient` omits `HttpLoggingInterceptor` in release (`!BuildConfig.DEBUG`) and uses `Level.BASIC` with header redaction in debug. | Verified via `SecurityClientHardeningTest`. |

---

## 2. Production Signing Keystore Generation (Operator Runbook)

When ready to distribute a signed release APK/AAB (Play Store or enterprise MDM), generate the upload/release keystore **outside** the repository:

```bash
keytool -genkeypair -v \
  -keystore ~/secureroute-release.jks \
  -alias secureroute-release \
  -keyalg RSA -keysize 4096 -validity 10000
```

Then build the signed release APK targeting the live HTTPS backend URL:

```bash
export SECUREROUTE_API_URL="https://<your-deployed-backend-domain>/"
export ANDROID_KEYSTORE_PATH="$HOME/secureroute-release.jks"
export ANDROID_KEYSTORE_PASSWORD="<keystore-password>"
export ANDROID_KEY_ALIAS="secureroute-release"
export ANDROID_KEY_PASSWORD="<key-password>"

./gradlew :app:assembleRelease
```

---

## 3. Verification Boundary

- **Verified Locally:**
  - `:app:testDebugUnitTest` (`5` tests)
  - `:app:lintDebug`
  - `:app:assembleDebug` and `:app:assembleRelease` (producing `app/build/outputs/apk/release/app-release-unsigned.apk`)
  - Custom HTTPS URL override (`SECUREROUTE_API_URL=https://staging.secureroute.example/`) and rejection of `http://` in release configuration.
- **Not Executed / Blocked:**
  - Live end-to-end Android emulator/device API call against a deployed public HTTPS backend URL (`BLOCKED` until cloud deployment & public TLS domain exist).
  - Signed release APK verification (`BLOCKED` until operator generates a real release keystore outside Git).
