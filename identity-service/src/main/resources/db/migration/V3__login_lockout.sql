-- Per-account brute-force protection.
ALTER TABLE staff_user
    ADD COLUMN failed_login_count integer NOT NULL DEFAULT 0,
    ADD COLUMN locked_until       timestamptz;
