-- When each person last used ResolveX, for the super admin's "last activity".
ALTER TABLE tenant_users ADD COLUMN last_seen_at TIMESTAMPTZ;
