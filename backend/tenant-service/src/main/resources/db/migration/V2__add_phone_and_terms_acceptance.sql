ALTER TABLE tenants ADD COLUMN terms_accepted_at TIMESTAMPTZ;

ALTER TABLE tenant_users ADD COLUMN phone VARCHAR(20);
