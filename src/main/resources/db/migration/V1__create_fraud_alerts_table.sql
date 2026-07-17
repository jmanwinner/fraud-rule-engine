CREATE EXTENSION IF NOT EXISTS pgcrypto;

CREATE TABLE fraud_alerts (
    id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    event_id          UUID NOT NULL,
    transaction_id    VARCHAR(100) NOT NULL,
    customer_id       UUID NOT NULL,
    amount            NUMERIC(19, 2) NOT NULL,
    currency          VARCHAR(3) NOT NULL,
    highest_severity  VARCHAR(10) NOT NULL,
    flags             JSONB NOT NULL,
    created_at        TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT uq_fraud_alerts_event_id UNIQUE (event_id)
);

CREATE INDEX idx_fraud_alerts_customer_id ON fraud_alerts (customer_id);
CREATE INDEX idx_fraud_alerts_created_at ON fraud_alerts (created_at);