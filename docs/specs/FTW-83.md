# FTW-83: Subscription screen and payment button

| Field | Value |
| --- | --- |
| Jira | [FTW-83](https://brunosapedro123.atlassian.net/browse/FTW-83) |
| Owner | Esteban Narváez (Frontend) |
| Sprint | Sprint 5B |
| Spec status | Draft |
| Course requirement | #7 Payment gateway (Confluence 1.3 Scope and technology checklist) |
| Product requirement | US-01 Sign up and choose a plan, US-18 Manage my subscription |
| Branch | `feature/FTW-83-subscription` |

## 1. Context

core-api already creates the Stripe Checkout in test mode and applies its webhook (FTW-77). The "Subscription" entry of the menu opens nothing, and a new account has no button to pay.

## 2. Requirement

- **In scope:** the Subscription page of the main admin, the payment button of a new account, and what the customer sees when Stripe sends them back.
- **Out of scope:** the list of past payments, because the API does not give it; card data, which only Stripe sees; changes in the API.

## 3. Contract

`GET` and `PUT /v1/account/subscription` of `packages/api-contract/openapi.yaml`.

- **Summary:** plan, status, vehicle limit, paid and used vehicles, days of history and monthly price without IVA. The prices are in one file, `features/signup/plans.ts`.
- **Change:** plan and number of vehicles. When the API answers a `checkoutUrl`, the page goes to Stripe, which shows the exact amount. Only `https` addresses are opened.
- **Cancel:** one confirmation in the page; the account works until the end of the paid period.
- **`GRACE` and `READ_ONLY`:** a warning and "Pay now", which opens the Stripe portal.
- **Back from Stripe:** `/app/account/subscription?checkout=success` opens Subscription with "Payment received". The webhook can arrive later, so the page asks again every 5 seconds. A new account opens by itself and is not asked to pay twice.
- **Errors:** each code of the API has its own message. A second admin sees "Only the main admin can manage the subscription".

## 4. Acceptance criteria

| # | Given | When | Then |
| --- | --- | --- | --- |
| 1 | The main admin | They open Subscription | They see the plan, the status, the vehicles and the monthly price |
| 2 | A plan with more vehicles | They press "Update subscription" | Stripe Checkout opens |
| 3 | Fewer vehicles than the registered ones | They press "Update subscription" | A message says how many to remove first |
| 4 | A new account | It presses "Continue to payment" | Stripe Checkout opens |
| 5 | A payment was made | Stripe sends the customer back | The page says "Payment received" and does not ask to pay again |
| 6 | A second admin | They open Subscription | They see that only the main admin can manage it |

## 5. Test plan

| Level | What is tested | Tool |
| --- | --- | --- |
| Unit | Data, change with and without checkout, errors, cancel, grace, new account and return from Stripe | Vitest and Testing Library |
| Manual | A payment with a Stripe test card, from the sign-up to the active account | Browser in QA, with the test keys |

## 6. Observability (ODD)

Not applicable: no new logs. The payments are already logged by core-api (FTW-77).

## 7. QA and production impact

QA needs `STRIPE_SECRET_KEY` and `STRIPE_WEBHOOK_SECRET` of the Stripe test mode. Without them the button answers "Payments are not available now". Rollback reverts the commits of this task.

## 8. Links

- Jira: FTW-83. Depends on FTW-77 and FTW-201.
