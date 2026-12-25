-- The coupon a checkout was started with. The order amount stays the full monthly price; the discount comes off
-- the first payment only.
ALTER TABLE payment_orders
  ADD COLUMN coupon_id       UUID REFERENCES coupons (id),
  ADD COLUMN discount_amount NUMERIC(12,2) NOT NULL DEFAULT 0,
  ADD COLUMN coupon_email    VARCHAR(255),
  ADD COLUMN tenant_kind     VARCHAR(10);
