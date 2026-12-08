# SecureRoute — Phase 2 Security & Regression Test Report

**Execution Date:** 2026-12-08  
**Environment:** PostgreSQL `16.16` (`127.0.0.1:5433/secureroute_test`), Java `21.0.7` toolchain, Spring Boot `4.2.0`, Android Gradle Plugin `9.5.3`  
**Total Automated Tests Executed:** **`41`** (`37` Backend + `4` Android) — **`41 passed, 0 failed, 0 skipped`**

---

## 1. Test Commands & Observed Summary

| Command | Scope | Result |
| :--- | :--- | :--- |
| `./gradlew :backend:test --rerun-tasks` | Unit + SpringBootTest + PostgreSQL 16 + Flyway V1/V2 | **37 passed, 0 skipped, 0 failed** |
| `./gradlew :app:testDebugUnitTest` | Android JVM Unit Tests | **4 passed, 0 skipped, 0 failed** |
| `./gradlew :app:assembleDebug` | Android Debug APK Build | **Succeeded** |
| `./gradlew :app:assembleRelease` | Android Release APK Build (R8) | **Succeeded** |
| `./gradlew :app:lintDebug` | Android Static Lint Check | **Succeeded** |

---

## 2. Backend Test Inventory (`37` Tests)

### A. `JwtServiceTest` (`1` test)
- `generateAndParseTokenRoundTrip` — verifies HS256 JWT generation and `uid`/`sub` extraction.

### B. `ProductionSafetyValidatorTest` (`4` tests)
- `prodProfileRejectsDefaultDevSecret`
- `prodProfileRejectsEnabledDevSeeder`
- `shortSecretIsRejectedInAnyProfile`
- `prodProfileAcceptsStrongSecretAndDisabledSeeder`

### C. `SecureRouteBaselineIntegrationTest` (`3` regression tests)
- `fullLogisticsWorkflowEndToEnd` — order creation -> delivery creation -> assignment -> reassignment -> `IN_TRANSIT` -> `DELIVERED` -> order status sync.
- `adminCanCreateAndManageUsers` — admin user listing, creation, and role promotion.
- `registerAndCancelOrderWorks` — customer self-registration, order creation, and cancellation.

### D. `SecurityRegressionTest` (`16` security & concurrency regression tests)
- `unauthenticatedExpiredTamperedAndAlgNoneTokensAreRejected` — verifies `401` + `X-Request-Id` for missing, expired, signature-tampered, and `alg=none` tokens.
- `logoutRevokesJwtAndDeactivatedUserTokenIsRejected` — verifies `POST /api/auth/logout` invalidates `jti` immediately and admin deactivation invalidates active JWTs immediately.
- `weakPasswordRejectedAndRoleMassAssignmentIgnoredOnRegister` — verifies `"123456"` returns `400` and `"role":"ADMIN","active":false` in registration JSON is ignored (`CUSTOMER`, `active=true`).
- `loginBruteForceTriggersRateLimit429` — verifies 5 failed login attempts trigger `429 Too Many Requests` on attempt 6.
- `customerOrderOwnershipAndScopedListEnforcedAgainstBolaIdor` — verifies `GET /api/orders` scoping and `403 Forbidden` on cross-customer `GET`/`PUT`/`POST /cancel`.
- `deliveryAgentOwnershipAndScopedListEnforcedAgainstBolaIdor` — verifies `GET /api/deliveries` scoping and `403 Forbidden` on unassigned agent `GET`/`PATCH /status`/`POST /complete`/`POST /fail`.
- `nonAdminRolesCannotAccessAdminOrAuditEndpoints` — verifies `CUSTOMER`, `DISPATCHER`, and `DELIVERY_AGENT` receive `403` on `/api/admin/**`, and `CUSTOMER` receives `403` on `POST /api/deliveries`.
- `deliveryStateMachineRejectsInvalidTransitionsAndDuplicateCompletion` — verifies invalid jumps (`ASSIGNED -> DELIVERED`), duplicate `complete`, and backward transitions (`DELIVERED -> PENDING_ASSIGNMENT`) return `409 Conflict`.
- `injectionMalformedInputAndErrorSanitizationAreEnforced` — verifies SQLi strings do not execute SQL, malformed UUID/enum/negative weight return sanitized `400` with `correlationId` and no stack trace or Java class names.
- `securityHeadersCorsAllowlistAndActuatorHardeningVerified` — verifies evil `Origin` is rejected (`403`, no `Access-Control-Allow-Origin`), allowed `Origin` returns exact origin without `Allow-Credentials: true`, CSP/XFO/nosniff/Referrer-Policy/Permissions-Policy headers are present, and `/actuator/health` hides `components`.
- `optimisticLockingRejectsStaleConcurrentOrderUpdate` — verifies JPA `@Version` throws `ObjectOptimisticLockingFailureException` on stale concurrent writes.
- `roleDemotionTakesEffectImmediatelyOnExistingJwt` — verifies demoting an admin immediately invalidates their existing JWT's access to `/api/admin/**` (`403`).
- `jwtMissingJtiAndNonHs256AlgorithmAreRejected` — verifies tokens without `jti` or signed with `HS384` return `401`.
- `oversizedProofOfDeliveryAndFailureReasonAreRejectedWith400` — verifies `>500`-char delivery notes return `400` instead of `500`.
- `concurrentRateLimitRequestsEnforceExactThreshold` — verifies 10 concurrent failed login requests produce exactly `5` x `401` and `5` x `429`.
- `simultaneousDeliveryCompletionAndOrderUpdatesPreserveConsistentAudit` — verifies concurrent completion & update requests yield only `200`/`409` with exact matching `audit_events` counts and valid hash chain.

### E. `AuditTrailIntegrationTest` (`13` test methods covering all 12 required audit scenarios + tamper detection)
1. `test1_orderCreationGeneratesAuditEvent`
2. `test2_orderModificationRecordsPreviousAndNewValues` (verifies `pickupAddress`, `deliveryAddress`, `recipientName`, `packageDescription`, and `notes` diffs)
3. `test3_and_test4_deliveryAssignmentAndReassignmentAuditActorsAndDiffs`
4. `test5_deliveryCompletionGeneratesDeliveryAndOrderAuditEvents`
5. `test6_orderCancellationRecordsPreviousAndNewState`
6. `test7_adminUserCreationRoleAndStatusChangesRecordAdminActor`
7. `test8_auditTableRejectsUpdateAndDeleteAtDatabaseLevel`
8. `test9_nonAdminUsersCannotQueryOrVerifyAuditEvents`
9. `test10_failedBusinessTransactionLeavesZeroOrphanAuditEvents`
10. `test11_concurrentStateUpdatesPreserveHashChainAndDetectVersionConflict`
11. `test12_systemReconciliationRecordsSystemActor`
12. `test13_auditFilteringPaginationAndSensitiveDataExclusion`
13. `test14_verifyChainDetectsAlteredDeletedInsertedAndReorderedAuditRows` (tests `verifyChain()` against altered, deleted, inserted, and reordered rows inside rolled-back verification transactions)

---

## 3. Android Client Test Inventory (`4` Tests)

- `ExampleUnitTest#addition_isCorrect`
- `LogisticsModelTest#gsonParsesAuthResponseAndOrderRequest`
- `SecurityClientHardeningTest#aesGcmTokenEncryptionRoundTripAndTamperRejection` — verifies `AES/GCM/NoPadding` `ENC1:` token encryption round-trip, rejection of unencrypted legacy strings, and rejection of tampered ciphertext.
- `SecurityClientHardeningTest#okHttpClientDisablesLoggingInReleaseAndUsesBasicInDebug` — verifies `BuildConfig.DEBUG == false` omits `HttpLoggingInterceptor` while debug mode caps logging to `Level.BASIC`.
