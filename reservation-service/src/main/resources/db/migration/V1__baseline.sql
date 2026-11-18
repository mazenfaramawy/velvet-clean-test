-- Baseline for the "reservation" schema, owned exclusively by reservation-service.
-- Domain tables are added by later migrations (phase 4).
COMMENT ON SCHEMA reservation IS 'reservation-service: Requests, bookings, walk-ins, table assignment, status lifecycle, attendance, booking codes, audit log, dashboard.';
