-- What triage decided about a submission, and who a complaint was given to. Both belong to feedback-service until
-- the ticket service exists. Names of designations are copied as text: the hierarchy belongs to org-service, and an
-- assignment must still read the same after the company changes it.

-- One row per submission. PENDING means it has not been classified yet, for example while ai-service is down.
CREATE TABLE submission_triage (
  submission_id   UUID PRIMARY KEY,
  tenant_id       UUID             NOT NULL,
  status          VARCHAR(10)      NOT NULL,
  sentiment       VARCHAR(10),
  -- The same names sla-service keeps its policies under. Empty for praise.
  priority        VARCHAR(10),
  -- How sure the model was, from 0 to 1. Empty when no model was asked.
  confidence      DOUBLE PRECISION,
  needs_review    BOOLEAN          NOT NULL DEFAULT false,
  attempts        INTEGER          NOT NULL DEFAULT 0,
  -- When a PENDING row should be tried again.
  next_attempt_at TIMESTAMPTZ,
  created_at      TIMESTAMPTZ      NOT NULL DEFAULT now(),
  triaged_at      TIMESTAMPTZ,
  CONSTRAINT ck_submission_triage_status CHECK (status IN ('PENDING', 'DONE')),
  CONSTRAINT ck_submission_triage_sentiment CHECK (sentiment IN ('PRAISE', 'COMPLAINT')),
  CONSTRAINT ck_submission_triage_priority CHECK (priority IN ('CRITICAL', 'HIGH', 'MEDIUM', 'NORMAL')),
  CONSTRAINT ck_submission_triage_confidence CHECK (confidence BETWEEN 0 AND 1),
  CONSTRAINT ck_submission_triage_done CHECK (status = 'PENDING' OR (sentiment IS NOT NULL AND triaged_at IS NOT NULL)),
  CONSTRAINT fk_submission_triage_submission FOREIGN KEY (submission_id, tenant_id)
    REFERENCES submissions (id, tenant_id) ON DELETE CASCADE
);

CREATE INDEX idx_submission_triage_tenant ON submission_triage (tenant_id);
CREATE INDEX idx_submission_triage_pending ON submission_triage (next_attempt_at) WHERE status = 'PENDING';

-- Only complaints get a row. assigned_level and assigned_at are what SLA timers will need to escalate later.
CREATE TABLE submission_assignments (
  submission_id          UUID PRIMARY KEY,
  tenant_id              UUID         NOT NULL,
  designation            VARCHAR(100) NOT NULL,
  assigned_level         INTEGER      NOT NULL,
  -- True when the level has nobody in it, for example a branch with no Branch Manager.
  unfilled               BOOLEAN      NOT NULL DEFAULT false,
  accused_designation    VARCHAR(100),
  against_branch_manager BOOLEAN      NOT NULL DEFAULT false,
  assigned_at            TIMESTAMPTZ  NOT NULL DEFAULT now(),
  CONSTRAINT ck_submission_assignments_level CHECK (assigned_level >= 1),
  CONSTRAINT fk_submission_assignments_triage FOREIGN KEY (submission_id)
    REFERENCES submission_triage (submission_id) ON DELETE CASCADE,
  CONSTRAINT fk_submission_assignments_submission FOREIGN KEY (submission_id, tenant_id)
    REFERENCES submissions (id, tenant_id) ON DELETE CASCADE
);

CREATE INDEX idx_submission_assignments_tenant ON submission_assignments (tenant_id, designation);
