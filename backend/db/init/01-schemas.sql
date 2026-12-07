-- One schema and one database user per service. Each service only touches its own schema.
-- Runs once, the first time the Docker volume is created. To re-run: docker compose down -v

CREATE SCHEMA IF NOT EXISTS tenant;

DO $$
BEGIN
  IF NOT EXISTS (SELECT FROM pg_roles WHERE rolname = 'tenant_svc') THEN
    CREATE ROLE tenant_svc LOGIN PASSWORD 'tenant_dev';
  END IF;
END
$$;

GRANT USAGE, CREATE ON SCHEMA tenant TO tenant_svc;
ALTER ROLE tenant_svc SET search_path = tenant;
