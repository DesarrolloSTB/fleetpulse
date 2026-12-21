# FTW-74: Route history API

| Field | Value |
| --- | --- |
| Jira | [FTW-74](https://brunosapedro123.atlassian.net/browse/FTW-74) |
| Spec status | Accepted |
| Product requirement | US-07 |

## 1. Context

Clients draw routes from coordinates and use capture times for playback.

## 2. Requirement

Return all visible, unexpired points in the requested interval, oldest first.

## 3. Contract

| Request or condition | API result |
| --- | --- |
| GET /api/v1/vehicles/{vehicleId}/history | Requires offset-bearing from and to. Truncate both to milliseconds. Include from and exclude to. |
| Valid range | 200 Position array, possibly empty. Omit missing speed and heading. |
| Missing or invalid token | 401 UNAUTHORIZED |
| Missing profile or driver | 403 NO_ACCOUNT or HISTORY_FORBIDDEN |
| Missing, foreign or unassigned vehicle | 404 VEHICLE_NOT_FOUND |
| Missing, malformed or offset-free bound, from >= to, future start or end after next Guayaquil midnight | 400 INVALID_HISTORY_RANGE |
| Start before the oldest allowed local midnight | 403 HISTORY_OUTSIDE_PLAN |
| More than 10,000 matching points | 400 HISTORY_RANGE_TOO_LARGE. Split the interval. |

These errors include code and message.

## 4. Acceptance criteria

| # | Given | When | Then |
| --- | --- | --- | --- |
| 1 | Admin or vehicle owner | Reading history | Admin sees account vehicles. Owner sees owned vehicles. Deny drivers before vehicle lookup. |
| 2 | Personal, Fleet or Business | Counting Guayaquil dates | Include today and the previous 6, 29 or 89 dates respectively. |
| 3 | Today's route | End is tomorrow at midnight | Include captures through the request clock. Exclude rows already expired at that clock. |
| 4 | Adjacent ranges | A point falls on the shared boundary | Only the second range includes it. |

## 5. Test plan

| Level | What is tested | Tool | Where it runs |
| --- | --- | --- | --- |
| Contract | History schema and responses | Redocly and TypeScript generation | API contract |
| Application | Plan, role, visibility and time limits | JUnit and fixed clock | Core API |
| HTTP | Binding, security and error bodies | MockMvc | Core API |
| Storage | Isolation, ordering, expiry, index scan and overflow read | MongoDB and explain | Testcontainers |

## 6. Observability (ODD)

The overflow error tells clients when to request a shorter interval.

## 7. QA and production impact

Use the existing positions collection and account, vehicle and time index.

## 8. Risks

The TTL monitor can leave expired rows in storage until its next pass. Filter on stored expiry at read time.
