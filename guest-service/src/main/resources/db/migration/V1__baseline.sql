-- Baseline for the "guest" schema, owned exclusively by guest-service.
-- Domain tables are added by later migrations (phase 3).
COMMENT ON SCHEMA guest IS 'guest-service: Guest profiles (phone-identified, unique per organization), categories, tags, notes, visit/no-show counters, blacklist.';
