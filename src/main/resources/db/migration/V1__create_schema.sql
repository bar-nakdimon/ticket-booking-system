CREATE TABLE users (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    email         VARCHAR(255) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    role          VARCHAR(20)  NOT NULL DEFAULT 'USER',
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT ck_users_role CHECK (role IN ('USER', 'ADMIN'))
);

-- Emails are unique regardless of letter case.
CREATE UNIQUE INDEX uq_users_email ON users (lower(email));

CREATE TABLE venues (
    id   BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name VARCHAR(200) NOT NULL,
    city VARCHAR(100) NOT NULL
);

-- A physical chair in a venue. It has no status: availability depends on the event.
CREATE TABLE seats (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    venue_id    BIGINT      NOT NULL REFERENCES venues (id),
    section     VARCHAR(50) NOT NULL,
    row_label   VARCHAR(10) NOT NULL,
    seat_number INTEGER     NOT NULL,
    CONSTRAINT uq_seats_position UNIQUE (venue_id, section, row_label, seat_number),
    CONSTRAINT ck_seats_number CHECK (seat_number > 0)
);

CREATE TABLE events (
    id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    venue_id   BIGINT       NOT NULL REFERENCES venues (id),
    name       VARCHAR(200) NOT NULL,
    starts_at  TIMESTAMPTZ  NOT NULL,
    created_at TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE INDEX ix_events_venue_id ON events (venue_id);

-- One seat at one event. This is what users compete for.
CREATE TABLE tickets (
    id       BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    event_id BIGINT         NOT NULL REFERENCES events (id),
    seat_id  BIGINT         NOT NULL REFERENCES seats (id),
    price    NUMERIC(10, 2) NOT NULL,
    status   VARCHAR(20)    NOT NULL DEFAULT 'AVAILABLE',
    CONSTRAINT uq_tickets_event_seat UNIQUE (event_id, seat_id),
    CONSTRAINT ck_tickets_price CHECK (price >= 0),
    CONSTRAINT ck_tickets_status CHECK (status IN ('AVAILABLE', 'HELD', 'SOLD'))
);

CREATE TABLE bookings (
    id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id    BIGINT      NOT NULL REFERENCES users (id),
    status     VARCHAR(20) NOT NULL DEFAULT 'HOLD',
    expires_at TIMESTAMPTZ NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_bookings_status CHECK (status IN ('HOLD', 'PAID', 'EXPIRED', 'CANCELLED'))
);

CREATE INDEX ix_bookings_user_id ON bookings (user_id);
-- Finds expired holds quickly without indexing finished bookings.
CREATE INDEX ix_bookings_hold_expiry ON bookings (expires_at) WHERE status = 'HOLD';

-- A booking can hold several tickets. A ticket can appear in several bookings over time
-- (for example, after an earlier hold expired), so ticket_id is deliberately not unique.
CREATE TABLE booking_tickets (
    booking_id BIGINT NOT NULL REFERENCES bookings (id),
    ticket_id  BIGINT NOT NULL REFERENCES tickets (id),
    PRIMARY KEY (booking_id, ticket_id)
);

CREATE INDEX ix_booking_tickets_ticket_id ON booking_tickets (ticket_id);

CREATE TABLE payments (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    booking_id      BIGINT         NOT NULL REFERENCES bookings (id),
    idempotency_key VARCHAR(100)   NOT NULL,
    amount          NUMERIC(10, 2) NOT NULL,
    status          VARCHAR(20)    NOT NULL DEFAULT 'PENDING',
    created_at      TIMESTAMPTZ    NOT NULL DEFAULT now(),
    CONSTRAINT uq_payments_idempotency_key UNIQUE (idempotency_key),
    CONSTRAINT ck_payments_amount CHECK (amount >= 0),
    CONSTRAINT ck_payments_status CHECK (status IN ('PENDING', 'SUCCEEDED', 'FAILED'))
);

CREATE INDEX ix_payments_booking_id ON payments (booking_id);
