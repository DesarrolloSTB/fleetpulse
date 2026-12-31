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

The runner signs up a dedicated Business admin and activates the linked account in local PostgreSQL. It reuses the admin with a fresh password on each run. Run one copy at a time. Newman runs Login through Phone cleanup, including Tracker.

For QA or production, configure the environment's CLI client and supply disposable test credentials.

**Get token** runs first and saves the access token for the Bearer folders. For the whole collection, omit the folder flags and supply `--env-var "osmandImei=$OSMAND_IMEI"` for a registered OsmAnd device.

| Folder | Requests |
| --- | --- |
| Login | Get a token with the password grant |
| Public | Discover Keycloak, check health, list plans, sign up as a Business admin and check 400, 401 and 404 responses; Stripe webhook without and with an invalid signature and with an oversized body |
| Account | Read the signed-in user |
| Users | Create, list, read and update a driver, reset the password and delete the driver; create a driver with invalid data |
| Vehicles | Create, list, read and update a vehicle, create and list share links, read public tracking, link a phone, read the phone, create/archive/restore a second GT06 vehicle, history, stats and 400/403/404 cases |
| Tracker | Send positions and stop tracking with the linked phone token; answer aboard, send a tracker SOS and 401 without the tracker token |
| Phone cleanup | Unlink the phone even when Tracker is skipped |
| Customers | Create, list, update and delete a customer, create a customer for trips; invalid data, missing token and unknown customer |
| Saved routes | Create, list, update, calculate and keep a route; list route ways; 400/401/404 cases |
| Trips | Plan/start/correct/change routes/arrive/end a trip, public track route while active, trip lines, share links and share by email; second trip and route cancel; 400/401/403/404 cases |
| Account and subscription | Read the subscription, try to update it without Stripe (503), register a phone (Firebase installation id); unknown user and missing token |
| Alerts and SOS | Watch and unwatch the GT06 vehicle, send an SOS as admin on Business (403), attend nonexistent SOS, answer alert invalid/nonexistent, list alerts; alerts outside the plan (403) |
| Small ones | Public track positions and address for a share link; audit events, address and places; delete the saved route and revoke the share link |
| OsmAnd | Send a position for the supplied IMEI |
| Assistant | Ask a fleet question with a Business admin account (503 without an AI key) |

The runner signs up a dedicated Business admin (`FTW-222 local`, plan `BUSINESS`, 20 GPS slots and 50 phone slots) if absent and activates the linked account in local PostgreSQL. It reuses the admin with a fresh password on each run. Run one copy at a time. Newman runs Login, Public, Account, Users, Account and subscription, Customers, Vehicles, Saved routes, Trips, Tracker, Alerts and SOS, Phone cleanup, and Small ones in that order, so each folder can use the ids returned by earlier folders (token, account, users, customers, vehicles, routes, trips, share links, phone token).

Tracker and OsmAnd need the GPS gateway. Assistant needs the assistant service and a gateway reachable at `/assistant/ask`. The supplied Caddy configuration forwards only the API prefix for REST calls. Skip Assistant and OsmAnd behind that ingress (they are not in the local run).

Use a disposable account for runs that write data. On a fresh stack, signup creates the Keycloak user and account once; users, the temporary customer, the saved route are deleted, the share link is revoked, and the phone is unlinked. The main vehicle, second vehicle, trip customer, and account remain after a run (the API has no implemented delete operation for vehicles/accounts or customers referenced by trips), so the local fixture provisions 20 GPS and 50 phone slots.

## Browser login with PKCE

In Postman, open the collection's Authorization tab and select **Get New Access Token**. Use the configured S256 flow with `fleetpulse-postman` and the registered browser callback `https://oauth.pstmn.io/v1/browser-callback`. Sign in, copy the access token to the local value of `accessToken`, and skip Login.

Keep credentials and tokens local. Clear runtime values before sharing exports, including access, tracker and share tokens.
