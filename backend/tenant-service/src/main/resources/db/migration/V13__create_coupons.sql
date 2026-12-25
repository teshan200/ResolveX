-- Discount codes made by super admins. A deleted coupon is hidden, not removed, so its history stays.
CREATE TABLE coupons (
  id            UUID PRIMARY KEY,
  code          VARCHAR(30)  NOT NULL,
  description   VARCHAR(200) NOT NULL,
  discount_type VARCHAR(10)  NOT NULL CONSTRAINT ck_coupons_type CHECK (discount_type IN ('PERCENT', 'FIXED')),
  discount_value INTEGER     NOT NULL CONSTRAINT ck_coupons_value CHECK (discount_value > 0),
  audience      VARCHAR(10)  NOT NULL CONSTRAINT ck_coupons_audience CHECK (audience IN ('NEW', 'EXISTING', 'ALL')),
  expires_on    DATE,
  max_tenants   INTEGER      CONSTRAINT ck_coupons_max CHECK (max_tenants > 0),
  paused        BOOLEAN      NOT NULL DEFAULT FALSE,
  created_at    TIMESTAMPTZ  NOT NULL,
  updated_at    TIMESTAMPTZ  NOT NULL,
  deleted_at    TIMESTAMPTZ
);
-- Two live coupons cannot share a code; a deleted coupon's code may be used again.
CREATE UNIQUE INDEX uq_coupons_code ON coupons (code) WHERE deleted_at IS NULL;

-- One company may use a coupon once.
CREATE TABLE coupon_redemptions (
  id              UUID PRIMARY KEY,
  coupon_id       UUID          NOT NULL REFERENCES coupons (id),
  tenant_id       UUID          NOT NULL REFERENCES tenants (id),
  admin_email     VARCHAR(255)  NOT NULL,
  plan_id         VARCHAR(20)   NOT NULL,
  tenant_kind     VARCHAR(10)   NOT NULL CONSTRAINT ck_coupon_redemptions_kind CHECK (tenant_kind IN ('NEW', 'EXISTING')),
  discount_amount NUMERIC(12,2) NOT NULL,
  invoice_ref     VARCHAR(100)  NOT NULL,
  used_at         TIMESTAMPTZ   NOT NULL,
  CONSTRAINT uq_coupon_redemptions_tenant UNIQUE (coupon_id, tenant_id)
);
