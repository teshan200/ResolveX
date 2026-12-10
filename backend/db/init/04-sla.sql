-- Schema and database user for sla-service (SLA policies; timers and escalation come later).
-- Runs once, the first time the Docker volume is created. For an existing volume, run this file by hand:
--   docker exec -i resolvex-postgres psql -U resolvex -d resolvex < backend/db/init/04-sla.sql

CREATE SCHEMA IF NOT EXISTS sla;

DO $$
BEGIN
  IF NOT EXISTS (SELECT FROM pg_roles WHERE rolname = 'sla_svc') THEN
    CREATE ROLE sla_svc LOGIN PASSWORD 'sla_dev';
  END IF;
END
$$;

GRANT USAGE, CREATE ON SCHEMA sla TO sla_svc;
ALTER ROLE sla_svc SET search_path = sla;
