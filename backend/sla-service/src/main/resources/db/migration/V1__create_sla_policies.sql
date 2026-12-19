-- One row per company and complaint priority. A company gets the default rows the first time its
-- policies are read, and they stay until its tenant administrator changes them.
CREATE TABLE sla_policies (
    tenant_id           UUID         NOT NULL,
    priority            VARCHAR(16)  NOT NULL,
    acknowledge_minutes INTEGER      NOT NULL,
    resolve_minutes     INTEGER      NOT NULL,
    warn_at_percent     INTEGER      NOT NULL,
    updated_at          TIMESTAMPTZ  NOT NULL DEFAULT now(),
    -- Asgardeo subject of the last editor; null while the row still holds the default.
    updated_by          VARCHAR(255),
    PRIMARY KEY (tenant_id, priority),
    CONSTRAINT sla_policies_priority CHECK (priority IN ('CRITICAL', 'HIGH', 'MEDIUM', 'NORMAL')),
    -- 43200 minutes is 30 days.
    CONSTRAINT sla_policies_acknowledge CHECK (acknowledge_minutes BETWEEN 1 AND 43200),
    CONSTRAINT sla_policies_resolve CHECK (resolve_minutes BETWEEN 1 AND 43200),
    CONSTRAINT sla_policies_order CHECK (resolve_minutes > acknowledge_minutes),
    CONSTRAINT sla_policies_warn_at CHECK (warn_at_percent BETWEEN 50 AND 95)
);
