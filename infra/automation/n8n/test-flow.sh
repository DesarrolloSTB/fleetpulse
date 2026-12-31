#!/bin/sh
set -eu

webhook=http://127.0.0.1:5678/webhook/fleetpulse-events
mailpit=http://127.0.0.1:8025/api/v1/messages
secret=${N8N_WEBHOOK_SECRET:-ftw66-local-webhook-secret}
body='{"id":"ftw66-test-1","type":"vehicle.sos","occurredAt":"2026-12-21T18:00:00Z","accountId":"account-1","data":{"vehicleId":"vehicle-1"}}'
escalation='{"id":"ftw66-test-2","type":"SosEscalated","occurredAt":"2026-12-21T18:05:00Z","accountId":"account-1","data":{"alertId":"alert-1","vehicleId":"vehicle-1","plate":"A-001","raisedAt":"2026-12-21T18:00:00Z","position":{"lat":-0.22,"lon":-78.51},"recipients":["admin@fleetpulse.local","owner@fleetpulse.local"]}}'
sos='{"id":"ftw257-test-1","type":"SosRaised","occurredAt":"2026-12-24T19:00:00Z","accountId":"account-1","data":{"alertId":"alert-4","plate":"A-005","raisedAt":"2026-12-24T19:00:00Z","position":{"lat":-0.22,"lon":-78.51},"recipients":["chief@fleetpulse.local"]}}'
report='{"id":"ftw118-test-1","type":"DailyReportReady","occurredAt":"2026-12-22T12:00:00Z","accountId":"account-1","data":{"reportDate":"2026-12-21","recipients":["boss@fleetpulse.local"],"subject":"FleetPulse daily report - 2026-12-21","text":"No events yesterday"}}'
alert='{"id":"ftw255-test-1","type":"AlertOpened","occurredAt":"2026-12-24T15:00:00Z","accountId":"account-1","data":{"alertId":"alert-2","plate":"A-002","type":"OFF_ROUTE","value":"812 m from the route","startedAt":"2026-12-24T15:00:00Z","closedAt":null}}'
ended='{"id":"ftw255-test-2","type":"AlertClosed","occurredAt":"2026-12-24T15:20:00Z","accountId":"account-1","data":{"alertId":"alert-3","plate":"A-003","type":"LOW_BATTERY","value":null,"startedAt":"2026-12-24T15:00:00Z","closedAt":"2026-12-24T15:20:00Z"}}'
arrival='{"id":"ftw255-test-3","type":"TripArrivedFar","occurredAt":"2026-12-24T16:00:00Z","accountId":"account-1","data":{"tripId":"trip-1","plate":"A-004","customer":"Andina","recipients":["planner@fleetpulse.local"]}}'
order='{"id":"ftw74-test-1","type":"GpsOrdered","occurredAt":"2026-12-24T17:00:00Z","accountId":"account-1","data":{"devices":8,"account":"Andina","name":"Ana","phone":"0990000000","city":"Quito"}}'
received='{"id":"ftw74-test-2","type":"GpsOrderReceived","occurredAt":"2026-12-24T17:00:00Z","accountId":"account-1","data":{"devices":8,"account":"Andina","name":"Ana","recipients":["buyer@fleetpulse.local"]}}'
failed='{"id":"ftw84-test-1","type":"MonthlyPaymentFailed","occurredAt":"2026-12-24T18:00:00Z","accountId":"account-1","data":{"account":"Andina","name":"Ana","graceUntil":"2026-12-31T18:00:00Z","recipients":["payer@fleetpulse.local"]}}'
started='{"id":"ftw74-test-3","type":"CustomerRouteStarted","occurredAt":"2026-12-24T20:00:00Z","accountId":"account-1","data":{"account":"Andina","customer":"Luis","origin":"Quito","destination":"Cuenca","url":"https://fleetpulse.local/track/token-1","recipients":["cargo@fleetpulse.local"]}}'
shared='{"id":"ftw347-test-1","type":"CustomerLinkShared","occurredAt":"2026-12-24T20:00:00Z","accountId":"account-1","data":{"account":"Andina","customer":"Luis","origin":"Quito","destination":"Cuenca","url":"https://fleetpulse.local/track/token-2","recipients":["reader@fleetpulse.local"]}}'
emergency='{"id":"ftw186-test-1","type":"EmergencyContactAlerted","occurredAt":"2026-12-24T20:00:00Z","accountId":"account-1","data":{"plate":"P-001","raisedAt":"2026-12-24T20:00:00Z","position":{"lat":-0.22,"lon":-78.51},"url":"https://fleetpulse.local/track/token-sos","recipients":["contact@fleetpulse.local"]}}'

message_count() {
  count=$(curl -fsS "$mailpit" | sed -n 's/.*"total"[[:space:]]*:[[:space:]]*\([0-9][0-9]*\).*/\1/p')
  [ -n "$count" ] || { echo "Mailpit API did not return a total message count" >&2; exit 1; }
  printf '%s' "$count"
}

expect_status() {
  expected=$1
  shift
  actual=$(curl --silent --show-error --output /dev/null --write-out '%{http_code}' "$@")
  [ "$actual" = "$expected" ] || {
    echo "Expected HTTP $expected, got $actual" >&2
    exit 1
  }
}

send_signed() {
  signature=$(printf '%s' "$1" | openssl dgst -sha256 -hmac "$secret" | awk '{print $NF}')
  expect_status 200 -X POST "$webhook" -H 'Content-Type: application/json' \
    -H "X-FleetPulse-Signature: sha256=$signature" --data-binary "$1"
}

require_text() {
  printf '%s' "$1" | grep -Eq "$2" || {
    echo "Missing $2 in Mailpit messages" >&2
    exit 1
  }
}

before=$(message_count)
send_signed "$body"
expect_status 401 -X POST "$webhook" -H 'Content-Type: application/json' \
  -H "X-FleetPulse-Signature: sha256=$(printf '%064d' 0)" --data-binary "$body"
expect_status 401 -X POST "$webhook" -H 'Content-Type: application/json' --data-binary "$body"
send_signed "$escalation"
send_signed "$report"
send_signed "$alert"
send_signed "$ended"
send_signed "$arrival"
send_signed "$order"
send_signed "$received"
send_signed "$failed"
send_signed "$sos"
send_signed "$started"
send_signed "$shared"
send_signed "$emergency"

after=$(message_count)
expected=$((before + 13))
[ "$after" = "$expected" ] || {
  echo "Expected thirteen new Mailpit messages (total $expected), got $after" >&2
  exit 1
}

messages=$(curl -fsS "$mailpit")
require_text "$messages" '"Subject"[[:space:]]*:[[:space:]]*"SOS not attended: A-001"'
require_text "$messages" '"Address"[[:space:]]*:[[:space:]]*"admin@fleetpulse\.local"'
require_text "$messages" '"Address"[[:space:]]*:[[:space:]]*"owner@fleetpulse\.local"'
require_text "$messages" '"Subject"[[:space:]]*:[[:space:]]*"FleetPulse daily report - 2026-12-21"'
require_text "$messages" '"Address"[[:space:]]*:[[:space:]]*"boss@fleetpulse\.local"'
require_text "$messages" '"Subject"[[:space:]]*:[[:space:]]*"Off route: A-002"'
require_text "$messages" '"Subject"[[:space:]]*:[[:space:]]*"Low battery ended: A-003"'
require_text "$messages" '"Subject"[[:space:]]*:[[:space:]]*"Arrived far from the destination: A-004"'
require_text "$messages" '"Address"[[:space:]]*:[[:space:]]*"planner@fleetpulse\.local"'
require_text "$messages" '"Subject"[[:space:]]*:[[:space:]]*"New GPS order: Andina"'
require_text "$messages" '"Subject"[[:space:]]*:[[:space:]]*"We received your GPS order"'
require_text "$messages" '"Address"[[:space:]]*:[[:space:]]*"buyer@fleetpulse\.local"'
require_text "$messages" '"Subject"[[:space:]]*:[[:space:]]*"Your FleetPulse payment failed"'
require_text "$messages" '"Address"[[:space:]]*:[[:space:]]*"payer@fleetpulse\.local"'
require_text "$messages" '"Subject"[[:space:]]*:[[:space:]]*"Emergency SOS: A-005"'
require_text "$messages" '"Address"[[:space:]]*:[[:space:]]*"chief@fleetpulse\.local"'
require_text "$messages" '"Subject"[[:space:]]*:[[:space:]]*"Your trip started: Quito - Cuenca"'
require_text "$messages" '"Address"[[:space:]]*:[[:space:]]*"cargo@fleetpulse\.local"'
require_text "$messages" 'https://fleetpulse\.local/track/token-1'
require_text "$messages" '"Subject"[[:space:]]*:[[:space:]]*"Follow your trip: Quito - Cuenca"'
require_text "$messages" '"Address"[[:space:]]*:[[:space:]]*"reader@fleetpulse\.local"'
require_text "$messages" 'https://fleetpulse\.local/track/token-2'
require_text "$messages" '"Subject"[[:space:]]*:[[:space:]]*"Emergency SOS: P-001"'
require_text "$messages" '"Address"[[:space:]]*:[[:space:]]*"contact@fleetpulse\.local"'
require_text "$messages" 'https://fleetpulse\.local/track/token-sos'
require_text "$messages" 'ECU 911'
require_text "$messages" 'maps\?q=-0\.22,-78\.51'

echo "Signed webhooks returned 200; invalid signatures returned 401; thirteen emails arrived with a clear subject, and reached their recipients."
