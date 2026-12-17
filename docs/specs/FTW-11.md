# FTW-11: C4 System Context and Containers

Confluence page: `4. Architecture > 4.2 C4 System Context and Containers` (`6455677`).

## Level 1: System Context

```mermaid
flowchart LR
    VIS["[Person]<br/>Visitor"]
    ADM["[Person]<br/>Account Admin / Vehicle Owner"]
    DRV["[Person]<br/>Driver"]
    CUS["[Person]<br/>Customer"]

    FP["[Software System]<br/>FleetPulse Platform<br/>(AWS + Docker)"]

    DEV["[External System]<br/>Coban GPS103 & Phones"]
    TILES["[External System]<br/>Map Tiles (Esri)"]
    GEO["[External System]<br/>Geocoding & Routing (Nominatim / Valhalla / OSRM)"]
    PAY["[External System]<br/>Stripe / PayPal (Sandbox)"]
    LLM["[External System]<br/>LLM Provider"]
    NOTIF["[External System]<br/>Email / Push Services"]
    OBS["[External System]<br/>Sentry & Site24x7"]

    VIS -->|"HTTPS/REST"| FP
    ADM -->|"HTTPS/REST + WebSocket + OIDC"| FP
    DRV -->|"HTTPS/REST + WebSocket + OIDC"| FP
    CUS -->|"HTTPS/REST + WebSocket"| FP
    DEV -->|"TCP GPS103 / HTTPS/REST"| FP
    FP -->|"HTTPS/REST"| TILES
    FP -->|"HTTPS/REST"| GEO
    PAY -->|"Webhooks (HTTPS)"| FP
    FP -->|"HTTPS/REST"| LLM
    FP -->|"HTTPS/REST / Webhooks"| NOTIF
    FP -->|"HTTPS/REST (errors & uptime)"| OBS
```

## Level 2: Containers

```mermaid
flowchart TB
    OP["[Person]<br/>Fleet Users (Web / Tauri Desktop & Android)"]
    VIS["[Person]<br/>Visitor / Customer"]
    GPS["[External System]<br/>Coban GPS103 & Phones"]
    PAY["[External System]<br/>Stripe / PayPal (Sandbox)"]
    LLM["[External System]<br/>LLM Provider"]
    NOTIF["[External System]<br/>Email / Push Services"]
    OBS["[External System]<br/>Sentry & Site24x7"]

    subgraph CLOUD["FleetPulse Cloud (AWS + Docker)"]
        EDGE["[Container: Edge]<br/>Cloudflare (DNS / TLS / WAF)"]
        LB["[Container: Load Balancers]<br/>AWS ALB (HTTPS) + NLB (TCP)"]
        CADDY["[Container: Reverse Proxy]<br/>Caddy 2 (:80 / :443)"]
        GW["[Container: API Gateway]<br/>Spring Cloud Gateway"]
        LAND["[Container: Landing Page]<br/>Astro SSG"]
        CMS["[Container: Content Service]<br/>Headless CMS (Strapi)"]
        FLEET["[Container: Fleet App]<br/>React + Vite + Tauri"]
        CUST["[Container: Customer Page]<br/>React"]
        CORE["[Container: Core API]<br/>Java 21 + Spring Boot"]
        GPSGW["[Container: GPS Gateway]<br/>Java 21 + Spring Boot"]
        AI["[Container: Assistant Service]<br/>Spring AI (LLM + RAG + MCP)"]
        N8N["[Container: Automation]<br/>n8n"]
        KC["[Container: Identity]<br/>Keycloak 26"]
        PG[("[Database]<br/>PostgreSQL 16 + pgvector")]
        MG[("[Database]<br/>MongoDB 8")]
        RD[("[Cache / PubSub]<br/>Redis 7")]
    end

    OP -->|"OIDC (PKCE)"| KC
    OP -->|"HTTPS/REST + WebSocket"| EDGE
    VIS -->|"HTTPS/REST"| EDGE
    EDGE -->|"HTTPS/REST"| LB
    LB -->|"HTTPS/REST + WebSocket"| CADDY
    CADDY -->|"HTTPS/REST"| LAND
    CADDY -->|"HTTPS/REST + WebSocket"| GW
    CADDY -->|"OIDC (/auth)"| KC
    LAND -->|"GraphQL (build fetch)"| CMS
    CMS -->|"Webhooks (HTTPS)"| EDGE

    GW -->|"HTTPS/REST + WebSocket"| FLEET
    GW -->|"HTTPS/REST + WebSocket"| CUST
    GW -->|"HTTPS/REST + GraphQL + WebSocket"| CORE
    GW -->|"HTTPS/REST"| AI
    GW -->|"RESP (Rate Limit & Pub/Sub)"| RD

    GPS -->|"TCP GPS103 :5001 / HTTPS"| LB
    LB -->|"TCP GPS103 :5001"| GPSGW
    PAY -->|"Webhooks (HTTPS)"| GW

    CORE -->|"OIDC / JWKS"| KC
    CORE -->|"JDBC / SQL"| PG
    CORE -->|"Mongo Wire"| MG
    CORE -->|"RESP + Pub/Sub"| RD
    CORE -->|"Webhooks (HTTPS)"| N8N
    GPSGW -->|"JDBC / SQL"| PG
    GPSGW -->|"Mongo Wire"| MG
    GPSGW -->|"RESP + Pub/Sub"| RD
    AI -->|"JDBC / pgvector"| PG
    AI -->|"HTTPS/REST"| LLM
    N8N -->|"HTTPS/REST / Webhooks"| NOTIF
    CORE -->|"HTTPS/REST (errors)"| OBS
    FLEET -->|"HTTPS/REST (errors)"| OBS
    OBS -.->|"HTTPS/REST (uptime)"| EDGE
```
