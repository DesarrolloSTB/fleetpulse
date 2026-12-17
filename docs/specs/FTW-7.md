# FTW-7: Redis Live-State Key Schema & Ingestion Flow

Confluence page: `5. Data > 5.3 Redis live-state key schema` (`7274518`).

## Live-State & Pub/Sub Flow

> Routing note: Coban GPS103 TCP (`:5001`) connects directly to `gps-gateway`; phone/OsmAnd HTTPS ingestion (`/api/osmand/**`) currently routes through `api-gateway` to `core-api` (routing phone HTTPS into `gps-gateway` is a target design).

```mermaid
flowchart LR
    GPS["Coban GPS103 (TCP :5001)"] -->|"1. Position + IMEI"| GW["gps-gateway"]
    PHONE["Phone / OsmAnd (HTTPS)"] -->|"1. /api/osmand/**"| APIGW["api-gateway"]
    APIGW -->|"Route to core-api"| CORE["core-api"]
    GW -->|"2. Lookup vehicle by IMEI"| PG[("PostgreSQL 16")]
    PG -->|"vehicle_id + account_id + plan"| GW
    GW -->|"3. HSET vehicle:{id}:state + PUBLISH"| RD[("Redis")]
    GW -->|"4. Insert historical point"| MG[("MongoDB")]
    RD -->|"5. Forward event"| CORE
    CORE -->|"Push live update (/ws/**)"| APP["fleet-app / customer-page"]
```

## API Gateway Rate-Limit Keys

`backend/api-gateway` uses Redis only for custom **fixed-window** rate-limit counters (`RedisWindowRateLimiter` + `RedisRateLimitStore` using `INCR` + `EXPIRE` on first increment; fail-open on Redis errors). It does not use Redis Pub/Sub or a sliding-window limiter.

- Key pattern: `ratelimit:{scope}:{key}:{bucket}`
  - `scope`: gateway route ID (`track`, `osmand`, `api`, `graphql`, `ws`, `assistant`, or `default`)
  - `key`: resolved by `ClientKeyResolver` (`imei:<id>` → `user:<sub>` → `ip:<addr>`)
  - `bucket`: fixed-window bucket (`epochSecond / windowSeconds`, default `windowSeconds = 60`)
