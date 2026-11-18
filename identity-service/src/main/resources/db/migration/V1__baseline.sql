-- Baseline for the "identity" schema, owned exclusively by identity-service.
-- Domain tables are added by later migrations (phase 2).
COMMENT ON SCHEMA identity IS 'identity-service: Organizations, staff users, roles, venue assignments, invite codes, sign-up + approval, login, RS256 JWT issuing.';
