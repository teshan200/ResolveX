-- Coupons apply at checkout only, so there is no choice of who may use one.
ALTER TABLE coupons DROP COLUMN audience;
