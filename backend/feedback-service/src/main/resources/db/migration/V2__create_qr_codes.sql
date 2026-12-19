-- QR codes that open a feedback form. A branch manager generates one for their branch; the tenant admin reviews,
-- previews and enables or disables them. Customers scan the code, which holds a link with an unguessable public code.
--
-- Data isolation:
--  * Every row has tenant_id and every query in the service filters by it.
--  * A QR code can only point at a form of the SAME company: the foreign key to forms includes tenant_id.
--  * branch_id is a plain value. Branches belong to org-service, so there is no foreign key and no cross-schema
--    query. branch_name is a copy taken when the code is generated, so lists need no call to org-service.

-- Makes (id, tenant_id) a valid target for the composite foreign key below.
ALTER TABLE forms ADD CONSTRAINT uq_forms_id_tenant UNIQUE (id, tenant_id);

CREATE TABLE qr_codes (
  id                 UUID PRIMARY KEY,
  tenant_id          UUID         NOT NULL,
  -- The readable id shown to people, for example QR-COL-0001. Unique inside the company.
  display_id         VARCHAR(20)  NOT NULL,
  name               VARCHAR(120) NOT NULL,
  form_id            UUID         NOT NULL,
  -- The branch (owned by org-service) the code was generated for.
  branch_id          UUID         NOT NULL,
  branch_name        VARCHAR(120) NOT NULL,
  -- The unguessable part of the link a customer opens. Unique across all companies.
  public_code        VARCHAR(40)  NOT NULL,
  -- A disabled code is never deleted; customers who scan it see an "inactive code" page.
  enabled            BOOLEAN      NOT NULL DEFAULT TRUE,
  created_by_subject VARCHAR(200) NOT NULL,
  created_by_name    VARCHAR(200) NOT NULL,
  created_by_role    VARCHAR(30)  NOT NULL,
  created_at         TIMESTAMPTZ  NOT NULL DEFAULT now(),
  updated_at         TIMESTAMPTZ  NOT NULL DEFAULT now(),
  CONSTRAINT uq_qr_codes_display_id UNIQUE (tenant_id, display_id),
  CONSTRAINT uq_qr_codes_public_code UNIQUE (public_code),
  CONSTRAINT uq_qr_codes_id_tenant UNIQUE (id, tenant_id),
  CONSTRAINT fk_qr_codes_form FOREIGN KEY (form_id, tenant_id) REFERENCES forms (id, tenant_id)
);

-- Two codes of one branch cannot share a name (ignoring upper and lower case).
CREATE UNIQUE INDEX uq_qr_codes_branch_name ON qr_codes (tenant_id, branch_id, lower(name));
CREATE INDEX idx_qr_codes_tenant ON qr_codes (tenant_id, created_at DESC);
CREATE INDEX idx_qr_codes_form ON qr_codes (form_id);

-- One row per time a customer opened a QR code. Used for the "scans in the last 30 days" figure.
CREATE TABLE qr_scans (
  id         UUID PRIMARY KEY,
  qr_code_id UUID        NOT NULL,
  tenant_id  UUID        NOT NULL,
  scanned_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT fk_qr_scans_code FOREIGN KEY (qr_code_id, tenant_id) REFERENCES qr_codes (id, tenant_id) ON DELETE CASCADE
);

CREATE INDEX idx_qr_scans_code ON qr_scans (qr_code_id, scanned_at);
CREATE INDEX idx_qr_scans_tenant ON qr_scans (tenant_id);
