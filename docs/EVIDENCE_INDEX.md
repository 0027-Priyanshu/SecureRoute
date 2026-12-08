# SecureRoute — Master Evidence Index

Maps every SecureRoute assignment requirement across Phases 1–4 directly to repository artifacts and observed verification evidence.

| Assignment Requirement | Primary Evidence Artifact(s) | Status |
| :--- | :--- | :--- |
| **System Baseline & Architecture** | `README.md`, `docs/SYSTEM_ARCHITECTURE.md`, `docs/BASELINE_TEST_REPORT.md`, `docs/PHASE_1_REVIEW.md` | **PASS** |
| **OWASP Top 10 Review & Findings** | `security/OWASP_ASSESSMENT.md`, `security/SECURITY_FINDINGS.md` (`F-01`–`F-07`) | **PASS** |
| **At Least Five Security Fixes** | `security/SECURITY_REMEDIATION.md` (all 7 findings `F-01`–`F-07` fixed), `docs/PHASE_2_REVIEW.md`, `docs/PHASE_2_FINAL_VERIFICATION.md` | **PASS** |
| **Automated Security & Regression Tests** | `backend/src/test/java/com/secureroute/backend/{SecurityRegressionTest,AuditTrailIntegrationTest,ProductionSafetyValidatorTest,HttpAccessLogFilterTest,SecureRouteBaselineIntegrationTest,JwtServiceTest}.java`, `app/src/test/java/com/example/secureroute/SecurityClientHardeningTest.java`, `docs/SECURITY_TEST_REPORT.md`, `docs/FINAL_VERIFICATION_REPORT.md` (`48/48` passing) | **PASS** |
| **Before / After Dependency Scans** | `security/DEPENDENCY_SCAN_BEFORE.md`, `security/raw-osv-before.json`, `security/DEPENDENCY_SCAN_AFTER.md`, `security/raw-osv-after.json`, `docs/FINAL_VERIFICATION_REPORT.md` (`osv-scanner 2.7.1`) | **PASS** |
| **Mandatory Tamper-Evident Audit Trail** | `backend/src/main/resources/db/migration/V2__audit_and_hardening.sql`, `AuditService.java`, `AuditController.java`, `docs/AUDIT_LOG_DESIGN.md`, `AuditTrailIntegrationTest.java` | **PASS** |
| **CI/CD Workflows & Verification** | `.github/workflows/{backend-ci,android-ci,cd-deploy}.yml`, `docs/CI_CD_DESIGN.md`, `docs/CI_CD_VERIFICATION.md` *(Local YAML/SHA/scan verified; remote GitHub execution pending git remote)* | **PARTIALLY COMPLETE** *(Local PASS / Remote pending)* |
| **Environment Separation & Secrets Management** | `backend/src/main/resources/{application,application-dev,application-prod}.yml`, `ProductionSafetyValidator.java`, `.env.example`, `.gitignore`, `docs/ENVIRONMENT_AND_SECRETS.md` | **PASS** |
| **Production Database & Least Privilege** | `infra/db/init-least-privilege-role.sql`, `docs/PRODUCTION_DATABASE.md` (`secureroute_app` verified on PG 16) | **PASS** |
| **Containerisation & Live Cloud Deployment** | `Dockerfile`, `.dockerignore`, `railway.toml`, `infra/docker/{entrypoint.sh,settings.backend.gradle.kts}`, `docs/BACKEND_DEPLOYMENT.md`, `docs/DEPLOYMENT_STATUS.md` | **BLOCKED (Cloud)** / **PASS (Local `prod` JAR)** |
| **Android Release Configuration & Signing** | `app/build.gradle.kts`, `app/src/main/res/xml/network_security_config.xml`, `app/src/main/keepRules/rules.keep`, `docs/ANDROID_RELEASE_CONFIGURATION.md`, `docs/DEPLOYMENT_STATUS.md` | **PARTIALLY COMPLETE** *(HTTPS unsigned release PASS / Signing pending keystore)* |
| **Monitoring & Structured Logging** | `HttpAccessLogFilter.java`, `CorrelationIdFilter.java`, `application-prod.yml`, `docs/MONITORING_AND_LOGGING.md` | **PASS** |
| **Backup & Disaster Recovery** | `infra/db/{backup.sh,restore_verify.sh}`, `docs/BACKUP_AND_RECOVERY.md` (live `pg_dump`/`pg_restore` + `verify` tested) | **PASS** |
| **Rollback Strategy** | `docs/ROLLBACK_PLAN.md` | **PASS** |
| **Five-Minute Demonstration** | `docs/DEMO_SCRIPT.md`, `docs/DEMO_CHECKLIST.md`, `docs/DEMO_TROUBLESHOOTING.md` | **PASS** |
| **Academic Retrospective & Viva Prep** | `docs/RETROSPECTIVE.md`, `docs/VIVA_QUESTIONS_AND_ANSWERS.md` | **PASS** |
| **Final Audit & Completion Report** | `docs/FINAL_REPOSITORY_AUDIT.md`, `docs/PHASE_4_FINAL_COMPLETION_REPORT.md`, `submission/` | **PASS** |
