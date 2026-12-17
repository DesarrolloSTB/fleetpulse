# FTW-96: DynamoDB Command Audit Log (4th Independent Database)

Confluence page: `5. Data > 5.4 DynamoDB command audit log` (`7012784`) · **ADR-025** (`Accepted`).

- **Table:** `command_audit` (local, `infra/db/dynamodb/command-audit-table.json`) / `fleetpulse-qa-command-audit` (QA) / `fleetpulse-prod-command-audit` (PROD)
- **Primary Key:** `PK = VEHICLE#<vehicleId>`, `SK = TS#<ISO-8601>#<eventId>`
- **GSI1 (Admin account view):** `GSI1PK = ACCOUNT#<accountId>`, `GSI1SK = TS#<ISO-8601>#<eventId>`
- **Attributes:** `accountId`, `vehicleId`, `commandId`, `type`, `previousStatus`, `newStatus`, `reason` (required only for `ENGINE_STOP` and engine requests), `requestedBy`, `approvedBy`, `result`, `deviceAck`, `source`, `ip`
- **Immutability:** Conditional `PutItem` (`attribute_not_exists(PK) AND attribute_not_exists(SK)`) + IAM denies `UpdateItem`, `DeleteItem`, and `BatchWriteItem`. No TTL; PITR enabled.

```mermaid
flowchart LR
    USER["Operator / Driver"] -->|"Command or Approval"| CORE["core-api"]
    CORE -->|"1. Save operational state"| PG[("PostgreSQL 16<br/>vehicle_command / engine_request")]
    CORE -->|"2. Conditional PutItem (append-only)"| DDB[("Amazon DynamoDB<br/>command_audit + GSI1")]
```
