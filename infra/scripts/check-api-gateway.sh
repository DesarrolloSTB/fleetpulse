#!/usr/bin/env bash
set +x
set -euo pipefail

if [[ $# -lt 2 || $# -gt 3 ]]; then
  echo "Usage: $0 <api-base-url> <web-origin> [ws-base-url]" >&2
  exit 2
fi

API_BASE="${1%/}"
WEB_ORIGIN="${2%/}"
WS_BASE="${3:-${WEB_ORIGIN}}"
WS_BASE="${WS_BASE%/}"

if ! command -v curl >/dev/null 2>&1; then
  echo "curl is required by check-api-gateway.sh" >&2
  exit 1
fi
if ! command -v node >/dev/null 2>&1; then
  echo "node is required by check-api-gateway.sh" >&2
  exit 1
fi

TMP_DIR="$(mktemp -d)"
trap 'rm -rf "${TMP_DIR}"' EXIT

PASS_COUNT=0
FAIL_COUNT=0

pass() {
  PASS_COUNT=$((PASS_COUNT + 1))
  echo "[PASS] $1"
}

fail() {
  FAIL_COUNT=$((FAIL_COUNT + 1))
  echo "[FAIL] $1" >&2
}

# request <prefix> <method> <url> [curl args...]
# Never aborts on a dead or unreachable backend: records status 000 and continues.
request() {
  local prefix="$1"
  local method="$2"
  local url="$3"
  shift 3
  local status
  : > "${prefix}.headers"
  : > "${prefix}.body"
  status="$(curl -sS --max-time 10 -X "${method}" \
    -D "${prefix}.headers" -o "${prefix}.body" -w '%{http_code}' "$@" "${url}")" || status="000"
  printf '%s' "${status}" > "${prefix}.status"
}

read_status() {
  cat "$1.status"
}

header_value() {
  local file="$1"
  local target="$2"
  node -e '
    const fs = require("fs");
    const target = process.argv[2].toLowerCase();
    const lines = fs.readFileSync(process.argv[1], "utf8").split(/\r?\n/);
    let last = "";
    for (const line of lines) {
      const idx = line.indexOf(":");
      if (idx > 0 && line.slice(0, idx).trim().toLowerCase() === target) {
        last = line.slice(idx + 1).trim();
      }
    }
    process.stdout.write(last);
  ' "${file}" "${target}"
}

echo "Checking API Gateway at ${API_BASE} (web origin: ${WEB_ORIGIN}, ws: ${WS_BASE})"

# Note: Jira FTW-208 mentioned ">5 signups/min -> 429", which matched Spring's per-IP 60s
# window. Amazon HTTP API route throttling is per-second shared across all clients combined,
# so sequential 429 probing is intentionally omitted here (see docs/specs/FTW-208.md).

# 1. Public plans -> 200 from core-api
request "${TMP_DIR}/plans" GET "${API_BASE}/api/v1/plans"
if [[ "$(read_status "${TMP_DIR}/plans")" == "200" ]] && node -e '
  const fs = require("fs");
  const body = JSON.parse(fs.readFileSync(process.argv[1], "utf8"));
  const codes = Array.isArray(body) ? body.map(p => p && p.code) : [];
  process.exit(["PERSONAL", "FLEET", "BUSINESS"].every(c => codes.includes(c)) ? 0 : 1);
' "${TMP_DIR}/plans.body" 2>/dev/null; then
  pass "GET /api/v1/plans -> 200 from core-api (PERSONAL, FLEET, BUSINESS)"
else
  fail "GET /api/v1/plans -> status=$(read_status "${TMP_DIR}/plans") body=$(cat "${TMP_DIR}/plans.body")"
fi

# 2. Private route without token -> 401 from API Gateway JWT authorizer (no core-api code field)
request "${TMP_DIR}/no_tok" GET "${API_BASE}/api/v1/me"
if [[ "$(read_status "${TMP_DIR}/no_tok")" == "401" ]] && node -e '
  const fs = require("fs");
  const b = JSON.parse(fs.readFileSync(process.argv[1], "utf8"));
  process.exit(b.message === "Unauthorized" && !b.code ? 0 : 1);
' "${TMP_DIR}/no_tok.body" 2>/dev/null; then
  pass "GET /api/v1/me without token -> 401 from API Gateway authorizer"
else
  fail "GET /api/v1/me without token -> status=$(read_status "${TMP_DIR}/no_tok") body=$(cat "${TMP_DIR}/no_tok.body")"
fi

# 3. Optional authenticated check when API_GATEWAY_ACCESS_TOKEN is provided
if [[ -n "${API_GATEWAY_ACCESS_TOKEN:-}" ]]; then
  request "${TMP_DIR}/me" GET "${API_BASE}/api/v1/me" \
    -H "Authorization: Bearer ${API_GATEWAY_ACCESS_TOKEN}"
  if [[ "$(read_status "${TMP_DIR}/me")" == "200" ]] && node -e '
    const fs = require("fs");
    const b = JSON.parse(fs.readFileSync(process.argv[1], "utf8"));
    process.exit(b && b.userId ? 0 : 1);
  ' "${TMP_DIR}/me.body" 2>/dev/null; then
    pass "GET /api/v1/me with API_GATEWAY_ACCESS_TOKEN -> 200 from core-api"
  else
    fail "GET /api/v1/me with API_GATEWAY_ACCESS_TOKEN -> status=$(read_status "${TMP_DIR}/me") body=$(cat "${TMP_DIR}/me.body")"
  fi
fi

# 4. Signup validation failure -> 400 VALIDATION_ERROR from core-api (read-only)
request "${TMP_DIR}/signup_bad" POST "${API_BASE}/api/v1/signup" \
  -H "Content-Type: application/json" \
  --data-binary '{}'
if [[ "$(read_status "${TMP_DIR}/signup_bad")" == "400" ]] && node -e '
  const fs = require("fs");
  const b = JSON.parse(fs.readFileSync(process.argv[1], "utf8"));
  process.exit(b.code === "VALIDATION_ERROR" ? 0 : 1);
' "${TMP_DIR}/signup_bad.body" 2>/dev/null; then
  pass "POST /api/v1/signup {} -> 400 VALIDATION_ERROR from core-api"
else
  fail "POST /api/v1/signup {} -> status=$(read_status "${TMP_DIR}/signup_bad") body=$(cat "${TMP_DIR}/signup_bad.body")"
fi

# 5. OsmAnd unknown IMEI -> 404 DEVICE_NOT_FOUND from gps-gateway (not API Gateway Not Found)
request "${TMP_DIR}/osmand" POST "${API_BASE}/api/osmand?id=000000000000000&lat=-0.22&lon=-78.49&timestamp=1765368000"
if [[ "$(read_status "${TMP_DIR}/osmand")" == "404" ]] && node -e '
  const fs = require("fs");
  const b = JSON.parse(fs.readFileSync(process.argv[1], "utf8"));
  process.exit(b.code === "DEVICE_NOT_FOUND" ? 0 : 1);
' "${TMP_DIR}/osmand.body" 2>/dev/null; then
  pass "POST /api/osmand?id=unknown -> 404 DEVICE_NOT_FOUND from gps-gateway"
else
  fail "POST /api/osmand?id=unknown -> status=$(read_status "${TMP_DIR}/osmand") body=$(cat "${TMP_DIR}/osmand.body")"
fi

# 6. Allowed CORS preflight
request "${TMP_DIR}/cors_ok" OPTIONS "${API_BASE}/api/v1/me" \
  -H "Origin: ${WEB_ORIGIN}" \
  -H "Access-Control-Request-Method: GET" \
  -H "Access-Control-Request-Headers: authorization,content-type"
ok_status="$(read_status "${TMP_DIR}/cors_ok")"
ok_acao="$(header_value "${TMP_DIR}/cors_ok.headers" "access-control-allow-origin")"
ok_acac="$(header_value "${TMP_DIR}/cors_ok.headers" "access-control-allow-credentials")"
ok_acam="$(header_value "${TMP_DIR}/cors_ok.headers" "access-control-allow-methods")"
ok_acah="$(header_value "${TMP_DIR}/cors_ok.headers" "access-control-allow-headers")"
if [[ "${ok_status}" == "204" || "${ok_status}" == "200" ]] \
  && [[ "${ok_acao}" == "${WEB_ORIGIN}" && "${ok_acac}" == "true" ]] \
  && node -e '
    const methods = process.argv[1].toUpperCase().split(",").map(s => s.trim());
    const headers = process.argv[2].toLowerCase().split(",").map(s => s.trim());
    process.exit(methods.includes("GET") && headers.includes("authorization") ? 0 : 1);
  ' "${ok_acam}" "${ok_acah}" 2>/dev/null; then
  pass "CORS preflight allowed for ${WEB_ORIGIN} (${ok_status}, credentials, methods, headers)"
else
  fail "CORS preflight allowed failed for ${WEB_ORIGIN} (status=${ok_status}, acao='${ok_acao}', acac='${ok_acac}', acam='${ok_acam}', acah='${ok_acah}')"
fi

# 7. Disallowed CORS preflight
request "${TMP_DIR}/cors_bad" OPTIONS "${API_BASE}/api/v1/me" \
  -H "Origin: https://invalid.example" \
  -H "Access-Control-Request-Method: GET" \
  -H "Access-Control-Request-Headers: authorization,content-type"
bad_status="$(read_status "${TMP_DIR}/cors_bad")"
bad_acao="$(header_value "${TMP_DIR}/cors_bad.headers" "access-control-allow-origin")"
bad_acac="$(header_value "${TMP_DIR}/cors_bad.headers" "access-control-allow-credentials")"
if [[ "${bad_status}" == "204" || "${bad_status}" == "200" ]] \
  && [[ -z "${bad_acao}" && -z "${bad_acac}" ]]; then
  pass "CORS preflight disallowed for https://invalid.example -> ${bad_status} without CORS headers"
else
  fail "CORS preflight disallowed failed (status=${bad_status}, acao='${bad_acao}', acac='${bad_acac}')"
fi

# 8. WebSocket /ws upgrade on the web address (ALB -> Caddy -> core-api)
set +e
curl -sS --http1.1 --max-time 2 \
  -D "${TMP_DIR}/ws.headers" -o /dev/null \
  -H "Origin: ${WEB_ORIGIN}" \
  -H "Connection: Upgrade" \
  -H "Upgrade: websocket" \
  -H "Sec-WebSocket-Version: 13" \
  -H "Sec-WebSocket-Key: dGhlIHNhbXBsZSBub25jZQ==" \
  "${WS_BASE}/ws"
ws_rc=$?
set -e
if [[ "${ws_rc}" -eq 0 || "${ws_rc}" -eq 28 ]] && [[ -f "${TMP_DIR}/ws.headers" ]]; then
  ws_upgrade="$(header_value "${TMP_DIR}/ws.headers" "upgrade")"
  ws_accept="$(header_value "${TMP_DIR}/ws.headers" "sec-websocket-accept")"
  if grep -q '^HTTP/1\.[01] 101' "${TMP_DIR}/ws.headers" \
    && [[ "${ws_upgrade,,}" == "websocket" ]] \
    && [[ "${ws_accept}" == "s3pPLMBiTxaQ9kYGzzhZRbK+xOo=" ]]; then
    pass "WebSocket handshake on ${WS_BASE}/ws -> 101 Switching Protocols"
  else
    fail "WebSocket handshake on ${WS_BASE}/ws failed: $(head -n 1 "${TMP_DIR}/ws.headers" || true)"
  fi
else
  fail "WebSocket handshake failed (curl rc=${ws_rc}) on ${WS_BASE}/ws"
fi

echo "Summary: ${PASS_COUNT} passed, ${FAIL_COUNT} failed."
if [[ "${FAIL_COUNT}" -ne 0 ]]; then
  exit 1
fi
