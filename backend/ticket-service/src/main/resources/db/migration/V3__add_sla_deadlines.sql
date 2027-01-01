-- The deadlines of an assignment, from the company's SLA policy at the moment it was made. A later change of the
-- policy does not move them. Empty while nobody has the ticket, and until sla-service has answered.
ALTER TABLE ticket_assignments ADD COLUMN claim_due_at TIMESTAMPTZ;
ALTER TABLE ticket_assignments ADD COLUMN resolve_due_at TIMESTAMPTZ;
-- How much of the time may pass before the app shows a warning.
ALTER TABLE ticket_assignments ADD COLUMN warn_at_percent INTEGER;
ALTER TABLE ticket_assignments ADD CONSTRAINT ck_ticket_assignments_deadlines CHECK (
  (claim_due_at IS NULL AND resolve_due_at IS NULL AND warn_at_percent IS NULL)
  OR (claim_due_at IS NOT NULL AND resolve_due_at IS NOT NULL AND warn_at_percent IS NOT NULL
    AND employee_id IS NOT NULL));

CREATE INDEX idx_ticket_assignments_no_deadlines ON ticket_assignments (assigned_at)
  WHERE employee_id IS NOT NULL AND ended_at IS NULL AND claim_due_at IS NULL;

-- What the SLA workflow still has to be told. A row is written together with the change it is about and removed
-- once the workflow has it, so nothing is lost while the workflow is down.
CREATE TABLE sla_events (
  id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  tracking_code VARCHAR(20) NOT NULL,
  tenant_id     UUID        NOT NULL,
  assignment_id UUID        NOT NULL REFERENCES ticket_assignments (id) ON DELETE CASCADE,
  kind          VARCHAR(10) NOT NULL,
  attempts      INTEGER     NOT NULL DEFAULT 0,
  next_try_at   TIMESTAMPTZ NOT NULL,
  CONSTRAINT ck_sla_events_kind CHECK (kind IN ('ASSIGNED', 'CLAIMED', 'ENDED')),
  CONSTRAINT fk_sla_events_ticket FOREIGN KEY (tracking_code, tenant_id)
    REFERENCES tickets (tracking_code, tenant_id) ON DELETE CASCADE
);

CREATE INDEX idx_sla_events_ticket ON sla_events (tracking_code, id);
CREATE INDEX idx_sla_events_due ON sla_events (next_try_at);
