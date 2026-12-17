# FTW-28: AWS Cloud Infrastructure and Environments

Confluence page: `6. DevOps > 6.2 AWS cloud infrastructure and environments` (`5996781`).

Executable manifests: `infra/compose.yaml` (local development), `infra/compose.qa.yaml` (QA, deployed on push to `test`), `infra/compose.prod.yaml` (production, deployed on push to `main`), and `.env.example`.

> **Note on High Availability (course 1.3 item 17):** Multi-AZ deployment (multiple compute instances across availability zones, RDS Multi-AZ, and ElastiCache primary + replica) is **proposed / pending professor confirmation** (ADR-019) and is not yet implemented.

## Infrastructure Diagram

```mermaid
flowchart TB
    USR["Fleet Users & Customers"] -->|"HTTPS 443"| EDGE["Cloudflare (edge)<br>DNS / TLS / WAF"]
    GPS["Coban GPS103 Devices"] -->|"TCP 5001"| NLB["AWS NLB<br>TCP :5001"]
    EDGE -->|"HTTPS 443"| ALB["AWS ALB + ACM<br>HTTPS :443 / :80"]

    subgraph VPC["AWS VPC - Private Subnets"]
        subgraph APP_TIER["Compute (EC2 / ECS Fargate)"]
            CADDY["caddy :80/:443"]
            GW["api-gateway :8080"]
            LAND["landing :4321"]
            CMS["cms :1337"]
            FLEET["fleet-app :4173"]
            CUST["customer-page :4174"]
            CORE["core-api :8081"]
            GPSGW["gps-gateway :5001/:8082"]
            AI["assistant :8083"]
            N8N["n8n :5678"]
            KC["keycloak :8080 (/auth)"]
        end

        subgraph DATA_TIER["Private Data Tier"]
            PG[("RDS PostgreSQL 16 + pgvector<br>Multi-AZ (proposed) :5432")]
            RD[("ElastiCache Redis 7<br>Multi-AZ (proposed) :6379")]
            VPCE["DynamoDB VPC Gateway Endpoint"]
        end
    end

    MG[("MongoDB Atlas<br>Replica Set :27017")]
    DDB[("Amazon DynamoDB<br>On-Demand + PITR")]
    S3[("S3<br>Backups & Static Assets")]
    OBS["CloudWatch + Secrets Manager + Sentry + Site24x7"]

    ALB -->|"HTTP :80"| CADDY
    NLB -->|"TCP :5001"| GPSGW
    CADDY --> LAND
    CADDY --> FLEET
    CADDY --> CUST
    CADDY --> GW
    CADDY --> KC
    LAND --> CMS
    GW --> CORE
    GW --> AI
    GW --> RD
    CORE --> PG
    CORE --> MG
    CORE --> RD
    CORE --> VPCE
    VPCE --> DDB
    CORE --> N8N
    CORE --> KC
    GPSGW --> PG
    GPSGW --> MG
    GPSGW --> RD
    AI --> PG
    KC --> PG
    APP_TIER --> S3
    APP_TIER --> OBS
```
