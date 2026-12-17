# FTW-6: MongoDB Telemetry Schema and Retention Flow

Confluence page: `5. Data > 5.2 MongoDB telemetry schema and indexes` (`7372836`).

```mermaid
flowchart LR
    GPS["GPS Device / Phone"] -->|"Position + IMEI"| GW["gps-gateway"]
    GW -->|"Lookup vehicle & plan (7 / 30 / 90d)"| PG[("PostgreSQL 16")]
    GW -->|"Compute expiresAt (UTC) & insert"| MG[("MongoDB: positions")]
    MG -->|"TTL expireAfterSeconds: 0"| DEL["Auto-purge on expiresAt"]
```
