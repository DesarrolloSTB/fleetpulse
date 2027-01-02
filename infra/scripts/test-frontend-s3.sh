#!/bin/bash
# Checks the /app and /track routes of infra/Caddyfile with FRONTEND_SOURCE=s3 and with containers
# (FTW-337). A second Caddy plays the part of S3 and of the containers. It only needs Docker.
# Usage: infra/scripts/test-frontend-s3.sh
set -euo pipefail
cd "$(dirname "$0")/../.."
# Git Bash on Windows must not change the paths of the containers.
export MSYS_NO_PATHCONV=1

IMAGE=caddy:2.9.1-alpine
NET="fp-frontend-test-$$"
FAILED=0
cleanup() {
  docker rm -f "$NET-origin" "$NET-s3" "$NET-containers" >/dev/null 2>&1 || true
  docker network rm "$NET" >/dev/null 2>&1 || true
}
trap cleanup EXIT
docker network create "$NET" >/dev/null

# Like S3: 403 for a missing file, and its own headers. It repeats what it received.
docker run -d --name "$NET-origin" --network "$NET" --network-alias origin "$IMAGE" sh -c '
cat > /tmp/Caddyfile <<"CADDY"
:80 {
	header X-Amz-Request-Id test
	header X-Got "uri={uri} cookie={header.Cookie} auth={header.Authorization} host={host} fwd={header.X-Forwarded-Host}{header.X-Forwarded-For}{header.Cf-Connecting-Ip}{header.Referer}."
	@file path /app/index.html /app/config.json /app/assets/a.js /track/index.html /track/config.json /track/assets/b.js
	respond @file "file {path}" 200
	respond "AccessDenied" 403
}
CADDY
caddy run --config /tmp/Caddyfile' >/dev/null

for MODE in s3 containers; do
  docker create --name "$NET-$MODE" --network "$NET" \
    -e SITE_ADDRESS=:80 -e ACME_EMAIL=ci@example.com \
    -e FRONTEND_SOURCE=$MODE -e FRONTEND_S3_ORIGIN=http://origin:80 \
    -e FLEET_APP_UPSTREAM=origin:80 -e CUSTOMER_PAGE_UPSTREAM=origin:80 "$IMAGE" >/dev/null
  docker cp -q infra/Caddyfile "$NET-$MODE:/etc/caddy/Caddyfile"
  docker start "$NET-$MODE" >/dev/null
done

# check <mode> <path> <text that must be in the answer, headers included>
check() {
  local answer
  answer=$(docker exec "$NET-$1" wget -S -O- --header 'Cookie: secret' --header 'Authorization: Bearer secret' \
    --header 'CF-Connecting-IP: 192.0.2.1' --header 'Referer: http://x/?code=1' \
    "http://127.0.0.1$2" 2>&1 || true)
  if grep -qF -- "$3" <<<"$answer"; then
    echo "ok   $1 $2 -> $3"
  else
    echo "FAIL $1 $2: expected '$3' in: $answer"
    return 1
  fi
}

for MODE in s3 containers; do
  for _ in $(seq 100); do
    docker exec "$NET-$MODE" wget -qO- http://127.0.0.1/app/index.html >/dev/null 2>&1 && break
    sleep 0.2
  done
done

# All at the same time.
CHECKS=()
check s3 /app/ 'file /app/index.html' & CHECKS+=($!)
check s3 /app/vehicles/12 'file /app/index.html' & CHECKS+=($!)
check s3 '/app/callback?code=abc' 'uri=/app/index.html cookie= auth= host=origin fwd=.' & CHECKS+=($!)
check s3 /app/config.json 'file /app/config.json' & CHECKS+=($!)
check s3 /app/assets/a.js 'file /app/assets/a.js' & CHECKS+=($!)
check s3 /app/assets/old.js '404 Not Found' & CHECKS+=($!)
check s3 /track/some.token 'file /track/index.html' & CHECKS+=($!)
check s3 /assets/b.js 'file /track/assets/b.js' & CHECKS+=($!)
check s3 /config.json 'file /track/config.json' & CHECKS+=($!)
check s3 /app/ 'Content-Security-Policy' & CHECKS+=($!)
check containers /app/config.json 'file /app/config.json' & CHECKS+=($!)
# Not /track/assets/b.js: the containers get the path without changes.
check containers /assets/b.js '403 Forbidden' & CHECKS+=($!)
for CHECK in "${CHECKS[@]}"; do
  wait "$CHECK" || FAILED=1
done

if docker exec "$NET-s3" wget -S -O- http://127.0.0.1/app/ 2>&1 | grep -i 'x-amz-'; then
  echo "FAIL the headers of S3 reach the browser"; FAILED=1
fi
exit $FAILED
