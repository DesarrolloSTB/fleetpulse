# FTW-50: API gateway with Spring Cloud Gateway

Retroactive spec (SDD template, `specs/_template.md`), required by FTW-36. The task was merged
before its spec existed, so this file is written from the merged code and records what is
still open. A point without evidence in the repository is marked **To confirm**.

| Field | Value |
| --- | --- |
| Jira | [FTW-50](https://brunosapedro123.atlassian.net/browse/FTW-50) |
| Owner | Bruno Sampedro (Backend) |
| Sprint | Sprint 2 – Platform Foundation |
| Spec status | Implemented (retroactive) |
| Course requirement | #12 API Gateway (Jira label `req-12`; Confluence 1.3) |
| Product requirement | None directly; every API call of the user stories in Confluence 2.1 goes through it |
| Branch | `feature/FTW-50-api-gateway` (merged into `dev` with PR #10) |

## 1. Context

Confluence 4.2 places one API gateway in front of the REST, GraphQL and WebSocket APIs (ADR-015
API gateway). Before this task `backend/api-gateway` was an empty Spring MVC skeleton. The Jira
text says `apps/gateway`; the monorepo path is `backend/api-gateway` (Confluence 6.1, also noted
in 10.5 and 7.2). FTW-60 and FTW-44 depend on it.

## 2. Requirement

- **Course requirement:** #12 API Gateway.
- **Product requirement:** none directly.
- **In scope:** routes to `core-api` and `assistant`, Keycloak JWT validation, rate limit with
  Redis, security headers, `X-Request-Id`, CORS, the `api-gateway` service in Compose.
- **Out of scope:** the ECS service behind the ALB (FTW-40, FTW-52), the Resource Server in
  `core-api` (FTW-56).

## 3. Contract

| Area | Contract |
| --- | --- |
| Routes | `/api/public/track/**`, `/api/osmand/**`, `/api/**`, `/graphql/**`, `/ws/**` → `core-api` (`CORE_API_URI`); `/assistant/**` → `assistant` (`ASSISTANT_URI`) |
| Authentication | JWT from Keycloak (`KEYCLOAK_ISSUER_URI`); missing or invalid token → **401**, the request never reaches the backend; public paths: `/actuator/health`, `/actuator/info`, `/healthz`, `/api/public/**`, `/api/osmand/**`, `/api/positions` and `OPTIONS` |
| Rate limit | Redis key `ratelimit:{scope}:{key}:{window}` (Confluence 5.3); key by IMEI, then user, then IP; limits per route (`track` 60/min, `osmand` 1/min, `api` 60/min, `graphql` 30/min, `assistant` 30/min); over the limit → **429** with `X-RateLimit-Limit`, `X-RateLimit-Remaining`, `Retry-After`; fail-open if Redis is down |
| Headers | CSP, HSTS, `X-Content-Type-Options`, `X-Frame-Options`, `Referrer-Policy`; `Server` removed; `X-Request-Id` generated or propagated |
| Configuration | `backend/api-gateway/src/main/resources/application.yml` (prefix `spring.cloud.gateway.server.webflux.*`), variables in `.env.example` |
| Deployment | Service `api-gateway` in `infra/compose.yaml`, `compose.qa.yaml` and `compose.prod.yaml`; Caddy sends `/api/*` and `/ws/*` to `api-gateway:8080` |

## 4. Acceptance criteria

The criteria of the Jira task, written as Given / When / Then. Checked on 2026-12-01 against
`dev` at `f1f4bf2`.

| # | Given | When | Then | Status |
| --- | --- | --- | --- | --- |
| 1 | QA or production | An external client calls the API | The traffic enters through the gateway | Partly met in configuration: Caddy routes `/api/*` and `/ws/*` to `api-gateway`, and the backend ports are not published. The GPS TCP port 5001 goes straight to `gps-gateway` by design. Not checked in a real environment (no QA host yet) |
| 2 | A client over the configured limit | It sends one more request | The gateway answers 429 | Met: test `exceedingRateLimitReturns429` (in-memory counter with the same rules as Redis) |
| 3 | A request with an invalid token | It reaches the gateway | 401, and the backend receives nothing | Met: tests `withoutTokenReturns401AndNeverReachesBackend` and `invalidTokenReturns401` |
| 4 | Deliverable QA / PROD | The gateway is deployed | It runs as an ECS service behind the ALB | **Not done as written:** the approved design (6.2, FTW-48) runs it as a Compose service behind Caddy on EC2; ECS and the ALB are a later evolution |

## 5. Test plan

| Level | What is tested | Tool | Where it runs |
| --- | --- | --- | --- |
| Integration | Routing, 401, 429, `X-Request-Id`, security headers (10 tests) | JUnit 5, WebTestClient, HTTP stub of the JDK, mocked `ReactiveJwtDecoder`, in-memory rate limit store | CI on every PR (`./gradlew build`) |
| Integration with Redis | The real Redis counter | Testcontainers | **Pending:** not used because Docker was not available to the author; proposal for FTW-55 |
| Security scan | Headers and TLS | OWASP ZAP | Local validation (`pnpm security:zap`, FTW-101) |

Result reported by the author: `./gradlew :backend:services:api-gateway:test` → 10 tests, 0 failures.

## 6. Observability (ODD)

- Every request carries `X-Request-Id`, also on 401 responses, and the gateway logs it.
- A Redis failure in the rate limiter logs a warning and lets the request through.
- Sentry and metrics are not configured by this task: **To confirm** in FTW-63.

## 7. QA and production impact

- **Validation in QA:** after the merge to `test`, call `/api/...` without a token (401), with a
  valid token (200 from `core-api`), and above the limit (429); check the security headers and
  `X-Request-Id` in the response.
- **Promotion to production:** in the weekly `test` → `main` PR approved by Thursday 18:00
  (Confluence 6.1), after the QA checks pass.
- **Configuration per environment:** `KEYCLOAK_ISSUER_URI`, `CORS_ALLOWED_ORIGINS`,
  `CORE_API_URI`, `ASSISTANT_URI`, `REDIS_HOST` and `REDIS_PORT` per environment.
- **Rollback:** deploy the previous image sha, or revert the merge commit of PR #10.

## 8. Risks and open points

- **Jira path:** the Jira summary still says `apps/gateway`; the code is in
  `backend/api-gateway`. Proposal: update the Jira text.
- **ECS and ALB deliverable:** the Jira deliverable does not match the approved EC2 and Compose
  design.
- **Fail-open rate limit:** if Redis is down there is no limit; accepted by design, but it should
  raise an alert.

## 9. Links

- Jira: [FTW-50](https://brunosapedro123.atlassian.net/browse/FTW-50); depends on FTW-32;
  blocks FTW-60, FTW-44
- Confluence: 4.2 C4 context and containers; 5.3 Redis; 7.2 OWASP Top 10 (A05, A09); ADR-015
- Commits: `1e446ef` reactive gateway with JWT, rate limit and headers; `f293deb` Compose and docs
- Pull request: #10 (`feature/FTW-50-api-gateway` → `dev`)
