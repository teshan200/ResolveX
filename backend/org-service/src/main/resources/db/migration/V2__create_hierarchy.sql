-- A company's hierarchy: its ordinary levels (1..n) and the designations (job titles) placed on them.
-- Branch Manager (n+1) and Tenant Admin (n+2) are always added on top and are not stored.

CREATE TABLE hierarchy_levels (
  id           UUID PRIMARY KEY,
  tenant_id    UUID         NOT NULL,
  level_number INTEGER      NOT NULL,
  name         VARCHAR(100) NOT NULL,
  CONSTRAINT ck_hierarchy_levels_number CHECK (level_number >= 1),
  CONSTRAINT uq_hierarchy_levels_tenant_number UNIQUE (tenant_id, level_number)
);

CREATE TABLE designations (
  id           UUID PRIMARY KEY,
  tenant_id    UUID         NOT NULL,
  name         VARCHAR(100) NOT NULL,
  -- The level this designation is placed on. Null means "unused" (defined, but not on any level).
  level_number INTEGER,
  -- Order inside its level, or inside the unused list.
  position     INTEGER      NOT NULL,
  created_at   TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX uq_designations_tenant_name ON designations (tenant_id, lower(name));
CREATE INDEX idx_designations_tenant ON designations (tenant_id);
