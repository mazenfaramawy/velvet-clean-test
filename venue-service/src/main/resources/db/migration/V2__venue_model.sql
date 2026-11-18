-- venue-service domain: venues (with their booking policy), areas, tables, weekly slots, blackout dates.

CREATE TABLE venue (
    id                        uuid PRIMARY KEY,
    organization_id           uuid         NOT NULL,
    name                      varchar(120) NOT NULL,
    slug                      varchar(60)  NOT NULL,
    timezone                  varchar(64)  NOT NULL DEFAULT 'Africa/Cairo',
    description               varchar(500),
    address                   varchar(250),
    phone                     varchar(20),
    -- policy
    capacity                  integer      NOT NULL,
    booking_window_days       integer      NOT NULL DEFAULT 30,
    no_show_grace_minutes     integer      NOT NULL DEFAULT 15,
    auto_confirm_high_caliber boolean      NOT NULL DEFAULT true,
    active                    boolean      NOT NULL DEFAULT true,
    created_at                timestamptz  NOT NULL,
    updated_at                timestamptz  NOT NULL,
    CONSTRAINT uq_venue_org_slug UNIQUE (organization_id, slug),
    CONSTRAINT ck_venue_slug CHECK (slug ~ '^[a-z0-9]+(-[a-z0-9]+)*$'),
    CONSTRAINT ck_venue_capacity CHECK (capacity BETWEEN 1 AND 5000),
    CONSTRAINT ck_venue_window CHECK (booking_window_days BETWEEN 0 AND 365),
    CONSTRAINT ck_venue_grace CHECK (no_show_grace_minutes BETWEEN 0 AND 240)
);
CREATE INDEX ix_venue_org ON venue (organization_id);

CREATE TABLE area (
    id              uuid PRIMARY KEY,
    organization_id uuid        NOT NULL,
    venue_id        uuid        NOT NULL REFERENCES venue (id),
    name            varchar(60) NOT NULL,
    type            varchar(16) NOT NULL,
    sort_order      integer     NOT NULL DEFAULT 0,
    active          boolean     NOT NULL DEFAULT true,
    created_at      timestamptz NOT NULL,
    updated_at      timestamptz NOT NULL,
    CONSTRAINT ck_area_type CHECK (type IN ('INDOOR', 'OUTDOOR', 'BAR', 'TERRACE', 'PRIVATE', 'OTHER'))
);
CREATE UNIQUE INDEX uq_area_venue_name ON area (venue_id, lower(name));

CREATE TABLE dining_table (
    id              uuid PRIMARY KEY,
    organization_id uuid        NOT NULL,
    venue_id        uuid        NOT NULL REFERENCES venue (id),
    area_id         uuid        NOT NULL REFERENCES area (id),
    label           varchar(20) NOT NULL,
    min_seats       integer     NOT NULL,
    max_seats       integer     NOT NULL,
    sort_order      integer     NOT NULL DEFAULT 0,
    active          boolean     NOT NULL DEFAULT true,
    created_at      timestamptz NOT NULL,
    updated_at      timestamptz NOT NULL,
    CONSTRAINT ck_table_seats CHECK (min_seats >= 1 AND max_seats >= min_seats AND max_seats <= 50)
);
CREATE UNIQUE INDEX uq_table_venue_label ON dining_table (venue_id, lower(label));
CREATE INDEX ix_table_area ON dining_table (area_id);

-- One row per slot; weekday_mask bit 0 = Monday … bit 6 = Sunday.
-- end_time <= start_time means the slot ends the next day (e.g. 22:00 → 02:00).
CREATE TABLE time_slot (
    id                uuid PRIMARY KEY,
    organization_id   uuid        NOT NULL,
    venue_id          uuid        NOT NULL REFERENCES venue (id),
    name              varchar(60) NOT NULL,
    weekday_mask      integer     NOT NULL,
    start_time        time        NOT NULL,
    end_time          time        NOT NULL,
    capacity_override integer,
    sort_order        integer     NOT NULL DEFAULT 0,
    active            boolean     NOT NULL DEFAULT true,
    created_at        timestamptz NOT NULL,
    updated_at        timestamptz NOT NULL,
    CONSTRAINT ck_slot_mask CHECK (weekday_mask BETWEEN 1 AND 127),
    CONSTRAINT ck_slot_times CHECK (start_time <> end_time),
    CONSTRAINT ck_slot_capacity CHECK (capacity_override IS NULL OR capacity_override BETWEEN 1 AND 5000)
);
CREATE INDEX ix_slot_venue ON time_slot (venue_id);

CREATE TABLE blackout_date (
    id              uuid PRIMARY KEY,
    organization_id uuid         NOT NULL,
    venue_id        uuid         NOT NULL REFERENCES venue (id),
    date            date         NOT NULL,
    reason          varchar(200),
    created_at      timestamptz  NOT NULL,
    updated_at      timestamptz  NOT NULL,
    CONSTRAINT uq_blackout_venue_date UNIQUE (venue_id, date)
);
