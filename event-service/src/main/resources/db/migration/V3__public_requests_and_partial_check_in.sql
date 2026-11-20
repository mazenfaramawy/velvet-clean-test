-- event-service, phase 7: guests request places on a public event page, staff approve, every
-- person gets their own pass, and the door can admit part of a group.

-- ---- event: public page settings ---------------------------------------------------------------
ALTER TABLE event ADD COLUMN slug              varchar(80);
ALTER TABLE event ADD COLUMN published         boolean       NOT NULL DEFAULT false;
ALTER TABLE event ADD COLUMN requires_approval boolean       NOT NULL DEFAULT true;
ALTER TABLE event ADD COLUMN max_group_size    integer       NOT NULL DEFAULT 6;
ALTER TABLE event ADD COLUMN house_rules       varchar(2000);

-- existing events get a slug from their name plus a short piece of their id
UPDATE event
SET slug = left(trim(both '-' from regexp_replace(lower(name), '[^a-z0-9]+', '-', 'g')), 60)
           || '-' || substr(replace(id::text, '-', ''), 1, 4);
UPDATE event SET slug = 'event-' || substr(replace(id::text, '-', ''), 1, 8) WHERE slug !~ '^[a-z0-9]+(-[a-z0-9]+)*$';

ALTER TABLE event ALTER COLUMN slug SET NOT NULL;
ALTER TABLE event ADD CONSTRAINT uq_event_slug UNIQUE (slug);
ALTER TABLE event ADD CONSTRAINT ck_event_slug CHECK (slug ~ '^[a-z0-9]+(-[a-z0-9]+)*$');
ALTER TABLE event ADD CONSTRAINT ck_event_group CHECK (max_group_size BETWEEN 1 AND 20);

-- ---- requests from the public page -------------------------------------------------------------
CREATE TABLE event_request (
    id              uuid PRIMARY KEY,
    organization_id uuid          NOT NULL,
    event_id        uuid          NOT NULL REFERENCES event (id),
    code            varchar(8)    NOT NULL,
    host_guest_id   uuid,
    host_name       varchar(120)  NOT NULL,
    host_phone      varchar(16)   NOT NULL,     -- E.164, as guest-service normalised it
    host_email      varchar(254)  NOT NULL,
    host_gender     varchar(8)    NOT NULL,
    party_size      integer       NOT NULL,
    note            varchar(500),
    status          varchar(16)   NOT NULL,
    decided_by      uuid,
    decided_at      timestamptz,
    decision_reason varchar(300),
    version         integer       NOT NULL DEFAULT 0,
    created_at      timestamptz   NOT NULL,
    updated_at      timestamptz   NOT NULL,
    CONSTRAINT uq_event_request_code UNIQUE (code),
    CONSTRAINT ck_event_request_party CHECK (party_size BETWEEN 1 AND 20),
    CONSTRAINT ck_event_request_gender CHECK (host_gender IN ('MALE', 'FEMALE')),
    CONSTRAINT ck_event_request_status CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED', 'CANCELLED')),
    CONSTRAINT ck_event_request_decided CHECK ((status = 'PENDING') = (decided_at IS NULL))
);
-- one live request per phone per event
CREATE UNIQUE INDEX uq_event_request_live ON event_request (event_id, host_phone) WHERE status IN ('PENDING', 'APPROVED');
CREATE INDEX ix_event_request_event ON event_request (event_id, status);

-- the other people in the group (the host is on the request itself)
CREATE TABLE event_request_guest (
    id         uuid PRIMARY KEY,
    request_id uuid          NOT NULL REFERENCES event_request (id) ON DELETE CASCADE,
    position   integer       NOT NULL,
    full_name  varchar(120)  NOT NULL,
    phone      varchar(30),
    email      varchar(254),
    gender     varchar(8)    NOT NULL,
    CONSTRAINT uq_event_request_guest_position UNIQUE (request_id, position),
    CONSTRAINT ck_event_request_guest_gender CHECK (gender IN ('MALE', 'FEMALE'))
);

-- ---- passes: one per person, partial check-in --------------------------------------------------
ALTER TABLE pass ALTER COLUMN guest_id DROP NOT NULL;     -- a friend without a phone has no profile
ALTER TABLE pass ALTER COLUMN guest_phone DROP NOT NULL;
ALTER TABLE pass ADD COLUMN request_id      uuid REFERENCES event_request (id);
ALTER TABLE pass ADD COLUMN gender          varchar(8);
ALTER TABLE pass ADD COLUMN admitted        integer NOT NULL DEFAULT 0;
ALTER TABLE pass ADD COLUMN admitted_male   integer NOT NULL DEFAULT 0;
ALTER TABLE pass ADD COLUMN admitted_female integer NOT NULL DEFAULT 0;

UPDATE pass SET admitted = admits WHERE status = 'CHECKED_IN';

ALTER TABLE pass DROP CONSTRAINT ck_pass_checked_in;
ALTER TABLE pass ADD CONSTRAINT ck_pass_gender CHECK (gender IS NULL OR gender IN ('MALE', 'FEMALE'));
ALTER TABLE pass ADD CONSTRAINT ck_pass_admitted CHECK (admitted BETWEEN 0 AND admits);
-- passes from before this migration have no male/female split, so the split may fall short
ALTER TABLE pass ADD CONSTRAINT ck_pass_admitted_split CHECK (admitted_male >= 0 AND admitted_female >= 0
    AND admitted_male + admitted_female <= admitted);
-- first arrival stamps the time; the pass is used up exactly when everyone it admits is in
ALTER TABLE pass ADD CONSTRAINT ck_pass_checked_in CHECK ((admitted > 0) = (checked_in_at IS NOT NULL)
    AND (status = 'REVOKED' OR (status = 'CHECKED_IN') = (admitted = admits)));

DROP INDEX uq_pass_guest_live;
CREATE UNIQUE INDEX uq_pass_guest_live ON pass (event_id, guest_phone) WHERE status <> 'REVOKED' AND guest_phone IS NOT NULL;
CREATE INDEX ix_pass_request ON pass (request_id);

-- ---- guest emails ------------------------------------------------------------------------------
CREATE TABLE event_notification (
    id              uuid PRIMARY KEY,
    organization_id uuid          NOT NULL,
    request_id      uuid          NOT NULL REFERENCES event_request (id) ON DELETE CASCADE,
    kind            varchar(24)   NOT NULL,
    recipient       varchar(254)  NOT NULL,
    subject         varchar(200)  NOT NULL,
    status          varchar(8)    NOT NULL,
    detail          varchar(500),
    created_at      timestamptz   NOT NULL,
    CONSTRAINT ck_event_notification_status CHECK (status IN ('SENT', 'FAILED', 'SKIPPED'))
);
CREATE INDEX ix_event_notification_request ON event_notification (request_id, created_at);
