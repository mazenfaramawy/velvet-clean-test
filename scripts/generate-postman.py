#!/usr/bin/env python3
"""Generates docs/velvet.postman_collection.json and docs/velvet.postman_environment.json.

Every request goes through the gateway ({{baseUrl}}) and authenticates with {{token}} (set by the
sign-in requests). Each folder holds working calls (✓) and deliberate failures (✗) whose tests
assert the documented status and error code. Requests run in order and pass ids to each other,
so the whole collection runs end to end against the demo stack:  npx newman run docs/velvet.postman_collection.json -e docs/velvet.postman_environment.json
"""
import json, uuid, pathlib

ROOT = pathlib.Path(__file__).resolve().parent.parent
LUNE = "00000000-0000-4000-a000-000000000101"
ORG = "00000000-0000-4000-a000-000000000001"

def req(name, method, path, body=None, status=200, code=None, tests="", public=False, auth="{{token}}", prerequest=""):
    lines = [f"pm.test('{status}', () => pm.response.to.have.status({status}));"]
    if code:
        lines.append(f"pm.test('error code {code}', () => pm.expect(pm.response.json().code).to.eql('{code}'));")
        lines.append("pm.test('shared error format', () => { const b = pm.response.json(); ['status','code','message','errors','timestamp'].forEach(k => pm.expect(b).to.have.property(k)); });")
    if tests:
        lines.append(tests)
    item = {
        "name": name,
        "event": [{"listen": "test", "script": {"type": "text/javascript", "exec": lines}}],
        "request": {
            "method": method,
            "header": [{"key": "Content-Type", "value": "application/json"}] if body is not None else [],
            "url": {"raw": "{{baseUrl}}" + path, "host": ["{{baseUrl}}"], "path": [p for p in path.split("?")[0].split("/") if p],
                    **({"query": [{"key": kv.split("=")[0], "value": kv.split("=")[1]} for kv in path.split("?")[1].split("&")]} if "?" in path else {})},
            "auth": {"type": "noauth"} if public else {"type": "bearer", "bearer": [{"key": "token", "value": auth, "type": "string"}]},
        },
    }
    if prerequest:
        item["event"].append({"listen": "prerequest", "script": {"type": "text/javascript", "exec": [prerequest]}})
    if body is not None:
        item["request"]["body"] = {"mode": "raw", "raw": json.dumps(body, indent=2, ensure_ascii=False), "options": {"raw": {"language": "json"}}}
    return item

def folder(name, description, items):
    return {"name": name, "description": description, "item": items}

def login(name, email, password, var):
    return req(name, "POST", "/api/auth/login", {"email": email, "password": password}, public=True,
               tests=f"pm.environment.set('{var}', pm.response.json().accessToken); pm.environment.set('token', pm.response.json().accessToken);")

collection = {
    "info": {
        "_postman_id": str(uuid.uuid5(uuid.NAMESPACE_URL, "velvet-postman")),
        "name": "Velvet API (through the gateway)",
        "description": "Every Velvet endpoint, called through the API gateway. Start the stack with `docker compose up` (demo seed on), select the **Velvet local** environment, then run the collection in order. ✓ = expected to succeed, ✗ = deliberate failure with its documented status and error code.",
        "schema": "https://schema.getpostman.com/json/collection/v2.1.0/collection.json",
    },
    "event": [{"listen": "prerequest", "script": {"type": "text/javascript", "exec": [
        "// tomorrow in Cairo (UTC+2/+3) and a fresh phone number per run",
        "if (!pm.environment.get('tomorrow')) { pm.environment.set('tomorrow', new Date(Date.now() + 2*3600e3 + 86400e3).toISOString().slice(0,10)); }",
        "if (!pm.environment.get('phone')) { pm.environment.set('phone', '0101' + Math.floor(1000000 + Math.random()*8999999)); }",
    ]}}],
    "item": [],
}

collection["item"].append(folder("0. Sign in", "Stores {{token}} (and per-role tokens) for the requests that follow.", [
    login("✓ Sign in as agent (Nour)", "nour@demo.velvet.test", "Velvet-Demo-2026", "agentToken"),
    login("✓ Sign in as super admin", "superadmin@velvet.test", "Velvet-Super-2026", "superToken"),
    login("✓ Sign in as admin (Mariam): becomes {{token}}", "admin@demo.velvet.test", "Velvet-Demo-2026", "adminToken"),
]))

collection["item"].append(folder("1. Auth (identity-service)", "Login, session, sign-up.", [
    req("✓ Who am I", "GET", "/api/auth/me", tests="pm.test('admin', () => pm.expect(pm.response.json().role).to.eql('ADMIN'));"),
    req("✗ Wrong password → 401 INVALID_CREDENTIALS", "POST", "/api/auth/login", {"email": "admin@demo.velvet.test", "password": "not-the-password"}, status=401, code="INVALID_CREDENTIALS", public=True),
    req("✗ Pending agent cannot sign in → 403 BR-14", "POST", "/api/auth/login", {"email": "youssef@demo.velvet.test", "password": "Velvet-Demo-2026"}, status=403, code="BR-14", public=True),
    req("✗ Sign-up with an unknown invite → 400", "POST", "/api/auth/signup", {"inviteCode": "NOPE-NOPE-1", "fullName": "New Agent", "email": "new-{{phone}}@demo.velvet.test", "password": "Velvet-Demo-2026"}, status=400, code="INVALID_INVITE_CODE", public=True),
    req("✗ Sign-up with invalid fields → 400 VALIDATION_FAILED", "POST", "/api/auth/signup", {"inviteCode": "", "fullName": "X", "email": "nope", "password": "short"}, status=400, code="VALIDATION_FAILED", public=True),
    req("✗ No token → 401", "GET", "/api/auth/me", status=401, code="UNAUTHORIZED", public=True),
]))

collection["item"].append(folder("2. Organizations & staff (identity-service)", "Super admin manages organizations; admins manage staff and invite codes.", [
    req("✓ Organizations (super admin)", "GET", "/api/organizations", auth="{{superToken}}"),
    req("✗ Organizations as admin → 403", "GET", "/api/organizations", status=403, code="FORBIDDEN"),
    req("✓ Organization settings", "GET", "/api/organization/settings"),
    req("✗ Threshold out of range → 400", "PATCH", "/api/organization/settings", {"noShowBlacklistThreshold": 0}, status=400, code="VALIDATION_FAILED"),
    req("✓ Pending sign-ups", "GET", "/api/staff?status=PENDING"),
    req("✓ Staff as super admin in the demo organization", "GET", "/api/staff", auth="{{superToken}}",
        prerequest=f"pm.request.headers.add({{key: 'X-Organization-Id', value: '{ORG}'}});"),
    req("✗ Staff as super admin without choosing an organization → 400", "GET", "/api/staff", status=400, code="VALIDATION_FAILED", auth="{{superToken}}"),
    req("✗ Staff list as agent → 403", "GET", "/api/staff", status=403, code="FORBIDDEN", auth="{{agentToken}}"),
    req("✗ Approve an agent without venues → 400", "POST", "/api/staff/00000000-0000-4000-a000-000000000923/approve", {"venueIds": []}, status=400, code="VALIDATION_FAILED"),
    req("✓ Create an invite code", "POST", "/api/invite-codes", {"label": "Postman run", "maxUses": 1, "expiresInDays": 1}, status=201),
    req("✓ Invite codes", "GET", "/api/invite-codes"),
]))

collection["item"].append(folder("3. Venues (venue-service)", "Venues, rooms, tables, slots, closed dates, policy; the public venue page.", [
    req("✓ Venues", "GET", "/api/venues"),
    req("✓ Lune Rooftop", "GET", f"/api/venues/{LUNE}"),
    req("✗ Unknown venue → 404", "GET", "/api/venues/11111111-1111-4111-8111-111111111111", status=404, code="NOT_FOUND"),
    req("✗ Create venue with a bad slug → 400", "POST", "/api/venues", {"name": "Bad", "slug": "Not A Slug", "capacity": 10}, status=400, code="VALIDATION_FAILED"),
    req("✓ Rooms", "GET", f"/api/venues/{LUNE}/areas"),
    req("✓ Tables", "GET", f"/api/venues/{LUNE}/tables"),
    req("✗ Table in an unknown room → 404", "POST", f"/api/venues/{LUNE}/tables", {"areaId": "00000000-0000-0000-0000-000000000000", "label": "X1", "minSeats": 2, "maxSeats": 4}, status=404, code="NOT_FOUND"),
    req("✓ Slots", "GET", f"/api/venues/{LUNE}/slots"),
    req("✗ Overlapping slot → 409", "POST", f"/api/venues/{LUNE}/slots", {"name": "Clash", "weekdays": ["MONDAY"], "startTime": "20:00", "endTime": "21:00"}, status=409, code="CONFLICT"),
    req("✓ Schedule tomorrow", "GET", f"/api/venues/{LUNE}/schedule?date={{{{tomorrow}}}}",
        tests="pm.environment.set('slot1', pm.response.json().slots.find(s => s.name === 'Slot 1').id); pm.environment.set('slot2', pm.response.json().slots.find(s => s.name === 'Slot 2').id);"),
    req("✗ Policy with an unknown time zone → 400", "PUT", f"/api/venues/{LUNE}/policy", {"timezone": "Mars/Olympus", "capacity": 90, "bookingWindowDays": 30, "noShowGraceMinutes": 15, "autoConfirmHighCaliber": True}, status=400, code="VALIDATION_FAILED"),
    req("✗ Agent changing setup → 403", "POST", f"/api/venues/{LUNE}/areas", {"name": "Bar", "type": "BAR"}, status=403, code="FORBIDDEN", auth="{{agentToken}}"),
    req("✓ Public venue page", "GET", "/api/public/venues/demo-hospitality/lune-rooftop", public=True),
    req("✗ Public slots in the past → 400 BR-05", "GET", "/api/public/venues/demo-hospitality/lune-rooftop/slots?date=2020-01-01", status=400, code="BR-05", public=True),
]))

collection["item"].append(folder("4. Guests (guest-service)", "Profiles identified by phone (BR-12), labels, notes, blacklist.", [
    req("✓ Search guests", "GET", "/api/guests?q=Laila", tests="pm.environment.set('guestId', pm.response.json().items[0].id);"),
    req("✓ Guest profile", "GET", "/api/guests/{{guestId}}"),
    req("✗ Invalid phone → 400 BR-12", "POST", "/api/guests", {"fullName": "Someone", "phone": "12345"}, status=400, code="BR-12"),
    req("✗ Known phone → 409 with the existing guest id", "POST", "/api/guests", {"fullName": "Laila again", "phone": "0100 111 2233"}, status=409, code="CONFLICT",
        tests="pm.test('points at the profile', () => pm.expect(pm.response.json().errors.guestId).to.eql(pm.environment.get('guestId')));"),
    req("✓ Add a note (agent)", "POST", "/api/guests/{{guestId}}/notes", {"body": "Added from Postman"}, status=201, auth="{{agentToken}}"),
    req("✓ Labels", "GET", "/api/guest-tags"),
    req("✓ Categories", "GET", "/api/guest-categories"),
    req("✗ Agent blacklisting → 403", "POST", "/api/guests/{{guestId}}/blacklist", {"reason": "test"}, status=403, code="FORBIDDEN", auth="{{agentToken}}"),
]))

pub = "/api/public/venues/demo-hospitality/lune-rooftop"
collection["item"].append(folder("5. Reservations (reservation-service)", "Public booking, the host's actions, every business rule.", [
    req("✓ Public availability tomorrow", "GET", f"{pub}/availability?date={{{{tomorrow}}}}&partySize=2", public=True),
    req("✓ Guest requests a table → PENDING", "POST", f"{pub}/reservation-requests",
        {"date": "{{tomorrow}}", "slotId": "{{slot1}}", "partySize": 2, "fullName": "Postman Guest", "phone": "{{phone}}", "email": "postman@example.com"},
        status=201, public=True, tests="pm.environment.set('bookingCode', pm.response.json().bookingCode); pm.test('pending', () => pm.expect(pm.response.json().status).to.eql('PENDING'));"),
    req("✗ Same phone, same slot → 409 BR-13", "POST", f"{pub}/reservation-requests",
        {"date": "{{tomorrow}}", "slotId": "{{slot1}}", "partySize": 2, "fullName": "Postman Guest", "phone": "{{phone}}"}, status=409, code="BR-13", public=True),
    req("✗ Date in the past → 400 BR-05", "POST", f"{pub}/reservation-requests",
        {"date": "2020-01-01", "slotId": "{{slot1}}", "partySize": 2, "fullName": "Late Guest", "phone": "0109 000 0001"}, status=400, code="BR-05", public=True),
    req("✗ Blacklisted guest → 403 BR-06", "POST", f"{pub}/reservation-requests",
        {"date": "{{tomorrow}}", "slotId": "{{slot1}}", "partySize": 2, "fullName": "Hazem Salah", "phone": "0120 111 2233"}, status=403, code="BR-06", public=True),
    req("✓ Guest looks up the booking", "GET", "/api/public/reservations/{{bookingCode}}?phone={{phone}}", public=True),
    req("✓ The request in the host's queue", "GET", f"/api/venues/{LUNE}/reservations?date={{{{tomorrow}}}}&status=REQUESTED&q={{{{bookingCode}}}}",
        tests="pm.environment.set('reservationId', pm.response.json()[0].id);"),
    req("✓ Tables in Slot 1 (pick a free 2-top)", "GET", f"/api/venues/{LUNE}/availability?date={{{{tomorrow}}}}&slotId={{{{slot1}}}}",
        tests="const t = pm.response.json().tables.find(x => x.state === 'FREE' && x.minSeats <= 2 && x.maxSeats >= 2); pm.environment.set('tableId', t.id);"),
    req("✗ Approve on a table too small → 400 BR-04 (party of 2 on an 8-top)", "POST", "/api/reservations/{{reservationId}}/approve", {"tableId": "{{bigTableId}}"}, status=400, code="BR-04",
        prerequest="pm.sendRequest({url: pm.environment.get('baseUrl') + '/api/venues/" + LUNE + "/tables', header: {Authorization: 'Bearer ' + pm.environment.get('token')}}, (e, r) => pm.environment.set('bigTableId', r.json().find(t => t.minSeats >= 4).id));"),
    req("✓ Approve on the free table → CONFIRMED", "POST", "/api/reservations/{{reservationId}}/approve", {"tableId": "{{tableId}}"}),
    req("✗ Approve again → 409 BR-07", "POST", "/api/reservations/{{reservationId}}/approve", {"tableId": "{{tableId}}"}, status=409, code="BR-07"),
    req("✗ No-show before the grace period → 409 BR-08", "POST", "/api/reservations/{{reservationId}}/no-show", status=409, code="BR-08"),
    req("✗ Check in nobody → 400 BR-10", "POST", "/api/reservations/{{reservationId}}/check-in", {"attendedMale": 0, "attendedFemale": 0}, status=400, code="BR-10"),
    req("✓ Check in 3 for a booking of 2 (the host's exception) → ARRIVED", "POST", "/api/reservations/{{reservationId}}/check-in", {"attendedMale": 2, "attendedFemale": 1},
        tests="pm.test('three seated', () => pm.expect(pm.response.json().attendedMale + pm.response.json().attendedFemale).to.eql(3));"),
    req("✓ Complete → table free again", "POST", "/api/reservations/{{reservationId}}/complete"),
    req("✓ Audit trail", "GET", "/api/reservations/{{reservationId}}/audit",
        tests="pm.test('four steps', () => pm.expect(pm.response.json().map(e => e.to)).to.eql(['REQUESTED','CONFIRMED','ARRIVED','COMPLETED']));"),
    req("✓ Direct booking (phone) → CONFIRMED", "POST", f"/api/venues/{LUNE}/reservations",
        {"date": "{{tomorrow}}", "slotId": "{{slot2}}", "partySize": 3, "fullName": "Phone Booking", "phone": "{{phone}}", "email": "phone@example.com"},
        status=201, tests="pm.environment.set('directId', pm.response.json().id);"),
    req("✓ Cancellation messages", "GET", f"/api/message-templates?venueId={LUNE}", tests="pm.environment.set('templateId', pm.response.json()[0].id);"),
    req("✓ Preview the cancellation email", "GET", "/api/reservations/{{directId}}/cancel-preview?templateId={{templateId}}"),
    req("✓ Cancel with the message (agent)", "POST", "/api/reservations/{{directId}}/cancel", {"templateId": "{{templateId}}"}, auth="{{agentToken}}"),
    req("✗ Guest cancel with the wrong phone → 404", "POST", "/api/public/reservations/DEM0C0DE/cancel", {"phone": "0100 000 0000"}, status=404, code="NOT_FOUND", public=True),
    req("✓ Dashboard counters", "GET", f"/api/venues/{LUNE}/dashboard?date={{{{tomorrow}}}}&slotId={{{{slot1}}}}"),
    req("✗ Reservations with no token → 401", "GET", f"/api/venues/{LUNE}/reservations?date={{{{tomorrow}}}}", status=401, code="UNAUTHORIZED", public=True),
]))

collection["item"].append(folder("6. Events & passes (event-service)", "Events, passes, one-time QR check-in (BR-11).", [
    req("✓ Create an event tomorrow", "POST", f"/api/venues/{LUNE}/events",
        {"name": "Postman Night", "date": "{{tomorrow}}", "startTime": "22:00", "endTime": "02:00", "capacity": 50}, status=201,
        tests="pm.environment.set('eventId', pm.response.json().id);"),
    req("✗ Agent creating an event → 403", "POST", f"/api/venues/{LUNE}/events",
        {"name": "Agent Night", "date": "{{tomorrow}}", "startTime": "22:00", "endTime": "23:00", "capacity": 5}, status=403, code="FORBIDDEN", auth="{{agentToken}}"),
    req("✓ Issue a pass (agent)", "POST", "/api/events/{{eventId}}/passes", {"fullName": "Postman Guest", "phone": "{{phone}}", "admits": 2}, status=201,
        auth="{{agentToken}}", tests="pm.environment.set('passId', pm.response.json().id); pm.environment.set('passCode', pm.response.json().code);"),
    req("✗ Second pass for the same guest → 409", "POST", "/api/events/{{eventId}}/passes", {"fullName": "Postman Guest", "phone": "{{phone}}"}, status=409, code="CONFLICT"),
    req("✓ Pass QR code (SVG)", "GET", "/api/passes/{{passId}}/qr.svg"),
    req("✗ Scan tomorrow's pass today → 409 BR-11", "POST", "/api/passes/check-in", {"scanned": "{{passCode}}"}, status=409, code="BR-11"),
    req("✓ Passes for the event", "GET", "/api/events/{{eventId}}/passes"),
    req("✓ Revoke the pass", "DELETE", "/api/passes/{{passId}}", status=204),
    req("✓ Cancel the event", "POST", "/api/events/{{eventId}}/cancel"),
]))

env = {
    "id": str(uuid.uuid5(uuid.NAMESPACE_URL, "velvet-postman-env")),
    "name": "Velvet local",
    "values": [{"key": "baseUrl", "value": "http://localhost:8080", "enabled": True}] +
              [{"key": k, "value": "", "enabled": True} for k in ["token", "adminToken", "agentToken", "superToken", "tomorrow", "phone"]],
    "_postman_variable_scope": "environment",
}

(ROOT / "docs" / "velvet.postman_collection.json").write_text(json.dumps(collection, indent=2, ensure_ascii=False) + "\n")
(ROOT / "docs" / "velvet.postman_environment.json").write_text(json.dumps(env, indent=2) + "\n")
print("requests:", sum(len(f["item"]) for f in collection["item"]))
