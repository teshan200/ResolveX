-- What the billing page shows about the card. PayHere sends it masked; only the last four digits are kept.
ALTER TABLE payments ADD COLUMN card_method VARCHAR(20);
ALTER TABLE payments ADD COLUMN card_last4 VARCHAR(4);
ALTER TABLE payments ADD COLUMN card_expiry VARCHAR(8);
