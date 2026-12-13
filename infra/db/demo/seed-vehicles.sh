#!/usr/bin/env bash
set -euo pipefail

if [[ $# -ne 1 || -z ${1//[[:space:]]/} ]]; then
    echo "Usage: bash infra/db/demo/seed-vehicles.sh <demo-keycloak-user-subject>" >&2
    exit 2
fi

seed_dir=$(dirname -- "${BASH_SOURCE[0]}")
# Services by name, so it works whatever the engine calls the containers.
compose() { "${CONTAINER_ENGINE:-docker}" compose -f "$seed_dir/../../compose.yaml" "$@"; }

compose exec -T postgres sh -c '
    export PGPASSWORD="$POSTGRES_PASSWORD"
    exec psql -X -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d "$POSTGRES_DB" -v demo_subject="$1"
' seed "$1" < "$seed_dir/vehicles.sql"

redis_hset() {
    compose exec -T redis sh -c '
        if [ -n "${REDIS_PASSWORD:-}" ]; then export REDISCLI_AUTH="$REDIS_PASSWORD"; fi
        exec redis-cli -e HSET "$@"
    ' seed "$@"
}

# Redis derives online status from last_seen. Rerun immediately before the demo to refresh it.
redis_hset vehicle:f4300000-0000-4000-8000-000000000011:state \
    lat -0.224167 lng -78.493333 speed 47.2 heading 180 last_seen "$(date -u +%Y-%m-%dT%H:%M:%SZ)"
redis_hset vehicle:f4300000-0000-4000-8000-000000000012:state \
    lat -0.235000 lng -78.500000 speed 0 heading 90 last_seen '2000-01-01T00:00:00Z'

echo "Loaded DEMO-001 (recent), DEMO-002 (offline), and DEMO-003 (no live state)."
