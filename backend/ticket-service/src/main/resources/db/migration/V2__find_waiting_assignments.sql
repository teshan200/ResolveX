-- When to look again for someone who can take the ticket. Empty once an employee has it, and for a complaint about
-- the Branch Manager: that one is for the Tenant Admin, who is not an employee.
ALTER TABLE ticket_assignments ADD COLUMN next_try_at TIMESTAMPTZ;
ALTER TABLE ticket_assignments ADD CONSTRAINT ck_ticket_assignments_next_try
  CHECK (next_try_at IS NULL OR (employee_id IS NULL AND ended_at IS NULL));

CREATE INDEX idx_ticket_assignments_waiting ON ticket_assignments (next_try_at) WHERE next_try_at IS NOT NULL;

-- How busy an employee is and when they were last given a ticket, past ones included.
CREATE INDEX idx_ticket_assignments_workload ON ticket_assignments (tenant_id, employee_id, assigned_at);
