# SecureRoute — Submission Evidence Index

*(Submission copy of `docs/EVIDENCE_INDEX.md` mapping every requirement to exact repository paths.)*

| Assignment Requirement | Evidence Location in Repository | Status |
| :--- | :--- | :--- |
| **System Overview & Setup** | `../README.md`, `PROJECT_OVERVIEW.md`, `../docs/SYSTEM_ARCHITECTURE.md` | **PASS** |
| **OWASP Top 10 Review** | `../security/OWASP_ASSESSMENT.md`, `../security/SECURITY_FINDINGS.md` | **PASS** |
| **Minimum 5 Security Fixes** | `../security/SECURITY_REMEDIATION.md` (`F-01`–`F-07` fixed), `../docs/PHASE_2_FINAL_VERIFICATION.md` | **PASS** |
| **Security & Regression Tests** | `../docs/SECURITY_TEST_REPORT.md`, `FINAL_VERIFICATION_REPORT.md` (`48/48` passing) | **PASS** |
| **Before / After Dependency Scans** | `../security/DEPENDENCY_SCAN_BEFORE.md`, `../security/DEPENDENCY_SCAN_AFTER.md`, `FINAL_VERIFICATION_REPORT.md` | **PASS** |
| **Mandatory Audit Trail** | `../docs/AUDIT_LOG_DESIGN.md`, `../backend/src/main/java/com/secureroute/backend/audit/AuditService.java`, `../backend/src/main/resources/db/migration/V2__audit_and_hardening.sql` | **PASS** |
| **CI/CD Pipelines** | `../.github/workflows/{backend-ci,android-ci,cd-deploy}.yml`, `../docs/CI_CD_DESIGN.md`, `../docs/CI_CD_VERIFICATION.md` | **PARTIALLY COMPLETE** *(Local verified; remote pending git remote)* |
| **Secrets & Environment Separation** | `../docs/ENVIRONMENT_AND_SECRETS.md`, `../.env.example`, `../backend/src/main/java/com/secureroute/backend/config/ProductionSafetyValidator.java` | **PASS** |
| **Database & Deployment Status** | `../docs/PRODUCTION_DATABASE.md`, `../docs/BACKEND_DEPLOYMENT.md`, `DEPLOYMENT_STATUS.md` | **PASS (Local)** / **BLOCKED (Cloud)** |
| **Monitoring & Structured Logging** | `../docs/MONITORING_AND_LOGGING.md`, `../backend/src/main/java/com/secureroute/backend/security/HttpAccessLogFilter.java` | **PASS** |
| **Backup, Recovery & Rollback** | `../docs/BACKUP_AND_RECOVERY.md`, `../docs/ROLLBACK_PLAN.md`, `../infra/db/{backup.sh,restore_verify.sh}` | **PASS** |
| **Five-Minute Demo** | `DEMO_SCRIPT.md`, `../docs/DEMO_CHECKLIST.md`, `../docs/DEMO_TROUBLESHOOTING.md` | **PASS** |
| **Retrospective & Viva Prep** | `RETROSPECTIVE.md`, `VIVA_QUESTIONS_AND_ANSWERS.md` | **PASS** |
| **Final Completion Report** | `../docs/PHASE_4_FINAL_COMPLETION_REPORT.md` | **PASS** |
