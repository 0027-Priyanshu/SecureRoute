ALTER TABLE deliveries ADD COLUMN IF NOT EXISTS picked_up_at TIMESTAMPTZ;
ALTER TABLE deliveries ADD COLUMN IF NOT EXISTS in_transit_at TIMESTAMPTZ;

CREATE INDEX IF NOT EXISTS idx_orders_customer_created ON orders(customer_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_orders_created_desc ON orders(created_at DESC);
CREATE INDEX IF NOT EXISTS idx_deliveries_agent_created ON deliveries(assigned_agent_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_deliveries_created_desc ON deliveries(created_at DESC);
CREATE INDEX IF NOT EXISTS idx_users_role_active ON users(role, active);
CREATE INDEX IF NOT EXISTS idx_audit_events_action ON audit_events(action);
