# SecureRoute — CI/CD Verification Evidence

**Verification Date:** 2026-12-08  
**Scope:** Local structural validation, action SHA verification, OSV-Scanner gate dry run, and remote execution boundary report.

---

## 1. Local Workflow & Command Verification

| Check | Command / Evidence | Outcome |
| :--- | :--- | :--- |
| **YAML Syntax Parsing** | `ruby -e "require 'yaml'; Dir.glob('.github/workflows/*.yml').sort.each { \|f\| YAML.safe_load(File.read(f)); puts f + ': OK' }"` | **PASS** — `.github/workflows/android-ci.yml: OK`, `.github/workflows/backend-ci.yml: OK`, `.github/workflows/cd-deploy.yml: OK` |
| **Action SHA Resolution** | `gh api repos/<owner>/<repo>/git/ref/tags/<tag>` | **PASS** — All 5 action SHAs resolved directly from GitHub API on 2026-12-08 |
| **OSV Binary Digest** | `gh api repos/google/osv-scanner/releases/tags/v2.7.1` | **PASS** — Confirmed `osv-scanner_linux_amd64` SHA-256 `fb7dab19a8bd9bbe5c3189f09d4b7ee1820c9553a23bac202648a56efd2f6ee8` |
| **Backend Lockfile Scan** | `osv-scanner scan source -L backend/gradle.lockfile --format table` | **PASS** — `147` packages scanned, **0 vulnerabilities** (`exitCode=0`) |
| **Android Runtime Lockfile Scan** | `grep -v '=androidLintTool$' app/gradle.lockfile > /tmp/app-runtime-gradle.lockfile && osv-scanner scan source -L gradle.lockfile:/tmp/app-runtime-gradle.lockfile --format table` | **PASS** — `126` packages scanned, **0 vulnerabilities** (`exitCode=0`) |

*(Note: During verification, testing `osv-scanner` against `/tmp/app-runtime-gradle.lockfile` without the `gradle.lockfile:` prefix returned exit code `127` because `osv-scanner` infers lockfile parsers from filenames. Adding the `gradle.lockfile:` prefix in `.github/workflows/android-ci.yml` resolved the parser selection and produced an exact `exitCode=0` scan of all 126 non-`androidLintTool` packages.)*

---

## 2. Remote GitHub Actions Execution Status

- **Status:** **`NOT EXECUTED ON GITHUB RUNNERS (NO REMOTE CONFIGURED)`**
- **Reason:** No `git remote` repository is currently linked in this local workspace (`git remote -v` is empty), and no `RAILWAY_TOKEN` exists for the `cd-deploy.yml` `deploy-production` job.
- **Verification Scope:** All workflow YAML syntax, pinned action SHAs, OSV-Scanner lockfile filters, and underlying Gradle build/test/scan commands were executed locally. Live GitHub Runner execution awaits connecting a GitHub repository and pushing `main`.
