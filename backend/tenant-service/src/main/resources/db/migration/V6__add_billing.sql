-- One subscription per company. The trial is run by us; PayHere takes over once the company pays.
CREATE TABLE subscriptions (
  id                      UUID PRIMARY KEY,
  tenant_id               UUID          NOT NULL UNIQUE REFERENCES tenants (id) ON DELETE CASCADE,
  plan_id                 VARCHAR(20)   NOT NULL,
  outlets                 INTEGER       NOT NULL CHECK (outlets > 0),
  amount                  NUMERIC(12,2) NOT NULL,
  status                  VARCHAR(20)   NOT NULL,
  trial_ends_at           TIMESTAMPTZ,
  payhere_subscription_id VARCHAR(64),
  next_payment_on         DATE,
  created_at              TIMESTAMPTZ   NOT NULL,
  updated_at              TIMESTAMPTZ   NOT NULL
);

-- What we asked PayHere to charge. A notification is only accepted if it matches one of these.
CREATE TABLE payment_orders (
  id         UUID PRIMARY KEY,
  tenant_id  UUID          NOT NULL REFERENCES tenants (id) ON DELETE CASCADE,
  plan_id    VARCHAR(20)   NOT NULL,
  outlets    INTEGER       NOT NULL,
  amount     NUMERIC(12,2) NOT NULL,
  currency   VARCHAR(3)    NOT NULL,
  created_at TIMESTAMPTZ   NOT NULL
);

-- Every verified notification about money, once.
CREATE TABLE payments (
  id                 UUID PRIMARY KEY,
  order_id           UUID          NOT NULL REFERENCES payment_orders (id) ON DELETE CASCADE,
  payhere_payment_id VARCHAR(64)   NOT NULL,
  status_code        INTEGER       NOT NULL,
  message_type       VARCHAR(40),
  amount             NUMERIC(12,2) NOT NULL,
  currency           VARCHAR(3)    NOT NULL,
  received_at        TIMESTAMPTZ   NOT NULL,
  UNIQUE (payhere_payment_id, status_code)
);
