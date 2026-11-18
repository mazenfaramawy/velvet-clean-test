# Velvet

Reservations and guest management for restaurant and nightlife groups in Egypt and MENA, by **Werkhaus**.
A venue's reservations team runs service from Velvet: time slots, tables, guest requests, walk-ins, check-in, no-shows and guest profiles.

> **Status: Phase 2 (identity).** Infrastructure plus staff accounts: organizations, invite sign-up, approval, login and RS256 tokens.
> Venues, guests and reservations arrive in the next phases (see [Roadmap](#roadmap)).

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
3. venue-service + guest-service: CRUD, scoping, phone normalization (E.164), find-or-create, labels, blacklist.
4. reservation-service: availability, requests, bookings, walk-ins, state machine, all BRs, concurrency, Feign + Resilience4j, audit, dashboard, cancellation templates + email.
5. Frontend: public booking flow, staff dashboard, admin pages.
6. event-service, Swagger polish, Postman collection, CI.
