ALTER TABLE payments DROP CONSTRAINT ck_payments_status;
ALTER TABLE payments ADD CONSTRAINT ck_payments_status
    CHECK (status IN ('PENDING', 'SUCCEEDED', 'FAILED', 'REFUNDED'));

-- A booking can have many failed payments, but only one that is in progress or succeeded.
CREATE UNIQUE INDEX uq_payments_active_booking ON payments (booking_id) WHERE status IN ('PENDING', 'SUCCEEDED');

-- Messages are saved here in the same transaction as the change they describe, and sent to Kafka later.
CREATE TABLE outbox (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    topic       VARCHAR(100) NOT NULL,
    message_key VARCHAR(100) NOT NULL,
    payload     TEXT         NOT NULL,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    sent_at     TIMESTAMPTZ
);

CREATE INDEX ix_outbox_unsent ON outbox (id) WHERE sent_at IS NULL;
