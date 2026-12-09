# SecureRoute — System Architecture

## 1. Overview
**SecureRoute** is a security-hardened last-mile logistics and delivery management platform consisting of:
1. **Backend (`:backend`):** Java 21 / Spring Boot `4.2.0` REST API using Spring Security, JJWT (`0.13.0`), Spring Data JPA (`@EntityGraph`, `JpaSpecificationExecutor`), Flyway (`V1`–`V3`), and PostgreSQL 16 (`127.0.0.1:5433/secureroute`).
2. **Android Client (`:app`):** Native Java 11 Android XML Views + Material 3 application (`com.example.secureroute`, `minSdk 24`, `compileSdk/targetSdk 37`) built with role-specific Fragments, dedicated Detail/Form Activities, `ListAdapter`/`DiffUtil`, `CallTracker`, and Retrofit `3.0.0` + OkHttp `5.5.1` + Gson.

```text
+-----------------------------------+          HTTP/JSON (JWT Bearer)         +-----------------------------------------+
|   Android Client (:app, Java 11)  | --------------------------------------> |   Spring Boot API (:backend, Java 21)   |
| - LoginActivity & MainActivity    |                                         | - SecurityConfig + JwtAuthFilter        |
| - 10 Role Fragments + 3 Activities|                                         | - Auth / Order / Delivery / Admin / Audit|
| - AndroidKeyStore AES-256-GCM     |                                         | - AuditService (SHA-256 + Advisory Lock)|
+-----------------------------------+                                         +-----------------------------------------+
                                                                                                   |
                                                                                                   v
                                                                              +-----------------------------------------+
                                                                              |     PostgreSQL 16 (Flyway V1–V3)        |
                                                                              | users, orders, deliveries,              |
                                                                              | revoked_tokens, audit_events (trigger)  |
                                                                              +-----------------------------------------+
```

## 2. Repository Structure
- `backend/` — Spring Boot REST API (`com.secureroute.backend`)
  - `config/`: `SecurityConfig.java`, `JwtProperties.java`, `ProductionSafetyValidator.java`, `DevDataSeeder.java`
  - `security/`: `JwtService.java`, `JwtAuthenticationFilter.java`, `LoginRateLimiter.java`, `UserPrincipal.java`, `CustomUserDetailsService.java`
  - `audit/`: `AuditEvent.java`, `AuditEventRepository.java`, `AuditService.java`, `AuditVerificationResponse.java`
  - `domain/`: `User`, `Order`, `Delivery`, `RevokedToken`, `Role`, `OrderStatus`, `DeliveryStatus`
  - `repository/`: `UserRepository`, `OrderRepository`, `DeliveryRepository`, `RevokedTokenRepository`
  - `service/`: `AuthService`, `OrderService`, `DeliveryService`, `UserAdminService`
  - `controller/`: `AuthController`, `OrderController`, `DeliveryController`, `AdminUserController`, `AdminDashboardController`, `AuditController`, `GlobalExceptionHandler`
  - `src/main/resources/db/migration/`: `V1__initial_schema.sql`, `V2__audit_and_hardening.sql`, `V3__indexes_and_timeline.sql`
- `app/` — Android Java client (`com.example.secureroute`)
  - `ui/`: `LoginActivity`, `MainActivity`
  - `ui/customer/`: `CustomerDashboardFragment`, `CustomerOrdersFragment`
  - `ui/dispatcher/`: `DispatcherDashboardFragment`, `DispatcherQueueFragment`, `DispatcherDeliveriesFragment`, `AgentPickerDialog`
  - `ui/agent/`: `AgentDashboardFragment`, `AgentDeliveriesFragment`
  - `ui/admin/`: `AdminDashboardFragment`, `AdminUsersFragment`, `AdminOperationsFragment`, `AdminAuditFragment`
  - `ui/order/`: `CreateOrderActivity`, `OrderDetailActivity`
  - `ui/detail/`: `DeliveryDetailActivity`
  - `ui/common/`: `ProfileFragment`, `StateViewHelper`
  - `ui/adapter/`: `OrderAdapter`, `DeliveryAdapter`, `UserAdapter`, `AuditAdapter`
  - `util/`: `UiFormatter`, `ApiErrorParser`, `CallTracker`
  - `data/model/`: `AuthModels`, `OrderModels`, `DeliveryModels`, `AdminModels`, `AuditModels`, `PageResult`
  - `data/remote/`: `ApiClient`, `ApiService`
  - `data/local/`: `TokenManager`

## 3. Database Schema (Flyway V1–V3)
- **`users`**: `id (UUID PK)`, `email (UNIQUE)`, `full_name`, `password_hash (BCrypt 12)`, `role`, `active`, `version`, `created_at`, `updated_at`. Indexed on `(role, active)`.
- **`orders`**: `id (UUID PK)`, `tracking_code (UNIQUE)`, `customer_id (FK -> users.id)`, `pickup_address`, `delivery_address`, `recipient_name`, `recipient_phone`, `package_description`, `weight_kg`, `status`, `notes`, `version`, `created_at`, `updated_at`. Indexed on `(customer_id, created_at DESC)`, `(created_at DESC)`, `status`.
- **`deliveries`**: `id (UUID PK)`, `order_id (UNIQUE FK -> orders.id)`, `assigned_agent_id (FK -> users.id)`, `dispatcher_id (FK -> users.id)`, `status`, `failure_reason`, `proof_of_delivery`, `assigned_at`, `picked_up_at`, `in_transit_at`, `completed_at`, `version`, `created_at`, `updated_at`. Indexed on `(assigned_agent_id, created_at DESC)`, `(created_at DESC)`, `status`.
- **`revoked_tokens`**: `jti (PK)`, `expires_at` (indexed).
- **`audit_events`**: `event_id (UUID PK)`, `sequence_number (BIGSERIAL UNIQUE)`, `actor_id`, `actor_role`, `action`, `entity_type`, `entity_id`, `previous_value (JSONB)`, `new_value (JSONB)`, `correlation_id`, `prev_hash`, `event_hash`, `event_timestamp`. Guarded by `trg_audit_events_immutable`.

## 4. Key API Surface
| Endpoint Group | Permitted Roles | Capabilities |
| :--- | :--- | :--- |
| `/api/auth/**` | Public / Auth | `register`, `login` (rate-limited), `me`, `logout` (`jti` revocation) |
| `/api/orders/**` | `CUSTOMER`, `DISPATCHER`, `ADMIN` | Filtered/paged list (`PageResult`), `summary`, `unassigned`, `get`, `create`, `update`, `cancel` |
| `/api/deliveries/**` | `CUSTOMER`, `DISPATCHER`, `DELIVERY_AGENT`, `ADMIN` | Filtered/paged list (`PageResult`), `summary`, `agents` (Dispatcher/Admin), `get`, `create`, `assign`, `reassign`, `status`, `complete`, `fail` |
| `/api/admin/**` | `ADMIN` | `dashboard/summary`, `users` CRUD + role/status toggle, `audit-events` search/filter + `verify` hash chain |
