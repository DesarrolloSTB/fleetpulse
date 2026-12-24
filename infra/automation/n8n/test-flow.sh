#!/bin/sh
set -eu

webhook=http://127.0.0.1:5678/webhook/fleetpulse-events
mailpit=http://127.0.0.1:8025/api/v1/messages
secret=${N8N_WEBHOOK_SECRET:-ftw66-local-webhook-secret}
body='{"id":"ftw66-test-1","type":"vehicle.sos","occurredAt":"2026-12-21T18:00:00Z","accountId":"account-1","data":{"vehicleId":"vehicle-1"}}'
escalation='{"id":"ftw66-test-2","type":"SosEscalated","occurredAt":"2026-12-21T18:05:00Z","accountId":"account-1","data":{"alertId":"alert-1","vehicleId":"vehicle-1","plate":"A-001","raisedAt":"2026-12-21T18:00:00Z","position":{"lat":-0.22,"lon":-78.51},"recipients":["admin@fleetpulse.local","owner@fleetpulse.local"]}}'
report='{"id":"ftw118-test-1","type":"DailyReportReady","occurredAt":"2026-12-22T12:00:00Z","accountId":"account-1","data":{"reportDate":"2026-12-21","recipients":["boss@fleetpulse.local"],"subject":"FleetPulse daily report - 2026-12-21","text":"No events yesterday"}}'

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

after=$(message_count)
expected=$((before + 3))
[ "$after" = "$expected" ] || {
  echo "Expected three new Mailpit messages (total $expected), got $after" >&2
  exit 1
}

messages=$(curl -fsS "$mailpit")
require_text "$messages" '"Subject"[[:space:]]*:[[:space:]]*"SOS not attended: A-001"'
require_text "$messages" '"Address"[[:space:]]*:[[:space:]]*"admin@fleetpulse\.local"'
require_text "$messages" '"Address"[[:space:]]*:[[:space:]]*"owner@fleetpulse\.local"'
require_text "$messages" '"Subject"[[:space:]]*:[[:space:]]*"FleetPulse daily report - 2026-12-21"'
require_text "$messages" '"Address"[[:space:]]*:[[:space:]]*"boss@fleetpulse\.local"'

echo "Signed webhooks returned 200; invalid signatures returned 401; three emails arrived; the SOS and the daily report reached their recipients."
