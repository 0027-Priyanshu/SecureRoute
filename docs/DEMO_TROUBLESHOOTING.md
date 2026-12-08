# SecureRoute — Demo Troubleshooting Guide

| Symptom | Likely Cause | Fast Resolution |
| :--- | :--- | :--- |
| Backend fails to start (`Connection refused` on `5433`) | PostgreSQL 16 service stopped | Run `brew services start postgresql@16` and confirm `pg_isready -h 127.0.0.1 -p 5433`. |
| Android emulator fails to reach backend | Backend bound to wrong port or emulator offline | Confirm backend listens on `:8080` and debug APK uses `http://10.0.2.2:8080/`. |
| Login returns `429 Too Many Requests` during practice | `RateLimitService` (`5` failed logins/min) triggered | Wait 60 seconds or restart `:backend:bootRun` (in-memory rate limit resets on restart). |
| Android login stays signed in from earlier run | Encrypted session persisted in `TokenManager` | Tap **Logout** in `MainActivity` or clear app data (`adb shell pm clear com.example.secureroute`). |
| `psql` fails on `audit_events` update during demo | Expected behavior (`trg_audit_events_immutable`) | Highlight the PostgreSQL exception message as proof of append-only tamper resistance. |
