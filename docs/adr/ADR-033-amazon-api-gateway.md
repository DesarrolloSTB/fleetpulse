# ADR-033: Amazon API Gateway HTTP API in place of Spring Cloud Gateway

- **Status:** Proposed (supersedes [ADR-015](ADR-015-api-gateway.md) only when accepted)
- **Date:** 2026-12-25
- **Jira:** [FTW-208](https://brunosapedro123.atlassian.net/browse/FTW-208) (epic FTW-204; implemented incrementally by FTW-206, FTW-207, FTW-209, FTW-212)

## Context

[ADR-015](ADR-015-api-gateway.md) placed a Spring Cloud Gateway service (`apps/backend/services/api-gateway`)
in front of `core-api`, `gps-gateway`, and `assistant` to validate Keycloak JWTs, apply Redis
rate limits, handle CORS, and add `X-Request-Id` and security headers. Epic
[FTW-204](https://brunosapedro123.atlassian.net/browse/FTW-204) evaluates moving edge JWT validation,
CORS, and routing to **Amazon API Gateway (HTTP API)** so FleetPulse removes one Spring Boot
container (`api-gateway`) from QA and PROD.

Before deleting `apps/backend/services/api-gateway` (`FTW-212`) or enabling API Gateway in PROD,
the team needs a clear record of the scope, trade-offs, cost, rollback path, and the open
cross-cutting decisions that remain for the user to choose.

## Options

1. **Keep Spring Cloud Gateway (ADR-015):** zero migration work, keeps per-IMEI/user/IP Redis rate
   limiting, `/api/docs`, `X-Request-Id`, and security headers in one JVM service, at the cost of
   running and patching `api-gateway` in every environment.
2. **Amazon API Gateway REST API (v1):** supports API keys, per-client usage plans, AWS WAF
   integration, and request schema validation
   ([AWS REST vs HTTP](https://docs.aws.amazon.com/apigateway/latest/developerguide/http-api-vs-rest.html)),
   but costs `$3.50` per million requests (first 333M in `us-east-1`), has higher latency, and
   lacks native OIDC/JWT authorizers (would require a custom Lambda authorizer, adding cold-start
   latency and `iam:CreateRole` issues in Learner Lab).
3. **Amazon API Gateway HTTP API (v2) + ALB/Caddy for `/ws`:** native OIDC/JWT validation against
   Keycloak without Lambda
   ([AWS JWT authorizers](https://docs.aws.amazon.com/apigateway/latest/developerguide/http-api-jwt-authorizer.html)),
   built-in CORS preflight handling
   ([AWS HTTP API CORS](https://docs.aws.amazon.com/apigateway/latest/developerguide/http-api-cors.html)),
   lower latency, and `$1.00` per million requests (`us-east-1`), while WebSocket `/ws` continues
   through the existing ALB -> Caddy -> `core-api` path.

## Decision

Adopt **Option 3 (Amazon API Gateway HTTP API)** in QA first (`FTW-206`, `FTW-207`, `FTW-209`,
verified by `FTW-208`) before accepting this ADR and removing Spring `api-gateway` (`FTW-212`).

### What it replaces and what it does NOT replace

- **Replaced:** edge HTTP routing (`application.yml:53-92`), edge JWT validation
  (`SecurityConfig.java:33-40`), and edge CORS (`application.yml:36-40`) currently done by
  `apps/backend/services/api-gateway`.
- **NOT replaced:**
  - `core-api` (business REST/GraphQL APIs, STOMP WebSocket `/ws`, and defense-in-depth JWT
    validation in `core-api/.../SecurityConfig.java:62-70`);
  - `gps-gateway` (HTTP ingestion `/api/osmand`, `/api/v1/tracker/**` and TCP `5023` GT06);
  - `assistant` (Spring AI endpoints under `/assistant/**`);
  - `Keycloak` (OIDC identity provider issuing tokens; requires `oidc-audience-mapper` on client
    tokens so `aud` matches the JWT authorizer, verified locally in PR #315).

### Why HTTP API and not REST API

- **Native JWT authorizer:** HTTP API validates Keycloak RS256 signatures via `/.well-known/openid-configuration`
  and `jwks_uri`, checking `iss`, `aud` (or `client_id` when `aud` is absent), and `exp` with no
  Lambda authorizer ([AWS JWT authorizers](https://docs.aws.amazon.com/apigateway/latest/developerguide/http-api-jwt-authorizer.html)).
  REST API requires Cognito or a Lambda authorizer.
- **Cost and simplicity:** HTTP API costs `$1.00`/million requests vs `$3.50`/million for REST APIs
  in `us-east-1` (first 300M/333M;
  [AWS API Gateway pricing](https://aws.amazon.com/api-gateway/pricing/)), and uses `$default` stage
  auto-deploy and native CORS preflight handling.
- **Usage plans not a fit:** REST API per-client throttling requires API keys on every request, which
  does not fit anonymous OsmAnd/tracker devices or public `/api/v1/signup`.

### Why `/ws` goes through the ALB

Amazon API Gateway HTTP API does not support WebSocket upgrades; AWS offers a separate WebSocket
API product (`apigatewayv2` `WEBSOCKET`,
[AWS WebSocket APIs](https://docs.aws.amazon.com/apigateway/latest/developerguide/apigateway-websocket-api.html)).
Instead of adding and rewriting `/ws` around a separate WebSocket API and `$connect` connection-table
callbacks, FleetPulse keeps `/ws` on the existing ALB (`infra/terraform/modules/alb/main.tf:15`,
`idle_timeout = 3600`) -> Caddy (`infra/Caddyfile:58-63`, `flush_interval -1`) -> `core-api:8081`.
Browser `/ws` handshakes cannot carry `Authorization`, and `core-api` validates the origin
(`WebSocketConfig.java:62`) and the Keycloak token on the STOMP `CONNECT` frame.

### What is lost compared to Spring `api-gateway`

Verified in `apps/backend/services/api-gateway`:

1. **Per-client / per-IMEI / per-user Redis rate limiting:** `ClientKeyResolver.java:45-61` keys
   `/api/osmand` and `/api/v1/tracker` by IMEI (`X-IMEI`, `imei`, or `id`; our phone app sends the
   IMEI only in the path, so today it is limited by IP), authenticated routes by
   JWT `sub`, and public routes by client IP (`XForwardedRemoteAddressResolver`), enforced by
   `RedisWindowRateLimiter.java:39-64` in 60-second windows (`application.yml:114-135`). HTTP API
   `route_settings` only enforces a global token bucket in **requests per second shared across all
   clients combined** (account default: `10,000` RPS steady-state, `5,000` burst per Region;
   [AWS HTTP API throttling](https://docs.aws.amazon.com/apigateway/latest/developerguide/http-api-throttling.html)).
2. **Swagger UI (`/api/docs`):** served directly by `DocsController.java:14-43` using resources
   packaged in `api-gateway/build.gradle.kts:15-31`.
3. **Local single HTTP entry (`localhost:8000`):** `infra/compose.yaml:182-199` exposes `api-gateway`
   on port `8000` for `/api/**`, `/assistant/**`, `/api/osmand`, and `/ws/**`.
4. **Edge `X-Request-Id` and security headers:** `RequestIdWebFilter.java:34-59` validates/generates
   `X-Request-Id`, forwards it upstream, sets it on responses (including `401`), and logs timing;
   `SecurityHeadersWebFilter.java:18-58` adds CSP (specifically for `/api/*`), HSTS,
   `X-Content-Type-Options`, `X-Frame-Options`, `Referrer-Policy`, `Permissions-Policy`, and strips
   `Server`.
5. **Learner Lab constraint on access logs:** `iam:CreateRole` is denied in the course Learner Lab
   (`docs/devops/aws-learner-lab-permissions.md:22`), so API Gateway CloudWatch access logs cannot
   be enabled unless an existing role (`LabRole`) is permitted and tested (unverified in AWS here).

### Cost

- **Amazon API Gateway HTTP API (`us-east-1`):** `$1.00` per million requests for the first
  300M/month (`$0.90` above 300M), metered in 512 KB payload increments, with 1M/month Free Tier for
  12 months ([AWS API Gateway pricing](https://aws.amazon.com/api-gateway/pricing/)). At FleetPulse
  QA/early PROD volume (~1–5M req/month), API Gateway request charges are roughly `$0–$5/month`
  (plus standard AWS data transfer out; exact VPC Link v2 ENI/data charges were not verified on the
  pricing page here).
- **No direct saving when `api-gateway` is removed (`FTW-212`):** the replicas are EC2 instances that
  run every container (`infra/terraform/modules/environment/compute.tf`), so the bill stays the same
  and each replica only frees the memory of one JVM. The Fargate prices in
  `docs/devops/6.2-infrastructure.md` are an old estimate of a design that is not deployed.

### Way back (rollback)

Until `FTW-212` removes `api-gateway`, Caddy and the ALB continue running. Rolling back means:
1. Pointing frontend/app configuration back to the web hostname (`https://<host>` instead of the
   API Gateway domain) and/or restoring Caddy `reverse_proxy {$GATEWAY_UPSTREAM}` for `/api/*` and
   `/assistant/*` (`infra/Caddyfile:65-71`) instead of pointing directly to `core-api` / `assistant`.
2. Setting `count = 0` on `module.api` (or removing `internal_listener_arn` wiring in `envs/qa`).

## Consequences

- **Good:** Removes one JVM service at the edge, lowers API Gateway unit cost vs REST API, keeps
  JWT validation managed by AWS, and allows testing routing/JWT/CORS locally with Floci (`FTW-299`).
- **Bad:** Loses per-IMEI/per-IP/per-user rate limiting, `/api/docs`, `X-Request-Id`, and `/api/*`
  CSP unless handled by the open proposals below; `401` rejections from the API Gateway JWT
  authorizer happen before Caddy, so they will not carry Caddy security headers or `X-Request-Id`.

---

## Proposal: Open Cross-Cutting Decisions (User Decides)

> **Status: Open for decision.** None of the four topics below are decided yet; each lists options
> verified against the codebase, required work, and one recommendation.

### 1. Limit per client and per IMEI (`ClientKeyResolver` + Redis)

**Verified in code:** `ClientKeyResolver.java:45-61` resolves keys per IMEI (`X-IMEI`, `imei`, `id`)
only on `/api/osmand` and `/api/v1/tracker` (`60`/min in `application.yml:129-131`), per JWT `sub`
on authenticated routes (`60`/min `/api/**`, `30`/min `/assistant/**`), and per client IP on public
routes (`5`/min on `/api/v1/signup`, `60`/min on `/api/public/track/**`, `120`/min on
`/api/v1/webhooks/payments`, `application.yml:123-135`). Neither `core-api`, `gps-gateway`, nor
`assistant` implements HTTP rate limiting today.

**Two facts that any option must handle:**

- **The phone app is limited by IP today, not by IMEI.** `TrackerClient.kt:28` puts the IMEI in the
  path (`/v1/tracker/{imei}/...`) and the resolver reads only the header and the query. Phones behind
  the same mobile operator address share 60 requests per minute. The new limit must read the path.
- **The client IP arrives in another header.** HTTP APIs translate `X-Forwarded-*` into the standard
  `Forwarded` header
  ([AWS notes](https://docs.aws.amazon.com/apigateway/latest/developerguide/api-gateway-known-issues.html)),
  and users report that the backend behind a VPC Link and an ALB sees only a private address in
  `X-Forwarded-For`
  ([re:Post](https://repost.aws/questions/QUOkURt43zTxeFiBoKlK4QMA/http-api-gw-vpc-link-private-alb-lost-x-forwarded-for-header-why)).
  A limit per IP that reads `X-Forwarded-For` would then count all clients as one. Test in the lab
  account which header arrives, and trust only the value that API Gateway adds, never one the client
  sends.

- **Option A — Move Redis fixed-window limiter into `gps-gateway` and `core-api`:**
  - *Paths covered:* `/api/osmand`, `/api/osmand/**`, `/api/v1/tracker/**` (per IMEI) in
    `gps-gateway`; `/api/v1/signup` (per client IP, see above) and optionally
    `/api/public/track/**` (per IP) in `core-api`. Both already connect to ElastiCache Redis
    (`infra/compose.aws.yaml:22-27, 77, 95`).
  - *Work:* Small servlet `OncePerRequestFilter` or interceptor using `StringRedisTemplate` (`INCR` +
    `EXPIRE`, fail-open, matching `RedisRateLimitStore.java:28-44`) in `gps-gateway` and `core-api`.
- **Option B — Caddy rate limiting:**
  - *Work:* Standard `caddy:2.9.1-alpine` (`infra/compose.qa.yaml:498`) does **not** include
    `rate_limit` natively; requires building a custom Caddy image (`xcaddy` + `caddy-ratelimit`),
    maintaining it, and reading the client IP behind API Gateway + ALB. Does not
    easily share counters across multiple EC2 replicas or key by `X-IMEI` header/query/path.
- **Option C — Cloudflare WAF rate limiting rules:**
  - *Work:* Cloudflare **Free** plan allows only **1** rate-limiting rule per zone, keyed by **IP
    only**, with a fixed **10-second** window and 10-second block (`developers.cloudflare.com`). It
    cannot key by IMEI, cannot apply different limits to `/api/v1/signup` and `/api/osmand`
    independently, and only applies if API Gateway traffic goes through Cloudflare (`FTW-207`).
- **Recommendation:** **Option A** — enforce per-IMEI limits in `gps-gateway` and per-IP
  `/api/v1/signup` (and `/api/public/track/**`) limits in `core-api` using the existing Redis,
  keeping Amazon HTTP API global route limits (`FTW-206`) as an outer volumetric buffer.

### 2. Where `/api/docs` goes (`DocsController`, FTW-220)

**Verified in code:** `DocsController.java:14-43` serves `/api/docs` (`308` -> `/api/docs/`) and
`/api/docs/{*file}` from classpath `docs/`, packaged at build time by
`api-gateway/build.gradle.kts:15-31` from `packages/api-contract/{openapi.yaml,components.yaml,paths/*.yaml}`
and `org.webjars:swagger-ui:5.32.0`. `SecurityConfig.java:35` permits anonymous `GET`. Note that in
PR #314 (`FTW-206`), `ANY /api/{proxy+}` has the JWT authorizer, so `/api/docs` currently requires
auth unless added as a public route.

- **Option A — Move `DocsController` and Swagger UI packaging into `core-api`:**
  - *Work:* Move `DocsController.java`, `resources/docs/{index.html,init.js}`, and the
    `processResources` block (`build.gradle.kts:15-31`) to `core-api`; permit `/api/docs` and
    `/api/docs/**` in `core-api/.../SecurityConfig.java:38-45`; add public (`NONE`) routes
    `GET /api/docs` and `GET /api/docs/{proxy+}` in Terraform `modules/api` (and Floci).
- **Option B — Serve static docs from `landing` (Astro) or Caddy:**
  - *Work:* Copy `packages/api-contract/*.yaml` and Swagger UI bundle into `landing` or a Caddy
    static mount at `/api/docs`, and route `/api/docs*` through Caddy/ALB instead of API Gateway.
    Avoids Java code, but separates contract packaging from the backend Gradle build and changes the
    host if API Gateway uses a separate subdomain (`api.qa.<domain>`).
- **Option C — Drop `/api/docs` in deployed environments:**
  - *Work:* Zero migration effort, but breaks `FTW-220` acceptance criteria.
- **Recommendation:** **Option A** — move `DocsController` and `processResources` into `core-api`
  and register `/api/docs` + `/api/docs/{proxy+}` as public `GET` routes in API Gateway.

### 3. Local entry when Spring `api-gateway` is deleted (`FTW-212`)

**Verified in code:** Today `infra/compose.yaml:182-199` exposes `api-gateway` on `8000:8080` as
the single local entry for `/api/**`, `/assistant/**`, `/api/osmand`, and `/ws/**`. Floci
(`infra/compose.floci.yaml` in PR #315) exposes HTTP API routing on `127.0.0.1:4566`, omits `/ws`,
and overrides `core-api`/`assistant` JWT issuers to `http://127.0.0.1:8080/realms/fleetpulse`
because Floci rejects `http://localhost:8080`.

- **Option A — Add a lightweight Caddy service to `infra/compose.yaml` on port `8000`:**
  - *Work:* Add `caddy:2.9.1-alpine` with a local `Caddyfile.local` proxying `/api/*`,
    `/api/osmand*`, `/ws*` -> `core-api:8081` / `gps-gateway:8082`, and `/assistant/*` ->
    `assistant:8080`. Works out of the box with `localhost:8080` Keycloak and `/ws` STOMP, since
    `core-api` already validates JWTs (`core-api/.../SecurityConfig.java:62-70`).
- **Option B — Use `infra/compose.floci.yaml` as the only local entry:**
  - *Work:* Fails for local `/ws` testing (HTTP APIs do not carry WebSockets) and forces `127.0.0.1`
    issuer overrides that differ from standard `localhost:8080` frontend config.
- **Option C — Caddy on port `8000` by default + optional `compose.floci.yaml`:**
  - *Work:* Default `compose.yaml` runs local Caddy on `8000` so web, customer, mobile, and `/ws`
    work unchanged; `compose.floci.yaml` stays optional when verifying API Gateway JWT/CORS rules.
- **Recommendation:** **Option C** — local Caddy on port `8000` as default local reverse proxy,
  keeping `compose.floci.yaml` as the optional AWS HTTP API simulator.

### 4. Request ID and security headers (`RequestIdWebFilter`, `SecurityHeadersWebFilter`)

**Verified line by line in `RequestIdWebFilter.java`, `SecurityHeadersWebFilter.java`, and
`infra/Caddyfile`:**

| Behavior in Spring `api-gateway` | Present in `infra/Caddyfile` today? | Gap to address in `FTW-209` / backend |
| --- | --- | --- |
| `Strict-Transport-Security`, `X-Content-Type-Options`, `X-Frame-Options`, `Referrer-Policy`, `Permissions-Policy`, `-Server` (`SecurityHeadersWebFilter.java:31-50`) | **Yes** (`infra/Caddyfile:94-100`) | Preserved by Caddy for all responses reaching Caddy. |
| API `Content-Security-Policy` (`SecurityHeadersWebFilter.java:27-29`, `frame-ancestors 'self'`) | **No** (`infra/Caddyfile:91-93` explicitly skips `/api/*` assuming the gateway adds it) | Must add `header Content-Security-Policy "..."` inside `@api` and `@assistant` in `infra/Caddyfile` (noting Swagger UI `/api/docs` uses `'self'` + `'unsafe-inline'` styles). |
| `X-Request-Id` validation (`[A-Za-z0-9._-]{1,64}`), UUID generation, upstream propagation, response header, duration log (`RequestIdWebFilter.java:34-59`) | **No** (not in `infra/Caddyfile`, `core-api`, `gps-gateway`, or `assistant`; only `core-api/.../CorsConfig.java:23-24` allows/exposes `X-Request-Id`) | Must add `X-Request-Id` handling in Caddy (`{http.request.uuid}` when absent, `header_up`/`header_down`) **and/or** a shared `OncePerRequestFilter` in `libs/web-security` so `core-api`/`gps-gateway`/`assistant` log `requestId`. |
| Edge `401` responses carry `X-Request-Id` and security headers (`HIGHEST_PRECEDENCE`, `RequestIdWebFilter.java:25`, `SecurityHeadersWebFilter.java:18`) | **No** (API Gateway JWT authorizer returns `401` *before* VPC Link / ALB / Caddy) | API Gateway sends its own `Apigw-Requestid` on `401`, without Caddy's security headers. |
| WebSocket allowed origins (`application.yml:41-43`) | Handled by `core-api` | `core-api/.../WebSocketConfig.java:62` already enforces `setAllowedOrigins(allowedOrigins)`. |

- **Option A — Caddy-only (`FTW-209`):**
  - *Work:* Add the `/api/*` and `/assistant/*` CSP header and `X-Request-Id` generation/logging to
    `infra/Caddyfile`; optionally map API Gateway `$context.requestId` via `request_parameters` on
    the integration. Simple, but backend Java logs still lack `requestId` unless a filter reads it.
- **Option B — Caddy headers + shared `OncePerRequestFilter` in `libs/web-security`:**
  - *Work:* Caddy sets edge security headers (including CSP on `/api/*` and `/assistant/*`), while a
    small servlet filter in `libs/web-security` validates/generates `X-Request-Id`, sets MDC / log
    field, and echoes the response header across `core-api`, `gps-gateway`, and `assistant`.
- **Recommendation:** **Option B** — keep security headers (adding `/api/*` and `/assistant/*` CSP)
  in `infra/Caddyfile` (`FTW-209`), and handle `X-Request-Id` validation/MDC logging in
  `libs/web-security` (with Caddy generating an ID if absent) so backend logs keep `requestId`
  traceability (`docs/security/owasp-top-10.md:24`).
