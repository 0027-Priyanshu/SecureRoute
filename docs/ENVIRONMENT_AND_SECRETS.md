# SecureRoute — Environment Separation & Secrets Management

## 1. Profile Separation

| Property / Behavior | `dev` (`application-dev.yml`, default) | `test` (`application-test.yml`) | `prod` (`application-prod.yml`) |
| :--- | :--- | :--- | :--- |
| **Database Target** | `127.0.0.1:5433/secureroute` | `127.0.0.1:5433/secureroute_test` (or CI PG 16) | Required `${SECUREROUTE_DB_URL}` (mapped from `DATABASE_URL` in container) |
| **Database Role** | Local owner (`priyanshu`) | Test owner (`priyanshu` / CI user) | Least-privilege `${SECUREROUTE_DB_USERNAME}` (`secureroute_app`) |
| **DB Password** | Optional locally | Optional locally / CI password | **Mandatory non-blank** (`ProductionSafetyValidator`) |
| **JWT Secret** | Local dev fallback allowed | Dedicated 56-byte CI test key | **Mandatory `${JWT_SECRET}`** (`>= 32` bytes, entropy & placeholder checked) |
| **JWT Expiration** | `3600000` ms (1 hr) | `3600000` ms (1 hr) | `900000` ms (15 min default) |
| **`DevDataSeeder`** | Enabled (`true`) | Disabled (`false`) | **Strictly disabled (`false`)** |
| **CORS Origins** | `http://localhost:3000`, `http://10.0.2.2:8080` | `http://localhost:3000` | Empty by default (`${CORS_ALLOWED_ORIGINS:}`), wildcard `*` rejected |
| **SQL Logging** | `false` | `false` | Strictly `false` (`ProductionSafetyValidator` fails if `true`) |
| **Console Logging** | Standard Spring Boot console | Standard console | Structured ECS JSON (`logging.structured.format.console: ecs`) |
| **Actuator `/actuator/health`** | `show-details: never` | `show-details: never` | `show-details: never`, liveness/readiness probes enabled |
| **Graceful Shutdown** | `20s` drain window | Default | `20s` drain window (`server.shutdown: graceful`) |

---

## 2. Fail-Fast Startup Guardrails (`ProductionSafetyValidator`)

`ProductionSafetyValidator` executes via `@PostConstruct` before the web server accepts traffic and aborts startup (`IllegalStateException`) if any of the following hold:
1. `secureroute.jwt.secret` is missing or shorter than 32 UTF-8 bytes (all profiles).
2. In `prod` or `enforce-strong-secrets=true`:
   - JWT secret starts with `secureroute-local-dev` or contains `change-me` / `replace-with`.
   - JWT secret has fewer than 12 distinct characters (rejects repeated-character placeholders).
   - `secureroute.seed.enabled` evaluates to `true`.
   - `secureroute.security.allowed-cors-origins` contains `*`.
3. In `prod`:
   - `spring.datasource.url`, `spring.datasource.username`, or `spring.datasource.password` is blank.
   - `spring.jpa.show-sql` is `true`.

All failure messages describe *which configuration check failed* without ever echoing secret values.

---

## 3. Secret Storage & Rotation Policy

- **Repository Hygiene:** `.gitignore` excludes `.env`, `.env.*` (except `.env.example`), `*.jks`, `*.keystore`, `*.p12`, `*.pem`, `*.key`, `backups/`, and `*.dump`. Both `backend-ci.yml` and `android-ci.yml` fail immediately if secret/keystore files become tracked.
- **Runtime Injection:**
  - **Railway Service Variables:** `SPRING_PROFILES_ACTIVE=prod`, `JWT_SECRET`, `SECUREROUTE_DB_USERNAME=secureroute_app`, `SECUREROUTE_DB_PASSWORD`, and `DATABASE_URL` (auto-linked from Railway PostgreSQL plugin).
  - **GitHub Environment (`production`) Secrets:** `RAILWAY_TOKEN`, plus optional `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD` for signed APK releases.
- **Secret Generation & Rotation:**
  - Generate `JWT_SECRET`: `openssl rand -base64 48` (produces 64 high-entropy characters).
  - Rotate `JWT_SECRET` during a planned maintenance window (or accept 15-minute access-token re-authentication since `JWT_EXPIRATION_MS=900000` in `prod`).
  - Rotate `secureroute_app` password via `ALTER ROLE secureroute_app WITH PASSWORD '...'`, update Railway env var, and trigger rolling redeploy.
