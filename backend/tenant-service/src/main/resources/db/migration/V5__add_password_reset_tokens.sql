-- One row per password reset link. Only a SHA-256 hash of the token is stored; a link works once.
CREATE TABLE password_reset_tokens (
  id          UUID PRIMARY KEY,
  user_id     UUID        NOT NULL REFERENCES tenant_users (id) ON DELETE CASCADE,
  token_hash  VARCHAR(64) NOT NULL UNIQUE,
  created_at  TIMESTAMPTZ NOT NULL,
  expires_at  TIMESTAMPTZ NOT NULL,
  consumed_at TIMESTAMPTZ
);

CREATE INDEX idx_password_reset_tokens_user ON password_reset_tokens (user_id);
