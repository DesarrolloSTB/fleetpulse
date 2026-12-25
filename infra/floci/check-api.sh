#!/usr/bin/env bash
set +x
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
INFRA_DIR="$(cd "${SCRIPT_DIR}/.." && pwd)"

export NO_PROXY="localhost,127.0.0.1"
export no_proxy="localhost,127.0.0.1"

FLOCI_URL="${FLOCI_URL:-http://127.0.0.1:4566}"
KC_URL="${KC_URL:-http://127.0.0.1:8080}"
GATEWAY_URL="${GATEWAY_URL:-http://127.0.0.1:8000}"
API_NAME="${FLOCI_API_NAME:-fleetpulse-local}"
EXPECTED_ISSUER="${JWT_ISSUER:-http://127.0.0.1:8080/realms/fleetpulse}"
WEB_REDIRECT_URI="http://localhost:5173/app/callback"

# Load only missing variables from ENV_FILE (or infra/.env if present), without echoing values.
ENV_SOURCE="${ENV_FILE:-}"
if [[ -z "${ENV_SOURCE}" && -f "${INFRA_DIR}/.env" ]]; then
  ENV_SOURCE="${INFRA_DIR}/.env"
fi
if [[ -n "${ENV_SOURCE}" && -f "${ENV_SOURCE}" ]]; then
  while IFS= read -r line || [[ -n "${line}" ]]; do
    line="${line%$'\r'}"
    [[ -z "${line}" || "${line}" =~ ^[[:space:]]*# ]] && continue
    [[ "${line}" != *=* ]] && continue
    key="${line%%=*}"
    val="${line#*=}"
    if [[ "${val}" == \"*\" && "${val}" == *\" ]]; then
      val="${val:1:${#val}-2}"
    elif [[ "${val}" == \'*\' && "${val}" == *\' ]]; then
      val="${val:1:${#val}-2}"
    fi
    if [[ -z "${!key+x}" ]]; then
      export "${key}=${val}"
    fi
  done < "${ENV_SOURCE}"
fi

: "${KEYCLOAK_ADMIN_PASSWORD:?Set KEYCLOAK_ADMIN_PASSWORD or provide ENV_FILE}"
: "${KEYCLOAK_SCHEDULER_SECRET:?Set KEYCLOAK_SCHEDULER_SECRET or provide ENV_FILE}"
KEYCLOAK_ADMIN="${KEYCLOAK_ADMIN:-admin}"

if ! command -v node >/dev/null 2>&1; then
  echo "node is required by check-api.sh" >&2
  exit 1
fi
if ! command -v curl >/dev/null 2>&1; then
  echo "curl is required by check-api.sh" >&2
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

# request <out_prefix> <method> <url> [extra curl args...]
# Writes <out_prefix>.status, <out_prefix>.headers, <out_prefix>.body.
request() {
  local prefix="$1"
  local method="$2"
  local url="$3"
  shift 3
  local status
  : > "${prefix}.headers"
  : > "${prefix}.body"
  # A dead or slow service gives status 000 and a [FAIL] line instead of stopping the script.
  status="$(curl -sS --noproxy '*' --max-time 10 -X "${method}" \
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

decode_jwt_payload() {
  node -e '
    const tok = process.argv[1];
    const parts = tok.split(".");
    if (parts.length !== 3) process.exit(1);
    const json = Buffer.from(parts[1], "base64url").toString("utf8");
    process.stdout.write(json);
  ' "$1"
}

echo "Discovering HTTP API '${API_NAME}' at ${FLOCI_URL}..."
request "${TMP_DIR}/apis" GET "${FLOCI_URL}/v2/apis"
if [[ "$(read_status "${TMP_DIR}/apis")" != "200" ]]; then
  echo "Failed to list Floci HTTP APIs (status $(read_status "${TMP_DIR}/apis"))." >&2
  exit 1
fi

API_ID="$(node -e '
  const fs = require("fs");
  const data = JSON.parse(fs.readFileSync(process.argv[1], "utf8"));
  const items = data.items || data.Items || [];
  const target = process.argv[2];
  const hit = items.find(i => (i.name || i.Name) === target);
  if (!hit) process.exit(1);
  process.stdout.write(hit.apiId || hit.ApiId || "");
' "${TMP_DIR}/apis.body" "${API_NAME}" || true)"

if [[ -z "${API_ID}" ]]; then
  echo "HTTP API '${API_NAME}' not found at ${FLOCI_URL}." >&2
  exit 1
fi

API_BASE="${FLOCI_URL}/execute-api/${API_ID}/\$default"
echo "Testing HTTP API '${API_NAME}' (id=${API_ID}) at ${API_BASE}"

# 1. Public plans -> 200 from core-api
request "${TMP_DIR}/plans" GET "${API_BASE}/api/v1/plans"
if [[ "$(read_status "${TMP_DIR}/plans")" == "200" ]] && node -e '
  const fs = require("fs");
  const body = JSON.parse(fs.readFileSync(process.argv[1], "utf8"));
  const codes = Array.isArray(body) ? body.map(p => p.code) : [];
  const ok = ["PERSONAL", "FLEET", "BUSINESS"].every(c => codes.includes(c));
  process.exit(ok ? 0 : 1);
' "${TMP_DIR}/plans.body"; then
  pass "Public GET /api/v1/plans -> 200 from core-api (PERSONAL, FLEET, BUSINESS)"
else
  fail "Public GET /api/v1/plans -> status=$(read_status "${TMP_DIR}/plans") body=$(cat "${TMP_DIR}/plans.body")"
fi

# 2. Private without token -> 401 from API Gateway JWT authorizer
request "${TMP_DIR}/no_tok" GET "${API_BASE}/api/v1/me"
if [[ "$(read_status "${TMP_DIR}/no_tok")" == "401" ]] && node -e '
  const fs = require("fs");
  const b = JSON.parse(fs.readFileSync(process.argv[1], "utf8"));
  process.exit(b.message === "Unauthorized" && !b.code ? 0 : 1);
' "${TMP_DIR}/no_tok.body"; then
  pass "Private GET /api/v1/me without token -> 401 from API Gateway authorizer"
else
  fail "Private GET /api/v1/me without token -> status=$(read_status "${TMP_DIR}/no_tok") body=$(cat "${TMP_DIR}/no_tok.body")"
fi

# 3. Broken token -> 401 from API Gateway JWT authorizer
request "${TMP_DIR}/bad_tok" GET "${API_BASE}/api/v1/me" \
  -H "Authorization: Bearer not.a.valid-jwt"
if [[ "$(read_status "${TMP_DIR}/bad_tok")" == "401" ]] && node -e '
  const fs = require("fs");
  const b = JSON.parse(fs.readFileSync(process.argv[1], "utf8"));
  process.exit(b.message === "Unauthorized" && !b.code ? 0 : 1);
' "${TMP_DIR}/bad_tok.body"; then
  pass "Private GET /api/v1/me with broken token -> 401 from API Gateway authorizer"
else
  fail "Private GET /api/v1/me with broken token -> status=$(read_status "${TMP_DIR}/bad_tok") body=$(cat "${TMP_DIR}/bad_tok.body")"
fi

# 4. Scheduler token (client_credentials) accepted by authorizer and enforced by core-api
request "${TMP_DIR}/sched_tok" POST "${KC_URL}/realms/fleetpulse/protocol/openid-connect/token" \
  -d "grant_type=client_credentials" \
  -d "client_id=fleetpulse-scheduler" \
  --data-urlencode "client_secret=${KEYCLOAK_SCHEDULER_SECRET}"
if [[ "$(read_status "${TMP_DIR}/sched_tok")" == "200" ]]; then
  SCHED_TOKEN="$(node -e '
    const fs = require("fs");
    process.stdout.write(JSON.parse(fs.readFileSync(process.argv[1], "utf8")).access_token || "");
  ' "${TMP_DIR}/sched_tok.body")"
  SCHED_CLAIMS="$(decode_jwt_payload "${SCHED_TOKEN}")"
  if node -e '
    const c = JSON.parse(process.argv[1]);
    const issOk = c.iss === process.argv[2];
    const aud = Array.isArray(c.aud) ? c.aud : (c.aud ? [c.aud] : []);
    const clientOk = c.client_id === "fleetpulse-scheduler" || aud.includes("fleetpulse-scheduler");
    process.exit(issOk && clientOk ? 0 : 1);
  ' "${SCHED_CLAIMS}" "${EXPECTED_ISSUER}"; then
    pass "Scheduler JWT claims verified (iss=${EXPECTED_ISSUER}, client_id/aud=fleetpulse-scheduler)"
  else
    fail "Scheduler JWT claims unexpected: ${SCHED_CLAIMS}"
  fi

  request "${TMP_DIR}/sched_job" POST "${API_BASE}/api/internal/jobs/pending-account-cleanup" \
    -H "Authorization: Bearer ${SCHED_TOKEN}"
  if [[ "$(read_status "${TMP_DIR}/sched_job")" == "204" ]]; then
    pass "Scheduler POST /api/internal/jobs/pending-account-cleanup -> 204 from core-api"
  else
    fail "Scheduler POST /api/internal/jobs/pending-account-cleanup -> status=$(read_status "${TMP_DIR}/sched_job") body=$(cat "${TMP_DIR}/sched_job.body")"
  fi

  request "${TMP_DIR}/sched_veh" GET "${API_BASE}/api/v1/vehicles" \
    -H "Authorization: Bearer ${SCHED_TOKEN}"
  if [[ "$(read_status "${TMP_DIR}/sched_veh")" == "403" ]] && node -e '
    const fs = require("fs");
    const b = JSON.parse(fs.readFileSync(process.argv[1], "utf8"));
    process.exit(b.code === "FORBIDDEN" ? 0 : 1);
  ' "${TMP_DIR}/sched_veh.body"; then
    pass "Scheduler GET /api/v1/vehicles -> 403 FORBIDDEN from core-api (authorizer accepted token)"
  else
    fail "Scheduler GET /api/v1/vehicles -> status=$(read_status "${TMP_DIR}/sched_veh") body=$(cat "${TMP_DIR}/sched_veh.body")"
  fi
else
  fail "Failed to obtain scheduler token (status=$(read_status "${TMP_DIR}/sched_tok"))"
fi

# 5. fleetpulse-web Authorization Code + PKCE login (never enables direct access grants)
HEX_ID="$(node -e 'process.stdout.write(require("crypto").randomBytes(6).toString("hex"))')"
TEST_EMAIL="floci-check-${HEX_ID}@example.invalid"
TEST_PASS="Aa1$(node -e 'process.stdout.write(require("crypto").randomBytes(12).toString("hex"))')"
SIGNUP_BODY="$(node -e '
  process.stdout.write(JSON.stringify({
    accountName: "Floci Check",
    adminName: "Check",
    plan: "PERSONAL",
    email: process.argv[1],
    password: process.argv[2],
    gpsVehicles: 0,
    phoneVehicles: 1
  }));
' "${TEST_EMAIL}" "${TEST_PASS}")"

request "${TMP_DIR}/signup" POST "${API_BASE}/api/v1/signup" \
  -H "Content-Type: application/json" \
  --data-binary "${SIGNUP_BODY}"

if [[ "$(read_status "${TMP_DIR}/signup")" == "201" ]]; then
  pass "Public POST /api/v1/signup -> 201 from core-api"

  request "${TMP_DIR}/admin_tok" POST "${KC_URL}/realms/master/protocol/openid-connect/token" \
    -d "grant_type=password" \
    -d "client_id=admin-cli" \
    --data-urlencode "username=${KEYCLOAK_ADMIN}" \
    --data-urlencode "password=${KEYCLOAK_ADMIN_PASSWORD}"
  ADMIN_TOKEN="$(node -e '
    const fs = require("fs");
    process.stdout.write(JSON.parse(fs.readFileSync(process.argv[1], "utf8")).access_token || "");
  ' "${TMP_DIR}/admin_tok.body")"

  request "${TMP_DIR}/kc_user" GET \
    "${KC_URL}/admin/realms/fleetpulse/users?exact=true&email=${TEST_EMAIL}" \
    -H "Authorization: Bearer ${ADMIN_TOKEN}"
  KC_USER_ID="$(node -e '
    const fs = require("fs");
    const users = JSON.parse(fs.readFileSync(process.argv[1], "utf8"));
    process.stdout.write(users[0]?.id || "");
  ' "${TMP_DIR}/kc_user.body")"

  # Signup sets only firstName; complete profile so interactive login does not stop at UPDATE_PROFILE.
  if [[ -n "${KC_USER_ID}" ]]; then
    UPDATE_USER="$(node -e '
      process.stdout.write(JSON.stringify({
        firstName: "Check",
        lastName: "User",
        email: process.argv[1],
        emailVerified: true,
        requiredActions: []
      }));
    ' "${TEST_EMAIL}")"
    request "${TMP_DIR}/kc_user_upd" PUT \
      "${KC_URL}/admin/realms/fleetpulse/users/${KC_USER_ID}" \
      -H "Authorization: Bearer ${ADMIN_TOKEN}" \
      -H "Content-Type: application/json" \
      --data-binary "${UPDATE_USER}"
  fi

  PKCE_JSON="$(node -e '
    const crypto = require("crypto");
    const verifier = crypto.randomBytes(32).toString("base64url");
    const challenge = crypto.createHash("sha256").update(verifier).digest("base64url");
    const state = crypto.randomBytes(16).toString("base64url");
    process.stdout.write(JSON.stringify({ verifier, challenge, state }));
  ')"
  CODE_VERIFIER="$(node -e 'process.stdout.write(JSON.parse(process.argv[1]).verifier)' "${PKCE_JSON}")"
  CODE_CHALLENGE="$(node -e 'process.stdout.write(JSON.parse(process.argv[1]).challenge)' "${PKCE_JSON}")"
  OAUTH_STATE="$(node -e 'process.stdout.write(JSON.parse(process.argv[1]).state)' "${PKCE_JSON}")"

  AUTH_URL="${KC_URL}/realms/fleetpulse/protocol/openid-connect/auth"
  curl -sS --noproxy '*' --max-time 10 -c "${TMP_DIR}/cookies.txt" -b "${TMP_DIR}/cookies.txt" \
    -G "${AUTH_URL}" \
    --data-urlencode "client_id=fleetpulse-web" \
    --data-urlencode "response_type=code" \
    --data-urlencode "scope=openid" \
    --data-urlencode "redirect_uri=${WEB_REDIRECT_URI}" \
    --data-urlencode "code_challenge=${CODE_CHALLENGE}" \
    --data-urlencode "code_challenge_method=S256" \
    --data-urlencode "state=${OAUTH_STATE}" \
    -o "${TMP_DIR}/login.html"

  FORM_ACTION="$(node -e '
    const fs = require("fs");
    const html = fs.readFileSync(process.argv[1], "utf8");
    const m = html.match(/<form[^>]*id="kc-form-login"[^>]*action="([^"]+)"/i)
      || html.match(/<form[^>]*action="([^"]+)"[^>]*id="kc-form-login"/i);
    if (!m) process.exit(1);
    const url = m[1].replace(/&amp;/g, "&");
    process.stdout.write(url);
  ' "${TMP_DIR}/login.html" || true)"

  if [[ -z "${FORM_ACTION}" ]]; then
    fail "Could not extract Keycloak login form action from PKCE authorize response"
  else
    request "${TMP_DIR}/login_post" POST "${FORM_ACTION}" \
      -b "${TMP_DIR}/cookies.txt" -c "${TMP_DIR}/cookies.txt" \
      --data-urlencode "username=${TEST_EMAIL}" \
      --data-urlencode "password=${TEST_PASS}" \
      --data-urlencode "credentialId="
    LOCATION="$(header_value "${TMP_DIR}/login_post.headers" "location")"
    AUTH_CODE="$(node -e '
      const raw = process.argv[1];
      const expectedState = process.argv[2];
      if (!raw) process.exit(1);
      const u = new URL(raw);
      if (u.searchParams.get("state") !== expectedState) process.exit(2);
      const code = u.searchParams.get("code");
      if (!code) process.exit(3);
      process.stdout.write(code);
    ' "${LOCATION}" "${OAUTH_STATE}" || true)"

    if [[ -z "${AUTH_CODE}" ]]; then
      fail "PKCE login redirect missing valid code/state (status=$(read_status "${TMP_DIR}/login_post"), location=${LOCATION})"
    else
      request "${TMP_DIR}/web_tok" POST "${KC_URL}/realms/fleetpulse/protocol/openid-connect/token" \
        -d "grant_type=authorization_code" \
        -d "client_id=fleetpulse-web" \
        --data-urlencode "code=${AUTH_CODE}" \
        --data-urlencode "redirect_uri=${WEB_REDIRECT_URI}" \
        --data-urlencode "code_verifier=${CODE_VERIFIER}"

      if [[ "$(read_status "${TMP_DIR}/web_tok")" == "200" ]]; then
        WEB_TOKEN="$(node -e '
          const fs = require("fs");
          process.stdout.write(JSON.parse(fs.readFileSync(process.argv[1], "utf8")).access_token || "");
        ' "${TMP_DIR}/web_tok.body")"
        WEB_CLAIMS="$(decode_jwt_payload "${WEB_TOKEN}")"
        if node -e '
          const c = JSON.parse(process.argv[1]);
          const issOk = c.iss === process.argv[2];
          const aud = Array.isArray(c.aud) ? c.aud : (c.aud ? [c.aud] : []);
          const audOk = aud.includes("fleetpulse-web");
          process.exit(issOk && audOk ? 0 : 1);
        ' "${WEB_CLAIMS}" "${EXPECTED_ISSUER}"; then
          pass "fleetpulse-web PKCE token has iss=${EXPECTED_ISSUER} and aud includes fleetpulse-web"
        else
          fail "fleetpulse-web PKCE token claims mismatch: ${WEB_CLAIMS}"
        fi

        request "${TMP_DIR}/me" GET "${API_BASE}/api/v1/me" \
          -H "Authorization: Bearer ${WEB_TOKEN}"
        if [[ "$(read_status "${TMP_DIR}/me")" == "200" ]] && node -e '
          const fs = require("fs");
          const b = JSON.parse(fs.readFileSync(process.argv[1], "utf8"));
          process.exit(b.userId && b.role === "ACCOUNT_ADMIN" ? 0 : 1);
        ' "${TMP_DIR}/me.body"; then
          pass "GET /api/v1/me with fleetpulse-web PKCE token -> 200 ACCOUNT_ADMIN from core-api"
        else
          fail "GET /api/v1/me with fleetpulse-web PKCE token -> status=$(read_status "${TMP_DIR}/me") body=$(cat "${TMP_DIR}/me.body")"
        fi

        # Verify /assistant/{proxy+} route forwards JWT to assistant service.
        request "${TMP_DIR}/assistant" POST "${API_BASE}/assistant/ask" \
          -H "Authorization: Bearer ${WEB_TOKEN}" \
          -H "Content-Type: application/json" \
          --data-binary '{"question":"ping"}'
        if [[ "$(read_status "${TMP_DIR}/assistant")" == "503" ]] && node -e '
          const fs = require("fs");
          const b = JSON.parse(fs.readFileSync(process.argv[1], "utf8"));
          process.exit(b.code === "ASSISTANT_UNAVAILABLE" ? 0 : 1);
        ' "${TMP_DIR}/assistant.body"; then
          pass "POST /assistant/ask with PKCE token -> 503 ASSISTANT_UNAVAILABLE from assistant"
        else
          fail "POST /assistant/ask with PKCE token -> status=$(read_status "${TMP_DIR}/assistant") body=$(cat "${TMP_DIR}/assistant.body")"
        fi
      else
        fail "PKCE code exchange failed (status=$(read_status "${TMP_DIR}/web_tok")) body=$(cat "${TMP_DIR}/web_tok.body")"
      fi
    fi
  fi
else
  fail "Public POST /api/v1/signup -> status=$(read_status "${TMP_DIR}/signup") body=$(cat "${TMP_DIR}/signup.body")"
fi

# 6. Stripe webhook without signature -> 400 INVALID_SIGNATURE from core-api (not authorizer)
request "${TMP_DIR}/stripe" POST "${API_BASE}/api/v1/webhooks/payments" \
  -H "Content-Type: application/json" \
  --data-binary '{"id":"evt_floci_check","type":"checkout.session.completed","data":{"object":{}}}'
if [[ "$(read_status "${TMP_DIR}/stripe")" == "400" ]] && node -e '
  const fs = require("fs");
  const b = JSON.parse(fs.readFileSync(process.argv[1], "utf8"));
  process.exit(b.code === "INVALID_SIGNATURE" ? 0 : 1);
' "${TMP_DIR}/stripe.body"; then
  pass "POST /api/v1/webhooks/payments without signature -> 400 INVALID_SIGNATURE from core-api"
else
  fail "POST /api/v1/webhooks/payments without signature -> status=$(read_status "${TMP_DIR}/stripe") body=$(cat "${TMP_DIR}/stripe.body")"
fi

# 7. Phone tracker and OsmAnd with unknown device -> answered by gps-gateway
request "${TMP_DIR}/tracker" POST "${API_BASE}/api/v1/tracker/000000000000000/positions" \
  -H "Content-Type: application/json" \
  --data-binary '[{"lat":-0.22,"lon":-78.49,"recordedAt":"2026-01-01T00:00:00Z"}]'
if [[ "$(read_status "${TMP_DIR}/tracker")" == "401" ]] && node -e '
  const fs = require("fs");
  const b = JSON.parse(fs.readFileSync(process.argv[1], "utf8"));
  process.exit(b.code === "INVALID_TRACKER_TOKEN" ? 0 : 1);
' "${TMP_DIR}/tracker.body"; then
  pass "POST /api/v1/tracker/.../positions -> 401 INVALID_TRACKER_TOKEN from gps-gateway"
else
  fail "POST /api/v1/tracker/.../positions -> status=$(read_status "${TMP_DIR}/tracker") body=$(cat "${TMP_DIR}/tracker.body")"
fi

request "${TMP_DIR}/osmand" POST "${API_BASE}/api/osmand?id=000000000000000&lat=-0.22&lon=-78.49&timestamp=1765368000"
if [[ "$(read_status "${TMP_DIR}/osmand")" == "404" ]] && node -e '
  const fs = require("fs");
  const b = JSON.parse(fs.readFileSync(process.argv[1], "utf8"));
  process.exit(b.code === "DEVICE_NOT_FOUND" ? 0 : 1);
' "${TMP_DIR}/osmand.body"; then
  pass "POST /api/osmand?id=unknown... -> 404 DEVICE_NOT_FOUND from gps-gateway"
else
  fail "POST /api/osmand?id=unknown... -> status=$(read_status "${TMP_DIR}/osmand") body=$(cat "${TMP_DIR}/osmand.body")"
fi

# 8. CORS preflight: allowed origins get headers, disallowed origin gets none
for origin in "http://localhost:4321" "http://localhost:5173" "http://localhost:5174"; do
  slug="$(echo "${origin}" | tr -c 'a-zA-Z0-9' '_')"
  request "${TMP_DIR}/cors_${slug}" OPTIONS "${API_BASE}/api/v1/me" \
    -H "Origin: ${origin}" \
    -H "Access-Control-Request-Method: GET" \
    -H "Access-Control-Request-Headers: authorization,content-type"
  acao="$(header_value "${TMP_DIR}/cors_${slug}.headers" "access-control-allow-origin")"
  acac="$(header_value "${TMP_DIR}/cors_${slug}.headers" "access-control-allow-credentials")"
  acam="$(header_value "${TMP_DIR}/cors_${slug}.headers" "access-control-allow-methods")"
  acah="$(header_value "${TMP_DIR}/cors_${slug}.headers" "access-control-allow-headers")"
  if [[ "$(read_status "${TMP_DIR}/cors_${slug}")" == "204" && "${acao}" == "${origin}" && "${acac}" == "true" ]] \
    && node -e '
      const methods = process.argv[1].toUpperCase().split(",").map(s => s.trim());
      const headers = process.argv[2].toLowerCase().split(",").map(s => s.trim());
      const mOk = ["GET","POST","PUT","PATCH","DELETE","OPTIONS"].every(m => methods.includes(m));
      const hOk = ["authorization","content-type"].every(h => headers.includes(h));
      process.exit(mOk && hOk ? 0 : 1);
    ' "${acam}" "${acah}"; then
    pass "CORS preflight allowed for ${origin} (204, credentials, methods, headers)"
  else
    fail "CORS preflight failed for ${origin} (status=$(read_status "${TMP_DIR}/cors_${slug}"), acao='${acao}', acac='${acac}', acam='${acam}', acah='${acah}')"
  fi
done

request "${TMP_DIR}/cors_bad" OPTIONS "${API_BASE}/api/v1/me" \
  -H "Origin: https://evil.example" \
  -H "Access-Control-Request-Method: GET" \
  -H "Access-Control-Request-Headers: authorization,content-type"
bad_acao="$(header_value "${TMP_DIR}/cors_bad.headers" "access-control-allow-origin")"
bad_acac="$(header_value "${TMP_DIR}/cors_bad.headers" "access-control-allow-credentials")"
if [[ "$(read_status "${TMP_DIR}/cors_bad")" == "204" && -z "${bad_acao}" && -z "${bad_acac}" ]]; then
  pass "CORS preflight disallowed for https://evil.example -> 204 without CORS headers"
else
  fail "CORS preflight disallowed failed (status=$(read_status "${TMP_DIR}/cors_bad"), acao='${bad_acao}', acac='${bad_acac}')"
fi

# 9. /ws is NOT in the HTTP API and still connects via the Spring api-gateway on port 8000
request "${TMP_DIR}/ws_floci" GET "${API_BASE}/ws"
if [[ "$(read_status "${TMP_DIR}/ws_floci")" == "404" ]] && node -e '
  const fs = require("fs");
  const b = JSON.parse(fs.readFileSync(process.argv[1], "utf8"));
  process.exit(b.message === "Not Found" ? 0 : 1);
' "${TMP_DIR}/ws_floci.body"; then
  pass "GET /ws on Floci HTTP API -> 404 Not Found (omitted by design)"
else
  fail "GET /ws on Floci HTTP API -> status=$(read_status "${TMP_DIR}/ws_floci") body=$(cat "${TMP_DIR}/ws_floci.body")"
fi

set +e
curl -sS --http1.1 --noproxy '*' --max-time 2 \
  -D "${TMP_DIR}/ws_gw.headers" -o /dev/null \
  -H "Origin: http://localhost:5173" \
  -H "Connection: Upgrade" \
  -H "Upgrade: websocket" \
  -H "Sec-WebSocket-Version: 13" \
  -H "Sec-WebSocket-Key: dGhlIHNhbXBsZSBub25jZQ==" \
  "${GATEWAY_URL}/ws"
ws_curl_rc=$?
set -e
if [[ "${ws_curl_rc}" -eq 0 || "${ws_curl_rc}" -eq 28 ]] && [[ -f "${TMP_DIR}/ws_gw.headers" ]]; then
  ws_upgrade="$(header_value "${TMP_DIR}/ws_gw.headers" "upgrade")"
  ws_accept="$(header_value "${TMP_DIR}/ws_gw.headers" "sec-websocket-accept")"
  if grep -q '^HTTP/1\.1 101' "${TMP_DIR}/ws_gw.headers" \
    && [[ "${ws_upgrade,,}" == "websocket" ]] \
    && [[ "${ws_accept}" == "s3pPLMBiTxaQ9kYGzzhZRbK+xOo=" ]]; then
    pass "WebSocket handshake on ${GATEWAY_URL}/ws -> 101 Switching Protocols"
  else
    fail "WebSocket handshake on ${GATEWAY_URL}/ws failed: $(head -n 1 "${TMP_DIR}/ws_gw.headers" || true) upgrade='${ws_upgrade}' accept='${ws_accept}'"
  fi
else
  fail "WebSocket handshake curl failed (rc=${ws_curl_rc}) on ${GATEWAY_URL}/ws"
fi

echo "Summary: ${PASS_COUNT} passed, ${FAIL_COUNT} failed."
if [[ "${FAIL_COUNT}" -ne 0 ]]; then
  exit 1
fi
