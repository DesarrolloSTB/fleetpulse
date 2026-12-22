#!/bin/sh
set -eu

webhook=http://127.0.0.1:5678/webhook/fleetpulse-events
mailpit=http://127.0.0.1:8025/api/v1/messages
secret=${N8N_WEBHOOK_SECRET:-ftw66-local-webhook-secret}
body='{"id":"ftw66-test-1","type":"vehicle.sos","occurredAt":"2026-12-21T18:00:00Z","accountId":"account-1","data":{"vehicleId":"vehicle-1"}}'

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

before=$(message_count)
signature=$(printf '%s' "$body" | openssl dgst -sha256 -hmac "$secret" | awk '{print $NF}')

expect_status 200 -X POST "$webhook" -H 'Content-Type: application/json' \
  -H "X-FleetPulse-Signature: sha256=$signature" --data-binary "$body"
expect_status 401 -X POST "$webhook" -H 'Content-Type: application/json' \
  -H "X-FleetPulse-Signature: sha256=$(printf '%064d' 0)" --data-binary "$body"
expect_status 401 -X POST "$webhook" -H 'Content-Type: application/json' --data-binary "$body"

after=$(message_count)
expected=$((before + 1))
[ "$after" = "$expected" ] || {
  echo "Expected one new Mailpit message (total $expected), got $after" >&2
  exit 1
}

echo "Signed webhook returned 200; invalid signatures returned 401; exactly one email arrived."
