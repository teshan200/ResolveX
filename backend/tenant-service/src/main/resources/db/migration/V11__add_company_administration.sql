-- A company removed by a super admin is kept, so its email cannot register again.
ALTER TABLE tenants DROP CONSTRAINT ck_tenants_status;
ALTER TABLE tenants ADD CONSTRAINT ck_tenants_status CHECK (status IN ('PENDING', 'ACTIVE', 'SUSPENDED', 'DELETED'));

-- Extra days a super admin gave on top of the normal grace period after a failed payment.
ALTER TABLE subscriptions ADD COLUMN grace_extra_days INTEGER NOT NULL DEFAULT 0
  CONSTRAINT ck_subscriptions_grace_extra_days CHECK (grace_extra_days BETWEEN 0 AND 30);

-- What super admins did to companies, and why.
CREATE TABLE platform_audit_log (
  id               UUID PRIMARY KEY,
  actor_user_email VARCHAR(255) NOT NULL,
  action           VARCHAR(40)  NOT NULL,
  target_tenant_id UUID         NOT NULL REFERENCES tenants (id),
  reason           VARCHAR(500) NOT NULL,
  details          VARCHAR(500),
  created_at       TIMESTAMPTZ  NOT NULL
);
CREATE INDEX idx_platform_audit_log_created ON platform_audit_log (created_at DESC);
