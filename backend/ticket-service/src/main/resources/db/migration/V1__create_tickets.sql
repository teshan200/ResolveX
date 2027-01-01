-- A complaint as a ticket, who has had it, and what happened to it.
--
--  * The tracking code feedback-service gave the customer is the ticket's only identifier. Assignments, history and
--    the SLA timers all use it; there is no separate case or ticket number.
--  * Every row has tenant_id, and the composite foreign keys refuse a row that mixes companies.
--  * Branches, employees and designations belong to org-service. Their names are copied as text, so a ticket still
--    reads the same after someone leaves or the company changes its hierarchy.

CREATE TABLE tickets (
  tracking_code          VARCHAR(20)  PRIMARY KEY,
  tenant_id              UUID         NOT NULL,
  branch_id              UUID         NOT NULL,
  branch_name            VARCHAR(120) NOT NULL,
  -- Where in the branch the QR code is, for example "Table 7".
  service_point          VARCHAR(120),
  -- What the customer answered. Never their contact details.
  description            TEXT         NOT NULL,
  priority               VARCHAR(10)  NOT NULL,
  status                 VARCHAR(15)  NOT NULL,
  -- What triage found out about the complaint.
  accused_designation    VARCHAR(100),
  against_branch_manager BOOLEAN      NOT NULL DEFAULT false,
  needs_review           BOOLEAN      NOT NULL DEFAULT false,
  confidence             DOUBLE PRECISION,
  submitted_at           TIMESTAMPTZ  NOT NULL,
  created_at             TIMESTAMPTZ  NOT NULL DEFAULT now(),
  resolved_at            TIMESTAMPTZ,
  -- Raised with every change, so a claim and an escalation at the same moment cannot both win.
  version                BIGINT       NOT NULL DEFAULT 0,
  CONSTRAINT uq_tickets_code_tenant UNIQUE (tracking_code, tenant_id),
  CONSTRAINT ck_tickets_tracking_code CHECK (tracking_code ~ '^RX-[A-HJ-NP-Z2-9]{8}$'),
  -- The same names sla-service keeps its policies under.
  CONSTRAINT ck_tickets_priority CHECK (priority IN ('CRITICAL', 'HIGH', 'MEDIUM', 'NORMAL')),
  CONSTRAINT ck_tickets_status CHECK (status IN ('ASSIGNED', 'CLAIMED', 'IN_PROGRESS', 'RESOLVED')),
  CONSTRAINT ck_tickets_confidence CHECK (confidence BETWEEN 0 AND 1),
  CONSTRAINT ck_tickets_resolved CHECK ((status = 'RESOLVED') = (resolved_at IS NOT NULL))
);

CREATE INDEX idx_tickets_branch ON tickets (tenant_id, branch_id, created_at DESC);

-- One row each time a ticket is given to someone. An escalation ends the current row and adds the next one.
CREATE TABLE ticket_assignments (
  id            UUID PRIMARY KEY,
  tracking_code VARCHAR(20)  NOT NULL,
  tenant_id     UUID         NOT NULL,
  designation   VARCHAR(100) NOT NULL,
  level         INTEGER      NOT NULL,
  -- Both empty while nobody who holds the designation can take it, for example in a branch without a manager.
  employee_id   UUID,
  employee_name VARCHAR(200),
  assigned_at   TIMESTAMPTZ  NOT NULL,
  claimed_at    TIMESTAMPTZ,
  ended_at      TIMESTAMPTZ,
  end_reason    VARCHAR(15),
  CONSTRAINT ck_ticket_assignments_level CHECK (level >= 1),
  CONSTRAINT ck_ticket_assignments_employee CHECK ((employee_id IS NULL) = (employee_name IS NULL)),
  CONSTRAINT ck_ticket_assignments_claimed CHECK (claimed_at IS NULL OR employee_id IS NOT NULL),
  CONSTRAINT ck_ticket_assignments_end_reason CHECK (end_reason IN ('ESCALATED', 'RESOLVED')),
  CONSTRAINT ck_ticket_assignments_ended CHECK ((ended_at IS NULL) = (end_reason IS NULL)),
  CONSTRAINT fk_ticket_assignments_ticket FOREIGN KEY (tracking_code, tenant_id)
    REFERENCES tickets (tracking_code, tenant_id) ON DELETE CASCADE
);

-- A ticket is with one person at a time.
CREATE UNIQUE INDEX uq_ticket_assignments_open ON ticket_assignments (tracking_code) WHERE ended_at IS NULL;
CREATE INDEX idx_ticket_assignments_ticket ON ticket_assignments (tracking_code, assigned_at);
-- An employee's own tickets, and how many they have open.
CREATE INDEX idx_ticket_assignments_employee ON ticket_assignments (tenant_id, employee_id) WHERE ended_at IS NULL;

-- The history staff see. Rows are only ever added.
CREATE TABLE ticket_events (
  id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  tracking_code VARCHAR(20)  NOT NULL,
  tenant_id     UUID         NOT NULL,
  kind          VARCHAR(15)  NOT NULL,
  -- The employee who did it. Both empty when the system did, for example when a deadline passed.
  actor_id      UUID,
  actor_name    VARCHAR(200),
  note          VARCHAR(1000),
  happened_at   TIMESTAMPTZ  NOT NULL,
  CONSTRAINT ck_ticket_events_kind CHECK (kind IN ('CREATED', 'ASSIGNED', 'CLAIMED', 'PROGRESS', 'ESCALATED', 'RESOLVED')),
  CONSTRAINT ck_ticket_events_actor CHECK ((actor_id IS NULL) = (actor_name IS NULL)),
  CONSTRAINT fk_ticket_events_ticket FOREIGN KEY (tracking_code, tenant_id)
    REFERENCES tickets (tracking_code, tenant_id) ON DELETE CASCADE
);

CREATE INDEX idx_ticket_events_ticket ON ticket_events (tracking_code, id);
