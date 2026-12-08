-- Schema and database user for feedback-service (feedback forms, versions, QR codes).
-- Runs once, the first time the Docker volume is created. For an existing volume, run this file by hand:
--   docker exec -i resolvex-postgres psql -U resolvex -d resolvex < backend/db/init/03-feedback.sql

CREATE SCHEMA IF NOT EXISTS feedback;

DO $$
BEGIN
  IF NOT EXISTS (SELECT FROM pg_roles WHERE rolname = 'feedback_svc') THEN
    CREATE ROLE feedback_svc LOGIN PASSWORD 'feedback_dev';
  END IF;
END
$$;

GRANT USAGE, CREATE ON SCHEMA feedback TO feedback_svc;
ALTER ROLE feedback_svc SET search_path = feedback;
