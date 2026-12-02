CREATE TABLE branches (
  id                  UUID PRIMARY KEY,
  tenant_id           UUID         NOT NULL,
  name                VARCHAR(200) NOT NULL,
  address             VARCHAR(300) NOT NULL,
  phone               VARCHAR(30)  NOT NULL,
  email               VARCHAR(255) NOT NULL,
  status              VARCHAR(20)  NOT NULL,
  -- The branch manager is an employee of this service. The column is a plain id for now; the employees
  -- table and its foreign key arrive with the Employees step. Null means "Unassigned".
  manager_employee_id UUID,
  manager_since       TIMESTAMPTZ,
  created_at          TIMESTAMPTZ  NOT NULL DEFAULT now(),
  updated_at          TIMESTAMPTZ  NOT NULL DEFAULT now(),
  CONSTRAINT ck_branches_status CHECK (status IN ('ACTIVE', 'INACTIVE'))
);

-- A tenant cannot have two branches with the same name, whatever the letter case.
CREATE UNIQUE INDEX uq_branches_tenant_name ON branches (tenant_id, lower(name));
CREATE INDEX idx_branches_tenant ON branches (tenant_id);
