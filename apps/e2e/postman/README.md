# FleetPulse Postman Workspace

Shared Postman collection (`v2.1`) and the **local** environment for testing the FleetPulse REST API.

**Note:** only the `local` environment is kept here; QA and PROD belong to deploy and are not part of the refactor.

## Files

| File | Purpose |
| --- | --- |
| `fleetpulse.postman_collection.json` | Collection with `Public`, `Vehicles`, and `Local token` folders |
| `environments/local.postman_environment.json` | Local stack URLs and `fleetpulse-local-cli` |

## Import

1. Open Postman and create or open the team's shared workspace.
2. Click **Import** and select:
   - `apps/e2e/postman/fleetpulse.postman_collection.json`
   - `apps/e2e/postman/environments/local.postman_environment.json`

## Authenticate

QA/PROD use collection-level OAuth 2.0 **Authorization Code (With PKCE, S256)** via the public Keycloak client `fleetpulse-postman` (one-time manual setup). The local environment targets the local Keycloak on port **8080** and the API gateway on port **8000**.

## Run with Newman (local)

Ensure the local stack is running (`docker compose -f infra/compose.yaml up -d`: Keycloak on `:8080`, API gateway on `:8000`).

Run the **Public** folder:

```bash
pnpm dlx newman run apps/e2e/postman/fleetpulse.postman_collection.json \
  -e apps/e2e/postman/environments/local.postman_environment.json \
  --folder "Public"
```

Run the **Local token** folder (pass local credentials via `--env-var`, never commit them):

```bash
pnpm dlx newman run apps/e2e/postman/fleetpulse.postman_collection.json \
  -e apps/e2e/postman/environments/local.postman_environment.json \
  --folder "Local token" \
  --env-var "username=<demo-user>" \
  --env-var "password=<demo-password>"
```

## Exporting safely (no secrets)

- Never commit tokens, passwords, or current values to Git.
- Before exporting the collection or an environment from Postman:
  1. Clear any **Current Value** for `accessToken`, `username`, and `password` (keep **Initial Value** empty `""`).
  2. Export **Initial values only** (or verify the diff shows `"value": ""` for all secret/token fields).
