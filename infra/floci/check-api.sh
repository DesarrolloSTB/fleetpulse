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

echo "Summary: ${PASS_COUNT} passed, ${FAIL_COUNT} failed."
if [[ "${FAIL_COUNT}" -ne 0 ]]; then
  exit 1
fi
