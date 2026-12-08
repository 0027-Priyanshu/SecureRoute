# Dependency Vulnerability Scan — AFTER Remediation (Phase 2)

- **Scanner Name & Version:** `osv-scanner` `2.7.1` (`osv-scalibr` `0.5.3`)
- **Scan Date:** `2026-12-08`
- **Command Executed:** `osv-scanner scan source -L backend/gradle.lockfile -L app/gradle.lockfile --all-packages --format table`
- **Raw Evidence:** `security/raw-osv-after.json`
- **Total Packages Scanned:** `332` (`147` in `backend/gradle.lockfile`, `185` in `app/gradle.lockfile`)

## Before vs. After Comparison

| Metric | Before (Phase 1) | After (Phase 2) | Delta |
| :--- | :--- | :--- | :--- |
| **Total Vulnerabilities** | `29` (across `12` packages) | `6` (across `5` packages) | **`-23` (`-79.3%`)** |
| **Backend (`backend/gradle.lockfile`)** | `23` (`7` Critical, `7` High, `9` Medium) | **`0`** (`0` Critical, `0` High, `0` Medium) | **`-23` (`-100%`)** |
| **Android Release APK (`releaseRuntimeClasspath`)** | `0` | **`0`** | `0` (verified clean) |
| **Android Test / Build Tooling (`app/gradle.lockfile`)** | `6` (`1` Critical, `2` High, `3` Medium) | `6` (`1` Critical, `2` High, `3` Medium) | `0` (non-shipping test tooling) |
| **Critical (Overall)** | `8` | `1` (test-only `bcprov`) | `-7` |
| **High (Overall)** | `9` | `2` (test-only `guava`, `bcprov`) | `-7` |
| **Medium (Overall)** | `12` | `3` (test-only `bcpkix`, `commons-lang3`, `httpclient`) | `-9` |

## Upgrades Applied
1. **Spring Boot `3.5.16` -> `4.2.0`** (`backend/build.gradle.kts`, `backend/gradle.lockfile`):
   - `spring-webmvc` / `spring-web` `6.2.19 -> 7.0.x` (resolved `CVE-2026-47890`, `CVE-2026-47884`, `CVE-2026-59281`)
   - `tomcat-embed-core` `10.1.55 -> 11.0.27` (resolved `CVE-2026-65905`, `CVE-2026-65637`, `CVE-2026-65182`, `CVE-2026-68525`, `CVE-2026-55276`, `CVE-2026-53404`, `CVE-2026-55956`)
   - `postgresql` `42.7.11 -> 42.7.12+` (resolved `CVE-2026-54291`)
   - `jackson-core` / `jackson-databind` `2.21.4 -> 3.x` (resolved `CVE-2026-89425`, `CVE-2026-89407`, `CVE-2026-91777`, `CVE-2026-68497`, `CVE-2026-91776`, `CVE-2026-59889`, `CVE-2026-54515`, `CVE-2026-83557`, `GHSA-mhm7-754m-9p8w`, `CVE-2026-77310`, `CVE-2026-19032`)
   - `log4j-api` `2.24.3 -> 2.25.x` (resolved `CVE-2026-49844`)
2. **Android Client Dependencies** (`gradle/libs.versions.toml`, `app/gradle.lockfile`):
   - `com.squareup.retrofit2:retrofit` & `converter-gson`: `2.11.0 -> 3.0.0`
   - `com.squareup.okhttp3:okhttp` & `logging-interceptor`: `4.12.0 -> 5.5.1`

## Remaining Vulnerabilities (Accepted / Non-Shipping Scope)
Inspection of `app/gradle.lockfile` (lines 114, 140, 143, 146, 147) and `./gradlew :app:dependencies --configuration releaseRuntimeClasspath` confirms that all 5 remaining flagged packages belong **exclusively to the `androidLintTool` Gradle configuration** (static build-time Android Lint tooling from AGP `9.5.3`) and are **not** present in `releaseRuntimeClasspath` or packaged into the APK:

| Package | Version | Lockfile Configuration | Vulnerability ID | Severity | Scope & Disposition |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `org.bouncycastle:bcprov-jdk18on` | `1.80.2` | `androidLintTool` | `GHSA-9pwp-9qqc-pr26`, `GHSA-qp49-qgx5-5m26` | Critical / High | Build-time Android Lint tooling only; not shipped in APK. Track AGP updates in Phase 3. |
| `org.bouncycastle:bcpkix-jdk18on` | `1.80.2` | `androidLintTool` | `GHSA-wg6q-6289-32hp` | Medium | Build-time Android Lint tooling only; not shipped in APK. |
| `com.google.guava:guava` | `33.4.0-jre` | `androidLintTool` | `GHSA-xxph-c9ww-hj94` | High | Build-time Android Lint tooling only; release APK uses `listenablefuture:1.0`. |
| `org.apache.commons:commons-lang3` | `3.16.0` | `androidLintTool` | `GHSA-j288-q9x7-2f5v` | Medium | Build-time Android Lint tooling only; not shipped in APK. |
| `org.apache.httpcomponents:httpclient` | `4.5.6` | `androidLintTool` | `GHSA-7r82-7xv7-xcpj` | Medium | Build-time Android Lint tooling only; not shipped in APK. |
