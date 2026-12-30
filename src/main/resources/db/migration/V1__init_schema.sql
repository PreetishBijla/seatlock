CREATE TABLE events (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name        VARCHAR(200) NOT NULL,
    total_seats INTEGER      NOT NULL CHECK (total_seats > 0),
    start_time  TIMESTAMPTZ  NOT NULL,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE seats (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    event_id    BIGINT      NOT NULL REFERENCES events (id),
    seat_number VARCHAR(16) NOT NULL,
    status      VARCHAR(16) NOT NULL CHECK (status IN ('AVAILABLE', 'HELD', 'BOOKED')),
    version     BIGINT      NOT NULL DEFAULT 0,
    UNIQUE (event_id, seat_number)
);

CREATE TABLE bookings (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id         VARCHAR(64)  NOT NULL,
    seat_id         BIGINT       NOT NULL REFERENCES seats (id),
    status          VARCHAR(16)  NOT NULL CHECK (status IN ('PENDING', 'CONFIRMED', 'EXPIRED')),
    idempotency_key VARCHAR(128) NOT NULL UNIQUE,
    expires_at      TIMESTAMPTZ  NOT NULL,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE outbox_events (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    aggregate_id BIGINT      NOT NULL,
    event_type   VARCHAR(64) NOT NULL,
    payload      JSONB       NOT NULL,
    processed    BOOLEAN     NOT NULL DEFAULT FALSE,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- Invariant: at most one live booking per seat.
CREATE UNIQUE INDEX ux_bookings_active_seat ON bookings (seat_id) WHERE status IN ('PENDING', 'CONFIRMED');
CREATE INDEX ix_bookings_expiry ON bookings (expires_at) WHERE status = 'PENDING';
CREATE INDEX ix_outbox_pending ON outbox_events (created_at, id) WHERE processed = FALSE;
