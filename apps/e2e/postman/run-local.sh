#!/usr/bin/env bash
set +x
set -euo pipefail
cd "$(dirname "$0")"

host=${1:-localhost}
if [[ $# -gt 1 || ( $host != localhost && $host != 127.0.0.1 ) ]]; then
  echo "Use localhost or 127.0.0.1." >&2
  exit 2
fi
: "${KEYCLOAK_ADMIN:?}" "${KEYCLOAK_ADMIN_PASSWORD:?}" "${POSTGRES_PASSWORD:?}"
command -v psql >/dev/null || { echo "Install the PostgreSQL client." >&2; exit 1; }
export NO_PROXY=localhost,127.0.0.1 no_proxy=localhost,127.0.0.1
gateway=http://$host:8000
kc=http://localhost:8080
realm=$kc/admin/realms/fleetpulse
client=fleetpulse-local-cli
username=ftw-222-local-admin@example.invalid
http=(curl -q -fsS --noproxy '*')
db() {
  PGHOSTADDR=127.0.0.1 PGPASSWORD=$POSTGRES_PASSWORD psql -XqAtw -v ON_ERROR_STOP=1 \
    -h localhost -p 5432 -U "${POSTGRES_USER:-fleetpulse}" -d fleetpulse "$@"
}
admin_token=$(printf %s "$KEYCLOAK_ADMIN_PASSWORD" | "${http[@]}" \
  -d grant_type=password -d client_id=admin-cli --data-urlencode "username=$KEYCLOAK_ADMIN" \
  --data-urlencode password@- "$kc/realms/master/protocol/openid-connect/token" | jq -er .access_token)
admin=("${http[@]}" -H "Authorization: Bearer $admin_token")
clients=$("${admin[@]}" "$realm/clients?clientId=$client")
if jq -e 'length == 0' <<<"$clients" >/dev/null; then
  "${admin[@]}" "$realm/clients" --json '{
    "clientId":"fleetpulse-local-cli","protocol":"openid-connect","publicClient":true,
    "standardFlowEnabled":false,"directAccessGrantsEnabled":true,"fullScopeAllowed":true,
    "defaultClientScopes":["basic","roles","profile","email"]
  }'
fi

profile="FROM user_profile p JOIN account a ON a.id=p.account_id
  WHERE p.email='$username' AND p.role='ACCOUNT_ADMIN' AND a.name='FTW-222 local' AND a.plan='BUSINESS'"
subject=$(db -c "SELECT p.keycloak_id $profile")
password="Aa1$(openssl rand -hex 20)"
if [[ -z $subject ]]; then
  jq -nc --arg email "$username" --arg password "$password" \
    '{accountName:"FTW-222 local",adminName:"Local",plan:"BUSINESS",email:$email,
      password:$password,gpsVehicles:0,phoneVehicles:1}' |
    "${http[@]}" --json @- "$gateway/api/v1/signup" >/dev/null
  subject=$(db -c "SELECT p.keycloak_id $profile")
else
  jq -nc --arg value "$password" '{type:"password",value:$value,temporary:false}' |
    "${admin[@]}" -X PUT --json @- "$realm/users/$subject/reset-password"
fi
[[ -n $subject ]] || { echo "Signup profile missing." >&2; exit 1; }
# Signup supplies only the first name. Complete the profile for password login.
"${admin[@]}" -X PUT --json "{\"firstName\":\"Local\",\"lastName\":\"Admin\",\"email\":\"$username\"}" "$realm/users/$subject"
db -c "UPDATE account SET status='ACTIVE' WHERE status='PENDING_PAYMENT'
  AND id IN (SELECT p.account_id $profile)"

# Keep the password out of pnpm's command and error messages.
export username password gateway
unset KEYCLOAK_ADMIN_PASSWORD POSTGRES_PASSWORD
pnpm --package=newman@6.2.3 dlx bash -c '
  exec newman run fleetpulse.postman_collection.json --ignore-redirects \
    --env-var keycloakUrl=http://localhost:8080 --env-var cliClientId=fleetpulse-local-cli \
    --env-var "gatewayUrl=$gateway" --env-var "apiBaseUrl=$gateway/api" \
    --env-var "healthUrl=$gateway/actuator/health" --env-var "username=$username" \
    --env-var "password=$password" --folder Login --folder Public --folder Account \
    --folder Users --folder Vehicles --folder Tracker --folder "Phone cleanup"
'
