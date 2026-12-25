# FTW-74: Route history API, GPS order and link of the customer

| Field | Value |
| --- | --- |
| Jira | [FTW-74](https://brunosapedro123.atlassian.net/browse/FTW-74) |
| Spec status | Accepted |
| Product requirement | US-07 |

## 1. Context

Clients draw routes from coordinates and use capture times for playback.

## 2. Requirement

Return all visible, unexpired points in the requested interval, oldest first.

GPS order: when a checkout with GPS devices is paid, FleetPulse and the main admin of the account get one
email each, to agree on the installation.

Link of the customer: when the route of a customer starts, that customer gets one email with the link of the trip.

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

### Events of a GPS order

core-api writes both events in the transaction of the payment, and n8n sends the emails.

| Event | Email to | Text |
| --- | --- | --- |
| `GpsOrdered` | `ALERT_EMAIL_TO`, the mailbox of the team | Devices, account, name, phone and city |
| `GpsOrderReceived` | The main admin | The payment arrived, and FleetPulse will contact them |

The first payment orders every GPS of the plan. A later one orders only the added devices.

### Event of the customer

core-api writes `CustomerRouteStarted` in the transaction that starts the route, with the button or when the vehicle
leaves the first place (FTW-242). The email goes to the customer of that route and has the company, the places and
the link `/track/<token>` of FTW-242. Without a customer, without an email, or with a revoked or expired link, there is
no event. A customer with two routes gets one email for each start, with the same link.
Out of scope: the QR, because the link opens with a tap on the phone that reads the email, and an estimated arrival time.

## 4. Acceptance criteria

| # | Given | When | Then |
| --- | --- | --- | --- |
| 1 | Admin or vehicle owner | Reading history | Admin sees account vehicles. Owner sees owned vehicles. Deny drivers before vehicle lookup. |
| 2 | Personal, Fleet or Business | Counting Guayaquil dates | Include today and the previous 6, 29 or 89 dates respectively. |
| 3 | Today's route | End is tomorrow at midnight | Include captures through the request clock. Exclude rows already expired at that clock. |
| 4 | Adjacent ranges | A point falls on the shared boundary | Only the second range includes it. |
| 5 | A new account with 8 GPS | The checkout is paid | Both events are saved once, with 8 devices, also when Stripe repeats the event. |
| 6 | An account with 8 GPS | It pays for 10 | The order has 2 devices. |
| 7 | An account with phones only | The checkout is paid | There is no order. |
| 8 | Two routes with different customers | Each route starts | Only the customer of that route gets the link |
| 9 | A customer without an email, or with a revoked link | The route starts | There is no event |

## 5. Test plan

| Level | What is tested | Tool | Where it runs |
| --- | --- | --- | --- |
| Contract | History schema and responses | Redocly and TypeScript generation | API contract |
| Application | Plan, role, visibility and time limits | JUnit and fixed clock | Core API |
| HTTP | Binding, security and error bodies | MockMvc | Core API |
| Storage | Isolation, ordering, expiry, index scan and overflow read | MongoDB and explain | Testcontainers |
| GPS order | Number of devices, recipients and repeated events | PostgreSQL and JUnit | Testcontainers |
| GPS order | Subjects and recipients of both emails | `infra/automation/n8n/test-flow.sh` with Mailpit | Local compose |
| Link of the customer | Criteria 8 and 9, with a start by hand and a start alone | PostgreSQL and JUnit | Testcontainers |
| Link of the customer | Subject, recipient and link of the email | `infra/automation/n8n/test-flow.sh` with Mailpit | Local compose |

## 6. Observability (ODD)

The overflow error tells clients when to request a shorter interval.

## 7. QA and production impact

Use the existing positions collection and account, vehicle and time index.

The link uses `PUBLIC_BASE_URL`, which core-api already has. After the deploy, n8n restarts to load the new flow. Real
emails need the SMTP values of FTW-66.

## 8. Risks

The TTL monitor can leave expired rows in storage until its next pass. Filter on stored expiry at read time.
