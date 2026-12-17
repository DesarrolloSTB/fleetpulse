# FTW-73: Add expiration to the customer tracking link

| Field | Value |
| --- | --- |
| Jira | [FTW-73](https://brunosapedro123.atlassian.net/browse/FTW-73) |
| Owner | Bruno Sampedro (Backend) |
| Sprint | Sprint 4 |
| Spec status | Implemented |
| Course requirement | Customer tracking link (Confluence 1.3) |
| Product requirement | Customer tracking without an account (Confluence 2.1) |
| Branch | `feature/FTW-73-tracking-link-expiry` |

## 1. Context

A customer follows a vehicle or a trip through a share link (`share_link` in
`infra/db/postgres/schema.sql`) without a Keycloak account. The table already stores
`expires_at` and `revoked`, but core-api had no endpoint that read them. The gateway already
forwards `/api/public/track/**` without a JWT, and core-api's `SecurityConfig` lists it as public.

## 2. Requirement

- **In scope:** `GET /api/public/track/{token}` returns the link data and the vehicle's live
  state while the link is valid, and 410 Gone once it is revoked, expired or its trip ended.
- **Out of scope:** `/positions` and `/route` of the link (route history, FTW-74); creating,
  sharing by QR and revoking links (FTW-122); the expired screen in the customer app (FTW-76).

## 3. Contract

`packages/api-contract/paths/public.yaml#/track`, unchanged.

| Status | When | Body |
| --- | --- | --- |
| 200 | Link known, not revoked, `now < expiresAt`, trip not ended | `PublicTrack`: `kind`, `plate`, `tripStatus` (TRIP only), `expiresAt`, `live` (absent when the device never reported) |
| 404 | Unknown token | `{"code": "LINK_NOT_FOUND", "message": ...}` |
| 410 | Revoked, expired or trip ended | `{"code": "LINK_REVOKED" \| "LINK_EXPIRED" \| "TRIP_ENDED", "message": ...}` |

Rules (domain `ShareLink.unavailableAt`): revoked wins over expired, expired wins over ended
trip. A link expires exactly at `expiresAt` (`now >= expiresAt`). The time comes from an
injected `Clock` (UTC). The 200 answer carries `Cache-Control: no-store`: it is a live location
and must never be served from a shared cache, above all after the link is revoked. FTW-76 shows the expired screen for any 410 and can use `code` to word it.

## 4. Acceptance criteria

| # | Given | When | Then |
| --- | --- | --- | --- |
| 1 | A valid VEHICLE link | The customer opens it without a token | 200 with the plate, `expiresAt` and the live state |
| 2 | A link whose `expiresAt` has passed | The customer opens it | 410 `LINK_EXPIRED`, live state never read |
| 3 | A revoked link | The customer opens it | 410 `LINK_REVOKED` |
| 4 | A TRIP link whose trip is ENDED | The customer opens it | 410 `TRIP_ENDED` |
| 5 | An unknown token | The customer opens it | 404 `LINK_NOT_FOUND` |

## 5. Test plan

| Level | What is tested | Tool | Where it runs |
| --- | --- | --- | --- |
| Unit | `ShareLinkTest` (boundaries and precedence), `ResolvePublicTrackUseCaseTest` | JUnit 5 | CI on every PR |
| Integration | `JdbcShareLinkAdapterTests` (VEHICLE and TRIP joins, H2), `PublicTrackTests` (real security chain, 200/404/410 without a token) | JUnit 5 + MockMvc | CI on every PR |

## 6. Observability (ODD)

No new logs: 404 and 410 are normal answers for old links. Unexpected errors reach Sentry
once FTW-63 is merged.

## 7. QA and production impact

- **Validation in QA:** insert a `share_link` row with `expires_at` one minute ahead, call
  `GET https://<qa-host>/api/public/track/<token>`: 200; repeat after the minute: 410.
- **Configuration per environment:** none.
- **Rollback:** revert the PR; the endpoint goes back to 404.

## 8. Risks and open points

- The token is the only credential: tokens must be long and random (FTW-122 creates them).
- The gateway rate limit per client IP on `/api/public/track/**` protects against guessing.

## 9. Links

- Jira: FTW-73 (unblocks FTW-76)
- Pull request: <link when opened>
