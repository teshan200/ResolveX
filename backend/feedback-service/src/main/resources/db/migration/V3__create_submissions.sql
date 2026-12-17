-- What a customer sends when they submit a feedback form: the submission itself, one row per answer, and one row per
-- uploaded photo. The photo bytes are NOT stored here; only where they are kept (storage_key) and what they are.
--
-- Data isolation, as in the QR code tables:
--  * Every row has tenant_id and every query in the service filters by it.
--  * A submission can only point at a QR code and a form version of the SAME company (composite foreign keys).
--  * branch_id is a plain value (branches belong to org-service). It is copied from the QR code when the customer
--    submits, so reports need no call to org-service.
--  * case_id is a plain value too: the ticket service (not built yet) owns cases and fills it in later.

-- Makes (id, tenant_id) a valid target for the composite foreign key below.
ALTER TABLE form_versions ADD CONSTRAINT uq_form_versions_id_tenant UNIQUE (id, tenant_id);

CREATE TABLE submissions (
  id              UUID PRIMARY KEY,
  tenant_id       UUID         NOT NULL,
  qr_code_id      UUID         NOT NULL,
  -- The exact version the customer saw, so the answers always match the questions.
  form_version_id UUID         NOT NULL,
  branch_id       UUID         NOT NULL,
  -- What the customer keeps to follow the case, for example RX-7K4M9Q2X. Random, never a running number, so another
  -- customer's code cannot be guessed. The alphabet has no 0, O, 1 or I. Unique across all companies because the
  -- customer looks it up without signing in.
  tracking_code   VARCHAR(20)  NOT NULL,
  -- Sent by the browser with the submission. A retried request with the same key returns the same submission.
  idempotency_key VARCHAR(100) NOT NULL,
  -- Filled in by the ticket service when it creates the case.
  case_id         UUID,
  submitted_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
  CONSTRAINT uq_submissions_tracking_code UNIQUE (tracking_code),
  CONSTRAINT uq_submissions_id_tenant UNIQUE (id, tenant_id),
  CONSTRAINT uq_submissions_idempotency UNIQUE (qr_code_id, idempotency_key),
  CONSTRAINT ck_submissions_tracking_code CHECK (tracking_code ~ '^RX-[A-HJ-NP-Z2-9]{8}$'),
  CONSTRAINT fk_submissions_qr_code FOREIGN KEY (qr_code_id, tenant_id) REFERENCES qr_codes (id, tenant_id),
  CONSTRAINT fk_submissions_version FOREIGN KEY (form_version_id, tenant_id) REFERENCES form_versions (id, tenant_id)
);

CREATE INDEX idx_submissions_tenant ON submissions (tenant_id, submitted_at DESC);
CREATE INDEX idx_submissions_qr_code ON submissions (qr_code_id, submitted_at DESC);
CREATE INDEX idx_submissions_branch ON submissions (tenant_id, branch_id, submitted_at DESC);

-- One row per answered question. The value is JSON because its shape depends on the question type: a number for a
-- rating, text for a text answer, a list for tiles, an object for contact details.
CREATE TABLE submission_answers (
  id            UUID PRIMARY KEY,
  submission_id UUID         NOT NULL,
  tenant_id     UUID         NOT NULL,
  question_id   VARCHAR(100) NOT NULL,
  question_type VARCHAR(30)  NOT NULL,
  value         JSONB        NOT NULL,
  CONSTRAINT uq_submission_answers_question UNIQUE (submission_id, question_id),
  CONSTRAINT fk_submission_answers_submission FOREIGN KEY (submission_id, tenant_id)
    REFERENCES submissions (id, tenant_id) ON DELETE CASCADE
);

CREATE INDEX idx_submission_answers_tenant ON submission_answers (tenant_id);

-- One row per uploaded photo. storage_key is the path in the file storage (the bucket stays private).
CREATE TABLE submission_files (
  id            UUID PRIMARY KEY,
  submission_id UUID         NOT NULL,
  tenant_id     UUID         NOT NULL,
  question_id   VARCHAR(100) NOT NULL,
  storage_key   VARCHAR(500) NOT NULL,
  content_type  VARCHAR(100) NOT NULL,
  size_bytes    BIGINT       NOT NULL,
  created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
  CONSTRAINT uq_submission_files_key UNIQUE (storage_key),
  CONSTRAINT ck_submission_files_size CHECK (size_bytes > 0),
  CONSTRAINT fk_submission_files_submission FOREIGN KEY (submission_id, tenant_id)
    REFERENCES submissions (id, tenant_id) ON DELETE CASCADE
);

CREATE INDEX idx_submission_files_submission ON submission_files (submission_id);
CREATE INDEX idx_submission_files_tenant ON submission_files (tenant_id);
