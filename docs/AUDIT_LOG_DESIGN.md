# SecureRoute — Audit Trail Architecture & Design

**Document Version:** 1.0 (Phase 2)  
**Primary Implementation:**
- `backend/src/main/resources/db/migration/V2__audit_and_hardening.sql`
- `backend/src/main/java/com/secureroute/backend/audit/AuditService.java`
- `backend/src/main/java/com/secureroute/backend/audit/AuditDtos.java`
- `backend/src/main/java/com/secureroute/backend/controller/AuditController.java`

---

## 1. Architecture Overview
Every business-state mutation and security-relevant lifecycle event in SecureRoute is persisted synchronously inside PostgreSQL (`audit_events`) using `NamedParameterJdbcTemplate` and JSONB payloads (`previous_value`, `new_value`), chained together via a SHA-256 cryptographic hash chain and protected at the database level against updates or deletions.

```
Controller (Auth / Order / Delivery / Admin / System Job)
   │
   ▼  @Transactional (business mutation + audit append share 1 DB transaction)
Service (OrderService / DeliveryService / UserAdminService / AuthService / SystemReconciliationService)
   │  1. Capture snapshot(before)
   │  2. Mutate & save JPA entity (@Version optimistic lock)
   │  3. Capture snapshot(after)
   │  4. Call AuditService.recordAuthenticated / recordActor / recordSystem (Propagation.MANDATORY)
   ▼
AuditService
   │  1. Acquire PostgreSQL transaction-scoped advisory lock: pg_advisory_xact_lock(728391042)
   │  2. Read latest event_hash (or GENESIS_HASH = 64*'0')
   │  3. Canonicalize snapshots (sorted keys + normalized decimals) & compute SHA-256 event_hash
   │  4. INSERT INTO audit_events (...)
   ▼
PostgreSQL 16 (audit_events + trg_audit_events_immutable BEFORE UPDATE OR DELETE)
```

---

## 2. Database Schema (`V2__audit_and_hardening.sql`)

| Column | Type | Purpose |
| :--- | :--- | :--- |
| `sequence_number` | `BIGSERIAL UNIQUE NOT NULL` | Monotonic insertion ordering for deterministic hash-chain traversal & pagination |
| `event_id` | `UUID PRIMARY KEY` | Globally unique event identifier |
| `actor_id` | `UUID NOT NULL` | Backend-authenticated user UUID, or `00000000-0000-0000-0000-000000000000` for `SYSTEM` / `ANONYMOUS` |
| `actor_role` | `VARCHAR(40) NOT NULL` | `CUSTOMER`, `DISPATCHER`, `DELIVERY_AGENT`, `ADMIN`, `SYSTEM`, or `ANONYMOUS` |
| `event_timestamp` | `TIMESTAMPTZ NOT NULL` | Microsecond-truncated UTC timestamp (`Instant.now().truncatedTo(ChronoUnit.MICROS)`) |
| `entity_type` | `VARCHAR(60) NOT NULL` | `ORDER`, `DELIVERY`, `USER`, `AUTH_SESSION` |
| `entity_id` | `VARCHAR(64) NOT NULL` | Primary identifier of affected entity (UUID string or normalized login email for anonymous auth failure) |
| `action` | `VARCHAR(80) NOT NULL` | e.g., `ORDER_CREATED`, `ORDER_UPDATED`, `DELIVERY_ASSIGNED`, `DELIVERY_REASSIGNED`, `DELIVERY_COMPLETED`, `USER_ROLE_CHANGED`, `SYSTEM_DELIVERY_EXPIRED` |
| `previous_value` | `JSONB` | Structured pre-mutation snapshot (`NULL` on entity creation) |
| `new_value` | `JSONB` | Structured post-mutation snapshot |
| `correlation_id` | `VARCHAR(64)` | Request `X-Request-Id` / MDC UUID propagated by `CorrelationIdFilter` |
| `prev_hash` | `VARCHAR(64) NOT NULL` | `event_hash` of `sequence_number - 1`, or 64 zero hex characters for the first event |
| `event_hash` | `VARCHAR(64) NOT NULL` | Hex SHA-256 digest over canonicalized event fields + `prev_hash` |

Indexes: `idx_audit_events_entity(entity_type, entity_id)`, `idx_audit_events_actor(actor_id)`, `idx_audit_events_timestamp(event_timestamp DESC)`.

---

## 3. Event Lifecycle & Audited Operations

| Entity | Action | Actor Derivation | `previous_value` | `new_value` |
| :--- | :--- | :--- | :--- | :--- |
| `USER` | `USER_REGISTERED` | Explicit newly created `user.getId()` (`CUSTOMER`) | `null` | `{id, role, active}` |
| `USER` | `USER_CREATED`, `USER_STATUS_CHANGED`, `USER_ROLE_CHANGED` | Authenticated `ADMIN` from `SecurityContextHolder` | `null` or prior `{id, role, active}` | Updated `{id, role, active}` |
| `AUTH_SESSION` | `AUTH_LOGOUT` | Authenticated caller | `{revoked: false}` | `{revoked: true, userId}` |
| `AUTH_SESSION` | `AUTH_LOGIN_FAILED`, `AUTH_RATE_LIMITED` | `SYSTEM_ACTOR_ID` (`ANONYMOUS`) | `null` | Reason / client IP (`REQUIRES_NEW`) |
| `ORDER` | `ORDER_CREATED`, `ORDER_UPDATED`, `ORDER_CONFIRMED`, `ORDER_IN_DELIVERY`, `ORDER_DELIVERED`, `ORDER_CANCELLED` | Authenticated caller | `null` or prior order snapshot | Updated `{id, trackingCode, customerId, status, weightKg, notes}` |
| `ORDER` / `DELIVERY` | `SYSTEM_ORDER_EXPIRED`, `SYSTEM_DELIVERY_EXPIRED` | `SYSTEM` (`00000000-...`) | Prior status snapshot | Cancelled snapshot + timeout reason |
| `DELIVERY` | `DELIVERY_CREATED`, `DELIVERY_ASSIGNED`, `DELIVERY_REASSIGNED`, `DELIVERY_STATUS_CHANGED`, `DELIVERY_COMPLETED`, `DELIVERY_FAILED`, `DELIVERY_CANCELLED` | Authenticated `DISPATCHER` / `DELIVERY_AGENT` / `ADMIN` | `null` or prior delivery snapshot | Updated `{id, orderId, assignedAgentId, dispatcherId, status, failureReason, proofOfDelivery}` |

**Secret Exclusion:** Passwords, `passwordHash`, and JWT tokens/headers are never included in DTO snapshots (`UserAdminService.snapshot` excludes `passwordHash` and PII beyond `id`/`role`/`active`).

---

## 4. Transactional Consistency Strategy
- **Business State Changes (`Propagation.MANDATORY`):** `recordAuthenticated`, `recordActor`, and `recordSystem` require an active Spring-managed database transaction. If the business operation fails or rolls back for any reason (including JPA `@Version` optimistic locking conflicts), PostgreSQL rolls back the `audit_events` row and releases `pg_advisory_xact_lock`, leaving **zero orphan audit records**.
- **Security Failure Events (`Propagation.REQUIRES_NEW`):** `recordSecurityEvent` runs in an independent transaction so failed login (`401`) and rate-limit (`429`) events persist even though the HTTP request fails and no entity transaction commits.

---

## 5. Tamper Resistance, Integrity & Threat Model

### Implemented Controls
1. **Append-Only Database Enforcement:** Trigger `trg_audit_events_immutable` (`BEFORE UPDATE OR DELETE ON audit_events`) raises a PostgreSQL exception (`audit_events is append-only; UPDATE and DELETE are prohibited`), blocking any application-level or SQL `UPDATE`/`DELETE`.
2. **Cryptographic Hash Chaining:** Each row commits `event_hash = SHA-256(eventId | actorId | actorRole | timestamp | entityType | entityId | action | canonical(prev) | canonical(new) | correlationId | prev_hash)` under a PostgreSQL transaction-scoped advisory lock (`pg_advisory_xact_lock`), guaranteeing serial chain integrity even under concurrent writes.
3. **No Mutation APIs:** `AuditController` exposes only read-only `GET /api/admin/audit-events` and `GET /api/admin/audit-events/verify`, guarded by both route-level `/api/admin/**` and `@PreAuthorize("hasRole('ADMIN')")`.

### Honest Threat-Model Limitations
- **Database Superuser / Schema Owner:** A PostgreSQL superuser or table owner can execute `ALTER TABLE audit_events DISABLE TRIGGER trg_audit_events_immutable` or `DROP TRIGGER`. Mitigations: (a) run the production runtime datasource under a dedicated least-privilege PostgreSQL role that has only `SELECT, INSERT` on `audit_events` (not table ownership), and (b) stream/ship verified `audit_events` hashes to immutable external WORM/SIEM storage in production (Phase 3+). Even if a DB administrator altered rows directly, `/api/admin/audit-events/verify` would detect the broken SHA-256 hash chain unless the entire chain from the tampered row onward was recomputed.

---

## 6. Example Audit Record (Observed from Live PostgreSQL 16 Verification)
```json
{
  "sequenceNumber": 2,
  "eventId": "7805c2c8-063d-4274-b961-1fe44ae22e50",
  "actorId": "9f55e057-12c5-48bc-87f0-a78d3f02c810",
  "actorRole": "CUSTOMER",
  "eventTimestamp": "2026-12-08T14:07:07.759679Z",
  "entityType": "ORDER",
  "entityId": "9dd352c4-7115-45e6-acfc-fdac856098b6",
  "action": "ORDER_CREATED",
  "previousValue": null,
  "newValue": {
    "id": "9dd352c4-7115-45e6-acfc-fdac856098b6",
    "notes": null,
    "status": "CREATED",
    "weightKg": 2.25,
    "customerId": "9f55e057-12c5-48bc-87f0-a78d3f02c810",
    "trackingCode": "SR-5560DA06"
  },
  "correlationId": "2124e219-dc8f-4beb-81a7-91f6bef76357",
  "prevHash": "cf45a40c3ddd0d8c7f4063c5fe57b3248eb6d12ea9497ea3ea0868d0537f30c0",
  "eventHash": "5148d0298dbeb94c32cbbf033768a33c931b543624f74852eb7ea915114b1ff6"
}
```
