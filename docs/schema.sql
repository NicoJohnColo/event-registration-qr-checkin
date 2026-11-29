-- Consolidated PostgreSQL schema for EventRegister (no migration tool required).
-- All timestamps use TIMESTAMPTZ (stored as UTC instants; rendered in Asia/Manila UTC+8).

CREATE TABLE IF NOT EXISTS staff_users (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name          VARCHAR(100) NOT NULL,
    username      VARCHAR(50)  NOT NULL UNIQUE,
    password_hash VARCHAR(100) NOT NULL,
    role          VARCHAR(20)  NOT NULL DEFAULT 'ORGANIZER',
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT chk_staff_role CHECK (role IN ('ORGANIZER', 'DOOR_STAFF'))
);

CREATE TABLE IF NOT EXISTS events (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    title       VARCHAR(150) NOT NULL,
    description TEXT         NOT NULL DEFAULT '',
    venue       VARCHAR(200) NOT NULL,
    starts_at   TIMESTAMPTZ  NOT NULL,
    ends_at     TIMESTAMPTZ  NOT NULL,
    capacity    INTEGER      NOT NULL,
    status      VARCHAR(20)  NOT NULL DEFAULT 'PUBLISHED',
    code_prefix VARCHAR(5)   NOT NULL,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT chk_event_capacity CHECK (capacity >= 1),
    CONSTRAINT chk_event_times    CHECK (ends_at > starts_at),
    CONSTRAINT chk_event_status   CHECK (status IN ('DRAFT', 'PUBLISHED', 'CLOSED'))
);

CREATE TABLE IF NOT EXISTS registrations (
    id                    BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    event_id              BIGINT       NOT NULL REFERENCES events (id),
    full_name             VARCHAR(120) NOT NULL,
    email                 VARCHAR(254) NOT NULL,
    mobile                VARCHAR(11)  NOT NULL,
    ticket_code           VARCHAR(20)  NOT NULL,
    status                VARCHAR(20)  NOT NULL DEFAULT 'CONFIRMED',
    waitlist_position     INTEGER,
    registered_at         TIMESTAMPTZ  NOT NULL DEFAULT now(),
    checked_in_at         TIMESTAMPTZ,
    checked_in_by         BIGINT REFERENCES staff_users (id),
    cancelled_at          TIMESTAMPTZ,
    cancelled_by_staff_id BIGINT REFERENCES staff_users (id),
    CONSTRAINT chk_reg_status CHECK (status IN ('CONFIRMED', 'CHECKED_IN', 'WAITLISTED', 'CANCELLED')),
    CONSTRAINT uq_reg_ticket_code UNIQUE (ticket_code)
);

-- One active registration per email per event (case-insensitive).
CREATE UNIQUE INDEX IF NOT EXISTS uq_reg_active_email
    ON registrations (event_id, lower(email))
    WHERE status IN ('CONFIRMED', 'CHECKED_IN');

CREATE INDEX IF NOT EXISTS idx_reg_event_status
    ON registrations (event_id, status);

CREATE UNIQUE INDEX IF NOT EXISTS uq_reg_event_waitlist_pos
    ON registrations (event_id, waitlist_position)
    WHERE status = 'WAITLISTED' AND waitlist_position IS NOT NULL;

CREATE TABLE IF NOT EXISTS audit_logs (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    action          VARCHAR(50) NOT NULL,
    entity_type     VARCHAR(50) NOT NULL,
    entity_id       BIGINT      NOT NULL,
    performed_by_id BIGINT REFERENCES staff_users (id),
    details         TEXT        NOT NULL DEFAULT '',
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_audit_logs_entity  ON audit_logs (entity_type, entity_id);
CREATE INDEX IF NOT EXISTS idx_audit_logs_created ON audit_logs (created_at DESC);
CREATE INDEX IF NOT EXISTS idx_audit_logs_action  ON audit_logs (action);
