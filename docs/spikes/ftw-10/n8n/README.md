# FTW-10 spike: n8n webhook -> email, with Mailpit as SMTP sink

Goal: prove that a FleetPulse SOS alert can be received by an n8n webhook and turned
into an email **without sending anything outside the machine**. Mailpit is both the
fake SMTP server (port 1025) and the web inbox (port 8025).

## Files

- `compose.yaml` - n8n + Mailpit.
- `workflow.json` - exported workflow: `Webhook` (POST `/webhook/ftw10-sos`) -> `Send Email`.

## Run with Docker (the intended path)

From this directory:

```bash
docker compose up -d
docker compose ps
```

1. Open http://localhost:5678 and finish the first-run n8n setup (owner account).
2. Go to **Settings -> Credentials -> Add credential** and pick **SMTP**.
   Name it `Mailpit SMTP (local)` and set:
   - Host: `mailpit` (inside Docker); use `localhost` if n8n runs on the host.
   - Port: `1025`
   - Secure/TLS: off. Authentication: none (leave user/password empty).
3. **Workflows -> Import from File** and select `workflow.json`.
   If n8n asks for the SMTP credential on the `Send Email` node, select the one
   created in step 2 (the exported JSON carries a placeholder credential id).
4. Make sure the workflow is **Active / Published** (in n8n 2.x use the Publish
   button, or `n8n publish:workflow --id=ftw10-sos-webhook-to-mailpit`), then fire
   the example SOS alert:

```bash
curl -i -X POST http://localhost:5678/webhook/ftw10-sos \
  -H 'Content-Type: application/json' \
  -d '{"type":"alert","vehicleId":"veh_123","alertType":"SOS","lat":-0.22,"lng":-78.49,"time":"2026-11-26T19:30:00Z"}'
```

5. Inspect the captured email:
   - Web inbox: http://localhost:8025
   - API: `curl -s http://localhost:8025/api/v1/messages`
   - Expected subject: `SOS alert from veh_123 (SOS)`; the body contains
     `-0.22, -78.49` and `2026-11-26T19:30:00Z`.

Stop and clean up with `docker compose down -v`.

## Optional: verify without Docker

If the Docker daemon is unavailable, n8n can run directly from npm and Mailpit
from its release binary. Everything stays inside this folder:

```bash
mkdir -p n8n-local mailpit-local
npm install --prefix n8n-local n8n@2.49.8
curl -fsSL -o mailpit-local/mailpit.tar.gz \
  https://github.com/axllent/mailpit/releases/download/v1.34.0/mailpit-linux-amd64.tar.gz
tar -xzf mailpit-local/mailpit.tar.gz -C mailpit-local
./mailpit-local/mailpit --smtp 127.0.0.1:1025 --listen 127.0.0.1:8025 \
  --database mailpit-local/mailpit.db &
```

Copy `mailpit-credential.local.example.json` to `n8n-local/mailpit-credential.json`
(it contains only local dummy values). Import the credential and the workflow
with the Server CLI (it writes only to `n8n-local/`), publish, then start n8n:

```bash
cp mailpit-credential.local.example.json n8n-local/mailpit-credential.json
export N8N_USER_FOLDER="$PWD/n8n-local" N8N_DIAGNOSTICS_ENABLED=false
./n8n-local/node_modules/.bin/n8n import:credentials \
  --input=n8n-local/mailpit-credential.json
./n8n-local/node_modules/.bin/n8n import:workflow --input=workflow.json
./n8n-local/node_modules/.bin/n8n publish:workflow \
  --id=ftw10-sos-webhook-to-mailpit
./n8n-local/node_modules/.bin/n8n start
```

The credential JSON in `n8n-local/` uses `host: localhost` (rather than `mailpit`)
because both processes run on the host. n8n 2.x requires `fromEmail`/`toEmail`
parameters and exposes the webhook body as `$json.body`; the exported workflow
already uses both forms.

## Observation

No real email is sent: the `Send Email` node talks only to Mailpit on port 1025.
The webhook responds immediately (`responseMode: onReceived`) and email delivery
happens in the background n8n execution.
