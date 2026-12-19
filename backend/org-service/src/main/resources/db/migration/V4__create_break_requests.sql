-- Breaks asked for by staff. A request starts PENDING; the Branch Manager approves or rejects it, and ends an
-- approved break when the person is back in shift.

CREATE TABLE break_requests (
  id           UUID PRIMARY KEY,
  tenant_id    UUID        NOT NULL,
  employee_id  UUID        NOT NULL REFERENCES employees (id),
  status       VARCHAR(20) NOT NULL,
  requested_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  decided_at   TIMESTAMPTZ,
  -- The Branch Manager's employee id.
  decided_by   UUID REFERENCES employees (id),
  -- When the person is expected back, if the manager has set it.
  return_at    TIMESTAMPTZ,
  ended_at     TIMESTAMPTZ,
  CONSTRAINT ck_break_requests_status CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED', 'ENDED'))
);

-- A person has at most one break that is waiting or under way.
CREATE UNIQUE INDEX uq_break_requests_open ON break_requests (employee_id) WHERE status IN ('PENDING', 'APPROVED');
CREATE INDEX idx_break_requests_employee ON break_requests (tenant_id, employee_id, requested_at DESC);
