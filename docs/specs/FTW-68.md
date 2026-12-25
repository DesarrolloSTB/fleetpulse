# FTW-68: Durable domain events for n8n

| Field | Value |
| --- | --- |
| Jira | [FTW-68](https://brunosapedro123.atlassian.net/browse/FTW-68) |
| Owner | Esteban Narváez (Backend) |
| Sprint | Sprint 5B |
| Spec status | Draft |
| Product requirement | Event delivery |
| Branch | `feature/FTW-68-outbox` |

## 1. Context

Core API changes must reach n8n even when the webhook is unavailable or an API replica restarts.

## 2. Requirement

Write domain events to a PostgreSQL transactional outbox with the business change. A scheduled
publisher sends pending events to `${N8N_WEBHOOK_URL}/fleetpulse-events` with an HMAC-SHA256
signature. Delivery is at least once; consumers use the event `id` for deduplication.

## 3. Event catalog

| Event | When it is written | Data |
| --- | --- | --- |
| `AlertOpened` | An alert row is inserted | `alertId`, `vehicleId`, `plate`, `type`, `value`, `startedAt`, `closedAt`, `recipients` (FTW-257, null when the email is for the team) |
| `AlertClosed` | An open alert row is closed | `alertId`, `vehicleId`, `plate`, `type`, `value`, `startedAt`, `closedAt`, `recipients` (FTW-257, null when the email is for the team) |
| `AccountSignedUp` | An account is created | `accountId`, `plan` |
| `DailyReportReady` | The daily report of a Business account is ready (FTW-118) | `reportDate`, `recipients`, `subject`, `text` |
| `SosRaised` | A driver of a FLEET or BUSINESS account sends an SOS (FTW-257) | The same as `SosEscalated` |
| `SosEscalated` | An unattended open SOS on a FLEET or BUSINESS account is still unattended after 5 minutes (and no older than 24 hours) | `alertId`, `vehicleId`, `plate`, `raisedAt`, `position` (may be null), `recipients` |

No person name, password or token is included. Some events have emails,
because n8n cannot read the database: `recipients` is the JSON array of distinct `ACCOUNT_ADMIN`
emails of the account, plus the email of the vehicle owner in an alert or an SOS. `accountId` is also present at the event
envelope level. The event data is written only by the statement that changes the alert or SOS row.

## 4. Delivery

Every five seconds the publisher sends up to 10 due rows, one transaction for each row, claimed
with `FOR UPDATE SKIP LOCKED`. It stops at the first failure. The request body is signed as sent using
`X-FleetPulse-Signature: sha256=<lowercase hex>`. An empty `N8N_WEBHOOK_SECRET` disables sending;
events remain pending. Failures wait 1, 2, 4... minutes and stop after eight attempts,
about two hours. Sent events
are removed after 30 days.

## 5. Test plan

| Level | What is tested | Tool | Where it runs |
| --- | --- | --- | --- |
| Backend | Rollback, concurrent alert open, signed bytes, receiver recovery, concurrent publishers and retry limit | JUnit, PostgreSQL Testcontainers and JDK HTTP server | Core API |

## 6. Risks

A successful webhook request followed by a database failure can cause the event to be sent again.
Consumers must use `id` to make repeated delivery safe.
