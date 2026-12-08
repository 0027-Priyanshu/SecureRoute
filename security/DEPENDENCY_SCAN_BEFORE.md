# Dependency Vulnerability Scan — BEFORE Remediation (Phase 1)

- **Scanner Name & Version:** `osv-scanner` `2.7.1` (`osv-scalibr` `0.5.3`)
- **Scan Date:** `2026-12-08`
- **Command Executed:** `osv-scanner scan source -L backend/gradle.lockfile -L app/gradle.lockfile --all-packages --format table`
- **Raw Evidence:** `security/raw-osv-before.json`
- **Ecosystem:** Maven (Gradle dependency lockfiles)
- **Total Packages Scanned:** `298` (`113` in `backend/gradle.lockfile`, `185` in `app/gradle.lockfile`)

## Summary Counts
- **Total Vulnerabilities:** `29` across `12` packages
- **Critical:** `8`
- **High:** `9`
- **Medium:** `12`
- **Low:** `0`

## Detailed Findings

### A. Backend Dependencies (`backend/gradle.lockfile` — Production & Runtime)

| Package | Installed Version | Vulnerability ID | CVE / Alias | Severity | Fixed Version(s) |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `org.springframework:spring-webmvc` | `6.2.19` | `GHSA-j9f9-w8pj-32f8` | `CVE-2026-47890` | Critical | `7.0.9` |
| `org.springframework:spring-webmvc` | `6.2.19` | `GHSA-pc63-qcmh-9cmg` | `CVE-2026-47884` | Critical | `7.0.9` |
| `org.springframework:spring-web` | `6.2.19` | `GHSA-549f-4rpc-3rw9` | `CVE-2026-59281` | Medium | `7.0.9` |
| `org.apache.tomcat.embed:tomcat-embed-core` | `10.1.55` | `GHSA-9xv2-5v5q-p794` | `CVE-2026-65905` | Critical | `10.1.58`, `11.0.25` |
| `org.apache.tomcat.embed:tomcat-embed-core` | `10.1.55` | `GHSA-f525-44xv-f2qj` | `CVE-2026-65637` | Critical | `10.1.59`, `11.0.25` |
| `org.apache.tomcat.embed:tomcat-embed-core` | `10.1.55` | `GHSA-gcx9-497g-6cp6` | `CVE-2026-65182` | Critical | `10.1.58`, `11.0.25` |
| `org.apache.tomcat.embed:tomcat-embed-core` | `10.1.55` | `GHSA-h3x4-894j-xpx5` | `CVE-2026-68525` | Critical | `10.1.58`, `11.0.25` |
| `org.apache.tomcat.embed:tomcat-embed-core` | `10.1.55` | `GHSA-mqg3-r7h5-24x4` | `CVE-2026-55276` | Critical | `10.1.56`, `11.0.23` |
| `org.apache.tomcat.embed:tomcat-embed-core` | `10.1.55` | `GHSA-h792-v28v-ppgr` | `CVE-2026-53404` | High | `10.1.56`, `11.0.23` |
| `org.apache.tomcat.embed:tomcat-embed-core` | `10.1.55` | `GHSA-5v3h-fjv2-54fg` | `CVE-2026-55956` | Medium | `10.1.56`, `11.0.23` |
| `org.postgresql:postgresql` | `42.7.11` | `GHSA-j92g-9f8w-j867` | `CVE-2026-54291` | High | `42.7.12` |
| `com.fasterxml.jackson.core:jackson-core` | `2.21.4` | `GHSA-7hhh-6rmp-j9qf` | `CVE-2026-89425` | High | `2.21.7`, `3.1.7` |
| `com.fasterxml.jackson.core:jackson-core` | `2.21.4` | `GHSA-p6pp-m3f8-5c89` | `CVE-2026-89407` | High | `2.21.7`, `3.1.7` |
| `com.fasterxml.jackson.core:jackson-databind` | `2.21.4` | `GHSA-cxp5-3px4-pw24` | `CVE-2026-91777` | High | `2.21.7`, `3.1.7` |
| `com.fasterxml.jackson.core:jackson-databind` | `2.21.4` | `GHSA-q4xh-88c3-wmh7` | `CVE-2026-68497` | High | `2.21.6`, `3.1.6` |
| `com.fasterxml.jackson.core:jackson-databind` | `2.21.4` | `GHSA-wv8q-qhhj-9h54` | `CVE-2026-91776` | High | `2.21.7`, `3.1.7` |
| `com.fasterxml.jackson.core:jackson-databind` | `2.21.4` | `GHSA-5gvw-p9qm-jgwh` | `CVE-2026-59889` | Medium | `2.21.5`, `3.1.5` |
| `com.fasterxml.jackson.core:jackson-databind` | `2.21.4` | `GHSA-5jmj-h7xm-6q6v` | `CVE-2026-54515` | Medium | `2.21.5`, `3.1.4` |
| `com.fasterxml.jackson.core:jackson-databind` | `2.21.4` | `GHSA-gx83-3vf8-gh7j` | `CVE-2026-83557` | Medium | `2.21.6`, `3.1.6` |
| `com.fasterxml.jackson.core:jackson-databind` | `2.21.4` | `GHSA-mhm7-754m-9p8w` | — | Medium | `2.21.5` |
| `com.fasterxml.jackson.core:jackson-databind` | `2.21.4` | `GHSA-vvgp-rfg2-7rr6` | `CVE-2026-77310` | Medium | `2.21.5`, `3.1.5` |
| `com.fasterxml.jackson.core:jackson-databind` | `2.21.4` | `GHSA-wjgm-6hv5-3cvf` | `CVE-2026-19032` | Medium | `2.21.6`, `3.1.6` |
| `org.apache.logging.log4j:log4j-api` | `2.24.3` | `GHSA-qv9r-c865-cp47` | `CVE-2026-49844` | Medium | `2.25.5` |

### B. Android Dependencies (`app/gradle.lockfile`)
Verification against `:app:dependencies --configuration releaseRuntimeClasspath` confirmed that none of the vulnerable Android packages below ship in the release APK runtime classpath; they are pulled into `debugAndroidTestRuntimeClasspath` / `testRuntimeClasspath` / AGP test tooling:

| Package | Installed Version | Vulnerability ID | CVE / Alias | Severity | Fixed Version(s) |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `org.bouncycastle:bcprov-jdk18on` | `1.80.2` | `GHSA-9pwp-9qqc-pr26` | `CVE-2026-8763` | Critical | `1.85` |
| `org.bouncycastle:bcprov-jdk18on` | `1.80.2` | `GHSA-qp49-qgx5-5m26` | `CVE-2026-13506` | High | `1.85` |
| `org.bouncycastle:bcpkix-jdk18on` | `1.80.2` | `GHSA-wg6q-6289-32hp` | `CVE-2026-5588` | Medium | `1.84` |
| `com.google.guava:guava` | `33.4.0-jre` | `GHSA-xxph-c9ww-hj94` | `CVE-2026-102554` | High | `33.7.2-android` |
| `org.apache.commons:commons-lang3` | `3.16.0` | `GHSA-j288-q9x7-2f5v` | `CVE-2025-48924` | Medium | `3.18.0` |
| `org.apache.httpcomponents:httpclient` | `4.5.6` | `GHSA-7r82-7xv7-xcpj` | `CVE-2020-13956` | Medium | `4.5.13` |
