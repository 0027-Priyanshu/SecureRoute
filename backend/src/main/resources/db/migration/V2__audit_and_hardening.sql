ALTER TABLE users ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE orders ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE deliveries ADD COLUMN version BIGINT NOT NULL DEFAULT 0;

CREATE TABLE revoked_tokens (
    jti VARCHAR(64) PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id),
    expires_at TIMESTAMPTZ NOT NULL,
    revoked_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_revoked_tokens_expires_at ON revoked_tokens(expires_at);

CREATE TABLE audit_events (
    sequence_number BIGSERIAL UNIQUE NOT NULL,
    event_id UUID PRIMARY KEY,
    actor_id UUID NOT NULL,
    actor_role VARCHAR(40) NOT NULL,
    event_timestamp TIMESTAMPTZ NOT NULL,
    entity_type VARCHAR(60) NOT NULL,
    entity_id VARCHAR(64) NOT NULL,
    action VARCHAR(80) NOT NULL,
    previous_value JSONB,
    new_value JSONB,
    correlation_id VARCHAR(64),
    prev_hash VARCHAR(64) NOT NULL,
    event_hash VARCHAR(64) NOT NULL
);

CREATE INDEX idx_audit_events_entity ON audit_events(entity_type, entity_id);
CREATE INDEX idx_audit_events_actor ON audit_events(actor_id);
CREATE INDEX idx_audit_events_timestamp ON audit_events(event_timestamp DESC);

CREATE OR REPLACE FUNCTION prevent_audit_events_mutation()
RETURNS trigger AS $$
BEGIN
    RAISE EXCEPTION 'audit_events is append-only; UPDATE and DELETE are prohibited';
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_audit_events_immutable
BEFORE UPDATE OR DELETE ON audit_events
FOR EACH ROW EXECUTE FUNCTION prevent_audit_events_mutation();
