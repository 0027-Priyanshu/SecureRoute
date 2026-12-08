-- SecureRoute PostgreSQL Least-Privilege Runtime Role Setup
-- Execute as the schema owner / PostgreSQL administrator AFTER Flyway V1 & V2 migrations.
-- Usage:
--   psql "$MIGRATOR_DB_URL" -v app_password='STRONG_RUNTIME_PASSWORD' -f infra/db/init-least-privilege-role.sql

\if :{?app_password}
\else
\echo 'ERROR: Pass -v app_password=<strong-password> to initialize secureroute_app safely.'
\quit 1
\endif

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'secureroute_app') THEN
        CREATE ROLE secureroute_app WITH
            LOGIN
            NOSUPERUSER
            NOCREATEDB
            NOCREATEROLE
            NOINHERIT
            NOREPLICATION
            NOBYPASSRLS;
    END IF;
END
$$;

ALTER ROLE secureroute_app WITH PASSWORD :'app_password';

-- Lock down default public privileges so non-owners cannot create objects or tamper with schema
REVOKE ALL ON SCHEMA public FROM PUBLIC;
REVOKE ALL ON ALL TABLES IN SCHEMA public FROM PUBLIC;
REVOKE ALL ON ALL SEQUENCES IN SCHEMA public FROM PUBLIC;

GRANT USAGE ON SCHEMA public TO secureroute_app;

-- Operational tables: standard CRUD for runtime service
GRANT SELECT, INSERT, UPDATE, DELETE ON TABLE
    users,
    orders,
    deliveries,
    revoked_tokens
TO secureroute_app;

-- Flyway metadata: read-only inspection (application does not alter schema under runtime role if migrated separately)
GRANT SELECT ON TABLE flyway_schema_history TO secureroute_app;

-- Tamper-evident audit ledger: strictly APPEND-ONLY (SELECT + INSERT only)
REVOKE ALL ON TABLE audit_events FROM secureroute_app;
GRANT SELECT, INSERT ON TABLE audit_events TO secureroute_app;
GRANT USAGE, SELECT ON SEQUENCE audit_events_sequence_number_seq TO secureroute_app;
