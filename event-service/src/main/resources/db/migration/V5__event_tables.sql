-- Event night on the floor plan: which group sits at which table. A group is a request (all its passes)
-- or a pass issued by hand. A table holds one group per event; a big group may take several tables.
CREATE TABLE event_table (
    id              uuid PRIMARY KEY,
    organization_id uuid        NOT NULL,
    event_id        uuid        NOT NULL REFERENCES event (id),
    table_id        uuid        NOT NULL,           -- venue-service table (another service: no FK)
    table_label     varchar(20) NOT NULL,           -- as it was when assigned, for the door and emails
    area_name       varchar(60),
    request_id      uuid REFERENCES event_request (id),
    pass_id         uuid REFERENCES pass (id),
    assigned_by     uuid,
    created_at      timestamptz NOT NULL,
    updated_at      timestamptz NOT NULL,
    CONSTRAINT ck_event_table_group CHECK ((request_id IS NULL) <> (pass_id IS NULL))
);
CREATE UNIQUE INDEX uq_event_table ON event_table (event_id, table_id);
CREATE INDEX ix_event_table_request ON event_table (request_id);
CREATE INDEX ix_event_table_pass ON event_table (pass_id);
