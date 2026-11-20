# Velvet

Reservations and guest management for restaurant and nightlife groups in Egypt and MENA, by **Werkhaus**.
A venue's reservations team runs service from Velvet: time slots, tables, guest requests, walk-ins, check-in, no-shows and guest profiles.

> **Status: v1 complete (phase 6).** `docker compose up` runs the whole product:
> - the public booking page
> - the staff app (service view, tables, guests, events, door scanner)
> - the admin pages
> - six Spring Boot services behind one gateway
>
> Every business rule BR-01 to BR-14 is enforced and tested.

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
| **Staff app** (sign in with a seed login below) | http://localhost:3000/app |
| **Guest booking page** (Lune Rooftop) | http://localhost:3000/book/demo-hospitality/lune-rooftop |
| Guest: view or cancel a booking | http://localhost:3000/book/cancel |
| **Event page** (demo event, once published) | http://localhost:3000/e/nile-sessions |
| Door scanner (event passes) | http://localhost:3000/app/door |
| API (gateway) | http://localhost:8080 |
| Eureka dashboard | http://localhost:8761 |
| Swagger UI (all services, via gateway) | http://localhost:8080/swagger-ui.html: sign in, click **Authorize**, paste the token. SUPER_ADMIN sets the `X-Organization-Id` field on each call. |
| Health of a service, via gateway | `http://localhost:8080/health/<service-name>` |
| Emails sent to guests (Mailpit) | http://localhost:8025 |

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
- About 30 demo reservations in every status, for today and tomorrow. Booking **`DEM0C0DE`** (tomorrow, Lune Rooftop, phone `0100 222 3344`) is there to try public lookup and cancellation.
- Four cancellation messages: Fully booked, Private event, Weather (outdoor), At guest's request.
- Demo invite code: **`DEMO-JOIN-26`**. Dashes and letter case are ignored.
- Demo organization ID: `00000000-0000-4000-a000-000000000001`.

These accounts come from `VELVET_SEED_DEMO=true` and the passwords in `docker-compose.yml`. Production sets only `VELVET_SUPERADMIN_EMAIL` and `VELVET_SUPERADMIN_PASSWORD`, with real values.

**Start empty instead:** set `VELVET_SEED_DEMO=false` in `.env`, then `docker compose down -v && docker compose up -d` (this deletes all local data). Only the super admin exists; sign in as them and create the first hospitality group with its admin from the start screen.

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

### Reservations

The lifecycle is an explicit state machine (`ReservationStatus`). Any move not listed below returns 409.

```
(new) ──public──▶ REQUESTED ──approve──▶ CONFIRMED ──check-in──▶ ARRIVED ──complete──▶ COMPLETED
(new) ──direct──▶ CONFIRMED                 │  └──no-show──▶ NO_SHOW
(new) ──walk-in─────────────────────────────────────────────▶ ARRIVED
REQUESTED ──▶ DECLINED | CANCELLED          CONFIRMED ──▶ CANCELLED
```

**Rules and the error codes they return**

| Rule | Error |
| --- | --- |
| BR-01: slot must run on the date | 400 |
| BR-02: capacity | 409 |
| BR-03: one active reservation per table per slot | 409 |
| BR-04: party fits the table | 400 |
| BR-05: booking window | 400 |
| BR-06: blacklisted guest declined automatically | 403 |
| BR-07: only requests can be approved or declined | 409 |
| BR-08: no-show only from CONFIRMED, after the grace period | 409 |
| BR-09: automatic blacklist after repeated no-shows | n/a (applied automatically) |
| BR-10: attendance adds up (men + women ≥ 1); hosts may admit more than booked, and the difference is audited | 400 |
| BR-12: phone normalization | 400 |
| BR-13: one active booking per phone per slot | 409 |

**What staff can do with a reservation**

- **Approve** a request onto a table; it becomes CONFIRMED.
- **Book directly** (phone or DM); it is CONFIRMED immediately.
- **Add a walk-in**; it is ARRIVED immediately. It goes into the slot running now, including last night's slot if that runs past midnight, otherwise the next slot today.
- **Check in** a confirmed booking with the male and female head count.
- **Mark a no-show**, at least 15 minutes after the arrival time.
- **Complete** a seated reservation; this frees the table.
- **Cancel** by picking an admin-written message. Agents can cancel only before the slot starts; admins can cancel at any time.

**Covers and capacity**

- Pending requests **hold covers**. The dashboard shows pending, confirmed and seated covers separately.
- Guests with a high-caliber category (e.g. VIP) are **confirmed automatically** on the smallest free table that fits, when there is room.

**Why double-booking is impossible**

- **Capacity (BR-02).** One counter row per venue, slot and date is locked (`SELECT … FOR UPDATE`) for every change in covers.
- **Same table (BR-03).** A partial unique index allows only one active reservation per table per slot.
- **Same phone (BR-13).** A partial unique index allows only one active booking per phone per slot.
- **Proven by test.** Ten agents approving onto the same table at the same moment: exactly one wins. Twenty bookings racing for a 20-cover slot: never more than capacity.

**Guests**

- A guest looks up or cancels a booking with its **8-character code plus the phone** it was made with. Codes come from a secure random generator (about 10¹² possibilities), so they can't be guessed.
- Notifications go out **after commit**, so a guest is never told about a booking that rolled back: request received, confirmed, declined, cancelled, and a reminder 3 hours before the slot.
- Messages go through a `NotificationPort` with logging and email adapters. WhatsApp and SMS adapters plug into the same interface.
- Public booking requests are rate-limited **per IP and per phone**: 5 quickly, then 1 per minute.

**Smoke test**

With the stack running, `./scripts/smoke-test.sh` runs 31 end-to-end checks through the gateway, including a deliberate guest-service outage. Set `SKIP_OUTAGE=1` to skip the outage check.

### Events and passes

- Admins create **events** at a venue, in the venue's time zone; an event may run past midnight.
- **Public page** (`/e/{slug}`). An admin publishes it and sets whether each request needs approval, the largest group, and the house rules.
  - Guests name **everyone in their group**: the host gives name, phone, email and gender; each friend gives name and gender, phone optional. They accept the house rules.
  - The host's phone goes through guest-service (BR-12 format, BR-06 blacklist) as a service call, and one phone holds one live request per event.
  - Waiting requests don't hold places, so a curated night can collect more requests than it has room for.
- **Approval** (admins and agents). Approving issues **one pass per person** and emails the host every pass, as a QR code, the 8-character code and a link to `/pass/{token}`. Friends who gave an email get their own. Rejecting emails the host, with a reason if one was given.
  - With approval switched off, a request gets its passes at once, while places last.
  - Every email attempt is recorded (sent / failed / switched off) and shown on the request.
- Staff can still **issue a pass by hand**; such a pass may admit a group.
- **What a pass carries.** The QR holds a 256-bit random token; the 8-character code is the fallback for typing.
- **BR-11: a pass admits its people only on its event's date**, and never more people than it holds. Late events keep admitting past midnight until they end.
  - The door can admit **part of a group** now and the rest later, counting men and women.
  - Admitting is a single conditional `UPDATE … WHERE admitted + n <= admits`, so simultaneous scans can never let in more people than the pass holds.
  - A refused scan says why: already used (with the time), revoked, cancelled, or for another date.
- **The Door screen** takes any code a guest shows:
  - **Event pass, one person:** a pass for one known person lets them straight in, unless their group still has to pay.
  - **Group pass:** asks how many men and women are coming in.
  - **Table booking code:** opens the normal check-in, warning if it isn't for today or isn't confirmed.

  It works with a handheld scanner, a typed code, or the device camera (browsers with QR detection, e.g. Chrome on Android).

- **Ticket types.** Each has a name, a price (0 for free / FOC), an optional own limit, and a "most per request". A hidden type is never shown on the page; only a **passcode** unlocks it.
  - A ticket's price can't change once passes have been issued at it (409).
  - Passcodes are case-insensitive, may have a use limit, and each request counts as one use. A rejected request gives its use back. Uses are taken with a conditional `UPDATE`, so two guests can't both take the last one.
- **Door rules**, checked when a group asks (staff-issued passes aren't limited):
  - **Gender rule:** anyone, mixed groups only (no all-male groups), or at least as many women as men.
  - **Minimum age:** the host confirms everyone is old enough; the page and emails say to bring ID.
- **Pay at the door.** A request with paid tickets carries the total due (`UNPAID`). Staff mark it paid on the request or at the Door, which shows the amount to collect for the host's group before letting anyone in. Free requests are `NONE`.
- **Event overview** (`GET /api/events/{id}/dashboard`): confirmed against places, paid, FOC, waiting approval, waiting payment, sales and the amount still to collect, people inside (men and women), the gender split, a row per ticket type, and seated vs standing.
- **Event night on the floor plan.** Staff give each group a table on the venue's map (event → Floor plan: pick a group, tap a free table). A group is a request (all its passes) or a pass issued by hand; a big group can take several tables.
  - One group per table per event (unique index, 409 naming who has it). The table must be one of the venue's active tables, checked with venue-service.
  - Rejecting a request or revoking a hand-issued pass frees its tables.
  - The Door shows the guest's table(s), the approval email names them, and the overview splits people into seated (their group has a table) and standing.
  - The Tables screen shows event groups on their tables for any slot that overlaps the event (`GET /api/venues/{id}/events/tables?date=`).

### Floor plan

- Each table can have a spot on its area's plan: position and size in % of the plan, square or round, and a rotation. Percentages keep the layout's shape on any screen; the plan keeps the drawing's proportions.
- **Venue setup → Floor plan:** drag tables into place, resize from the corner (Shift keeps them square), rotate, or take them off the plan; arrow keys and R work too. `PUT /api/venues/{id}/areas/{areaId}/layout` saves an area in one go (all or nothing).
- **Drawing:** an optional PNG or JPEG per area, up to 3 MB and 6000 px a side, stored in Postgres. Uploads are decoded to check they really are PNG/JPEG, whatever they claim to be.
- Moving a table to another area takes it off the plan, since its spot belonged to the old drawing.

### Service-to-service calls

- Calls between services use OpenFeign, addressed by Eureka name, with a Resilience4j circuit breaker. Each call forwards the caller's token, organization and correlation ID.
- When no staff member is involved, as with a guest's public booking, reservation-service uses a 5-minute **service token** from identity-service. That token is scoped to one organization and only accepted on `/internal/**`.
- A downstream 4xx keeps its code; for example, a BR-12 from guest-service reaches the client as BR-12.
- If a dependency is down or slow, the caller answers **503 SERVICE_UNAVAILABLE** and writes nothing: remote calls always happen before local writes.

## Frontend on Vercel, backend on this machine (demo)

The frontend can run on Vercel while the backend runs in Docker here. Vercel forwards `/api/*` to the gateway, so the browser only ever talks to the Vercel site and the sign-in cookie stays first-party.

1. Expose the gateway over HTTPS, for example `cloudflared tunnel --url http://localhost:8080` (prints an `https://….trycloudflare.com` address that changes each time you start it; a named Cloudflare tunnel or an ngrok static domain keeps one address).
2. In `.env`, allow the Vercel site: `VELVET_CORS_ORIGINS=http://localhost:3000,https://your-app.vercel.app`, then `docker compose up -d`.
3. In the Vercel project (root directory `frontend`), set `VELVET_BACKEND_URL` to the tunnel address and `NEXT_PUBLIC_API_URL` to the Vercel site's own address, then redeploy.

This machine has to be on, with Docker and the tunnel running, for the Vercel site to work. For a real deployment, host the backend (gateway, services, Postgres, Redis) on a server instead.

## Frontend

A Next.js (App Router) + TypeScript + Tailwind app in `frontend/`. It talks **only to the gateway**.

**Screens**

| Area | Path | What's there |
| --- | --- | --- |
| Guest booking | `/book/[org]/[venue]` | Mobile first: date, time, guests, details. Ends on a "place card" showing the booking code. |
| Guest manage | `/book/cancel` | Booking code plus phone: view or cancel. |
| Staff | `/app` | Venue switcher (assigned venues only), date and slot. **Service bar**: covers seated, confirmed and pending against capacity, plus tables reserved, arrived and walk-ins. **Requests queue**: approve on a table, or decline. **Reservations**: status filters, search, and per-row actions (check in with men/women counts, no-show, complete, cancel with message preview, history). Walk-in and new booking are reachable from anywhere. |
| Staff | `/app/tables` | Every table by room, with its state in the slot, as the floor plan or a grid. Event groups show on their tables. Tap a free table to seat a walk-in there. |
| Staff | `/app/guests` | Search, category, labels (create and attach), notes, booking history. Blacklist and un-blacklist for admins. |
| Admin | `/app/admin/setup` | Details and booking rules, time slots (past midnight allowed), rooms and tables, the floor plan editor, closed dates, the no-show limit. |
| Admin | `/app/admin/staff`, `/invites`, `/messages` | Staff approvals and venue assignments, invite codes, cancellation messages with a live preview. |
| Operator | `/app` as SUPER_ADMIN | Choose the organization to work in. Every action there is audited as SUPER_ADMIN. |

**How it works**

- **Sessions.** The access token is kept in memory only. Sessions survive reloads through the httpOnly refresh cookie, with a silent refresh before the token expires.
- **Live views.** The service bar, lists and tables refresh every 10 s while open.
- **Actions follow the server.** The actions offered on a reservation come from the server's state machine (`allowedNext`).
- **i18n-ready.** Every string lives in `messages/en.json`, served through `next-intl`. Layouts use logical CSS properties, so adding `messages/ar.json` switches to Arabic with right-to-left layout.
- **Design.** Velvet `#4A1426`, ink `#141214`, linen `#F7F3EE` and gold `#B08D57`. Bodoni Moda appears only where the brand speaks: venue names and the booking code. Instrument Sans with tabular figures carries everything a host reads at speed.
  - Touch targets are 48 px or larger, focus rings are visible, and reduced motion is respected.
  - Status colours are distinct and always paired with a word, so color is never the only signal.

**Developing the frontend**

```bash
cd frontend
cp .env.example .env.local   # NEXT_PUBLIC_API_URL=http://localhost:8080
npm ci
npm run dev                  # http://localhost:3000, against the running gateway
npm run typecheck && npm run check:i18n && npm run build
```

## Postman

`docs/velvet.postman_collection.json` holds 74 requests through the gateway, with the environment in `docs/velvet.postman_environment.json`.

- **Variables.** Everything goes through `{{baseUrl}}` and authenticates with `{{token}}`. The sign-in requests set `{{token}}` (the admin) plus `{{agentToken}}` and `{{superToken}}`.
- **Organization.** It's grouped by service. Each group has working calls (✓) and deliberate failures (✗) whose tests assert the documented status and error code (BR-xx).
- **Order matters.** Requests pass IDs to each other (booking code, reservation, table, event, pass), so run the collection in order against the demo stack:

```bash
npx newman run docs/velvet.postman_collection.json -e docs/velvet.postman_environment.json
```

Sign-in is rate-limited per IP: a burst of 10, then 1 per second. Straight after another login-heavy run, such as the smoke test, give it about 15 seconds first, or a few requests will get `429 RATE_LIMITED` as designed.

**The collection is generated.** To change it, edit `scripts/generate-postman.py`, not the JSON; CI fails if the two disagree.

## Continuous integration

`.github/workflows/ci.yml` runs on every push and pull request:

- **backend:** `./mvnw verify` runs every unit and Testcontainers integration test, including the concurrency and tenant-isolation tests.
- **frontend:** type check, translation-key check, production build.
- **consistency:** `docker-compose.yml` is valid, and the Postman collection matches its generator.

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
4. **reservation-service** ✅: availability, requests, direct bookings, walk-ins, state machine, every business rule, concurrency guarantees, service tokens, audit, dashboard, cancellation templates, email via Mailpit, per-phone rate limit, smoke test.
5. **Frontend** ✅: public booking flow, staff app (service bar, requests, reservations, tables, walk-ins, guests), admin pages.
6. **event-service, Swagger polish, Postman, CI** ✅:
   - events, passes, one-time QR check-in (BR-11), door scanner
   - organization header and hidden internal endpoints in Swagger
   - 74-request Postman collection
   - GitHub Actions workflow
