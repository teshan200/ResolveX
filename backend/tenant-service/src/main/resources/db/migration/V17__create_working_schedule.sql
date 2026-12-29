-- A company's weekly opening hours, one row per weekday (1 = Monday). Single dates that differ are closure_dates.
CREATE TABLE working_days (
  tenant_id   UUID        NOT NULL REFERENCES tenants (id),
  day_of_week SMALLINT    NOT NULL,
  holiday     BOOLEAN     NOT NULL,
  -- Kept on a holiday too, so turning the day back on restores them.
  opens_at    TIME        NOT NULL,
  closes_at   TIME        NOT NULL,
  updated_at  TIMESTAMPTZ NOT NULL,
  PRIMARY KEY (tenant_id, day_of_week),
  CONSTRAINT ck_working_days_day CHECK (day_of_week BETWEEN 1 AND 7)
);
