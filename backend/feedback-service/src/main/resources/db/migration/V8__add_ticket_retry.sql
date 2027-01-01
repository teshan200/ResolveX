-- When to try again to make the ticket of a complaint, for example after ticket-service was down. Every complaint has
-- either its ticket or a next try, so none can be forgotten.
ALTER TABLE submission_assignments ADD COLUMN ticket_attempts INTEGER NOT NULL DEFAULT 0;
ALTER TABLE submission_assignments ADD COLUMN ticket_next_attempt_at TIMESTAMPTZ;

-- Complaints from before there were tickets get one as well.
UPDATE submission_assignments SET ticket_next_attempt_at = now() WHERE ticket_created_at IS NULL;

ALTER TABLE submission_assignments ADD CONSTRAINT ck_submission_assignments_ticket
  CHECK ((ticket_created_at IS NULL) = (ticket_next_attempt_at IS NOT NULL));

CREATE INDEX idx_submission_assignments_no_ticket ON submission_assignments (ticket_next_attempt_at)
  WHERE ticket_created_at IS NULL;
