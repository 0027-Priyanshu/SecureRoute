# SecureRoute — System Architecture (Phase 1 Baseline)

## 1. Overview
**SecureRoute** is a last-mile logistics and delivery management platform consisting of:
1. **Backend (`:backend`):** Java 21 / Spring Boot `3.5.16` REST API using Spring Security, JJWT (`0.13.0`), Spring Data JPA (Hibernate `6.6.53.Final`), Flyway (`11.7.2`), and PostgreSQL 16 (`127.0.0.1:5433/secureroute`).
2. **Android Client (`:app`):** Native Java 11 Android Views + Material 3 application (`com.example.secureroute`, `minSdk 24`, `compileSdk/targetSdk 37`) communicating with the backend over Retrofit `2.11.0` + OkHttp `4.12.0` + Gson (`http://10.0.2.2:8080/`).

```text
+-----------------------------------+          HTTP/JSON (JWT Bearer)         +-----------------------------------------+
|   Android Client (:app, Java 11)  | --------------------------------------> |   Spring Boot API (:backend, Java 21)   |
| - LoginActivity                   |                                         | - SecurityConfig + JwtAuthFilter        |
| - MainActivity (Role Dashboards)  |                                         | - Auth / Order / Delivery / Admin APIs  |
| - Retrofit + OkHttp + TokenMgr    |                                         | - Spring Data JPA + Flyway Migrations   |
+-----------------------------------+                                         +-----------------------------------------+
                                                                                                   |
                                                                                                   v
                                                                              +-----------------------------------------+
                                                                              |     PostgreSQL 16 (port 5433)           |
                                                                              | Tables: users, orders, deliveries       |
                                                                              +-----------------------------------------+
```

## 2. Repository Structure
- `backend/` — Spring Boot REST API (`com.secureroute.backend`)
  - `config/`: `SecurityConfig.java`, `JwtProperties.java`, `DevDataSeeder.java`
  - `security/`: `JwtService.java`, `JwtAuthenticationFilter.java`, `UserPrincipal.java`, `CustomUserDetailsService.java`
  - `domain/`: `User`, `Order`, `Delivery`, `Role`, `OrderStatus`, `DeliveryStatus`
  - `repository/`: `UserRepository`, `OrderRepository`, `DeliveryRepository`
  - `service/`: `AuthService`, `OrderService`, `DeliveryService`, `UserAdminService`
  - `controller/`: `AuthController`, `OrderController`, `DeliveryController`, `AdminUserController`, `GlobalExceptionHandler`
  - `src/main/resources/db/migration/V1__initial_schema.sql`
- `app/` — Android Java client (`com.example.secureroute`)
  - `ui/`: `LoginActivity`, `LogisticsItemAdapter`, `MainActivity`
  - `data/model/`: `AuthModels`, `OrderModels`, `DeliveryModels`, `AdminModels`
  - `data/remote/`: `ApiClient`, `ApiService`
  - `data/local/`: `TokenManager`

## 3. Database Schema (Flyway V1)
- **`users`**: `id (UUID PK)`, `email (UNIQUE)`, `full_name`, `password_hash (BCrypt)`, `role`, `active`, `created_at`, `updated_at`.
- **`orders`**: `id (UUID PK)`, `tracking_code (UNIQUE)`, `customer_id (FK -> users.id)`, `pickup_address`, `delivery_address`, `recipient_name`, `recipient_phone`, `package_description`, `weight_kg`, `status`, `notes`, `created_at`, `updated_at`.
- **`deliveries`**: `id (UUID PK)`, `order_id (UNIQUE FK -> orders.id)`, `assigned_agent_id (FK -> users.id)`, `dispatcher_id (FK -> users.id)`, `status`, `failure_reason`, `proof_of_delivery`, `assigned_at`, `completed_at`, `created_at`, `updated_at`.

## 4. Roles & Endpoints
Roles defined in `Role.java`: `CUSTOMER`, `DISPATCHER`, `DELIVERY_AGENT`, `ADMIN`.

| Endpoint | Methods | Permitted Roles (Phase 1) | Purpose |
| :--- | :--- | :--- | :--- |
| `/api/auth/register` | `POST` | Public | Self-registration (`CUSTOMER` role) |
| `/api/auth/login` | `POST` | Public | Email/password login returning JWT |
| `/api/auth/me` | `GET` | Authenticated | Current user profile |
| `/api/orders` | `GET`, `POST` | `CUSTOMER`, `DISPATCHER`, `ADMIN` | Create or list orders |
| `/api/orders/{id}` | `GET`, `PUT` | `CUSTOMER`, `DISPATCHER`, `ADMIN` | Retrieve or modify order |
| `/api/orders/{id}/cancel` | `POST` | `CUSTOMER`, `DISPATCHER`, `ADMIN` | Cancel order & linked delivery |
| `/api/deliveries` | `POST` | `DISPATCHER`, `ADMIN` | Create delivery for order |
| `/api/deliveries` | `GET` | `DISPATCHER`, `DELIVERY_AGENT`, `ADMIN` | List deliveries |
| `/api/deliveries/{id}` | `GET` | `CUSTOMER`, `DISPATCHER`, `DELIVERY_AGENT`, `ADMIN` | Track delivery |
| `/api/deliveries/{id}/assign`, `/reassign` | `POST` | `DISPATCHER`, `ADMIN` | Assign or reassign delivery agent |
| `/api/deliveries/{id}/status` | `PATCH` | `DELIVERY_AGENT`, `DISPATCHER`, `ADMIN` | Update delivery status |
| `/api/deliveries/{id}/complete`, `/fail` | `POST` | `DELIVERY_AGENT`, `ADMIN` | Complete or fail delivery |
| `/api/admin/users/**` | `GET`, `POST`, `PATCH` | `ADMIN` | Create users, change status/role |

## 5. Logging & Monitoring (Phase 1 Baseline)
- Spring Boot Actuator exposes `/actuator/health` and `/actuator/info` (`show-details: always`).
- Hibernate SQL logging (`spring.jpa.show-sql: true`) is enabled in `application.yml`.
- **No persistent business audit trail (`audit_events`) exists in Phase 1.**
