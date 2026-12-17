# FTW-13: Star Network and Three-Layer Architecture

Confluence page: `4. Architecture > 4.3 Star network and three-layer architecture` (`7208962`).

## Star Network Topology

```mermaid
flowchart TB
    V1["Vehicles<br/>(Coban GPS Devices)"] -->|"TCP GPS103 (4G/LTE)"| NET4G(("4G / LTE<br/>Mobile Network"))
    NET4G -->|"TCP GPS103"| HUB["CENTRAL HUB<br/>AWS Cloud Server<br/>(ALB/NLB + Caddy + api-gateway + core-api + gps-gateway)"]

    WEB["Operator Web & Desktop Apps<br/>(React + Tauri)"] <-->|"HTTPS + WebSocket"| HUB
    AND["Owner / Driver Android App<br/>(Tauri)"] <-->|"HTTPS + WebSocket"| HUB
    CUS["Customer Browser"] <-->|"HTTPS"| HUB
    EXT["External Services<br/>(Maps, Payments, LLM, Email)"] <-->|"HTTPS / Webhooks"| HUB
```

## Three-Layer Architecture

```mermaid
flowchart TB
    L1["Layer 1: Presentation<br/>landing (Astro) · fleet-app (React + Tauri) · customer-page (React)"]
    L2["Layer 2: Business Logic<br/>api-gateway · core-api · gps-gateway · assistant · n8n · keycloak"]
    L3["Layer 3: Data<br/>postgres (PostgreSQL + pgvector) · mongo (MongoDB) · redis (Redis) · cms"]

    L1 -->|"Talks ONLY to Layer 2 (HTTPS/REST, GraphQL, WebSocket, OIDC)"| L2
    L2 -->|"Talks ONLY to Layer 3 (JDBC, Mongo Wire, RESP)"| L3
```
