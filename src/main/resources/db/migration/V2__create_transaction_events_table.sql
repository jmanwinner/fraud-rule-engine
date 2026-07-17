CREATE TABLE transaction_events (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    event_id        UUID NOT NULL,
    customer_id     UUID NOT NULL,
    transaction_id  VARCHAR(100) NOT NULL,
    amount          NUMERIC(19, 2) NOT NULL,
    currency        VARCHAR(3) NOT NULL,
    occurred_at     TIMESTAMPTZ NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT uq_transaction_events_event_id UNIQUE (event_id)
);

CREATE INDEX idx_transaction_events_customer_occurred
    ON transaction_events (customer_id, occurred_at);