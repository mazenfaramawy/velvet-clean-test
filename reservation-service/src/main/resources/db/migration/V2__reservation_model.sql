-- reservation-service domain: reservations + their lifecycle, per-slot capacity counters,
-- audit trail, cancellation message templates, notification log.

CREATE TABLE reservation (
    id               uuid PRIMARY KEY,
    organization_id  uuid         NOT NULL,
    venue_id         uuid         NOT NULL,
    venue_name       varchar(120) NOT NULL,
    slot_id          uuid         NOT NULL,
    slot_name        varchar(60)  NOT NULL,
    service_date     date         NOT NULL,       -- venue-local date the slot starts on
    slot_starts_at   timestamptz  NOT NULL,       -- UTC instants of the slot window
    slot_ends_at     timestamptz  NOT NULL,
    arrival_at       timestamptz  NOT NULL,       -- expected arrival (default: slot start); BR-08 counts from here
    table_id         uuid,
    table_label      varchar(20),
    guest_id         uuid         NOT NULL,
    guest_name       varchar(120) NOT NULL,
    guest_phone      varchar(16)  NOT NULL,       -- E.164, denormalized for BR-13
    guest_email      varchar(254),
    high_caliber     boolean      NOT NULL DEFAULT false,
    party_size       integer      NOT NULL,
    attended_male    integer,
    attended_female  integer,
    source           varchar(16)  NOT NULL,
    status           varchar(16)  NOT NULL,
    booking_code     varchar(8)   NOT NULL,
    guest_note       varchar(500),
    staff_note       varchar(500),
    status_reason    varchar(500),
    created_by       uuid,
    confirmed_at     timestamptz,
    arrived_at       timestamptz,
    completed_at     timestamptz,
    cancelled_at     timestamptz,
    reminder_sent_at timestamptz,
    version          integer      NOT NULL DEFAULT 0,
    created_at       timestamptz  NOT NULL,
    updated_at       timestamptz  NOT NULL,
    CONSTRAINT uq_reservation_booking_code UNIQUE (booking_code),
    CONSTRAINT ck_reservation_code CHECK (booking_code ~ '^[0-9A-HJKMNP-TV-Z]{8}$'),
    CONSTRAINT ck_reservation_party CHECK (party_size BETWEEN 1 AND 100),
    CONSTRAINT ck_reservation_status CHECK (status IN
        ('REQUESTED', 'CONFIRMED', 'DECLINED', 'ARRIVED', 'COMPLETED', 'CANCELLED', 'NO_SHOW')),
    CONSTRAINT ck_reservation_source CHECK (source IN ('PUBLIC', 'DIRECT', 'WALK_IN')),
    -- BR-10: attendance is recorded as a whole and never exceeds the party
    CONSTRAINT ck_reservation_attendance CHECK (
        (attended_male IS NULL AND attended_female IS NULL)
        OR (attended_male >= 0 AND attended_female >= 0
            AND attended_male + attended_female BETWEEN 1 AND party_size))
);

-- BR-03: a table holds at most one active reservation per slot and date. Enforced by the
-- database so two agents approving at the same instant cannot both win.
CREATE UNIQUE INDEX uq_reservation_table_active
    ON reservation (table_id, slot_id, service_date)
    WHERE table_id IS NOT NULL AND status IN ('REQUESTED', 'CONFIRMED', 'ARRIVED');

-- BR-13: one active reservation per phone per venue per slot per date.
CREATE UNIQUE INDEX uq_reservation_phone_active
    ON reservation (venue_id, slot_id, service_date, guest_phone)
    WHERE status IN ('REQUESTED', 'CONFIRMED');

CREATE INDEX ix_reservation_venue_day ON reservation (venue_id, service_date, slot_id, status);
CREATE INDEX ix_reservation_org_guest ON reservation (organization_id, guest_id, service_date DESC);
CREATE INDEX ix_reservation_reminders ON reservation (slot_starts_at) WHERE status = 'CONFIRMED' AND reminder_sent_at IS NULL;

-- BR-02: one row per venue/slot/date, locked (SELECT ... FOR UPDATE) for every change in covers.
-- pending = REQUESTED, confirmed = CONFIRMED, seated = ARRIVED/COMPLETED (incl. walk-ins).
CREATE TABLE slot_capacity (
    venue_id         uuid        NOT NULL,
    slot_id          uuid        NOT NULL,
    service_date     date        NOT NULL,
    organization_id  uuid        NOT NULL,
    capacity         integer     NOT NULL,
    covers_pending   integer     NOT NULL DEFAULT 0,
    covers_confirmed integer     NOT NULL DEFAULT 0,
    covers_seated    integer     NOT NULL DEFAULT 0,
    updated_at       timestamptz NOT NULL,
    PRIMARY KEY (venue_id, slot_id, service_date),
    CONSTRAINT ck_capacity_non_negative CHECK (covers_pending >= 0 AND covers_confirmed >= 0 AND covers_seated >= 0)
);

CREATE TABLE reservation_audit (
    id              uuid PRIMARY KEY,
    organization_id uuid        NOT NULL,
    reservation_id  uuid        NOT NULL REFERENCES reservation (id),
    actor_id        uuid,
    actor_type      varchar(16) NOT NULL,
    from_status     varchar(16),
    to_status       varchar(16),
    reason          varchar(500),
    correlation_id  varchar(64),
    at              timestamptz NOT NULL
);
CREATE INDEX ix_reservation_audit ON reservation_audit (reservation_id, at);

-- Messages an ADMIN writes once; agents pick one when cancelling (no free text).
CREATE TABLE message_template (
    id              uuid PRIMARY KEY,
    organization_id uuid          NOT NULL,
    venue_id        uuid,                         -- null = every venue of the organization
    kind            varchar(16)   NOT NULL,
    title           varchar(80)   NOT NULL,
    subject         varchar(150)  NOT NULL,
    body            varchar(4000) NOT NULL,
    active          boolean       NOT NULL DEFAULT true,
    created_at      timestamptz   NOT NULL,
    updated_at      timestamptz   NOT NULL,
    CONSTRAINT ck_template_kind CHECK (kind IN ('CANCELLATION'))
);
CREATE INDEX ix_template_org ON message_template (organization_id, kind);

CREATE TABLE notification_log (
    id              uuid PRIMARY KEY,
    organization_id uuid         NOT NULL,
    reservation_id  uuid         NOT NULL REFERENCES reservation (id),
    kind            varchar(24)  NOT NULL,
    channel         varchar(16)  NOT NULL,
    recipient       varchar(254),
    subject         varchar(150),
    status          varchar(16)  NOT NULL,
    detail          varchar(500),
    at              timestamptz  NOT NULL
);
CREATE INDEX ix_notification_reservation ON notification_log (reservation_id, at);
