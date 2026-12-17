# 11.2 Spike: n8n, RAG and MCP

Date: 2026-11-28. Branch: `feature/FTW-10-spike`. All artefacts are under
`spikes/ftw-10/`. Goal: one small exercise per technology to decide how each fits
FleetPulse (GPS fleet tracking SaaS, Spring Boot + React, PostgreSQL 16 + pgvector,
MongoDB, Redis).

## Verification environment (read this first)

Docker CLI 29.9.2 and Compose 5.6.1 are installed, but the daemon is not reachable
from this session:

```text
$ docker version
permission denied while trying to connect to the Docker API at unix:///var/run/docker.sock
$ sudo -n docker info
sudo: a password is required
```

Therefore **no `docker compose up` was run**. Both compose files were syntax-checked
with `docker compose config` (exit code 0), and each exercise was exercised by a
local no-Docker path where possible. No API keys are configured in this session
(`ANTHROPIC_API_KEY` and `OPENAI_API_KEY` are unset), so the RAG exercise ran in its
declared DEMO mode.

---

## 1. n8n: SOS webhook -> email via Mailpit

### What was done

`n8n/compose.yaml` starts n8n (port 5678) and Mailpit (SMTP 1025, web inbox 8025).
Mailpit is a local SMTP sink, so no real email leaves the machine.
`n8n/workflow.json` is an exported workflow with two nodes:
`Webhook` (POST `/webhook/ftw10-sos`, `responseMode: onReceived`) -> `Send Email`
(SMTP to Mailpit) using the example payload from FTW-10:

```json
{"type":"alert","vehicleId":"veh_123","alertType":"SOS","lat":-0.22,"lng":-78.49,"time":"2026-11-26T19:30:00Z"}
```

### How to run

See `n8n/README.md`. Short version, from `spikes/ftw-10/n8n`:

```bash
docker compose up -d
# create SMTP credential "Mailpit SMTP (local)": host mailpit, port 1025, no TLS/auth
# import workflow.json in the n8n UI and keep it Active
curl -i -X POST http://localhost:5678/webhook/ftw10-sos \
  -H 'Content-Type: application/json' \
  -d '{"type":"alert","vehicleId":"veh_123","alertType":"SOS","lat":-0.22,"lng":-78.49,"time":"2026-11-26T19:30:00Z"}'
curl -s http://localhost:8025/api/v1/messages
```

Without Docker, use the npm + Mailpit-binary path documented in
`n8n/README.md`, which is what was actually run here.

### Result (real output)

```text
$ cd spikes/ftw-10/n8n && docker compose config >/dev/null && echo "n8n compose config: OK"
n8n compose config: OK

$ python3 -m json.tool workflow.json >/dev/null && echo "workflow.json: valid JSON"
workflow.json: valid JSON
```

The Docker-based run was **not verified** (daemon permission denied, see above).
A complete local no-Docker run **was** verified with n8n 2.49.8 from npm and the
Mailpit 1.34.0 binary, all inside `n8n/`:

```text
$ ./n8n-local/node_modules/.bin/n8n --version
2.49.8

$ npm install --prefix n8n-local n8n@2.49.8    # installed locally, no global changes
$ ./mailpit-local/mailpit --smtp 127.0.0.1:1025 --listen 127.0.0.1:8025 --database mailpit-local/mailpit.db &
$ N8N_USER_FOLDER="$PWD/n8n-local" n8n import:credentials --input=n8n-local/mailpit-credential.json
Successfully imported 1 credential.
$ N8N_USER_FOLDER="$PWD/n8n-local" n8n import:workflow --input=workflow.json
Successfully imported 1 workflow.
$ N8N_USER_FOLDER="$PWD/n8n-local" n8n publish:workflow --id=ftw10-sos-webhook-to-mailpit
Publishing workflow with ID: ftw10-sos-webhook-to-mailpit (current version)
A running n8n applies this change shortly. If n8n is stopped, it applies the change when it starts.
$ N8N_USER_FOLDER="$PWD/n8n-local" n8n start
n8n ready on ::, port 5678

$ curl -i -X POST http://127.0.0.1:5678/webhook/ftw10-sos \
    -H 'Content-Type: application/json' \
    -d '{"type":"alert","vehicleId":"veh_123","alertType":"SOS","lat":-0.22,"lng":-78.49,"time":"2026-11-26T19:30:00Z"}'
HTTP/1.1 200 OK
Content-Type: application/json; charset=utf-8

{"message":"Workflow was started"}

$ curl -s http://127.0.0.1:8025/api/v1/messages
{
  "total": 2,
  ...
  "Subject": "SOS alert from veh_123 (SOS)",
  "From": {"Name": "FleetPulse Alerts", "Address": "alerts@fleetpulse.local"},
  "To": [{"Name": "", "Address": "ops@fleetpulse.local"}],
  "Snippet": "FleetPulse SOS alert Vehicle veh_123 Alert type SOS Position -0.22, -78.49 Time (UTC) 2026-11-26T19:30:00Z ..."
}
```

The first draft of the exported workflow used `from`/`to` and `$json.*`; n8n 2.x
rejected publication (`Missing or invalid required parameters: fromEmail, toEmail`)
and the first test email had empty fields. The committed `workflow.json` uses
`fromEmail`/`toEmail` and `$json.body.*`, and the re-run produced the output above.
Two emails appear because the webhook was fired twice.

### Where it fits FleetPulse

n8n is a good fit for integration glue that is not core domain logic: customer
emails, SOS escalation fan-out and the daily report, as proposed in **ADR-008**.
The spike shows that an SOS event can become a notification with no code change in
Spring Boot; production would swap Mailpit for the real SMTP/email provider and
add auth, retries and delivery auditing. It should not own vehicle state or
decision rules - those stay in FleetPulse services.

---

## 2. RAG: three FleetPulse docs in pgvector

### What was done

`rag/compose.yaml` runs `pgvector/pgvector:0.8.7-pg16` on port 55432 with fixed local
credentials in `.env.example` (no real secrets). `rag/rag_spike.py` (uv project)
loads three short docs written for this spike - plans and pricing, SOS handling,
engine-stop rules - chunks them, embeds them, stores them in a `vector` column,
runs a cosine-similarity query (`<=>`) and prints the top chunks.

Provider behaviour: with `OPENAI_API_KEY`, embeddings use
`text-embedding-3-small` and the answer uses `gpt-4o-mini`; with only
`ANTHROPIC_API_KEY`, Claude writes the answer (Anthropic has no embeddings API);
with neither key, the script is explicitly in DEMO mode with deterministic
hashed embeddings and retrieved chunks instead of an invented answer.

### How to run

See `rag/README.md`. Intended path:

```bash
cd spikes/ftw-10/rag
cp .env.example .env
docker compose up -d
uv sync
uv run python rag_spike.py
```

Because Docker was unavailable, the same script was run against `tools/`
(PGlite = PostgreSQL compiled to WASM, with the pgvector extension, exposed over
the Postgres wire protocol). This verifies the SQL and retrieval code, not the
Docker image:

```bash
cd tools && npm install && npm start
# second terminal, from rag/:
DATABASE_URL='postgresql://postgres:postgres@127.0.0.1:55432/postgres?sslmode=disable' \
  uv run python rag_spike.py
```

### Result (real output)

```text
$ cd spikes/ftw-10/rag && docker compose config >/dev/null && echo "rag compose config: OK"
rag compose config: OK

$ DATABASE_URL='postgresql://postgres:postgres@127.0.0.1:55432/postgres?sslmode=disable' uv run python rag_spike.py
DEMO EMBEDDINGS: deterministic signed hashing, 256 dimensions (no OPENAI_API_KEY set)
Question: How much does the Growth plan cost and what does it include?
Stored 9 chunks from 3 docs in pgvector.
Top chunks by cosine similarity:
  1. plans-and-pricing.md #0 (similarity=0.1507)
     # FleetPulse plans and pricing FleetPulse is billed per vehicle, per month. - Starter: 49 USD per month, up to 10 vehicles. Includes live GPS positions, 90 days of trip history and email support. - Growth: 149 USD per month, up to 50 vehicles. Adds geofences, SOS alert
  2. engine-stop-rules.md #2 (similarity=0.1363)
     with a 5-second cancel window. An engine stop never cuts power to the SOS button or to the GPS transmitter. Restarting the engine requires a normal ignition cycle and is never performed remotely by the platform.
  3. engine-stop-rules.md #0 (similarity=0.1334)
     # FleetPulse engine-stop rules A remote engine stop is available on Growth and Enterprise plans only. The user must hold the `fleet:engine:stop` permission; every attempt is written to the audit log with the user id and a reason.
DEMO: no API key set, so retrieved chunks are printed instead of an LLM answer.

$ DATABASE_URL='...' uv run python rag_spike.py --question 'Can I stop an engine during an SOS?' --top-k 2
DEMO EMBEDDINGS: deterministic signed hashing, 256 dimensions (no OPENAI_API_KEY set)
Question: Can I stop an engine during an SOS?
Stored 9 chunks from 3 docs in pgvector.
Top chunks by cosine similarity:
  1. engine-stop-rules.md #0 (similarity=0.5095)
     # FleetPulse engine-stop rules A remote engine stop is available on Growth and Enterprise plans only. The user must hold the `fleet:engine:stop` permission; every attempt is written to the audit log with the user id and a reason.
  2. sos-handling.md #2 (similarity=0.3477)
     closed by an authorized user after a manual check, and the closing action is written to the audit log with the user id and a reason. While an SOS is open, remote engine-stop commands for that vehicle are blocked.
DEMO: no API key set, so retrieved chunks are printed instead of an LLM answer.
```

The Docker image `pgvector/pgvector:0.8.7-pg16` itself was **not verified** (daemon
permission denied). Provider answers were **not verified** (no API keys), only the
demo fallback. The low first-question similarity scores are expected from a
hashing demo, not from a trained embedding model.

### Where it fits FleetPulse

RAG on the existing PostgreSQL 16 + pgvector is a natural fit for a Business-plan
assistant (plans, limits, pricing answers for sales/support) and for adding
context to the daily report, as proposed in **ADR-009**. Keeping embeddings next
to operational data avoids a second vector database, but production should use a
real embedding model and add access control: plan/pricing docs are public-ish,
SOS and engine rules must not leak customer data.

---

## 3. MCP: one read-only fleet tool over stdio

### What was done

`mcp/server.py` uses the official Python MCP SDK (v2) over stdio and exposes one
tool, `get_vehicle_status(vehicle_id)`. It reads `mock_vehicle_states.json`,
modelled on the Redis hash `vehicle:{id}:state` with lat, lng, speed, heading,
ignition, battery, engine_state, doors_state and last_seen, and computes
`online = last_seen < 30 s`. `mcp/client.py` is a tiny stdio client that lists
tools and calls it. There are no writes and no external calls.

### How to run

```bash
cd spikes/ftw-10/mcp
uv sync
uv run python client.py
# or with Inspector:
npx @modelcontextprotocol/inspector uv run --project . python server.py
```

### Result (real output)

```text
$ cd spikes/ftw-10/mcp && uv run python client.py
Tools exposed: ['get_vehicle_status']
veh_123 (is_error=False): {
  "lat": -0.22,
  "lng": -78.49,
  "speed": 0,
  "heading": 180,
  "ignition": true,
  "battery": 82.5,
  "engine_state": "running",
  "doors_state": "locked",
  "last_seen": "2026-11-28T22:02:45Z",
  "vehicle_id": "veh_123",
  "age_seconds": 5.6,
  "online": true
}
veh_456 (is_error=False): {
  "lat": -0.19,
  "lng": -78.52,
  "speed": 34,
  "heading": 95,
  "ignition": true,
  "battery": 61.2,
  "engine_state": "running",
  "doors_state": "closed",
  "last_seen": "2026-11-28T22:00:50Z",
  "vehicle_id": "veh_456",
  "age_seconds": 120.6,
  "online": false
}
veh_unknown (is_error=True): Error executing tool get_vehicle_status: Unknown vehicle_id: veh_unknown
```

MCP Inspector itself was **not run** (the stdio client exercised the same server
and protocol). Redis was **not** involved: the tool reads a mock JSON file.

### Where it fits FleetPulse

Per **ADR-009**, an agent runtime should get read-only fleet-query tools at
runtime (vehicle status, last position, trip lookups) and only optionally an email
tool; write/actuation tools must stay behind explicit authorization. This spike
shows the shape of such a tool and the online/offline derivation from Redis-style
state. Before production, add authentication per caller, tenant scoping, timeouts
and an audit trail for every tool call.

---

## Decision summary

- **n8n**: adopt for notification orchestration and scheduled reports (ADR-008),
  not for domain rules.
- **RAG**: adopt on PostgreSQL 16 + pgvector for the Business-plan assistant and
  daily-report context (ADR-009), with a real embedding provider in production.
- **MCP**: adopt as the read-only fleet-query surface for agents (ADR-009), with
  email optional; keep all mutating commands out of the read-only tool set.

## Official references

- n8n: https://docs.n8n.io/
- MCP: https://modelcontextprotocol.io/ and Python SDK v2 migration:
  https://py.sdk.modelcontextprotocol.io/v2/migration/
- pgvector: https://github.com/pgvector/pgvector
- Mailpit: https://github.com/axllent/mailpit
- PGlite pgvector extension (verification helper only):
  https://www.npmjs.com/package/@electric-sql/pglite-pgvector
