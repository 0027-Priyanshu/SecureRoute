# SecureRoute — Monitoring, Health Probes & Structured Logging

## 1. Health & Readiness Endpoints

| Endpoint | Exposure | Behavior in `prod` | Purpose |
| :--- | :--- | :--- | :--- |
| `GET /actuator/health` | Public (`SecurityConfig`) | Returns `{"groups":["liveness","readiness"],"status":"UP"}` (`show-details: never`) | Railway deploy readiness gate (`railway.toml`), Docker `HEALTHCHECK`, external uptime monitors |
| `GET /actuator/health/liveness` | Public via `/actuator/health/**`? *(Note: `SecurityConfig` permits `/actuator/health` specifically; `/actuator/health` exposes liveness/readiness groups)* | Container liveness probe | Container restart detection |

- **No Sensitive Actuator Endpoints Exposed:** `management.endpoints.web.exposure.include: health` prevents exposure of `/actuator/env`, `/actuator/beans`, `/actuator/mappings`, or `/actuator/heapdump`.

---

## 2. Structured JSON Logging & Correlation Tracing

1. **Correlation Propagation (`CorrelationIdFilter`):**
   - Validates incoming `X-Request-Id` against `^[A-Za-z0-9_-]{1,64}$` (rejects log-injection payloads) or generates a UUID.
   - Binds `correlationId` into SLF4J `MDC` and echoes `X-Request-Id` on every HTTP response and JSON error payload (`GlobalExceptionHandler` / `SecurityConfig`).
2. **Sanitized HTTP Access Logging (`HttpAccessLogFilter`):**
   - Logs `method`, `path`, `status`, and `durationMs` for every request (`INFO` for `<400`, `WARN` for `4xx`, `ERROR` for `5xx`) with CR/LF stripped.
   - **Never** logs `Authorization` headers, cookies, JWT tokens, query strings, request bodies, passwords, or PII.
   - Verified via `HttpAccessLogFilterTest` and live `prod`-profile execution.
3. **ECS Structured Console Output (`application-prod.yml`):**
   - `logging.structured.format.console: ecs` emits single-line Elastic Common Schema JSON logs to `stdout` for ingestion by Railway Logs / Datadog / OpenSearch.
   - **Real Observed Output from Live `prod` Boot:**
     ```json
     {"@timestamp":"2026-12-08T14:43:53.201113Z","log":{"level":"INFO","logger":"com.secureroute.backend.security.HttpAccessLogFilter"},"process":{"pid":86132,"thread":{"name":"http-nio-18080-exec-4"}},"service":{"name":"secureroute-backend","version":"0.1.0-SNAPSHOT"},"message":"http_request method=POST path=/api/orders status=201 durationMs=112","correlationId":"g-order-2","ecs":{"version":"8.11"}}
     ```

---

## 3. Recommended Production Alerts & Thresholds

| Signal | Threshold / Condition | Severity | Action |
| :--- | :--- | :--- | :--- |
| `/actuator/health` non-`200` | `>= 2` consecutive checks (30s interval) | **Critical** | Inspect Railway container logs & DB connectivity; trigger rollback if caused by recent deploy |
| `status=5xx` spike in `HttpAccessLogFilter` | `> 1%` of requests over 5 min | **High** | Correlate `correlationId` across `GlobalExceptionHandler` stack traces |
| `status=429` or `401` burst | `> 25/min` on `/api/auth/login` | **Medium (Security)** | Inspect source IPs/emails in `audit_events` (`AUTH_LOGIN_FAILED`); verify rate limiter |
| Audit chain integrity failure | `GET /api/admin/audit-events/verify` returns `valid: false` | **Critical (Security)** | Freeze writes/rotations immediately, capture forensic DB snapshot, initiate incident response |
| HikariCP connection timeout | `SQLTransientConnectionException` in logs | **High** | Check PostgreSQL CPU/connections (`DB_POOL_MAX=8`) and long-running queries |
