#!/usr/bin/env bash
# One database, one schema per service, one login role per service.
# Each role owns only its schema, so a service cannot read another service's tables.
set -euo pipefail

create_service_schema() {
  local schema="$1" role="$2" password="$3"
  psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" \
       -v role="$role" -v pw="$password" -v schema="$schema" -v dbname="$POSTGRES_DB" <<'SQL'
CREATE ROLE :"role" LOGIN PASSWORD :'pw';
CREATE SCHEMA IF NOT EXISTS :"schema" AUTHORIZATION :"role";
ALTER ROLE :"role" SET search_path = :"schema";
GRANT CONNECT ON DATABASE :"dbname" TO :"role";
SQL
}

psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" -v dbname="$POSTGRES_DB" <<'SQL'
REVOKE ALL ON SCHEMA public FROM PUBLIC;
REVOKE ALL ON DATABASE :"dbname" FROM PUBLIC;
SQL

create_service_schema identity    identity_svc    "$IDENTITY_DB_PASSWORD"
create_service_schema venue       venue_svc       "$VENUE_DB_PASSWORD"
create_service_schema guest       guest_svc       "$GUEST_DB_PASSWORD"
create_service_schema reservation reservation_svc "$RESERVATION_DB_PASSWORD"
create_service_schema event       event_svc       "$EVENT_DB_PASSWORD"
