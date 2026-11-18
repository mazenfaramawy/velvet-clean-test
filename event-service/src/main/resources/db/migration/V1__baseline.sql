-- Baseline for the "event" schema, owned exclusively by event-service.
-- Domain tables are added by later migrations (phase 6).
COMMENT ON SCHEMA event IS 'event-service: Events, passes and one-time QR check-in.';
