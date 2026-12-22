# FTW-66: Send signed FleetPulse events by email with n8n

| Field | Value |
| --- | --- |
| Jira | [FTW-66](https://brunosapedro123.atlassian.net/browse/FTW-66) |
| Owner | Esteban Narváez (DevOps/SRE) |
| Sprint | Sprint 5A |
| Spec status | Draft |
| Course requirement | #20 n8n |
| Branch | `feature/FTW-66-n8n` |

## 1. Context

FleetPulse needs email alerts for events sent by core-api. n8n runs on the internal
network and stores workflow state in PostgreSQL. The editor is available only through
an SSM port-forward. Local development uses Mailpit and must not send real mail.

## 2. Requirement

- **In scope:** provision n8n and its PostgreSQL database, configure secrets and SMTP
  placeholders, install a signed-event workflow, and provide a local verification script.
- **Out of scope:** signing requests in core-api (FTW-68), a public editor route, and
  sending local test messages to a real SMTP server.

## 3. Contract

| Request | Result |
| --- | --- |
| `POST http://n8n:5678/webhook/fleetpulse-events` with `{id, type, occurredAt, accountId, data}` and `X-FleetPulse-Signature: sha256=<lowercase hex>` | Compute HMAC-SHA256 over the exact request bytes. A match sends one plain-text email and returns 200. |
| Missing or incorrect signature | Return 401 and send no email. |
| Editor access | Not public; use SSM port forwarding to `127.0.0.1:5678`. |

The subject and plain-text body include the event type and occurrence time. Text values
are serialized safely; no HTML is rendered.

## 4. Acceptance criteria

| # | Given | When | Then |
| --- | --- | --- | --- |
| 1 | A valid signed event | It reaches the webhook | One email is sent and the response is 200. |
| 2 | A missing or wrong signature | It reaches the webhook | The response is 401 and no email is sent. |
| 3 | The local stack without the automation profile | It starts | Neither n8n nor Mailpit starts. |
| 4 | An AWS replica | n8n starts with SMTP placeholders | The replica starts; n8n is reachable only through localhost and SSM forwarding. |

## 5. Test plan

| Level | What is tested | Tool | Where it runs |
| --- | --- | --- | --- |
| Local integration | Valid, incorrect, and missing signatures; one email in Mailpit | `test-flow.sh`, curl, OpenSSL | Local Docker Compose |
| Infrastructure | Compose configuration and Terraform plan | Docker Compose, Terraform | Local and QA |
| Manual | SSM editor forwarding and configured SMTP delivery | AWS Systems Manager, browser | QA |

## 6. Observability (ODD)

n8n execution errors are available in the n8n UI and container logs. Email delivery
is checked in Mailpit locally and at the configured SMTP provider in QA.

## 7. QA and production impact

Apply Terraform to create the `n8n` database setup and SSM parameters. Fill the SMTP
and alert-address parameters before expecting delivery. Verify signatures and delivery
in QA before promotion. Rollback by reverting the compose and Terraform changes; keep
the database and generated encryption key so persisted credentials remain readable.

## 8. Risks and open points

SMTP values are supplied by hand. A placeholder SMTP configuration allows startup but
cannot deliver email. The exact SMTP TLS policy depends on the provider and port.

n8n 2.50.3 used about 700 MB in the local test. The QA replica (4 GB) had 1.1 GB free with the old
version running: check the free memory after the deploy.
