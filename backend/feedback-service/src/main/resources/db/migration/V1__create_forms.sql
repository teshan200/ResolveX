-- A feedback form and its versions. The form row is the thing the admin manages (active or inactive);
-- each version row holds a name and the question layout. A published version never changes: editing a live
-- form opens a new draft version, and publishing it retires the previous one.

CREATE TABLE forms (
  id         UUID PRIMARY KEY,
  tenant_id  UUID        NOT NULL,
  -- Whether customers may use the form. Inactive forms keep their versions but are not offered to anyone.
  status     VARCHAR(20) NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT ck_forms_status CHECK (status IN ('ACTIVE', 'INACTIVE'))
);

CREATE INDEX idx_forms_tenant ON forms (tenant_id);

CREATE TABLE form_versions (
  id           UUID PRIMARY KEY,
  form_id      UUID         NOT NULL REFERENCES forms (id) ON DELETE CASCADE,
  tenant_id    UUID         NOT NULL,
  number       INTEGER      NOT NULL,
  state        VARCHAR(20)  NOT NULL,
  name         VARCHAR(120) NOT NULL,
  -- The ordered questions: [{"id","type","text","required","aiHint","options":[...]}, ...]
  questions    JSONB        NOT NULL DEFAULT '[]'::jsonb,
  created_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
  updated_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
  published_at TIMESTAMPTZ,
  retired_at   TIMESTAMPTZ,
  CONSTRAINT ck_form_versions_number CHECK (number >= 1),
  CONSTRAINT ck_form_versions_state CHECK (state IN ('DRAFT', 'PUBLISHED', 'RETIRED')),
  CONSTRAINT ck_form_versions_questions_array CHECK (jsonb_typeof(questions) = 'array'),
  -- A draft was never published; published and retired versions were.
  CONSTRAINT ck_form_versions_published_at CHECK ((state = 'DRAFT') = (published_at IS NULL)),
  CONSTRAINT ck_form_versions_retired_at CHECK ((state = 'RETIRED') = (retired_at IS NOT NULL)),
  CONSTRAINT uq_form_versions_number UNIQUE (form_id, number)
);

-- At most one draft and at most one published (live) version per form.
CREATE UNIQUE INDEX uq_form_versions_one_draft ON form_versions (form_id) WHERE state = 'DRAFT';
CREATE UNIQUE INDEX uq_form_versions_one_published ON form_versions (form_id) WHERE state = 'PUBLISHED';
CREATE INDEX idx_form_versions_tenant ON form_versions (tenant_id);
