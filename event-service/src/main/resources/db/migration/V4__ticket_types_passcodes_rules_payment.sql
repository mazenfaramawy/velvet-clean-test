-- event-service, phase 8: ticket types with prices, passcodes for hidden types, door rules
-- (gender mix, minimum age), and pay-at-the-door until online payment.

-- ---- event: rules and currency -----------------------------------------------------------------
ALTER TABLE event ADD COLUMN currency    varchar(3)  NOT NULL DEFAULT 'EGP';
ALTER TABLE event ADD COLUMN min_age     integer     NOT NULL DEFAULT 0;
ALTER TABLE event ADD COLUMN gender_rule varchar(16) NOT NULL DEFAULT 'NONE';
ALTER TABLE event ADD CONSTRAINT ck_event_currency CHECK (currency ~ '^[A-Z]{3}$');
ALTER TABLE event ADD CONSTRAINT ck_event_min_age CHECK (min_age BETWEEN 0 AND 99);
ALTER TABLE event ADD CONSTRAINT ck_event_gender_rule CHECK (gender_rule IN ('NONE', 'MIXED', 'FEMALE_MAJORITY'));

-- ---- ticket types ------------------------------------------------------------------------------
-- An event with no active types works as before: free entry, one kind of pass.
CREATE TABLE event_ticket_type (
    id              uuid PRIMARY KEY,
    organization_id uuid           NOT NULL,
    event_id        uuid           NOT NULL REFERENCES event (id),
    name            varchar(60)    NOT NULL,
    description     varchar(300),
    price           numeric(10, 2) NOT NULL DEFAULT 0,
    capacity        integer,                        -- null: shares the event's places
    max_per_request integer        NOT NULL DEFAULT 10,
    hidden          boolean        NOT NULL DEFAULT false,   -- only with a passcode
    sort_order      integer        NOT NULL DEFAULT 0,
    active          boolean        NOT NULL DEFAULT true,
    version         integer        NOT NULL DEFAULT 0,
    created_at      timestamptz    NOT NULL,
    updated_at      timestamptz    NOT NULL,
    CONSTRAINT ck_ticket_type_price CHECK (price >= 0),
    CONSTRAINT ck_ticket_type_capacity CHECK (capacity IS NULL OR capacity BETWEEN 1 AND 20000),
    CONSTRAINT ck_ticket_type_max CHECK (max_per_request BETWEEN 1 AND 20)
);
CREATE INDEX ix_ticket_type_event ON event_ticket_type (event_id, sort_order);

-- ---- passcodes ---------------------------------------------------------------------------------
CREATE TABLE event_passcode (
    id              uuid PRIMARY KEY,
    organization_id uuid          NOT NULL,
    event_id        uuid          NOT NULL REFERENCES event (id),
    ticket_type_id  uuid          NOT NULL REFERENCES event_ticket_type (id),
    code            varchar(32)   NOT NULL,         -- upper case, compared case-insensitively
    note            varchar(200),
    max_uses        integer,                        -- null: unlimited
    uses            integer       NOT NULL DEFAULT 0,
    active          boolean       NOT NULL DEFAULT true,
    created_at      timestamptz   NOT NULL,
    updated_at      timestamptz   NOT NULL,
    CONSTRAINT uq_passcode_event_code UNIQUE (event_id, code),
    CONSTRAINT ck_passcode_code CHECK (code ~ '^[A-Z0-9-]{3,32}$'),
    CONSTRAINT ck_passcode_uses CHECK (uses >= 0 AND (max_uses IS NULL OR (max_uses >= 1 AND uses <= max_uses)))
);

-- ---- requests: who has which ticket, what's owed -----------------------------------------------
ALTER TABLE event_request ADD COLUMN host_ticket_type_id uuid REFERENCES event_ticket_type (id);
ALTER TABLE event_request ADD COLUMN passcode_id         uuid REFERENCES event_passcode (id);
ALTER TABLE event_request ADD COLUMN amount_due          numeric(10, 2) NOT NULL DEFAULT 0;
ALTER TABLE event_request ADD COLUMN payment_status      varchar(8)     NOT NULL DEFAULT 'NONE';
ALTER TABLE event_request ADD COLUMN paid_at             timestamptz;
ALTER TABLE event_request ADD COLUMN paid_by             uuid;
ALTER TABLE event_request ADD COLUMN age_confirmed       boolean        NOT NULL DEFAULT false;
ALTER TABLE event_request ADD CONSTRAINT ck_event_request_amount CHECK (amount_due >= 0);
ALTER TABLE event_request ADD CONSTRAINT ck_event_request_payment CHECK (payment_status IN ('NONE', 'UNPAID', 'PAID'));
ALTER TABLE event_request ADD CONSTRAINT ck_event_request_paid CHECK ((payment_status = 'PAID') = (paid_at IS NOT NULL));
ALTER TABLE event_request ADD CONSTRAINT ck_event_request_free CHECK ((payment_status = 'NONE') = (amount_due = 0));

ALTER TABLE event_request_guest ADD COLUMN ticket_type_id uuid REFERENCES event_ticket_type (id);

-- ---- passes: their ticket and price (0 = free of charge) ---------------------------------------
ALTER TABLE pass ADD COLUMN ticket_type_id uuid REFERENCES event_ticket_type (id);
ALTER TABLE pass ADD COLUMN price          numeric(10, 2) NOT NULL DEFAULT 0;
ALTER TABLE pass ADD CONSTRAINT ck_pass_price CHECK (price >= 0);
CREATE INDEX ix_pass_ticket_type ON pass (ticket_type_id);
