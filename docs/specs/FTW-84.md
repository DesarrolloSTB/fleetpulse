# FTW-84: n8n flow in the repository, and the warning of a failed payment

| Field | Value |
| --- | --- |
| Jira | [FTW-84](https://brunosapedro123.atlassian.net/browse/FTW-84) |
| Owner | Esteban Narváez |
| Sprint | Sprint 5B |
| Spec status | Draft |
| Course requirement | #20 n8n |
| Branch | `feature/FTW-84-failed-payment` |

## 1. Context

One flow, `infra/automation/n8n/workflow.json`, receives every signed event and writes its email. `start.sh` loads the file each time the container starts, so QA and PROD run the flow of their branch. Nobody has to import it, and a change made by hand in the editor is lost at the next start.

A failed monthly payment gives 7 days of grace (FTW-77), but the admin sees it only when they open the app.

## 2. Requirement

- **In scope:** one email to the main admin when a monthly payment fails.
- **Out of scope:** a job of GitHub Actions that imports the flow, because the container already loads it. The email with the link of a trip for the customer (FTW-74).

## 3. Contract

| Event | Saved when | Email to | Text |
| --- | --- | --- | --- |
| `MonthlyPaymentFailed` | An active account enters the grace period | The main admin | What failed, the last day to pay and "Pay now" in Subscription |

core-api saves the event in the transaction of the payment. Stripe tries the charge several times, but only the first failure sends the email.

## 4. Acceptance criteria

| # | Given | When | Then |
| --- | --- | --- | --- |
| 1 | An active account | Its monthly payment fails | The main admin gets one email with the last day to pay |
| 2 | An account in the grace period | The payment fails again | There is no other email |
| 3 | A new version of the flow in the repository | The n8n container starts | It runs the new version |

## 5. Test plan

| Level | What is tested | Tool |
| --- | --- | --- |
| Integration | The signed webhook saves one event for two failures | JUnit and PostgreSQL |
| Integration | The subject and the recipient | `infra/automation/n8n/test-flow.sh` with Mailpit |

## 6. Observability (ODD)

Not applicable: no new logs, metrics or Sentry events.

## 7. QA and production impact

No new values. Real emails need the SMTP values of FTW-66, and real failures need the Stripe test keys of FTW-77.

## 8. Links

- Jira: FTW-84. Depends on FTW-66, FTW-74 and FTW-77.
