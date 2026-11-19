#!/usr/bin/env bash
# End-to-end smoke test of the running stack, through the gateway only (like the frontend).
# Usage: ./scripts/smoke-test.sh            (stack started with `docker compose up`, demo seed on)
#        GATEWAY=http://host:8080 ./scripts/smoke-test.sh
# Re-runnable: every run uses fresh phone numbers and books for tomorrow (Cairo time).
# It sends real guest notifications through whatever SMTP is configured: run it against Mailpit
# (the default), not against a real mail provider.
set -uo pipefail

G=${GATEWAY:-http://localhost:8080}
ORG=demo-hospitality
LUNE=00000000-0000-4000-a000-000000000101
PASSWORD=Velvet-Demo-2026
D=$(TZ=Africa/Cairo date -v+1d +%F 2>/dev/null || TZ=Africa/Cairo date -d tomorrow +%F)
RUN=$(( (RANDOM % 900) + 100 ))$(( RANDOM % 10 ))
pass=0; fail=0

green() { printf '\033[32m%s\033[0m' "$1"; }
red() { printf '\033[31m%s\033[0m' "$1"; }
check() { # name expected actual
  if [[ "$3" == "$2" ]]; then pass=$((pass+1)); echo "  $(green PASS) $1"; else fail=$((fail+1)); echo "  $(red FAIL) $1 — expected [$2] got [$3]"; fi
}
j() { python3 -c "import sys,json
try: d=json.load(sys.stdin)
except Exception: d={}
try: print($1)
except Exception: print('')"; }
req() { # method path token body -> writes body to $OUT, prints status
  local auth=(); [[ -n "${3:-}" ]] && auth=(-H "Authorization: Bearer $3")
  curl -s -o /tmp/velvet-smoke.json -w '%{http_code}' -X "$1" "$G$2" -H 'Content-Type: application/json' ${auth[@]+"${auth[@]}"} ${4:+-d "$4"}
}
body() { cat /tmp/velvet-smoke.json; }
login() { curl -s "$G/api/auth/login" -H 'Content-Type: application/json' -d "{\"email\":\"$1\",\"password\":\"$2\"}" | j 'd["accessToken"]'; }
phone() { printf '0101%07d' "$((RUN * 1000 + $1))"; }
sent_mail() { # reservation id -> subjects Velvet recorded as SENT by email (works with any mail provider)
  curl -s "$G/api/reservations/$1/notifications" -H "Authorization: Bearer $ADMIN" | j '" | ".join(n["subject"] for n in d if n["channel"]=="EMAIL" and n["status"]=="SENT")'; }

echo "Velvet smoke test against $G (booking date $D)"
ADMIN=$(login admin@demo.velvet.test $PASSWORD)
NOUR=$(login nour@demo.velvet.test $PASSWORD)
KARIM=$(login karim@demo.velvet.test $PASSWORD)
check "staff can sign in" "true" "$([[ -n "$ADMIN" && -n "$NOUR" && -n "$KARIM" ]] && echo true)"

echo "Public booking page"
req GET "/api/public/venues/$ORG/lune-rooftop/availability?date=$D&partySize=2" >/dev/null
SLOT1=$(body | j '[s["id"] for s in d["slots"] if s["name"]=="Slot 1"][0]')
SLOT2=$(body | j '[s["id"] for s in d["slots"] if s["name"]=="Slot 2"][0]')
BRUNCH=$(body | j '[s["id"] for s in d["slots"] if s["name"]=="Brunch"][0]')
check "availability lists the three slots" "3" "$(body | j 'len(d["slots"])')"

P1=$(phone 1); E1="smoke-$RUN@example.com"
st=$(req POST "/api/public/venues/$ORG/lune-rooftop/reservation-requests" "" \
  "{\"date\":\"$D\",\"slotId\":\"$SLOT1\",\"partySize\":2,\"fullName\":\"Smoke Guest\",\"phone\":\"$P1\",\"email\":\"$E1\"}")
CODE=$(body | j 'd["bookingCode"]')
check "guest request is accepted (201)" "201" "$st"
check "request is pending" "PENDING" "$(body | j 'd["status"]')"
st=$(req GET "/api/public/reservations/$CODE?phone=$P1" "")
check "guest looks it up by code + phone" "200" "$st"
st=$(req POST "/api/public/venues/$ORG/lune-rooftop/reservation-requests" "" \
  "{\"date\":\"$D\",\"slotId\":\"$SLOT1\",\"partySize\":2,\"fullName\":\"Smoke Guest\",\"phone\":\"+2$P1\"}")
check "same phone, same slot is refused (BR-13)" "409 BR-13" "$st $(body | j 'd["code"]')"
st=$(req POST "/api/public/venues/$ORG/lune-rooftop/reservation-requests" "" \
  "{\"date\":\"$D\",\"slotId\":\"$SLOT1\",\"partySize\":2,\"fullName\":\"Hazem Salah\",\"phone\":\"01201112233\"}")
check "blacklisted guest is declined (BR-06)" "403 BR-06" "$st $(body | j 'd["code"]')"
st=$(req POST "/api/public/venues/$ORG/lune-rooftop/reservation-requests" "" \
  "{\"date\":\"2020-01-01\",\"slotId\":\"$SLOT1\",\"partySize\":2,\"fullName\":\"Late Guest\",\"phone\":\"$(phone 9)\"}")
check "date in the past is refused (BR-05)" "400 BR-05" "$st $(body | j 'd["code"]')"

echo "Host: requests queue, approve, check-in, complete"
req GET "/api/venues/$LUNE/reservations?date=$D&status=REQUESTED&q=$CODE" "$NOUR" >/dev/null
RID=$(body | j 'd[0]["id"]')
check "agent sees the request in the queue" "true" "$([[ -n "$RID" ]] && echo true)"
req GET "/api/venues/$LUNE/availability?date=$D&slotId=$SLOT1" "$NOUR" >/dev/null
TABLE=$(body | j '[t["id"] for t in d["tables"] if t["state"]=="FREE" and t["minSeats"]<=2<=t["maxSeats"]][0]')
st=$(req POST "/api/reservations/$RID/approve" "$NOUR" "{\"tableId\":\"$TABLE\"}")
check "agent approves on a free table" "200 CONFIRMED" "$st $(body | j 'd["status"]')"
st=$(req POST "/api/reservations/$RID/approve" "$NOUR" "{\"tableId\":\"$TABLE\"}")
check "approving twice is refused (BR-07)" "409 BR-07" "$st $(body | j 'd["code"]')"
st=$(req POST "/api/reservations/$RID/no-show" "$NOUR")
check "no-show before the grace period is refused (BR-08)" "409 BR-08" "$st $(body | j 'd["code"]')"
st=$(req POST "/api/reservations/$RID/check-in" "$NOUR" '{"attendedMale":0,"attendedFemale":0}')
check "checking in nobody is refused (BR-10)" "400 BR-10" "$st $(body | j 'd["code"]')"
GUEST=$(curl -s "$G/api/reservations/$RID" -H "Authorization: Bearer $NOUR" | j 'd["guest"]["id"]')
VISITS_BEFORE=$(curl -s "$G/api/guests/$GUEST" -H "Authorization: Bearer $NOUR" | j 'd["visitCount"]')
st=$(req POST "/api/reservations/$RID/check-in" "$NOUR" '{"attendedMale":2,"attendedFemale":1}')
check "host admits one more than booked" "200 ARRIVED 3" "$st $(body | j 'd["status"]') $(body | j 'd["attendedMale"]+d["attendedFemale"]')"
VISITS_AFTER=$(curl -s "$G/api/guests/$GUEST" -H "Authorization: Bearer $NOUR" | j 'd["visitCount"]')
check "guest-service counted the visit" "$((VISITS_BEFORE + 1))" "$VISITS_AFTER"
st=$(req POST "/api/reservations/$RID/complete" "$NOUR")
check "complete releases the table" "200 COMPLETED" "$st $(body | j 'd["status"]')"
check "audit trail has all four steps" "REQUESTED,CONFIRMED,ARRIVED,COMPLETED" \
  "$(curl -s "$G/api/reservations/$RID/audit" -H "Authorization: Bearer $ADMIN" | j '",".join(e["to"] for e in d)')"

echo "VIP guest is confirmed automatically"
VIPCAT=$(curl -s "$G/api/guest-categories" -H "Authorization: Bearer $ADMIN" | j '[c["id"] for c in d if c["highCaliber"]][0]')
P2=$(phone 2)
req POST "/api/guests" "$ADMIN" "{\"fullName\":\"Smoke VIP\",\"phone\":\"$P2\",\"categoryId\":\"$VIPCAT\"}" >/dev/null
st=$(req POST "/api/public/venues/$ORG/lune-rooftop/reservation-requests" "" \
  "{\"date\":\"$D\",\"slotId\":\"$BRUNCH\",\"partySize\":2,\"fullName\":\"Smoke VIP\",\"phone\":\"$P2\"}")
check "high-caliber request is confirmed at once" "201 CONFIRMED" "$st $(body | j 'd["status"]')"

echo "Cancellations and emails"
P3=$(phone 3); E3="smoke-cancel-$RUN@example.com"
st=$(req POST "/api/venues/$LUNE/reservations" "$NOUR" \
  "{\"date\":\"$D\",\"slotId\":\"$SLOT2\",\"partySize\":3,\"fullName\":\"Phone Booking\",\"phone\":\"$P3\",\"email\":\"$E3\"}")
DID=$(body | j 'd["id"]')
check "direct booking is confirmed" "201 CONFIRMED" "$st $(body | j 'd["status"]')"
TPL=$(curl -s "$G/api/message-templates?venueId=$LUNE" -H "Authorization: Bearer $NOUR" | j '[t["id"] for t in d if t["title"]=="Fully booked"][0]')
st=$(req POST "/api/message-templates" "$NOUR" '{"title":"x","subject":"x","body":"x"}')
check "agents cannot write messages" "403" "$st"
st=$(req POST "/api/reservations/$DID/cancel" "$NOUR" "{\"templateId\":\"$TPL\"}")
check "agent cancels with an admin-written message" "200 CANCELLED" "$st $(body | j 'd["status"]')"
P4=$(phone 4)
req POST "/api/public/venues/$ORG/lune-rooftop/reservation-requests" "" \
  "{\"date\":\"$D\",\"slotId\":\"$SLOT2\",\"partySize\":2,\"fullName\":\"Changed Mind\",\"phone\":\"$P4\"}" >/dev/null
C4=$(body | j 'd["bookingCode"]')
st=$(req POST "/api/public/reservations/$C4/cancel" "" '{"phone":"01000000000"}')
check "wrong phone cannot cancel (404)" "404" "$st"
st=$(req POST "/api/public/reservations/$C4/cancel" "" "{\"phone\":\"$P4\"}")
check "guest cancels with code + phone" "200 CANCELLED" "$st $(body | j 'd["status"]')"
sleep 2
check "guest got 'request received' and 'confirmed' emails" "true" \
  "$(s=$(sent_mail "$RID"); [[ "$s" == *"received your request"* && "$s" == *"confirmed"* ]] && echo true)"
check "cancellation email uses the admin's message" "true" \
  "$(s=$(sent_mail "$DID"); [[ "$s" == *"about your booking"* ]] && echo true)"

echo "Counters, permissions, limits"
req GET "/api/venues/$LUNE/dashboard?date=$D&slotId=$SLOT1" "$ADMIN" >/dev/null
check "dashboard reports capacity 90" "90" "$(body | j 'd["counters"]["capacity"]')"
st=$(req GET "/api/reservations/$RID" "$KARIM")
check "agent of another venue is refused (403)" "403" "$st"
st=$(req GET "/api/reservations/$RID" "")
check "no token: 401" "401" "$st"
P5=$(phone 5); codes=""
for i in 1 2 3 4 5 6; do
  codes="$codes $(req POST "/api/public/venues/$ORG/lune-rooftop/reservation-requests" "" \
    "{\"date\":\"$D\",\"slotId\":\"$BRUNCH\",\"partySize\":2,\"fullName\":\"Spammer\",\"phone\":\"$P5\"}")"
done
check "6th request from one phone in a row is rate-limited (429)" "429" "${codes##* }"

echo "Events and passes"
TODAY=$(TZ=Africa/Cairo date +%F)
st=$(req POST "/api/venues/$LUNE/events" "$ADMIN" "{\"name\":\"Smoke Night $RUN\",\"date\":\"$TODAY\",\"startTime\":\"23:00\",\"endTime\":\"02:00\",\"capacity\":10}")
EV=$(body | j 'd["id"]')
check "admin creates an event tonight" "201" "$st"
st=$(req POST "/api/events/$EV/passes" "$NOUR" "{\"fullName\":\"Smoke Pass\",\"phone\":\"$(phone 7)\",\"admits\":2}")
QR=$(body | j 'd["qrPayload"]')
check "agent issues a pass" "201" "$st"
st=$(req POST "/api/passes/check-in" "$NOUR" "{\"scanned\":\"$QR\"}")
check "first scan admits 2" "200 2" "$st $(body | j 'd["admits"]')"
st=$(req POST "/api/passes/check-in" "$NOUR" "{\"scanned\":\"$QR\"}")
check "second scan is refused (BR-11)" "409 BR-11" "$st $(body | j 'd["code"]')"
req POST "/api/venues/$LUNE/events" "$ADMIN" "{\"name\":\"Tomorrow $RUN\",\"date\":\"$D\",\"startTime\":\"21:00\",\"endTime\":\"23:00\",\"capacity\":10}" >/dev/null
EV2=$(body | j 'd["id"]')
req POST "/api/events/$EV2/passes" "$NOUR" "{\"fullName\":\"Early Bird\",\"phone\":\"$(phone 8)\"}" >/dev/null
st=$(req POST "/api/passes/check-in" "$NOUR" "{\"scanned\":\"$(body | j 'd["code"]')\"}")
check "tomorrow's pass is refused today (BR-11)" "409 BR-11" "$st $(body | j 'd["code"]')"

if [[ "${SKIP_OUTAGE:-}" != "1" ]]; then
  echo "Outage: guest-service stopped"
  docker compose stop guest-service >/dev/null 2>&1
  st=$(req POST "/api/public/venues/$ORG/lune-rooftop/reservation-requests" "" \
    "{\"date\":\"$D\",\"slotId\":\"$SLOT2\",\"partySize\":2,\"fullName\":\"During Outage\",\"phone\":\"$(phone 6)\"}")
  check "booking during a guest-service outage is 503" "503 SERVICE_UNAVAILABLE" "$st $(body | j 'd["code"]')"
  check "nothing was saved for it" "0" "$(curl -s "$G/api/venues/$LUNE/reservations?date=$D&q=During" -H "Authorization: Bearer $ADMIN" | j 'len(d)')"
  docker compose start guest-service >/dev/null 2>&1
  echo "  (guest-service restarting in the background)"
fi

echo
echo "Result: $(green "$pass passed"), $( ((fail)) && red "$fail failed" || echo "0 failed")"
exit $(( fail > 0 ))
