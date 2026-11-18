# Velvet

Reservations and guest management for restaurant and nightlife groups in Egypt and MENA, by **Werkhaus**.
A venue's reservations team runs service from Velvet: time slots, tables, guest requests, walk-ins, check-in, no-shows and guest profiles.

> **Status: Phase 3 (venues and guests).** Staff accounts, venue setup (areas, tables, slots, blackout dates, policies) and guest profiles (phone matching, labels, notes, blacklist) are in place.
> Reservations arrive in phase 4 (see [Roadmap](#roadmap)).

---

## Architecture

```
                        ┌──────────────────────────┐
  Browser / Postman ──▶ │  api-gateway  :8080      │  JWT check · CORS · rate limit (Redis) · correlation ID
                        └────────────┬─────────────┘
                                     │ lb://<service> (resolved via Eureka)
     ┌──────────────┬────────────────┼────────────────┬──────────────────┐
     ▼              ▼                ▼                ▼                  ▼
 identity :8081  venue :8082     guest :8083    reservation :8084   event :8085
     │              │                │                │                  │
     └──────────────┴──── PostgreSQL 16 (one DB, one schema + role per service) ──┘

 eureka-server :8761 (registry)      redis (gateway rate limiter)
```

| Service | Port | Owns |
| --- | --- | --- |
| `eureka-server` | 8761 | Service registry |
| `api-gateway` | 8080 | The only entry point: routing, JWT validation, CORS, rate limiting on public endpoints |
| `identity-service` | 8081 | Organizations, staff, roles, venue assignments, invite codes, sign-up + approval, login, RS256 JWT |
| `venue-service` | 8082 | Venues, areas, tables, weekday slots, blackout dates, capacity, policies |
| `guest-service` | 8083 | Guest profiles (phone, unique per org), categories, tags, notes, counters, blacklist |
| `reservation-service` | 8084 | Requests, bookings, walk-ins, status lifecycle, attendance, booking codes, audit, dashboard |
| `event-service` | 8085 | Events, passes, one-time QR check-in |

Only the gateway (8080), Eureka (8761) and Postgres (5432) are published to the host. The services are reachable only through the gateway.

### Shared `common` module

Every service gets the following from `common`, through Spring Boot auto-configuration:

- **One error format** for every service and the gateway:
  ```json
  {"status": 409, "code": "BR-03", "message": "Table already booked in this slot", "errors": {}, "timestamp": "2026-11-18T19:00:00Z"}
  ```
  Business rules keep their spec IDs (`BR-01` … `BR-14`). See `ErrorCode`.
- **JWT resource server.** Each service re-validates the RS256 token (defense in depth). The token is turned into a `VelvetPrincipal`: user, organization, role and assigned venues.
- **Tenant scoping.**
  - `CurrentUser.organizationId()` comes from the token, never from the request.
  - SUPER_ADMIN picks an organization per request with `X-Organization-Id`.
  - `@PreAuthorize("@venueAccess.canAccess(#venueId)")` limits AGENTs to their assigned venues.
- **Correlation IDs.** `X-Correlation-Id` is created at the gateway, put in the MDC, forwarded on Feign calls and echoed on every response.
- **AOP:**
  - `@LogExecutionTime` (`@Around`) times a method.
  - `@Audited` (`@AfterReturning`) sends audit events to the service's `AuditSink`.
  - Business-rule rejections are logged once with their BR code (`@AfterThrowing`).
- **JSON logs** in Logstash format, with a shared baseline config in `velvet-defaults.yml` that each service can override.

## Run it

Requirements: Docker with Compose v2. Java 21 is only needed to build or test outside Docker.

```bash
cp .env.example .env        # optional for local use; compose has local-only fallbacks
docker compose up --build   # first build takes a few minutes (Maven dependencies)
```

| What | URL |
| --- | --- |
| API (gateway) | http://localhost:8080 |
| Eureka dashboard | http://localhost:8761 |
| Swagger UI (all services, via gateway) | http://localhost:8080/swagger-ui.html |
| Health of a service, via gateway | `http://localhost:8080/health/<service-name>` |

### Seed logins (local stack only)

| Role | Email | Password | Notes |
| --- | --- | --- | --- |
| SUPER_ADMIN | `superadmin@velvet.test` | `Velvet-Super-2026` | Werkhaus operator. Choose an organization with the `X-Organization-Id` header |
| ADMIN | `admin@demo.velvet.test` | `Velvet-Demo-2026` | Demo Hospitality Group |
| AGENT | `nour@demo.velvet.test` | `Velvet-Demo-2026` | Lune Rooftop + Cedar House |
| AGENT | `karim@demo.velvet.test` | `Velvet-Demo-2026` | Cedar House |
| AGENT (pending) | `youssef@demo.velvet.test` | `Velvet-Demo-2026` | Login answers `403 BR-14` until an admin approves |

- Demo venues: **Lune Rooftop** (`lune-rooftop`) and **Cedar House** (`cedar-house`). Each has an indoor and an outdoor area, 18 tables, and the slots Brunch 16:00–19:00, Slot 1 19:00–22:00 and Slot 2 22:00–00:00, every day.
- 30 demo guests in the categories VIP (high caliber), Regular and New, with labels and visit history. One guest, Hazem Salah, was blacklisted automatically after 3 no-shows.
- Demo invite code: **`DEMO-JOIN-26`**. Dashes and letter case are ignored.
- Demo organization ID: `00000000-0000-4000-a000-000000000001`.

These accounts come from `VELVET_SEED_DEMO=true` and the passwords in `docker-compose.yml`. Production sets only `VELVET_SUPERADMIN_EMAIL` and `VELVET_SUPERADMIN_PASSWORD`, with real values.

### How sign-in works

- `POST /api/auth/login` returns a 15-minute **access token** (RS256 JWT) in the response body. A 14-day **refresh token** is set as an httpOnly cookie, scoped to `/api/auth`.
- The token carries `org`, `role` and, for agents, `venues`. Every service authorizes from the token without calling identity-service.
- `POST /api/auth/refresh` rotates the refresh token on every use. Reusing an old refresh token is treated as theft: the whole session chain is revoked.
- Venue changes, deactivation and organization suspension take effect within 15 minutes for open sessions (at the next refresh), and immediately for new logins.
- The signing key is generated into the `identity-keys` volume on first local start. In production, mount `private.pem` and `public.pem` at `/keys` and set `VELVET_JWT_GENERATE_IF_MISSING=false`. The public key is published at `/.well-known/jwks.json`.
- Login, sign-up and refresh are rate-limited per IP (burst of 10, then 1 per second). Public endpoints allow a burst of 20, then 5 per second.
- After 10 wrong passwords in a row, an account locks for 15 minutes from any IP (`429 ACCOUNT_LOCKED`). An admin can lift the lock early with `POST /api/staff/{id}/unlock`.

### Venues, slots and time

- Each venue has its own time zone, `Africa/Cairo` by default.
- Every instant is stored in UTC. Slot windows are computed in the venue's local time, including daylight-saving changes; Egypt observes DST again since 2023.
- A slot belongs to the date it **starts** on. When its end time is at or before its start time (`22:00 → 02:00`, `22:00 → 00:00`), it ends the next day.
- Active slots of one venue cannot overlap. This is checked across midnight and across the Sunday → Monday wrap, so every moment belongs to at most one slot.
- Slots, tables, areas and venues are **archived**, never deleted, so existing reservations keep pointing at them.
- The policy per venue covers capacity (BR-02), the booking window in days (BR-05, default 30), the no-show grace period (BR-08, default 15 minutes) and auto-confirm for high-caliber guests.

### Guests

- A guest is identified by phone number (BR-12). Any format (`0100 123 4567`, `+20 100…`, `0020…`) is normalized to E.164, `+201001234567`, before lookup. There is one profile per phone per organization.
- Admins and agents can create **labels** and attach them, then filter guests by label, category, blacklist status, or name/phone search.
- Only admins can blacklist or un-blacklist. A guest is blacklisted automatically on reaching the organization's no-show threshold (BR-09, default 3). Every change is audited.
- Visit and no-show counting is idempotent per reservation, so a retry never double-counts.

### Service-to-service calls

- Calls between services use OpenFeign, addressed by Eureka name, with a Resilience4j circuit breaker. Each call forwards the caller's token, organization and correlation ID.
- A downstream 4xx keeps its code; for example, a BR-12 from guest-service reaches the client as BR-12.
- If a dependency is down or slow, the caller answers **503 SERVICE_UNAVAILABLE** and writes nothing: remote calls always happen before local writes.

## Build & test

```bash
./mvnw verify          # unit tests + Testcontainers integration tests (needs Docker)
```

- `*Test` classes are unit and slice tests (Surefire).
- `*IT` classes boot a whole service against a real Postgres 16 container (Failsafe).

On macOS with Colima, point Testcontainers at the Colima socket:

```bash
export DOCKER_HOST=unix://$HOME/.colima/default/docker.sock
export TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=/var/run/docker.sock
```

## Repository layout

```
common/               shared error format, security, tenant scoping, correlation, AOP, defaults
eureka-server/        service registry
api-gateway/          Spring Cloud Gateway: routes, JWT, CORS, rate limiting, error format
identity-service/     ┐
venue-service/        │ Controller → Service → Repository, DTOs in/out, Flyway per schema
guest-service/        │
reservation-service/  │
event-service/        ┘
docker/postgres/      creates one schema + login role per service
docker-compose.yml    whole system
```

## Roadmap

1. **Skeleton** ✅: modules, `common`, Eureka, gateway, Postgres + Redis, health per service.
2. **identity-service** ✅: organizations, invite codes, sign-up → PENDING → approval, login, RS256 JWT, refresh rotation, SUPER_ADMIN seed.
3. **venue-service + guest-service** ✅: venue setup, slots across midnight, blackout dates, policies, public venue page, E.164 find-or-create, labels, notes, blacklist, BR-09, per-account login lockout.
4. reservation-service: availability, requests, bookings, walk-ins, state machine, all BRs, concurrency, Feign + Resilience4j, audit, dashboard, cancellation templates + email.
5. Frontend: public booking flow, staff dashboard, admin pages.
6. event-service, Swagger polish, Postman collection, CI.
