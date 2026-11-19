-- event-service: events at a venue, and passes with one-time QR check-in (BR-11).

CREATE TABLE event (
    id              uuid PRIMARY KEY,
    organization_id uuid          NOT NULL,
    venue_id        uuid          NOT NULL,
    venue_name      varchar(120)  NOT NULL,
    name            varchar(120)  NOT NULL,
    description     varchar(1000),
    event_date      date          NOT NULL,      -- venue-local date the event starts on
    starts_at       timestamptz   NOT NULL,
    ends_at         timestamptz   NOT NULL,
    timezone        varchar(64)   NOT NULL,
    capacity        integer       NOT NULL,
    status          varchar(16)   NOT NULL DEFAULT 'ACTIVE',
    created_by      uuid,
    version         integer       NOT NULL DEFAULT 0,
    created_at      timestamptz   NOT NULL,
    updated_at      timestamptz   NOT NULL,
    CONSTRAINT ck_event_capacity CHECK (capacity BETWEEN 1 AND 20000),
    CONSTRAINT ck_event_window CHECK (ends_at > starts_at),
    CONSTRAINT ck_event_status CHECK (status IN ('ACTIVE', 'CANCELLED'))
);
CREATE INDEX ix_event_venue_date ON event (venue_id, event_date);
CREATE INDEX ix_event_org ON event (organization_id);

CREATE TABLE pass (
    id              uuid PRIMARY KEY,
    organization_id uuid         NOT NULL,
    event_id        uuid         NOT NULL REFERENCES event (id),
    guest_id        uuid         NOT NULL,
    guest_name      varchar(120) NOT NULL,
    guest_phone     varchar(16)  NOT NULL,
    guest_email     varchar(254),
    admits          integer      NOT NULL DEFAULT 1,
    code            varchar(8)   NOT NULL,       -- short, typed at the door if the QR won't scan
    token           varchar(64)  NOT NULL,       -- 256-bit random, what the QR carries
    status          varchar(16)  NOT NULL,
    issued_by       uuid,
    checked_in_at   timestamptz,
    checked_in_by   uuid,
    revoked_at      timestamptz,
    created_at      timestamptz  NOT NULL,
    updated_at      timestamptz  NOT NULL,
    CONSTRAINT uq_pass_code UNIQUE (code),
    CONSTRAINT uq_pass_token UNIQUE (token),
    CONSTRAINT ck_pass_status CHECK (status IN ('ISSUED', 'CHECKED_IN', 'REVOKED')),
    CONSTRAINT ck_pass_admits CHECK (admits BETWEEN 1 AND 20),
    CONSTRAINT ck_pass_checked_in CHECK ((status = 'CHECKED_IN') = (checked_in_at IS NOT NULL))
);
-- one live pass per guest per event
CREATE UNIQUE INDEX uq_pass_guest_live ON pass (event_id, guest_phone) WHERE status <> 'REVOKED';
CREATE INDEX ix_pass_event ON pass (event_id, status);
