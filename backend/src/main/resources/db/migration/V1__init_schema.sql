-- Aeroline Travels PostgreSQL Schema (V1)
-- Compatible with PostgreSQL 15+ (Neon) and H2 MODE=PostgreSQL (local/test)

CREATE TABLE IF NOT EXISTS users (
    username        VARCHAR(100) PRIMARY KEY,
    password_hash   VARCHAR(255) NOT NULL,
    full_name       VARCHAR(200) NOT NULL,
    phone           VARCHAR(50)  NOT NULL DEFAULT '',
    email           VARCHAR(200) NOT NULL DEFAULT '',
    email_verified  BOOLEAN      NOT NULL DEFAULT FALSE,
    address         VARCHAR(500) NOT NULL DEFAULT '',
    role            VARCHAR(30)  NOT NULL,
    failed_attempts INT          NOT NULL DEFAULT 0,
    lockout_until   BIGINT       NOT NULL DEFAULT 0,
    created_at      VARCHAR(32)  NOT NULL DEFAULT '',
    last_login      VARCHAR(32)  NOT NULL DEFAULT ''
);

CREATE INDEX IF NOT EXISTS idx_users_email ON users (email);

CREATE TABLE IF NOT EXISTS buses (
    bus_id           VARCHAR(64)  PRIMARY KEY,
    bus_name         VARCHAR(200) NOT NULL,
    bus_type         VARCHAR(100) NOT NULL,
    source           VARCHAR(120) NOT NULL,
    destination      VARCHAR(120) NOT NULL,
    dep_time         VARCHAR(40)  NOT NULL,
    arr_time         VARCHAR(40)  NOT NULL,
    fare             DOUBLE PRECISION NOT NULL,
    total_seats      INT          NOT NULL,
    status           VARCHAR(30)  NOT NULL DEFAULT 'ACTIVE',
    operator_id      VARCHAR(100) NOT NULL DEFAULT '',
    stops            TEXT         NOT NULL DEFAULT '',
    operational_days VARCHAR(200) NOT NULL DEFAULT ''
);

CREATE INDEX IF NOT EXISTS idx_buses_status ON buses (status);

CREATE TABLE IF NOT EXISTS bookings (
    booking_id      VARCHAR(64)  PRIMARY KEY,
    pnr             VARCHAR(64)  NOT NULL UNIQUE,
    username        VARCHAR(100) NOT NULL,
    bus_id          VARCHAR(64)  NOT NULL,
    journey_date    VARCHAR(20)  NOT NULL,
    seat_numbers    TEXT         NOT NULL DEFAULT '',
    passengers_data TEXT         NOT NULL DEFAULT '',
    fare_paid       DOUBLE PRECISION NOT NULL,
    payment_status  VARCHAR(32)  NOT NULL,
    payment_ref     VARCHAR(64)  NOT NULL DEFAULT '',
    status          VARCHAR(32)  NOT NULL,
    created_at      VARCHAR(32)  NOT NULL DEFAULT '',
    CONSTRAINT fk_bookings_bus FOREIGN KEY (bus_id) REFERENCES buses(bus_id)
);

CREATE INDEX IF NOT EXISTS idx_bookings_bus_date ON bookings (bus_id, journey_date, status);
CREATE INDEX IF NOT EXISTS idx_bookings_username ON bookings (username);

CREATE TABLE IF NOT EXISTS payments (
    payment_ref VARCHAR(64)  PRIMARY KEY,
    booking_id  VARCHAR(64)  NOT NULL,
    username    VARCHAR(100) NOT NULL,
    amount      DOUBLE PRECISION NOT NULL,
    method      VARCHAR(40)  NOT NULL,
    status      VARCHAR(32)  NOT NULL,
    created_at  VARCHAR(32)  NOT NULL DEFAULT '',
    notes       TEXT         NOT NULL DEFAULT '',
    CONSTRAINT fk_payments_booking FOREIGN KEY (booking_id) REFERENCES bookings(booking_id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS cancellations (
    cancel_ref    VARCHAR(64)  PRIMARY KEY,
    booking_id    VARCHAR(64)  NOT NULL,
    username      VARCHAR(100) NOT NULL,
    original_fare DOUBLE PRECISION NOT NULL,
    refund_amount DOUBLE PRECISION NOT NULL,
    refund_status VARCHAR(32)  NOT NULL,
    created_at    VARCHAR(32)  NOT NULL DEFAULT '',
    reason        TEXT         NOT NULL DEFAULT '',
    CONSTRAINT fk_cancellations_booking FOREIGN KEY (booking_id) REFERENCES bookings(booking_id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS route_requests (
    request_id     VARCHAR(64)  PRIMARY KEY,
    username       VARCHAR(100) NOT NULL,
    source         VARCHAR(120) NOT NULL,
    destination    VARCHAR(120) NOT NULL,
    preferred_time VARCHAR(80)  NOT NULL DEFAULT '',
    notes          TEXT         NOT NULL DEFAULT '',
    status         VARCHAR(32)  NOT NULL DEFAULT 'PENDING',
    created_at     VARCHAR(32)  NOT NULL DEFAULT '',
    admin_reply    TEXT         NOT NULL DEFAULT ''
);

CREATE INDEX IF NOT EXISTS idx_route_requests_user ON route_requests (username);

CREATE TABLE IF NOT EXISTS whatsapp_deliveries (
    delivery_id   VARCHAR(64)  PRIMARY KEY,
    booking_id    VARCHAR(64)  NOT NULL,
    phone         VARCHAR(50)  NOT NULL,
    status        VARCHAR(32)  NOT NULL,
    attempt_count INT          NOT NULL DEFAULT 0,
    last_attempt  VARCHAR(32)  NOT NULL DEFAULT '',
    notes         TEXT         NOT NULL DEFAULT '',
    message_body  TEXT         NOT NULL DEFAULT '',
    CONSTRAINT fk_wa_booking FOREIGN KEY (booking_id) REFERENCES bookings(booking_id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS email_deliveries (
    id            BIGSERIAL    PRIMARY KEY,
    reference_id  VARCHAR(100) NOT NULL,
    email         VARCHAR(200) NOT NULL DEFAULT '',
    event_type    VARCHAR(64)  NOT NULL DEFAULT 'GENERAL',
    status        VARCHAR(32)  NOT NULL,
    sent_at       VARCHAR(32)  NOT NULL,
    error         TEXT         NOT NULL DEFAULT '',
    attempt_count INT          NOT NULL DEFAULT 1
);

CREATE TABLE IF NOT EXISTS otp_records (
    id         BIGSERIAL    PRIMARY KEY,
    email      VARCHAR(200) NOT NULL,
    hashed_otp VARCHAR(255) NOT NULL,
    expires_at BIGINT       NOT NULL,
    used       BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at BIGINT       NOT NULL,
    attempts   INT          NOT NULL DEFAULT 0
);

CREATE INDEX IF NOT EXISTS idx_otp_email ON otp_records (email);

CREATE TABLE IF NOT EXISTS used_reset_tokens (
    jti        VARCHAR(100) PRIMARY KEY,
    expires_at BIGINT       NOT NULL
);

CREATE TABLE IF NOT EXISTS audit_logs (
    id         BIGSERIAL    PRIMARY KEY,
    created_at VARCHAR(32)  NOT NULL,
    username   VARCHAR(100) NOT NULL,
    role       VARCHAR(30)  NOT NULL,
    action     VARCHAR(80)  NOT NULL,
    details    TEXT         NOT NULL DEFAULT ''
);

CREATE TABLE IF NOT EXISTS temporal_policy (
    id                        INT PRIMARY KEY,
    operator_start_hour       INT NOT NULL DEFAULT 6,
    operator_start_minute     INT NOT NULL DEFAULT 0,
    operator_end_hour         INT NOT NULL DEFAULT 23,
    operator_end_minute       INT NOT NULL DEFAULT 0,
    operator_allowed_days     VARCHAR(120) NOT NULL DEFAULT 'MONDAY,TUESDAY,WEDNESDAY,THURSDAY,FRIDAY,SATURDAY,SUNDAY',
    max_advance_booking_days  INT NOT NULL DEFAULT 60,
    booking_cutoff_minutes    INT NOT NULL DEFAULT 30,
    cancellation_cutoff_hours INT NOT NULL DEFAULT 2,
    reschedule_cutoff_hours   INT NOT NULL DEFAULT 4,
    emergency_override_24x7   BOOLEAN NOT NULL DEFAULT FALSE
);

CREATE TABLE IF NOT EXISTS ticket_artifacts (
    id               BIGSERIAL    PRIMARY KEY,
    booking_id       VARCHAR(64)  NOT NULL,
    artifact_type    VARCHAR(16)  NOT NULL,
    storage_provider VARCHAR(16)  NOT NULL,
    object_key       VARCHAR(255) NOT NULL,
    content_type     VARCHAR(100) NOT NULL,
    size_bytes       BIGINT       NOT NULL DEFAULT 0,
    sha256_checksum  VARCHAR(64)  NOT NULL DEFAULT '',
    created_at       VARCHAR(32)  NOT NULL,
    CONSTRAINT uq_ticket_artifact UNIQUE (booking_id, artifact_type),
    CONSTRAINT fk_ticket_booking FOREIGN KEY (booking_id) REFERENCES bookings(booking_id) ON DELETE CASCADE
);
