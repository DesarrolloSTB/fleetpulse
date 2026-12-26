# k6 load tests

The scripts use the current REST API and STOMP feed; gRPC and GraphQL are not implemented. Only QA or localhost is accepted.

Set `BASE_URL`, `USERNAME`, `PASSWORD` and `OIDC_CLIENT_ID` in the environment. `KEYCLOAK_URL` defaults to `BASE_URL/auth` in QA and to `http://localhost:8080` for localhost. Use a QA-only client with password grants. `positions.js` needs matching comma-separated `TRACKER_IMEIS` and `TRACKER_TOKENS`. Keep credentials in environment variables or GitHub secrets, never in the repo. API and live need a user with the `ACCOUNT_ADMIN` role and an accessible vehicle.

Smoke defaults: 1 position/second, 1 API VU (3 GETs every 5 seconds), or 1 WebSocket client for 30 seconds. Full profile: 500 positions/second, 50 API VUs, or 1,000 WebSocket clients, each for 5 minutes (500 tracker credentials). `live.js` needs an active tracker publisher or its receive threshold fails. Run one script at a time:

```sh
k6 run apps/e2e/load/positions.js
k6 run apps/e2e/load/api.js
k6 run apps/e2e/load/live.js
```

The workflow offers QA, one scenario and smoke/full size. Set `K6_LINUX_AMD64_SHA256` to the official k6 v2.4.0 Linux archive checksum and configure QA secrets and variables. The realm disables password grants for `fleetpulse-web`; use a QA test client. The workflow saves `k6-summary.json` as an artifact.

Gateway limits are 60 requests per fixed 60-second bucket per tracker (`X-IMEI`), 120 per user on `/api/**`, and 60 WebSocket handshakes per client IP on `/ws/**` (default 20 on other routes). These prevent full profiles; raise QA limits first and prepare 500 test trackers.
