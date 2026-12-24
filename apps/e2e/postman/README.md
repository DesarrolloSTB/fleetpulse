# FleetPulse Postman collection

Import the collection and select one environment.

| File | Purpose |
| --- | --- |
| `fleetpulse.postman_collection.json` | Ordered requests and response checks |
| `environments/local.postman_environment.json` | Local gateway and Keycloak |
| `environments/qa.postman_environment.json` | QA gateway and Keycloak |
| `environments/prod.postman_environment.json` | Production gateway and Keycloak |

## Run without a browser

Start the local stack as described in the root README. The gateway uses host port 8000, Keycloak uses 8080, and PostgreSQL uses 5432. The run uses `api-gateway`, `core-api`, `gps-gateway`, `keycloak`, `postgres`, `mongodb`, and `redis`. Compose also starts `assistant` as a gateway dependency.

Install Bash, curl (7.82 or later), jq, OpenSSL, psql, and pnpm. Export `KEYCLOAK_ADMIN` (normally `admin`), `KEYCLOAK_ADMIN_PASSWORD`, and `POSTGRES_PASSWORD` from your local settings. Set `POSTGRES_USER` if it differs from `fleetpulse`. From the repository root run:

```sh
pnpm --filter @fleetpulse/e2e test:api:local
```

The runner signs up a dedicated Business admin, completes the Keycloak profile and activates the linked account in local PostgreSQL. It reuses the admin with a fresh password on each run. Run one copy at a time. Newman runs Login through Phone cleanup, including Tracker.

For QA or production, configure the environment's CLI client and supply disposable test credentials.

**Get token** runs first and saves the access token for the Bearer folders. For the whole collection, omit the folder flags and supply `--env-var "osmandImei=$OSMAND_IMEI"` for a registered OsmAnd device.

| Folder | Requests |
| --- | --- |
| Login | Get a token with the password grant |
| Public | Discover Keycloak, check health, list plans, sign up and check 400, 401 and 404 responses |
| Account | Read the signed-in user |
| Users | Create, list, read and update a driver, reset the password and delete the driver |
| Vehicles | Create, list, read and update a vehicle, create and list share links, read public tracking, revoke the link and link a phone |
| Tracker | Send positions and stop tracking with the linked phone token |
| Phone cleanup | Unlink the phone even when Tracker is skipped |
| OsmAnd | Send a position for the supplied IMEI |
| Assistant | Ask a fleet question with a Business admin account |

Tracker and OsmAnd need the GPS gateway. Assistant needs the assistant service and a gateway reachable at `/assistant/ask`. The supplied Caddy configuration forwards only the API prefix for REST calls. Skip Assistant behind that ingress.

Use a disposable account for runs that write data. Signup and vehicle creation leave records because the API has no implemented delete operation for either. Repeated runs can reach the plan limit or the signup rate limit.

## Browser login with PKCE

In Postman, open the collection's Authorization tab and select **Get New Access Token**. Use the configured S256 flow with `fleetpulse-postman` and the registered browser callback `https://oauth.pstmn.io/v1/browser-callback`. Sign in, copy the access token to the local value of `accessToken`, and skip Login.

Keep credentials and tokens local. Clear runtime values before sharing exports, including access, tracker and share tokens.
