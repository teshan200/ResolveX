ALTER TABLE tenant_users ADD COLUMN email_verified_at TIMESTAMPTZ;

-- One row per verification link we have sent. Only a SHA-256 hash of the token is stored, so a
-- leaked table cannot be used to verify anyone. A row is kept after use so that clicking the
-- same link twice stays harmless.
CREATE TABLE email_verifications (
  id          UUID PRIMARY KEY,
  user_id     UUID        NOT NULL REFERENCES tenant_users (id) ON DELETE CASCADE,
  token_hash  VARCHAR(64) NOT NULL UNIQUE,
  created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
  expires_at  TIMESTAMPTZ NOT NULL,
  consumed_at TIMESTAMPTZ
);

CREATE INDEX idx_email_verifications_user ON email_verifications (user_id);
