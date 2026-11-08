CREATE TABLE tenants (
  id           UUID PRIMARY KEY,
  company_name VARCHAR(200) NOT NULL,
  status       VARCHAR(20)  NOT NULL,
  created_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
  CONSTRAINT ck_tenants_status CHECK (status IN ('PENDING', 'ACTIVE', 'SUSPENDED'))
);

CREATE TABLE tenant_users (
  id           UUID PRIMARY KEY,
  asgardeo_sub VARCHAR(100) NOT NULL UNIQUE,
  tenant_id    UUID         NOT NULL REFERENCES tenants (id),
  email        VARCHAR(255) NOT NULL,
  full_name    VARCHAR(200) NOT NULL,
  role         VARCHAR(30)  NOT NULL,
  status       VARCHAR(20)  NOT NULL,
  created_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
  CONSTRAINT ck_tenant_users_role CHECK (role IN ('SUPER_ADMIN', 'TENANT_ADMIN', 'BRANCH_MANAGER', 'STAFF')),
  CONSTRAINT ck_tenant_users_status CHECK (status IN ('ACTIVE', 'DISABLED'))
);

CREATE UNIQUE INDEX uq_tenant_users_email ON tenant_users (lower(email));
CREATE INDEX idx_tenant_users_tenant ON tenant_users (tenant_id);
