-- guest-service domain: guest profiles (phone-identified per organization), categories, labels,
-- notes, idempotent visit/no-show counters, blacklist, audit.

CREATE TABLE guest_category (
    id              uuid PRIMARY KEY,
    organization_id uuid        NOT NULL,
    name            varchar(40) NOT NULL,
    color           varchar(7)  NOT NULL DEFAULT '#B08D57',
    -- "high caliber" (e.g. VIP): requests are auto-confirmed when there is room
    high_caliber    boolean     NOT NULL DEFAULT false,
    sort_order      integer     NOT NULL DEFAULT 0,
    created_at      timestamptz NOT NULL,
    updated_at      timestamptz NOT NULL,
    CONSTRAINT ck_category_color CHECK (color ~ '^#[0-9A-Fa-f]{6}$')
);
CREATE UNIQUE INDEX uq_category_org_name ON guest_category (organization_id, lower(name));

-- Free labels staff attach to guests to find them later ("Birthday", "Nut allergy", "Window seat")
CREATE TABLE guest_tag (
    id              uuid PRIMARY KEY,
    organization_id uuid        NOT NULL,
    name            varchar(40) NOT NULL,
    color           varchar(7)  NOT NULL DEFAULT '#4A1426',
    created_by      uuid,
    created_at      timestamptz NOT NULL,
    updated_at      timestamptz NOT NULL,
    CONSTRAINT ck_tag_color CHECK (color ~ '^#[0-9A-Fa-f]{6}$')
);
CREATE UNIQUE INDEX uq_tag_org_name ON guest_tag (organization_id, lower(name));

CREATE TABLE guest (
    id               uuid PRIMARY KEY,
    organization_id  uuid         NOT NULL,
    full_name        varchar(120) NOT NULL,
    phone_e164       varchar(16)  NOT NULL,
    email            varchar(254),
    category_id      uuid         REFERENCES guest_category (id) ON DELETE SET NULL,
    visit_count      integer      NOT NULL DEFAULT 0,
    no_show_count    integer      NOT NULL DEFAULT 0,
    last_visit_at    timestamptz,
    blacklisted      boolean      NOT NULL DEFAULT false,
    blacklisted_at   timestamptz,
    blacklisted_by   uuid,
    blacklist_reason varchar(300),
    created_at       timestamptz  NOT NULL,
    updated_at       timestamptz  NOT NULL,
    -- BR-12: one profile per phone per organization (the same person in two groups = two profiles)
    CONSTRAINT uq_guest_org_phone UNIQUE (organization_id, phone_e164),
    CONSTRAINT ck_guest_phone CHECK (phone_e164 ~ '^\+[1-9][0-9]{6,14}$'),
    CONSTRAINT ck_guest_counts CHECK (visit_count >= 0 AND no_show_count >= 0)
);
CREATE INDEX ix_guest_org_name ON guest (organization_id, lower(full_name));
CREATE INDEX ix_guest_org_blacklisted ON guest (organization_id) WHERE blacklisted;

CREATE TABLE guest_tag_link (
    guest_id uuid NOT NULL REFERENCES guest (id) ON DELETE CASCADE,
    tag_id   uuid NOT NULL REFERENCES guest_tag (id) ON DELETE CASCADE,
    PRIMARY KEY (guest_id, tag_id)
);
CREATE INDEX ix_tag_link_tag ON guest_tag_link (tag_id);

CREATE TABLE guest_note (
    id              uuid PRIMARY KEY,
    organization_id uuid          NOT NULL,
    guest_id        uuid          NOT NULL REFERENCES guest (id) ON DELETE CASCADE,
    author_id       uuid          NOT NULL,
    author_name     varchar(120),
    body            varchar(1000) NOT NULL,
    created_at      timestamptz   NOT NULL,
    updated_at      timestamptz   NOT NULL
);
CREATE INDEX ix_note_guest ON guest_note (guest_id, created_at DESC);

-- One row per (reservation, kind): reservation-service may retry; a visit/no-show counts once.
CREATE TABLE guest_counter_event (
    id              uuid PRIMARY KEY,
    organization_id uuid        NOT NULL,
    guest_id        uuid        NOT NULL REFERENCES guest (id) ON DELETE CASCADE,
    reservation_id  uuid        NOT NULL,
    kind            varchar(16) NOT NULL,
    created_at      timestamptz NOT NULL,
    CONSTRAINT uq_counter_reservation_kind UNIQUE (reservation_id, kind),
    CONSTRAINT ck_counter_kind CHECK (kind IN ('VISIT', 'NO_SHOW'))
);

CREATE TABLE audit_log (
    id              uuid PRIMARY KEY,
    organization_id uuid,
    entity_type     varchar(40) NOT NULL,
    entity_id       uuid        NOT NULL,
    actor_id        uuid,
    actor_type      varchar(16) NOT NULL,
    from_state      varchar(40),
    to_state        varchar(40),
    reason          varchar(500),
    correlation_id  varchar(64),
    at              timestamptz NOT NULL
);
CREATE INDEX ix_audit_log_entity ON audit_log (entity_type, entity_id, at);
