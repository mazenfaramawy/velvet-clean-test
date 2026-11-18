-- Baseline for the "venue" schema, owned exclusively by venue-service.
-- Domain tables are added by later migrations (phase 3).
COMMENT ON SCHEMA venue IS 'venue-service: Venues, areas, tables, weekday time slots, blackout dates, capacity and venue policies.';
