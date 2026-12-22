# FTW-77: Subscriptions with Stripe Checkout and a signed webhook

| Field | Value |
| --- | --- |
| Jira | [FTW-77](https://brunosapedro123.atlassian.net/browse/FTW-77) (spec written in [FTW-69](https://brunosapedro123.atlassian.net/browse/FTW-69)) |
| Owner | Bruno Sampedro (Backend) |
| Sprint | Sprint 5 |
| Spec status | Approved |
| Course requirement | #7 Payment gateway and #14 Webhooks (Confluence 1.3 Scope and technology checklist) |
| Product requirement | US-01 Sign up and choose a plan, US-18 Manage my subscription (FR-01, FR-18) |
| Branch | `feature/FTW-77-stripe-subscriptions` |

## 1. Context

A visitor chooses a plan, pays online and starts using FleetPulse without calling anyone
(US-01). The account admin can later change the plan, add paid vehicles and cancel, and a failed
monthly payment gives 7 days of grace, then 30 days read-only, before the account is canceled
(US-18).

ADR-007 decides to use the hosted checkout and the webhook of a payment gateway in sandbox
mode, so FleetPulse never sees card data. This spec picks **Stripe** (test mode).

What exists today:

- `infra/db/postgres/schema.sql`: `account.plan`, `account.status` (`PENDING_PAYMENT`, `ACTIVE`,
  `GRACE`, `READ_ONLY`, `CANCELED`), `account.grace_until`, `account.gps_vehicles`,
  `account.phone_vehicles` and the `payment` table.
- `packages/api-contract`: `POST /v1/signup` (returns `checkoutUrl`), `GET` and
  `PUT /v1/account/subscription`, and `POST /v1/webhooks/payments`.
- FTW-184 creates `PENDING_PAYMENT` accounts at sign-up; there is no payment code yet in
  `core-api`.

### Plans and prices (decided 2026-12-17, Jira FTW-77)

Monthly price per vehicle, without IVA (Confluence 1.4):

| Plan | Max vehicles | Phone / month | GPS with SIM / month | History |
| --- | --- | --- | --- | --- |
| Personal | 3 | $4 | $8 | 7 days |
| Fleet | 25 | $8 | $12 | 30 days |
| Business | 100 | $11 | $15 | 90 days |

- Each GPS is sold for **$89 once, installed**. There is no GPS rental.
- The amount uses the phone and GPS vehicle counts saved at sign-up
  (`account.phone_vehicles`, `account.gps_vehicles`).
- The first month includes the GPS purchase: 10 GPS vehicles in Fleet cost
  `10 x $89 + 10 x $12 = $1010`, then `$120` per month. 8 GPS and 2 phone vehicles in Fleet
  cost `8 x $89 + 8 x $12 + 2 x $8 = $824`, then `$112` per month.
- A vehicle can change from phone to GPS later: the admin buys the GPS ($89) and the monthly
  price changes.
- The admin can add only as many vehicles as were paid for. Increasing the number pays the
  difference. Plan limits 3 / 25 / 100 still apply.

Depends on: ADR-007, ADR-016 (hexagonal core-api), FTW-43 (core-api), FTW-57, FTW-184,
Confluence 1.4, 2.1, 4.6, 7.1, 8.1.

## 2. Requirement

- **Course requirement:** #7: payments run through a real gateway in sandbox mode. #14: the
  gateway confirms the payment by calling a signed webhook.
- **Product requirement:** US-01 criteria 3 and 4, and US-18 criteria 2 to 7.
- **In scope:**
  - Stripe Checkout Session for sign up (a `PENDING_PAYMENT` account) and for a plan upgrade or
    more vehicles (the difference). GPS is a one-time $89 line, never a rental.
  - Stripe Customer Portal link, so the admin sees past payments and the card.
  - Subscription endpoints: read plan, status, grace date and limits; change plan or cancel.
  - Webhook that verifies the Stripe signature on the raw body, applies each event only once
    and updates the account in one transaction.
  - Confirmed payment turns `PENDING_PAYMENT` into `ACTIVE`; rejected payment stays
    `PENDING_PAYMENT` and the admin can ask for a new checkout.
  - Failed monthly payment: `GRACE` for 7 days, `READ_ONLY` for 30 days, then `CANCELED`. A
    payment in `GRACE` or `READ_ONLY` returns the account to `ACTIVE`.
  - Daily job that moves accounts through `GRACE`, `READ_ONLY` and `CANCELED`.
  - Only the main admin pays and changes the plan. A second admin gets
    `403 MAIN_ADMIN_REQUIRED` (check from FTW-201).
- **Out of scope:**
  - The n8n installation order (FTW-74).
  - Archived vehicles (FTW-203).
  - The checkout and subscription screens in the fleet app (FTW-83).
  - Blocking each feature in read-only mode: every feature checks `account.status` in its own
    task. This task only sets the status.
  - Live keys and real money.

## 3. Contract

**Architecture (hexagonal, `com.fleetpulse.coreapi`):**

| Layer | Piece | What it does |
| --- | --- | --- |
| Domain | `Subscription`, `Plan` pricing, `PaymentEvent` mapping | Prices, status and grace rules with `BigDecimal`; no Stripe code |
| Application | `StartCheckout`, `UpdateSubscription`, `HandlePaymentEvent`, `AdvanceSubscriptions` | Apply the rules and save the account |
| Output port | `PaymentGateway`, `SubscriptionPort` | Checkout Session, Customer Portal, account/payment persistence |
| Output adapter | `StripePaymentGateway` | Calls the Stripe API with the official Stripe Java SDK (test mode only) |
| Input adapter | `PaymentWebhookController` | Receives the webhook, checks the signature on the raw body, maps the event |

**API (source of truth: `packages/api-contract/openapi.yaml`):**

| Endpoint | Who | Result |
| --- | --- | --- |
| `POST /v1/signup` | Visitor | Creates the `PENDING_PAYMENT` account and returns `checkoutUrl`. If Stripe fails, the account stays and there is no `checkoutUrl`: the admin asks for it with `PUT /v1/account/subscription` |
| `GET /v1/account/subscription` | Account admin | Plan, status, `graceUntil`, limits, paid vehicle counts |
| `PUT /v1/account/subscription` | Account admin | Asks for a new checkout (`PENDING_PAYMENT`), upgrades and returns `checkoutUrl` (the difference), increases paid vehicles, downgrades checked against the vehicle limit (409 if it does not fit), or `cancel: true` cancels at period end |
| `POST /v1/webhooks/payments` | Stripe | 204 when applied or already applied; 400 when the signature is missing or wrong; nothing changes |

**Webhook:**

- Header `Stripe-Signature`, checked with the endpoint secret (`STRIPE_WEBHOOK_SECRET`) on the
  exact raw body before parsing.
- The body is the Stripe event as sent. `PaymentEvent` in `components.yaml` describes the
  Stripe event shape (`id`, `type`, `created`, `data.object`).
- Idempotency: the Stripe `event.id` is saved in `payment.gateway_id` with a unique index. A
  repeated `event.id` returns 204 and changes nothing. Events are applied in one transaction
  with the account change, and late or out-of-order events never move the account backwards.

| Stripe event | Effect on the account |
| --- | --- |
| `checkout.session.completed` | Saves the Stripe customer and subscription ids; plan and paid vehicle counts from metadata; `status = ACTIVE`; payment `PAID` |
| `invoice.paid` | `status = ACTIVE`, `grace_until = null`, payment `PAID` |
| `invoice.payment_failed` | `status = GRACE`, `grace_until = now + 7 days`, payment `FAILED` |
| `customer.subscription.deleted` | `status = CANCELED`, `grace_until = null` |

- The first invoice (`billing_reason = subscription_create`) is ignored: the checkout already
  records that payment. Events of another subscription of the same customer change nothing.
- In `GRACE` or `READ_ONLY`, `PUT /v1/account/subscription` returns the Stripe Customer Portal in
  `checkoutUrl`, to pay the failed invoice or change the card. Activate the portal once in the
  Stripe dashboard (test mode).
- One checkout can be paid at a time per account: a new request expires the previous one, and
  `409 PAYMENT_IN_PROGRESS` answers while a paid one waits for its webhook.
- A free change (lower plan or fewer vehicles) also expires the open checkout: its price was for
  the previous plan.
- A GPS vehicle (any device but `PHONE`) needs a paid GPS slot, when it is added and when a phone
  vehicle changes to GPS (`402 PLAN_LIMIT_REACHED` with `maxGpsVehicles`). A phone may use a GPS slot.
- `409 REMOVE_USERS_FIRST`: Personal has one user, so the others are deleted before that change.
- A plan or vehicle change after `cancel: true` drops the pending cancellation, once it is paid or free.
- `409 NO_SUBSCRIPTION`: `cancel: true` on an account that never paid through Stripe.

A daily job:

- moves `GRACE` accounts with `grace_until` in the past to `READ_ONLY` with a 30-day deadline
  (day 7 after the failed payment);
- moves `READ_ONLY` accounts whose 30 days are past to `CANCELED` (day 37 after the failed
  payment, counted from the start of grace).

**Schema changes** (only tables `account` and `payment`):

- `account.stripe_customer_id` and `account.stripe_subscription_id`, nullable.
- Unique index on `payment.gateway_id` for idempotency by `event.id`.
- Existing databases receive the same changes through `infra/db/postgres/upgrade-sprint-4.sql`,
  safe for existing rows.

**Configuration:** `STRIPE_SECRET_KEY` (test key) and `STRIPE_WEBHOOK_SECRET`. QA and PROD read
them from SSM `SecureString` parameters `/fleetpulse/<env>/env/STRIPE_SECRET_KEY` and
`/fleetpulse/<env>/env/STRIPE_WEBHOOK_SECRET`, created by hand; local runs read `.env`
(`.env.example` only has empty names). Without them the API starts and a checkout answers
`503 PAYMENT_UNAVAILABLE`. The return URLs come from `PUBLIC_BASE_URL`. The Stripe endpoint is
`https://<host>/api/v1/webhooks/payments`. No key is committed and tests use a stub gateway.

**Open question:** for the SIM deactivation email, no mail port exists in `core-api` yet. Left
open in the handoff; not built in this task.

## 4. Acceptance criteria

From 2.1 (US-01, US-18) and the Jira task.

| # | Given | When | Then |
| --- | --- | --- | --- |
| 1 | 10 GPS vehicles in Fleet | The first checkout is paid | The first month is $1010 (10 x $89 + 10 x $12) and the next months are $120 |
| 2 | 8 GPS and 2 phone vehicles in Fleet | The first checkout is paid | The first month is $824 (8 x $89 + 8 x $12 + 2 x $8) and the next months are $112 |
| 3 | 10 vehicles paid | The admin adds vehicle 11 | Rejected until the number of paid vehicles is increased (pays the difference) |
| 4 | The test card 4242 4242 4242 4242 | I pay at checkout | The webhook activates the account (`PENDING_PAYMENT` to `ACTIVE`) and I enter the app as account admin (US-01 #3). Needs QA, not claimed here |
| 5 | The card is rejected (test card 4000 0000 0000 0002) | I try to pay | The account stays `PENDING_PAYMENT` and the admin can ask for a new checkout (US-01 #4) |
| 6 | A higher plan or more vehicles | I change and pay the difference | The new functions appear at once (US-18 #2) |
| 7 | A lower plan | I change to it | Allowed only if my paid vehicles fit its limits; otherwise 409 and what to remove first (US-18 #3) |
| 8 | A monthly payment fails | The payment date passes | `GRACE` until day 7, `READ_ONLY` until day 37, then `CANCELED`; a payment before that returns to `ACTIVE` (US-18 #4) |
| 9 | I cancel the subscription | I confirm | The account stays active until the end of the paid month (US-18 #5) |
| 10 | A webhook without a valid signature | It is delivered | The API returns 400 and nothing changes (US-18 #6) |
| 11 | The same webhook event twice | It is delivered again | It is applied once: no second subscription or payment (US-18 #6) |
| 12 | A late or out-of-order event | It is delivered after a newer one | It is saved once but does not move the account backwards |

## 5. Test plan

| Level | What is tested | Tool | Where it runs |
| --- | --- | --- | --- |
| Unit | Price calculation (`BigDecimal`), grace/read-only/canceled transitions, downgrade limit, event mapping and ordering | JUnit 5 | CI on every PR |
| Unit | Signature check: valid, missing, wrong (Stripe test payloads) | JUnit 5 | CI on every PR |
| Integration | Webhook saved once with a repeated `event.id`, in one transaction | Testcontainers (PostgreSQL) | CI on every PR |
| Integration | Subscription endpoints authorize only the account admin and the read-only account can still pay | MockMvc / Spring Security | CI on every PR |
| Manual (QA) | Real checkout with test cards and `stripe listen` forwarding events | Stripe CLI, browser | Local and QA |

Test case IDs from 8.1 covered by this task: TC-US01-03, TC-US01-04, TC-US18-02 to TC-US18-07.

## 6. Observability (ODD)

- Log each webhook with `event.id`, event type and result (`applied`, `duplicate`,
  `bad-signature`), never the payload with personal data.
- Signature failures and Stripe API errors go to Sentry.
- Check: the Stripe dashboard shows the webhook deliveries with 2xx answers.

## 7. QA and production impact

- **Validation in QA:** sign up with card 4242 and see the plan active; send a repeated event
  from the Stripe dashboard and see one payment only; send an event with a wrong signature and
  get 400; verify a failed payment moves GRACE, then READ_ONLY and CANCELED.
- **Promotion to production:** in the weekly `test` to `main` PR, after the QA check passes
  (Confluence 6.1).
- **Configuration per environment:** QA uses Stripe test keys. PROD uses its own test-mode
  keys or another Stripe account, as agreed with the teacher. Each environment has its own
  webhook endpoint and secret in Secrets Manager.
- **Database:** run `infra/db/postgres/upgrade-sprint-4.sql` with the deploy; it can run more
  than once.
- **Rollback:** revert the PR; the webhook endpoint is disabled in the Stripe dashboard.

## 8. Risks and open points

- Jira says `/webhooks/stripe`; the contract says `/v1/webhooks/payments`. The contract wins.
- SIM deactivation email on `CANCELED`: no mail port exists in core-api; open question in the
  handoff.
- The webhook must be reachable from the internet: in QA and PROD through the gateway; locally
  with `stripe listen`.
- The real Stripe test card flow needs QA with test keys; it cannot be verified in CI without
  keys.

## 9. Links

- Jira: FTW-77, FTW-69
- Confluence: 1.4 Plans and pricing, 2.1 (US-01, US-18), 8.1, ADR-007
- Pull request: <link when opened>
