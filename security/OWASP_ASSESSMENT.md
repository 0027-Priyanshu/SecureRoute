# OWASP Top 10 Security Assessment — Phase 1 Baseline

**Target:** SecureRoute (`:backend` Spring Boot API + `:app` Android Java Client)  
**Assessment Date:** 2026-12-08  
**Methodology:** Manual code & configuration review, live local API probing, Android Manifest/source review, and OSV-Scanner SCA (`2.7.1`).

| # | OWASP Category | Applicability | Status | Findings / Evidence Summary |
| :--- | :--- | :--- | :--- | :--- |
| A01 | Broken Access Control | Applicable | **Confirmed Vulnerable** | Missing resource ownership & assignment checks on orders (`/api/orders/**`) and deliveries (`/api/deliveries/**`); unfiltered list endpoints (`F-01`). |
| A02 | Security Misconfiguration | Applicable | **Confirmed Vulnerable** | Wildcard CORS (`*`) with `allowCredentials(true)`, missing CSP/Referrer-Policy headers, verbose error details (`GlobalExceptionHandler`, `include-message=always`), `/actuator/health` `show-details: always`, `show-sql: true`, Android `allowBackup="true"` & global `usesCleartextTraffic="true"` (`F-02`, `F-05`). |
| A03 | Software Supply Chain Failures | Applicable | **Confirmed Vulnerable** | `osv-scanner` detected 29 vulnerabilities across 12 packages (8 Critical, 9 High, 12 Medium), including `spring-webmvc`, `tomcat-embed-core`, `postgresql`, `jackson-core/databind`, `log4j-api` (`F-04`). |
| A04 | Cryptographic Failures | Applicable | **Confirmed Vulnerable** | Hardcoded fallback JWT secret in `application.yml` (`F-03`); plaintext `SharedPreferences` JWT storage on Android (`F-05`). |
| A05 | Injection | Applicable | **No Identified Vulnerability** | All DB queries use Spring Data JPA parameterized queries; DTOs use Bean Validation (`@Valid`, `@Email`, `@NotBlank`, `@DecimalMin`). No string-concatenated SQL or command execution exists. |
| A06 | Insecure Design | Applicable | **Confirmed Vulnerable** | Missing delivery state-machine transition validation, missing optimistic locking (`@Version`) allowing duplicate completions and stale overwrites (`F-06`), and no pagination bounds on list endpoints. |
| A07 | Authentication Failures | Applicable | **Confirmed Vulnerable** | No brute-force rate limiting on `/api/auth/login`, weak 6-char minimum password policy, no token revocation/logout (`jti` tracking), and long 24h token TTL (`F-03`). |
| A08 | Software and Data Integrity Failures | Applicable | **Potential Risk / Hardening Gap** | Gradle dependency locking was added during Phase 1 baseline preparation; however, business-state transitions lack optimistic concurrency control (`@Version`) and tamper-evident integrity checks (`F-06`, `F-07`). |
| A09 | Security Logging and Alerting Failures | Applicable | **Confirmed Vulnerable** | Zero persistent `audit_events` trail for order/delivery/user mutations; meanwhile Android `ApiClient` logs full HTTP bodies & `Authorization` headers (`Level.BODY`) to Logcat (`F-05`, `F-07`). |
| A10 | Mishandling of Exceptional Conditions | Applicable | **Confirmed Vulnerable** | `GlobalExceptionHandler` exposes `ex.getClass().getSimpleName() + ": " + ex.getMessage()` on 500 errors and raw Spring auth/validation messages (`F-02`). |
