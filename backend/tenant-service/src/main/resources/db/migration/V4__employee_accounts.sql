-- Employees (branch managers and staff) sign in like anyone else, so each one gets a tenant_users row.
-- employee_id links it to the employee record that org-service keeps; this service never reads org-service's data.
ALTER TABLE tenant_users ADD COLUMN employee_id UUID;
CREATE UNIQUE INDEX uq_tenant_users_employee ON tenant_users (employee_id) WHERE employee_id IS NOT NULL;

-- One row per invitation link we have issued. Only a SHA-256 hash of the token is stored, so a leaked table
-- cannot be used to set anyone's password. A link works once.
CREATE TABLE user_invitations (
  id          UUID PRIMARY KEY,
  user_id     UUID        NOT NULL REFERENCES tenant_users (id) ON DELETE CASCADE,
  token_hash  VARCHAR(64) NOT NULL UNIQUE,
  created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
  expires_at  TIMESTAMPTZ NOT NULL,
  consumed_at TIMESTAMPTZ
);

CREATE INDEX idx_user_invitations_user ON user_invitations (user_id);
