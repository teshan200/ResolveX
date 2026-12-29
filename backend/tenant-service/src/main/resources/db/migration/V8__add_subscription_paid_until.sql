-- The end of the month already paid for: a cancelled company keeps access until then.
ALTER TABLE subscriptions ADD COLUMN paid_until TIMESTAMPTZ;
UPDATE subscriptions SET paid_until = updated_at + INTERVAL '1 month' WHERE status = 'ACTIVE';
