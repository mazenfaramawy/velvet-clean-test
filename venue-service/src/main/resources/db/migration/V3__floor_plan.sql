-- Floor plan: where each table sits on its area's plan, and an optional drawing of the area behind it.
-- Positions are percentages of the plan (x and width of its width, y and height of its height), so the
-- layout keeps its shape on any screen. A table with no position is simply "not on the plan".

ALTER TABLE dining_table
    ADD COLUMN pos_x    numeric(5, 2),
    ADD COLUMN pos_y    numeric(5, 2),
    ADD COLUMN width    numeric(5, 2),
    ADD COLUMN height   numeric(5, 2),
    ADD COLUMN shape    varchar(8) NOT NULL DEFAULT 'SQUARE',
    ADD COLUMN rotation integer    NOT NULL DEFAULT 0;

ALTER TABLE dining_table
    ADD CONSTRAINT ck_table_shape CHECK (shape IN ('SQUARE', 'ROUND')),
    ADD CONSTRAINT ck_table_rotation CHECK (rotation >= 0 AND rotation < 360),
    -- placed completely, or not at all
    ADD CONSTRAINT ck_table_placed CHECK (
        (pos_x IS NULL AND pos_y IS NULL AND width IS NULL AND height IS NULL)
        OR (pos_x IS NOT NULL AND pos_y IS NOT NULL AND width IS NOT NULL AND height IS NOT NULL)),
    ADD CONSTRAINT ck_table_geometry CHECK (pos_x IS NULL OR (
        pos_x >= 0 AND pos_y >= 0 AND width >= 1 AND height >= 1
        AND width <= 60 AND height <= 60 AND pos_x + width <= 100 AND pos_y + height <= 100));

-- One drawing per area (PNG or JPEG), with its pixel size so the plan keeps the drawing's proportions.
CREATE TABLE area_plan (
    id              uuid PRIMARY KEY,
    organization_id uuid        NOT NULL,
    venue_id        uuid        NOT NULL REFERENCES venue (id),
    area_id         uuid        NOT NULL REFERENCES area (id),
    content_type    varchar(20) NOT NULL,
    width_px        integer     NOT NULL,
    height_px       integer     NOT NULL,
    image           bytea       NOT NULL,
    created_at      timestamptz NOT NULL,
    updated_at      timestamptz NOT NULL,
    CONSTRAINT ck_area_plan_type CHECK (content_type IN ('image/png', 'image/jpeg')),
    CONSTRAINT ck_area_plan_size CHECK (width_px > 0 AND height_px > 0)
);
CREATE UNIQUE INDEX uq_area_plan_area ON area_plan (area_id);
CREATE INDEX ix_area_plan_venue ON area_plan (venue_id);
