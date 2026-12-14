# FTW-77: Subscriptions with Stripe Checkout and a signed webhook

| Field | Value |
| --- | --- |
| Jira | [FTW-77](https://brunosapedro123.atlassian.net/browse/FTW-77) (spec written in [FTW-69](https://brunosapedro123.atlassian.net/browse/FTW-69)) |
| Owner | Bruno Sampedro (Backend) |
| Sprint | Sprint 4 |
| Spec status | Draft |
| Course requirement | #7 Payment gateway and #14 Webhooks (Confluence 1.3 Scope and technology checklist) |
| Product requirement | US-01 Sign up and choose a plan, US-18 Manage my subscription (FR-01, FR-18) |
| Branch | `feature/FTW-77-stripe-subscriptions` |

## 1. Context

A visitor chooses a plan, pays online and starts using FleetPulse without calling anyone
(US-01). The account admin can later change or cancel the plan, and a failed monthly payment
gives 7 days of grace before the account becomes read-only (US-18).

ADR-007 decides to use the hosted checkout and the webhook of a payment gateway in sandbox
mode, so FleetPulse never sees card data. This spec picks **Stripe** (test mode).

What exists today:

- `infra/db/postgres/schema.sql`: `account.plan`, `account.status` (`ACTIVE`, `GRACE`,
  `READ_ONLY`, `CANCELED`), `account.grace_until` and the `payment` table.
- `packages/api-contract`: `POST /v1/signup` (returns `checkoutUrl`), `GET` and
  `PUT /v1/account/subscription`, and `POST /v1/webhooks/payments`.
- No payment code yet in `core-api`.

Plans and prices (Confluence 1.4, per vehicle per month): Personal $8 (up to 3 vehicles),
Fleet $12 (up to 50), Business $18 (no limit). GPS: buy $79 once, rent $6 per month.

Depends on: ADR-007, ADR-016 (hexagonal core-api), FTW-43 (core-api), FTW-57, Confluence 1.4,
2.1, 4.6, 7.1, 8.1.

## 2. Requirement

- **Course requirement:** #7: payments run through a real gateway in sandbox mode. #14: the
  gateway confirms the payment by calling a signed webhook.
- **Product requirement:** US-01 criteria 3 and 4, and US-18 criteria 2 to 7.
- **In scope:**
  - Stripe Checkout Session for sign up and for a plan upgrade (monthly subscription, one line
    per vehicle, plus the GPS purchase or rent when chosen).
  - Stripe Customer Portal link, so the admin sees past payments and the card.
  - Webhook that checks the Stripe signature, applies each event only once and updates the
    account.
  - Grace period of 7 days after a failed payment, then read-only.
  - Cancellation at the end of the paid month.
- **Out of scope:**
  - The checkout and subscription screens in the fleet app (frontend task after this one).
  - Blocking each feature in read-only mode: every feature checks `account.status` in its own
    task. This task only sets the status.
  - Live keys and real money.

## 3. Contract

**Architecture (hexagonal, `com.fleetpulse.coreapi`):**

| Layer | Piece | What it does |
| --- | --- | --- |
| Domain | `Subscription`, `PaymentSucceeded`, `PaymentFailed` | Plan, status and grace rules; no Stripe code |
| Application | `StartCheckout`, `ChangePlan`, `HandlePaymentEvent` use cases | Apply the rules and save the account |
| Output port | `PaymentGateway` | `createCheckout(...)`, `createPortalLink(...)` |
| Output adapter | `StripePaymentGateway` | Calls the Stripe API with the Stripe Java SDK |
| Input adapter | `PaymentWebhookController` | Receives the webhook, checks the signature, maps the event |

**API (source of truth: `packages/api-contract/openapi.yaml`):**

| Endpoint | Who | Result |
| --- | --- | --- |
| `POST /v1/signup` | Visitor | Creates the account as `PENDING` payment and returns `checkoutUrl` |
| `GET /v1/account/subscription` | Account admin | Plan, status, `graceUntil`, limits |
| `PUT /v1/account/subscription` | Account admin | Upgrade returns a `checkoutUrl`; downgrade is checked against the vehicle limit (409 if it does not fit); `cancel: true` cancels at period end |
| `POST /v1/webhooks/payments` | Stripe | 204 when applied or already applied; 400 when the signature is missing or wrong |

**Webhook:**

- Header `Stripe-Signature`, checked with the endpoint secret (`STRIPE_WEBHOOK_SECRET`).
- The body is the Stripe event as sent. `PaymentEvent` in `components.yaml` is updated in this
  task to describe the Stripe events used.
- Idempotency: the Stripe `event.id` is saved in `payment.gateway_id` with a unique index. A
  repeated `event.id` returns 204 and changes nothing.

| Stripe event | Effect on the account |
| --- | --- |
| `checkout.session.completed` | Plan active, `status = ACTIVE`, payment `PAID` |
| `invoice.paid` | `status = ACTIVE`, `grace_until = null`, payment `PAID` |
| `invoice.payment_failed` | `status = GRACE`, `grace_until = now + 7 days`, payment `FAILED` |
| `customer.subscription.deleted` | `status = CANCELED` |

A daily job changes `GRACE` accounts with `grace_until` in the past to `READ_ONLY`.

**Configuration:** `STRIPE_SECRET_KEY`, `STRIPE_WEBHOOK_SECRET` and the Stripe price IDs per
plan, read from AWS Secrets Manager in QA and PROD and from `.env` locally (`.env.example` only
has empty names).

## 4. Acceptance criteria

From 2.1 (US-01, US-18) and the Jira task.

| # | Given | When | Then |
| --- | --- | --- | --- |
| 1 | I see the order total | I pay with the test card 4242 4242 4242 4242 | The payment is confirmed, the plan is active and I enter the app as account admin (US-01 #3) |
| 2 | The card is rejected (test card 4000 0000 0000 0002) | I try to pay | I see the reason and the account is not activated (US-01 #4) |
| 3 | A higher plan | I change to it and pay the difference | The new functions appear at once (US-18 #2) |
| 4 | A lower plan | I change to it | It is allowed only if my vehicles fit its limits; otherwise I get 409 and what to remove first (US-18 #3) |
| 5 | A monthly payment fails | The payment date passes | The account is in grace for 7 days, then read-only: map, alerts and SOS keep working (US-18 #4) |
| 6 | I cancel the subscription | I confirm | The account stays active until the end of the paid month (US-18 #5) |
| 7 | A webhook without a valid signature | It is delivered | The API returns 400 and nothing changes (US-18 #6) |
| 8 | The same webhook event twice | It is delivered again | It is applied once: no second subscription or payment (US-18 #6) |

## 5. Test plan

| Level | What is tested | Tool | Where it runs |
| --- | --- | --- | --- |
| Unit | Grace and read-only rules, downgrade limit, event mapping | JUnit 5 | CI on every PR |
| Unit | Signature check: valid, missing, wrong | JUnit 5 with Stripe test payloads | CI on every PR |
| Integration | Webhook saved once with a repeated `event.id` | Testcontainers (PostgreSQL) | CI on every PR |
| Manual | Real checkout with test cards and `stripe listen` forwarding events | Stripe CLI, browser | Local and QA |

Test case IDs from 8.1 covered by this task: TC-US01-03, TC-US01-04, TC-US18-02 to TC-US18-07.

## 6. Observability (ODD)

- Log each webhook with `event.id`, event type and result (`applied`, `duplicate`,
  `bad-signature`), never the payload with personal data.
- Signature failures and Stripe API errors go to Sentry.
- Check: the Stripe dashboard shows the webhook deliveries with 2xx answers.

## 7. QA and production impact

- **Validation in QA:** sign up with card 4242 and see the plan active; send a repeated event
  from the Stripe dashboard and see one payment only; send an event with a wrong signature and
  get 400.
- **Promotion to production:** in the weekly `test` → `main` PR, after the QA check passes
  (Confluence 6.1).
- **Configuration per environment:** QA uses Stripe test keys. PROD uses its own test-mode
  keys or another Stripe account, as agreed with the teacher. Each environment has its own
  webhook endpoint and secret in Secrets Manager.
- **Rollback:** revert the PR; the webhook endpoint is disabled in the Stripe dashboard.

## 8. Risks and open points

- Jira says `/webhooks/stripe`; the contract says `/v1/webhooks/payments`. The contract wins.
- `PaymentEvent` in `components.yaml` does not match the Stripe event shape: update it here.
- `payment.gateway_id` needs a unique index for idempotency (schema change in this task).
- The webhook must be reachable from the internet: in QA and PROD through the gateway; locally
  with `stripe listen`.

## 9. Links

- Jira: FTW-77, FTW-69
- Confluence: 1.4 Plans and pricing, 2.1 (US-01, US-18), 8.1, ADR-007
- Pull request: <link when opened>
