-- The people who work for a company. A branch manager is an employee with is_branch_manager set and no designation:
-- the Branch Manager level sits above the ordinary levels and is not a designation.

CREATE TABLE employees (
  id                UUID PRIMARY KEY,
  tenant_id         UUID         NOT NULL,
  branch_id         UUID         NOT NULL REFERENCES branches (id),
  full_name         VARCHAR(200) NOT NULL,
  email             VARCHAR(255) NOT NULL,
  designation_id    UUID REFERENCES designations (id),
  is_branch_manager BOOLEAN      NOT NULL DEFAULT FALSE,
  status            VARCHAR(20)  NOT NULL,
  last_active_at    TIMESTAMPTZ,
  -- Removing an employee keeps the row (their history stays), so that tickets can still show who they were.
  removed_at        TIMESTAMPTZ,
  created_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),
  updated_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),
  CONSTRAINT ck_employees_status CHECK (status IN ('ACTIVE', 'INACTIVE')),
  CONSTRAINT ck_employees_manager_has_no_designation CHECK (NOT is_branch_manager OR designation_id IS NULL)
);

-- One email per company among the people who still work there.
CREATE UNIQUE INDEX uq_employees_tenant_email ON employees (tenant_id, lower(email)) WHERE removed_at IS NULL;
-- One Branch Manager per branch.
CREATE UNIQUE INDEX uq_employees_branch_manager ON employees (branch_id) WHERE is_branch_manager AND removed_at IS NULL;
CREATE INDEX idx_employees_tenant ON employees (tenant_id);
CREATE INDEX idx_employees_branch ON employees (branch_id);

ALTER TABLE branches ADD CONSTRAINT fk_branches_manager FOREIGN KEY (manager_employee_id) REFERENCES employees (id);
