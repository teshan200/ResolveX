-- Schema and database user for ticket-service (tickets, who has them and their history).
-- Runs once, the first time the Docker volume is created. For an existing volume, run this file by hand:
--   docker exec -i resolvex-postgres psql -U resolvex -d resolvex < backend/db/init/05-ticket.sql

CREATE SCHEMA IF NOT EXISTS ticket;

DO $$
BEGIN
  IF NOT EXISTS (SELECT FROM pg_roles WHERE rolname = 'ticket_svc') THEN
    CREATE ROLE ticket_svc LOGIN PASSWORD 'ticket_dev';
  END IF;
END
$$;

GRANT USAGE, CREATE ON SCHEMA ticket TO ticket_svc;
ALTER ROLE ticket_svc SET search_path = ticket;
