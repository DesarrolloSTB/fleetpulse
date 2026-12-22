# FTW-96: Sensitive account action audit

| Field | Value |
| --- | --- |
| Jira | [FTW-96](https://brunosapedro123.atlassian.net/browse/FTW-96) |
| Spec status | Accepted |
| Product requirement | Fourth independent database (ADR-025) |

## 1. Context

Account administrators need a history of sensitive changes in their account.

## 2. Requirement

Record user creation, update, deletion and password reset, vehicle creation and update, and share link creation and revocation. Vehicle deletion has no core-api use case.

## 3. Contract

| Request or condition | API result |
| --- | --- |
| GET /api/v1/audit-events | Return the newest 50 events for the caller's account, newest first. |
| Missing or invalid token | 401 |
| Missing account or role other than ACCOUNT_ADMIN | 403 |

## 4. Acceptance criteria

| # | Given | When | Then |
| --- | --- | --- | --- |
| 1 | A successful change | PostgreSQL commits | Append the event ID, account ID, actor ID, action, target type, target ID and time. |
| 2 | A failed change | PostgreSQL rolls back | Write no event. |
| 3 | An existing event | Its append is repeated | The conditional put refuses the duplicate. |
| 4 | An unavailable audit store | A change commits | Log the write failure and preserve the successful response. |

## 5. Test plan

| Level | What is tested | Tool | Where it runs |
| --- | --- | --- | --- |
| Unit | Committed events and write failures | JUnit | Core API |
| Storage | Append, duplicates, ordering and account isolation | DynamoDB Local | Testcontainers |

## 6. Observability (ODD)

The write waits 2 seconds at most, so a slow DynamoDB does not block the user. Log failed appends by event ID. Keep names, emails, tokens and passwords out of events and logs.

## 7. QA and production impact

Use the existing command_audit table selected by DYNAMODB_AUDIT_TABLE. PK is `EVENT#<eventId>` and SK is `EVENT`. GSI1PK is `ACCOUNT#<accountId>` and GSI1SK is `TS#<fixed-width UTC timestamp>#<eventId>`. The account index is eventually consistent.

## 8. Risks

A crash after commit or a failed append can leave a gap. Local DynamoDB does not check IAM.
