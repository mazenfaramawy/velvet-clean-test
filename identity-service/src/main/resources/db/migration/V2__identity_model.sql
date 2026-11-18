-- identity-service domain: organizations, staff, venue assignments, invite codes, refresh tokens, audit.

CREATE TABLE organization (
    id                          uuid PRIMARY KEY,
    name                        varchar(120) NOT NULL,
    slug                        varchar(60)  NOT NULL,
    timezone                    varchar(64)  NOT NULL DEFAULT 'Africa/Cairo',
    status                      varchar(16)  NOT NULL DEFAULT 'ACTIVE',
    no_show_blacklist_threshold integer      NOT NULL DEFAULT 3,
    created_at                  timestamptz  NOT NULL,
    updated_at                  timestamptz  NOT NULL,
    CONSTRAINT uq_organization_slug UNIQUE (slug),
    CONSTRAINT ck_organization_slug CHECK (slug ~ '^[a-z0-9]+(-[a-z0-9]+)*$'),
    CONSTRAINT ck_organization_status CHECK (status IN ('ACTIVE', 'SUSPENDED')),
    CONSTRAINT ck_organization_threshold CHECK (no_show_blacklist_threshold BETWEEN 1 AND 50)
);

CREATE TABLE staff_user (
    id              uuid PRIMARY KEY,
    organization_id uuid         REFERENCES organization (id),
    email           varchar(254) NOT NULL,
    password_hash   varchar(100) NOT NULL,
    full_name       varchar(120) NOT NULL,
    phone           varchar(20),
    role            varchar(16)  NOT NULL,
    status          varchar(16)  NOT NULL,
    token_version   integer      NOT NULL DEFAULT 0,
    last_login_at   timestamptz,
    approved_at     timestamptz,
    approved_by     uuid,
    created_at      timestamptz  NOT NULL,
    updated_at      timestamptz  NOT NULL,
    CONSTRAINT uq_staff_user_email UNIQUE (email),
    CONSTRAINT ck_staff_user_email_lower CHECK (email = lower(email)),
    CONSTRAINT ck_staff_user_role CHECK (role IN ('SUPER_ADMIN', 'ADMIN', 'AGENT')),
    CONSTRAINT ck_staff_user_status CHECK (status IN ('PENDING', 'ACTIVE', 'DEACTIVATED')),
    -- SUPER_ADMIN is the only user without an organization
    CONSTRAINT ck_staff_user_org CHECK ((role = 'SUPER_ADMIN') = (organization_id IS NULL))
);
CREATE INDEX ix_staff_user_org_status ON staff_user (organization_id, status);

CREATE TABLE venue_assignment (
    user_id         uuid        NOT NULL REFERENCES staff_user (id) ON DELETE CASCADE,
    venue_id        uuid        NOT NULL,
    organization_id uuid        NOT NULL REFERENCES organization (id),
    created_at      timestamptz NOT NULL,
    PRIMARY KEY (user_id, venue_id)
);
CREATE INDEX ix_venue_assignment_org ON venue_assignment (organization_id);

CREATE TABLE invite_code (
    id              uuid PRIMARY KEY,
    organization_id uuid        NOT NULL REFERENCES organization (id),
    code            varchar(16) NOT NULL,
    label           varchar(80),
    role            varchar(16) NOT NULL DEFAULT 'AGENT',
    max_uses        integer,
    uses            integer     NOT NULL DEFAULT 0,
    expires_at      timestamptz,
    revoked_at      timestamptz,
    created_by      uuid        NOT NULL,
    created_at      timestamptz NOT NULL,
    CONSTRAINT uq_invite_code UNIQUE (code),
    CONSTRAINT ck_invite_role CHECK (role = 'AGENT'),
    CONSTRAINT ck_invite_uses CHECK (uses >= 0 AND (max_uses IS NULL OR (max_uses >= 1 AND uses <= max_uses)))
);
CREATE INDEX ix_invite_code_org ON invite_code (organization_id);

-- Opaque refresh tokens: only the SHA-256 hash is stored. Rotation keeps a "family" so a reused
-- (stolen) token revokes the whole chain.
CREATE TABLE refresh_token (
    id          uuid PRIMARY KEY,
    user_id     uuid        NOT NULL REFERENCES staff_user (id) ON DELETE CASCADE,
    family_id   uuid        NOT NULL,
    token_hash  varchar(64) NOT NULL,
    expires_at  timestamptz NOT NULL,
    revoked_at  timestamptz,
    replaced_by uuid,
    created_at  timestamptz NOT NULL,
    CONSTRAINT uq_refresh_token_hash UNIQUE (token_hash)
);
CREATE INDEX ix_refresh_token_user ON refresh_token (user_id);
CREATE INDEX ix_refresh_token_family ON refresh_token (family_id);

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
CREATE INDEX ix_audit_log_org_at ON audit_log (organization_id, at);
