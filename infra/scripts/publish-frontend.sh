#!/bin/bash
# Copies the web app and the customer page from their containers to S3 (FTW-337).
# fleetpulse-sync runs it after `docker compose up`. An app without changes is not copied again.
# Usage: publish-frontend.sh <bucket> <docker compose command...>
set -euo pipefail

BUCKET=${1:-}
[ -n "$BUCKET" ] && [ $# -gt 1 ] || { echo "usage: $0 <bucket> <docker compose command...>"; exit 1; }
shift
COMPOSE=("$@")
WORK=$(mktemp -d)
trap 'rm -rf "$WORK"' EXIT

FOREVER="public, max-age=31536000, immutable"

# publish <folder in S3> <service> <files in the container> <address of config.json>
publish() {
  local folder=$1 service=$2 files=$3 config_url=$4 container config="" version
  # Compose fails when the profile of the service is off.
  container=$("${COMPOSE[@]}" ps -q "$service" 2>/dev/null || true)
  if [ -z "$container" ]; then
    echo "publish-frontend: $service is not running, skipped"
    return
  fi

  # nginx writes config.json with the values of this environment, so ask the container for it.
  for _ in $(seq 15); do
    config=$(docker exec "$container" wget -qO- "$config_url" 2>/dev/null) && break
    sleep 2
  done
  [ -n "$config" ] || { echo "publish-frontend: $service does not answer"; return 1; }

  version="$(docker inspect --format '{{.Image}}' "$container") $(sha256sum <<<"$config" | cut -d' ' -f1)"
  if [ "$(aws s3 cp "s3://$BUCKET/versions/$folder" - 2>/dev/null)" = "$version" ]; then
    return
  fi

  docker cp -q "$container:$files/." "$WORK/$folder"
  printf '%s' "$config" > "$WORK/$folder/config.json"

  # The page goes last: it must not ask for a file that is not there yet. The old files stay for the
  # tabs that are still open.
  local target="s3://$BUCKET/$folder" type
  aws s3 cp "$WORK/$folder/assets" "$target/assets" --recursive --only-show-errors --cache-control "$FOREVER" \
    --exclude '*.wasm' --exclude '*.webp' --exclude '*.woff2'
  # The AWS CLI does not always know these types, and the browser refuses a wrong one.
  for type in application/wasm image/webp font/woff2; do
    aws s3 cp "$WORK/$folder/assets" "$target/assets" --recursive --only-show-errors --cache-control "$FOREVER" \
      --exclude '*' --include "*.${type#*/}" --content-type "$type"
  done
  aws s3 cp "$WORK/$folder" "$target" --recursive --only-show-errors --exclude 'assets/*' --exclude index.html \
    --cache-control no-store
  aws s3 cp "$WORK/$folder/index.html" "$target/index.html" --only-show-errors --cache-control no-store
  printf '%s' "$version" | aws s3 cp - "s3://$BUCKET/versions/$folder" --only-show-errors
  echo "publish-frontend: $service published in $target"
}

# In the background, so an app that fails does not stop the other one, and `set -e` still works inside.
publish app fleet-app /usr/share/nginx/html/app http://127.0.0.1:4173/app/config.json & APP=$!
publish track customer-page /usr/share/nginx/html http://127.0.0.1:4174/config.json & TRACK=$!
STATUS=0
wait "$APP" || STATUS=1
wait "$TRACK" || STATUS=1
exit $STATUS
