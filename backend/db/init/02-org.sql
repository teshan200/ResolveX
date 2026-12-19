-- Schema and database user for org-service (branches, employees, hierarchy).
-- Runs once, the first time the Docker volume is created. For an existing volume, run this file by hand:
--   docker exec -i resolvex-postgres psql -U resolvex -d resolvex < backend/db/init/02-org.sql

CREATE SCHEMA IF NOT EXISTS org;

DO $$
BEGIN
  IF NOT EXISTS (SELECT FROM pg_roles WHERE rolname = 'org_svc') THEN
    CREATE ROLE org_svc LOGIN PASSWORD 'org_dev';
  END IF;
END
$$;

GRANT USAGE, CREATE ON SCHEMA org TO org_svc;
ALTER ROLE org_svc SET search_path = org;
