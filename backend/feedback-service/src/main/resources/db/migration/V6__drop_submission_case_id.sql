-- A submission has one identifier for the customer and for staff: its tracking code. The separate case id was for a
-- ticket service to fill in; nothing ever did. A ticket service can refer to the submission's id or tracking code.
ALTER TABLE submissions DROP COLUMN case_id;
