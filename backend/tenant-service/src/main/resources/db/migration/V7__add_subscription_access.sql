-- When a payment first failed (the 7-day grace period starts there), and whether the trial reminder went out.
ALTER TABLE subscriptions ADD COLUMN past_due_since TIMESTAMPTZ;
ALTER TABLE subscriptions ADD COLUMN trial_reminder_sent_at TIMESTAMPTZ;
