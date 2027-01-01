-- When ticket-service made the ticket of a complaint. Empty while it has none yet. The ticket has the same tracking
-- code as the submission, so no other id is kept.
ALTER TABLE submission_assignments ADD COLUMN ticket_created_at TIMESTAMPTZ;
