-- Dates on which a company is closed, apart from its weekly schedule (for example a Poya day).
CREATE TABLE closure_dates (
  id         UUID PRIMARY KEY,
  tenant_id  UUID         NOT NULL REFERENCES tenants (id),
  closed_on  DATE         NOT NULL,
  all_day    BOOLEAN      NOT NULL,
  remarks    VARCHAR(200) NOT NULL,
  created_at TIMESTAMPTZ  NOT NULL,
  updated_at TIMESTAMPTZ  NOT NULL,
  -- One entry per date; several closed periods belong to the same entry.
  CONSTRAINT uq_closure_dates_tenant_day UNIQUE (tenant_id, closed_on)
);

-- The closed hours of a date that is not closed all day.
CREATE TABLE closure_periods (
  closure_id UUID NOT NULL REFERENCES closure_dates (id) ON DELETE CASCADE,
  starts_at  TIME NOT NULL,
  ends_at    TIME NOT NULL,
  PRIMARY KEY (closure_id, starts_at),
  CONSTRAINT ck_closure_periods_order CHECK (ends_at > starts_at)
);
