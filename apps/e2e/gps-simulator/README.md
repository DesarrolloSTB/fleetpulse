# OsmAnd GPS Simulator (`FTW-64`)

Lightweight, zero-dependency Node.js script that replays a route in Quito, Ecuador to the
FleetPulse OsmAnd ingestion endpoint (`/api/osmand`) via `POST`.

## Prerequisites

- Node.js 22 (see `.nvmrc` at repository root).
- Local FleetPulse stack running (default `BASE_URL` is `http://localhost:8000`, the API gateway,
  which routes `/api/osmand` to the GPS gateway), with the target device IMEIs registered in
  PostgreSQL (`gps_device.imei`).
  - Demo seed IMEIs from `infra/db/demo/vehicles.sql`: `000000000043001`, `000000000043002`,
    `000000000043003`. Load them into the local stack with
    `bash infra/db/demo/seed-vehicles.sh <keycloak-user-sub>`.

## Quick Start

```bash
# Single route pass through the local API gateway (http://localhost:8000)
node apps/e2e/gps-simulator/simulate.mjs

# Continuous loop for multiple vehicles
node apps/e2e/gps-simulator/simulate.mjs --imeis 000000000043001,000000000043002 --cycles 0 --interval-ms 2000

# Trigger speeding state (test value 115 km/h, sent in knots per OsmAnd protocol)
node apps/e2e/gps-simulator/simulate.mjs --mode speeding

# Trigger no-signal / offline state (sends 2 route steps then stops)
node apps/e2e/gps-simulator/simulate.mjs --mode no-signal

# Target a non-local environment explicitly via BASE_URL (never hard-code QA/PROD URLs)
BASE_URL=https://qa.example.invalid node apps/e2e/gps-simulator/simulate.mjs --imeis 000000000043001
```

## Protocol & Rate-Limit Notes

- `OsmandController` (`apps/backend/services/gps-gateway`) accepts `POST` (and `GET`) on `/api/osmand`
  with query parameters `id` (IMEI), `lat`, `lon`, `timestamp` (Unix seconds), `speed` (knots),
  and `bearing` (degrees).
- **SOS / engine-on:** SOS and engine-on (`ignition`) states cannot be simulated via OsmAnd until
  the backend supports them.
- **Rate limit:** `api-gateway` (`application.yml`) limits `/api/osmand` to 60 requests per 60 s
  per IMEI. Keep `--interval-ms >= 1000` (the simulator prints a warning if `< 1000`).
- **Step counting:** `--stop-after <n>` counts route steps (each step sends one point per IMEI),
  and stops immediately after the last allowed step without an extra sleep.

## GT06 tracker (`FTW-246`)

`drive.mjs` drives the same route like the hardware tracker (WanWay GS10G): GT06 packets over TCP, port 5023.

```bash
# DEMO-002 of the demo seed, on the local stack
pnpm --filter @fleetpulse/e2e simulate:gt06

# Another server and tracker, with the battery at 5 % and without power from the vehicle
node apps/e2e/gps-simulator/drive.mjs --host gps.example.invalid --imei 000000000043002 --battery 1 --unplugged
```

- The battery is a level from 0 to 6, as in the real packet.
- The engine is on while it drives and off at the end, so the vehicle stays "Parked".
- It fails when the server does not know the IMEI. Never use the IMEI of the real tracker.
- `gt06.mjs` has the packets, for other tests. Their bytes are in [FTW-190](../../../docs/specs/FTW-190.md).
