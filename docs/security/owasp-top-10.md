# OWASP Top 10 (2021) control matrix

Repository copy of Confluence *FleetPulseWeb > 7. Security > 7.2 OWASP Top 10 (2021)*
(Jira [FTW-37](https://brunosapedro123.atlassian.net/browse/FTW-37), course requirement #26).
Confluence is the main page; this file keeps the matrix next to the code so reviewers can
check a PR against it. Spec: [`docs/specs/FTW-37.md`](../specs/FTW-37.md),
[`docs/specs/FTW-101.md`](../specs/FTW-101.md).

Sources of the controls: 7.1 Keycloak, roles and permission matrix (FTW-8), 6.1 Containers,
CI/CD and PR workflow, 6.2 AWS cloud infrastructure, 4.6 to 4.8 APIs, 5.x Data and the ADRs in
[`docs/adr`](../adr/README.md).

## 1. Control matrix

| Risk | Control | Component | Tool | Jira |
| --- | --- | --- | --- | --- |
| **A01** Broken Access Control | RBAC with the Keycloak roles `ACCOUNT_ADMIN`, `VEHICLE_OWNER` and `DRIVER`; the API checks role, plan and vehicle ownership on every request (7.1 matrix); public links show only their trip or vehicle and expire or can be revoked; tracker credentials have no user privileges | Keycloak, API gateway, Core API, assistant | Spring Security (`@PreAuthorize`), `ContractRoleTests`, `spring-security-test` | FTW-94, FTW-56, FTW-41, FTW-73 |
| **A02** Cryptographic Failures | HTTPS and WSS from the edge to the services; TLS at Cloudflare and the ALB; JWTs signed with RS256; secrets in AWS Secrets Manager / SSM `SecureString`, never in the repository; card data stays in Stripe Checkout; RDS/S3 encrypted at rest | Cloudflare, ALB, SSM/Secrets Manager, RDS, S3 | Cloudflare, AWS Certificate Manager, AWS SSM/Secrets Manager | FTW-49, FTW-48, FTW-77 |
| **A03** Injection | Input validation on every request (Bean Validation); parameterized SQL (`JdbcClient`, typed MongoDB queries); GraphQL schema validation; React escapes output; strict binary/query parsers for GT06 and OsmAnd | Core API, GPS gateway, fleet app | Jakarta Bean Validation, `JdbcClient`, OWASP ZAP | FTW-55, FTW-44, FTW-101 |
| **A04** Insecure Design | Plan and vehicle limits; read-only account write block after failed payment (preserving SOS/alerts); tenant isolation per account; one SDD spec per task; engine-stop command safety workflow (pending) | Core API, fleet app, specs | SDD specs, `ReadOnlyAccountInterceptor`, acceptance tests | FTW-87, FTW-97, FTW-36, FTW-116 |
| **A05** Security Misconfiguration | Security headers (CSP, HSTS, `X-Content-Type-Options`, `X-Frame-Options`, `Referrer-Policy`, `Permissions-Policy`) at gateway and Caddy; CORS per environment; Spring profiles `qa` and `prod`; private data subnets; Cloudflare IP allow-list on ALB | API gateway, Caddy, Core API, AWS network | Spring Cloud Gateway, Caddy, `CorsConfig`, OWASP ZAP | FTW-50, FTW-56, FTW-101, FTW-48 |
| **A06** Vulnerable and Outdated Components | Pinned versions changed only through a PR; `pnpm audit` and Trivy container image scans in `.github/workflows/security.yml`; OWASP Dependency-Check configured in Gradle (`dependencyCheckAnalyze`); image tags pinned by commit SHA | Repository, CI pipeline, Docker images | `pnpm audit`, Trivy, OWASP Dependency-Check (local/Gradle) | FTW-101, FTW-42, FTW-47 |
| **A07** Identification and Authentication Failures | Login only through Keycloak (OIDC + PKCE `S256`, direct grants disabled); password policy of 8+ characters with history; brute-force protection (5 failures); 5-minute access tokens with refresh token rotation; scoped, revocable tracker credentials | Keycloak realm `fleetpulse`, Core API, GPS gateway | Keycloak 26, OAuth2 Resource Server | FTW-41, FTW-56, FTW-8, FTW-194 |
| **A08** Software and Data Integrity Failures | Stripe payment webhooks accepted only with valid HMAC signature, idempotently; immutable audit log in DynamoDB; protected branches with `CODEOWNERS` and `commitlint`; lockfiles committed; QA images promoted to PROD by digest | Core API, GitHub, DynamoDB, Docker Hub | Stripe signature check, `DynamoAuditAdapter`, GitHub Actions (`deploy.yml`) | FTW-77, FTW-42, FTW-84, FTW-86 |
| **A09** Security Logging and Monitoring Failures | Errors sent to Sentry with tracking PII scrubbing (`libs/sentry-privacy`); `X-Request-Id` at the gateway; immutable audit trail in DynamoDB; Site24x7 uptime checks (ADR-018) | All Spring services, web, customer, gateway, Keycloak | Sentry, `SentryPrivacy`, `RequestIdWebFilter`, DynamoDB, Site24x7 | FTW-63, FTW-98, FTW-50, FTW-86, FTW-121 |
| **A10** Server-Side Request Forgery | Backend clients (`KeycloakAdminAdapter`, `OsrmClient`, `ValhallaClient`, `PhotonClient`, `N8nWebhookClient`, `OpenAiChatModel`) call only fixed external hosts read from configuration; no endpoint fetches a user-supplied URL | Core API, assistant, AWS network | Configuration allow-list, AWS security groups, OWASP ZAP | FTW-98, FTW-101 |

## 2. Expected evidence by environment

The OWASP ZAP web baseline and authenticated API scan run in each pull request against the local stack
(`newman.yml`), and locally with `pnpm security:zap` (FTW-101).
Production is promoted through the weekly PR to `main` (6.1); until the FTW-101 scans stop
being report-only, the "0 high findings" gate is a manual review of the scan reports. Evidence
is kept as local reports, pipeline artifacts or screenshots with date, build and result (8.1).

| Risk | Evidence in QA | Evidence in production |
| --- | --- | --- |
| A01 | Permission tests for every row of the 7.1 matrix pass in CI; another account or a missing role gets 403; an expired or revoked link shows no location | A driver cannot open admin routes; a token from the QA realm is rejected |
| A02 | Local ZAP report without TLS or cookie findings; HSTS present; no secrets in the repository or images | Valid certificate and HSTS on the public domain; secrets only in Secrets Manager / SSM |
| A03 | Local ZAP baseline and authenticated API scan with 0 high injection findings; malformed input rejected with 400 | No injection errors in Sentry |
| A04 | Acceptance and safety tests pass; read-only account writes rejected with 403 | Every audited action has an entry with account, actor, time and target |
| A05 | Local ZAP scan confirms security headers (CSP, HSTS, `nosniff`, `X-Frame-Options`, `Referrer-Policy`, `Permissions-Policy`); disallowed CORS origin blocked | Header check on the public domain; only Caddy/ALB and the GPS port are public |
| A06 | `pnpm audit`, Dependency-Check and Trivy reports with 0 high findings, or each one documented/mitigated | Promoted images are the exact verified QA digests (`deploy.yml`) |
| A07 | 5 wrong passwords lock the account; an expired/forged token gets 401; realm export matches 7.1 | Production realm export matches 7.1; PKCE required on public clients |
| A08 | Invalid webhook signature rejected; repeated event applied once; direct push to protected branch refused | Branch protection active on `main`; payment events processed once |
| A09 | A test error reaches the Sentry QA project and alerts; logs carry `X-Request-Id`; Site24x7 monitors are Up | Sentry production alerts reach the team; uptime monitors active |
| A10 | No endpoint accepts a URL to fetch; outbound calls only to configured hosts | Security groups allow outbound traffic only to the configured services |

## 3. Status in the repository (`dev`, 2026-12-31)

What the code and workflows on `dev` show today for each control. **Done** = present and
verified in repository tests/config; **Partial** = part of the control exists; **Missing** =
no runtime/automated evidence yet.

| Risk | Status | Evidence in the repository and workflows | Still missing |
| --- | --- | --- | --- |
| A01 | Done (CI) | JWT validation in `apps/backend/services/api-gateway/src/main/java/com/fleetpulse/apigateway/config/SecurityConfig.java`, `apps/backend/services/core-api/src/main/java/com/fleetpulse/coreapi/adapters/security/SecurityConfig.java`, and `apps/backend/services/assistant/src/main/java/com/fleetpulse/assistant/adapters/security/SecurityConfig.java`; `ContractRoleTests.java` checks every `core-api` controller method against OpenAPI `x-roles`; `ApiSecurityTests.java`, `FleetGraphqlSecurityTests.java`, `TripRoleTests.java`, `JdbcVehicleCatalogAdapterPostgresTests.java`, `ShareLinkRevocationTests.java`, `TrackerPositionsTests.java`, `AssistantControllerTests.java`; roles in `infra/keycloak/realm-fleetpulse.json` | Live QA verification of role isolation and revoked share links (QA off) |
| A02 | Partial | HSTS in `SecurityHeadersWebFilter.java` (`ApiGatewayApplicationTests.java`) and `infra/Caddyfile`; ACM TLS in `infra/terraform/modules/alb/main.tf`; Cloudflare proxy IP allow-list in `infra/terraform/modules/network/cloudflare.tf`; RDS `storage_encrypted = true` (`infra/terraform/modules/environment/data.tf`); S3 KMS (`infra/terraform/bootstrap/main.tf`); SSM `SecureString` (`infra/terraform/modules/environment/ssm.tf`); Stripe Checkout (`StripePaymentGateway.java`, `SubscriptionApiTests.java`); `infra/.env.example` has placeholders only | Live Cloudflare WAF/proxy check (`FTW-49`, `FTW-98`) and ZAP scan against QA (`FTW-101`, QA off) |
| A03 | Partial | Bean Validation (`RequestValidationErrors.java` -> `400 VALIDATION_ERROR`); parameterized `JdbcClient` SQL across `JdbcSosAdapter.java`, `JdbcTripAdapter.java`, and sibling adapters; GraphQL schema types (`FleetGraphqlController.java`); React JSX escaping; GT06 binary frame parser (`Gt06Frame.java`, `Gt06FrameTest.java`, `Gt06LocationTest.java`); OsmAnd validation (`OsmandTests.java`); local ZAP runner (`scripts/zap-baseline.mjs`, `.zap/rules.tsv`) including API mode with the local admin token (`newman.yml`, 2027-01-01: 0 high/medium alerts, 330 2xx answers, 2 low warning types; earlier scans: a null character gives 500 on `/api/osmand` (`FTW-364`) and on `POST /api/v1/customers` (`FTW-365`)) | Run `pnpm security:zap` against QA (`FTW-101`; QA off) |
| A04 | Partial | `RegisterVehicleUseCase.java`, `RegisterVehicleUseCaseTest.java`, `ArchiveVehicleUseCase.java`, `ArchiveVehicleUseCaseTest.java` (`Plan.allowsAnotherVehicle()`); `ReadOnlyAccountInterceptor.java` + `ReadOnlyAccountInterceptorTest.java` (`403 ACCOUNT_READ_ONLY` while allowing SOS/alerts); account isolation across `Jdbc*Adapter` queries; SDD specs in `docs/specs/` | Engine-stop command safety rules (`FTW-87`) and full QA acceptance run (`FTW-97`) |
| A05 | Partial | `SecurityHeadersWebFilter.java` + `ApiGatewayApplicationTests.java` (CSP, HSTS, `nosniff`, `X-Frame-Options: DENY`, `Referrer-Policy`, `Permissions-Policy`, removes `Server`); `infra/Caddyfile` (site-wide headers, per-route CSP, `/auth/*` 404); `CorsConfig.java` + `CorsTests.java` (rejects `*` / empty origins); `infra/compose.qa.yaml` / `infra/compose.prod.yaml` (`expose` only on internal services); `infra/terraform/modules/network/cloudflare.tf` | Run `pnpm security:zap` against QA (`FTW-101`) and live QA header check (`curl -sI`; QA off) |
| A06 | Partial | `.github/workflows/security.yml` runs `pnpm audit --audit-level=high` (`continue-on-error: true`, uploads `pnpm-audit` artifact) and `trivy-images` (`aquasecurity/trivy-action`, `HIGH,CRITICAL`, `exit-code: '0'`, uploads `trivy-<image>` artifacts across `apps/backend/Dockerfile`, `apps/cms/Dockerfile`, `apps/web/Dockerfile`, `apps/customer/Dockerfile`, `apps/landing/Dockerfile`); `apps/backend/build.gradle.kts` + `apps/backend/gradle/dependency-check-suppressions.xml` + `docs/devops/dependency-check.md` configure OWASP Dependency-Check (`13.0.0`, `failBuildOnCVSS = 9.0f`) for local `./gradlew dependencyCheckAnalyze`; `apps/backend/services/core-api/build.gradle.kts` pins MongoDB driver `5.15.0`; `.github/workflows/ci.yml` runs `pnpm install --frozen-lockfile`; open findings documented in section 5 | First CI run of `trivy-images` (no Trivy report artifact yet; Docker off locally), running Dependency-Check in `security.yml`, and making scans blocking once open findings are resolved |
| A07 | Done (config + CI) | `infra/keycloak/realm-fleetpulse.json`: `bruteForceProtected: true`, `failureFactor: 5`, password policy (`length(8)` + `passwordHistory(3)`), `accessTokenLifespan: 300`, `revokeRefreshToken: true`, PKCE `S256`, `directAccessGrantsEnabled: false`; OAuth2 Resource Server in `SecurityConfig.java` (`api-gateway`, `core-api`, `assistant`); scoped revocable tracker credentials (`JdbcTrackerTokenAdapter.java`, `JdbcTrackerTokenAdapterTests.java`, `TrackerPositionsTests.java`) | Manual lockout test in QA (QA off) |
| A08 | Partial | Stripe webhook HMAC verification and idempotency (`StripeWebhookReader.java`, `PaymentWebhookTests.java`); immutable DynamoDB audit log (`DynamoAuditAdapter.java`, `DynamoAuditAdapterTests.java`, `AuditControllerTest.java`); `.github/workflows/deploy.yml` commit-SHA tags and QA-to-PROD digest promotion; `.github/workflows/commitlint.yml`; `.github/CODEOWNERS`; committed lockfiles (`pnpm-lock.yaml`, `apps/backend/gradle/libs.versions.toml`) | `n8n` flow promotion (`FTW-84`) and GitHub branch protection verification evidence |
| A09 | Partial | `RequestIdWebFilter.java` + `ApiGatewayApplicationTests.java` (`X-Request-Id`); Sentry SDK in all Spring services (`apps/backend/build-logic/src/main/kotlin/fleetpulse.spring-service.gradle.kts`) with PII scrubbing (`SentryPrivacy.java`, `SentryPrivacyTest.java`); `@sentry/react` in `apps/web/src/observability/sentry.test.ts`, `apps/customer/src/observability/sentry.test.ts`, and `apps/landing/tests/sentry.test.ts`; DynamoDB audit log (`AuditController.java`, `AuditControllerTest.java`); Site24x7 QA monitors (`docs/specs/FTW-121.md`, `docs/devops/6.2-infrastructure.md`) | Verify PROD Sentry alerts and CloudWatch log retention (`FTW-98`) |
| A10 | Partial | Verified in code that no endpoint fetches a user-supplied URL; outbound HTTP clients (`KeycloakAdminAdapter.java`, `OsrmClient.java`, `ValhallaClient.java`, `PhotonClient.java`, `N8nWebhookClient.java`, `AssistantConfiguration.java`) read fixed URLs from environment configuration | Outbound security-group egress audit and explicit SSRF negative tests (`FTW-98` or dedicated task — no SSRF test exists today) |

> **Planned — Migration to Amazon API Gateway (`epic FTW-204`):** Once `FTW-206`, `FTW-207`,
> `FTW-208`, `FTW-209`, `FTW-211`, and `FTW-212` replace Spring `api-gateway`, **A01/A07** edge
> JWT checks move to Amazon API Gateway's JWT authorizer (requiring `oidc-audience-mapper` on
> Keycloak clients), **A04/A05** per-IMEI/per-client Redis rate limiting moves to `gps-gateway` /
> `core-api` (or agreed component) since HTTP APIs throttle globally per second, **A05/A09** edge
> `/api/*` CSP and `X-Request-Id` move from `SecurityHeadersWebFilter` / `RequestIdWebFilter` to
> Caddy (`infra/Caddyfile`) and `libs/web-security` (noting AWS `401` authorizer rejections happen
> before Caddy), while `/ws` stays on ALB → Caddy → `core-api`.

## 4. Gaps and follow-ups

| Gap | Proposal | Owner |
| --- | --- | --- |
| A10 has no dedicated Jira task or SSRF test; the `FTW-98` checklist covers rate limits but not SSRF | Add outbound egress verification and SSRF negative tests to `FTW-98` or a dedicated task | Bruno |
| `security.yml` currently runs `pnpm audit` and `trivy-images` in report-only mode (`continue-on-error: true` / `exit-code: '0'`), and Dependency-Check runs only locally | Resolve or suppress open findings (section 5), add Dependency-Check to `security.yml`, and make the scans blocking (`FTW-101`) | Bruno |
| Trivy container image reports have not been collected from CI or local Docker yet | Run `security.yml` (`workflow_dispatch`) and scan built images locally once Docker is available | Bruno |
| Raw TCP GT06 tracker channel (`gps-gateway` port `5023`) is unencrypted by device protocol design | Keep compensating controls: restricted `gps_cidr_blocks`, registered IMEI validation, rate limit (`FTW-98`), and hardware verification (`FTW-190`) | Bruno, Esteban |
| ZAP runs in CI against the local stack (web pages and API with the local admin token), but not against QA yet; the API active scan is capped at 3 minutes (5-minute token), and the gateway limits are raised only in the scanned stack | Run `pnpm security:zap` against QA from a computer of the team (`FTW-101`) | Bruno |

## 5. Open high and critical findings (`2026-12-31`)

Measured locally with `pnpm audit --audit-level=high --json` (**1 critical, 20 high** across 2,051
workspace dependencies) and `apps/backend/gradle/dependency-check-suppressions.xml`. Trivy image
scans and CI Dependency-Check runs have not produced reports yet (Docker is off locally).

### 5.1 Strapi CMS (`apps/cms`, Strapi `5.68.0`, Jira FTW-101 / `docs/specs/FTW-323.md`)

| Severity | Package (`version`) | Fixed in | Advisory | Reachable in our CMS? | Action |
| --- | --- | --- | --- | --- | --- |
| critical | `cross-spawn` (`7.0.6`) | `>=7.1.0` | GHSA-ghv9-86vm-4v8m | No. Windows command injection in `execa` used only by Strapi CLI/install commands; QA/PROD run in Linux containers and `strapi start` does not spawn processes. | Monitor Strapi releases; avoid unvetted `pnpm.overrides` |
| high | `axios` (`1.20.0`) | `>=1.21.0` | GHSA-6746-99mh-37fc | Only in admin UI code (telemetry disabled, plus logo fetch) and unused `@strapi/cloud-cli`. Not in the public API. | Monitor Strapi releases |
| high | `cross-spawn` (`7.0.6`) | `>=7.1.0` | GHSA-m6qr-m48x-3xhh | No. Same `execa` CLI/install path on Windows; not run in the Linux CMS container. | Monitor Strapi releases |
| high | `cross-spawn` (`7.0.6`) | `>=7.1.1` | GHSA-w3gc-668g-rf8f | No. Same `execa` CLI/install path on Windows; not run in the Linux CMS container. | Monitor Strapi releases |
| high | `domutils` (`2.8.0`) | `>=4.1.0` | GHSA-42h4-gpjh-8xhf | No. Build-time `webpack`/`html-webpack-plugin`/`svgo` dependency; not loaded by the running server. | Monitor Strapi releases |
| high | `domutils` (`2.8.0`) | `>=4.1.0` | GHSA-67qx-9g9r-35qr | No. Build-time `webpack`/`html-webpack-plugin`/`svgo` dependency; not loaded by the running server. | Monitor Strapi releases |
| high | `html-minifier-terser` (`6.1.0`) | none | GHSA-8hjf-fpv2-qp3w | No. Build-time `webpack`/`minimizer-webpack-plugin` minifier on static trusted admin assets; not used on user input at runtime. | No upstream fix; keep build-time isolation |
| high | `html-minifier-terser` (`6.1.0`) | none | GHSA-fqqw-8w82-9whr | No. Same build-time `minimizer-webpack-plugin` path; not run on user input. | No upstream fix; keep build-time isolation |
| high | `react-router` (`6.30.6`) | `>=7.18.3` | GHSA-x8j4-g9rr-8j87 | Only in the admin panel client bundle for authenticated admins; Strapi controls the routes. Not in the public API. | Monitor Strapi releases |
| high | `ws` (`8.23.0`) | `>=8.23.2` | GHSA-rx28-c24h-x234 | Only with a transfer token. Strapi serves `/admin/transfer/runner/*` over WebSocket (`@strapi/data-transfer`), but Caddy has no route to the CMS, so it is not public. | Monitor Strapi releases |
| high | `ws` (`8.23.0`) | `>=8.23.2` | GHSA-w7p6-25gg-jppr | Same transfer endpoint: only with a transfer token, not public. | Monitor Strapi releases |
| high | `ws` (`8.23.0`) | `>=8.23.4` | GHSA-8862-65x6-997w | Same transfer endpoint: only with a transfer token, not public. | Monitor Strapi releases |
| high | `ws` (`8.23.0`) | `>=8.23.4` | GHSA-25qv-j4h4-x525 | Same transfer endpoint: only with a transfer token, not public. | Monitor Strapi releases |
| high | `zod` (`3.25.76`) | `>=4.6.6` | GHSA-mrhx-c7xc-m3w5 | No. `koa-body` uses this copy only to validate its own options at server startup, never request payloads. | Monitor Strapi releases |

### 5.2 Other workspace `pnpm audit` findings

| Severity | Package (`version`) | Fixed in | Advisory | Workspaces & path | Reachable at runtime? | Action |
| --- | --- | --- | --- | --- | --- | --- |
| high | `minimatch` (`11.0.1`) | `>=11.0.7` | GHSA-cf2h-pxjq-68xw | `apps/web` (`write-excel-file > archiver-node > readdir-glob > minimatch`) | No. `apps/web` imports `write-excel-file/universal-single-thread` in the browser (`apps/web/src/features/history/historyFile.ts`) for client-side `.xlsx` export; `archiver-node`/`readdir-glob` is Node-only and unused. | Upgrade `write-excel-file` when patched |
| high | `ws` (`8.23.2`) | `>=8.23.4` | GHSA-8862-65x6-997w, GHSA-25qv-j4h4-x525 | `apps/web`, `apps/customer`, `apps/landing`, `apps/wasm`, `packages/ui` (`vitest > jsdom > ws`) | No. Test-only (`vitest` / `jsdom`); never bundled into production frontend images. | Upgrade `vitest` / `jsdom` in routine maintenance |
| high | `ws` (`7.5.15`) | `>=7.5.16` | GHSA-8862-65x6-997w, GHSA-25qv-j4h4-x525 | `packages/api-contract` (`@redocly/cli > simple-websocket > ws`, `dev=true`) | No. OpenAPI lint CLI (`dev=true`); never shipped at runtime. | Upgrade `@redocly/cli` in routine maintenance |
| high | `flatted` (`3.3.3`) | `>=3.4.0`, `>=3.4.2` | GHSA-25h7-pfq9-p65f, GHSA-rf6f-7fwh-wjgh | `apps/web`, `apps/customer`, `apps/landing`, `apps/wasm`, `packages/eslint-config`, `packages/ui` (`eslint > file-entry-cache > flat-cache > flatted`, `dev=true`) | No. ESLint build/lint cache (`dev=true`); never shipped at runtime. | Upgrade ESLint toolchain in routine maintenance |
| high | `parse5` (`7.3.0`) | `>=8.1.1` | GHSA-wp8c-jm64-5g84 | `apps/web`, `apps/customer`, `apps/landing`, `apps/wasm`, `packages/ui` (`vitest > jsdom > parse5`, `dev=true`) | No. Test-only (`vitest` / `jsdom`); never shipped at runtime. | Upgrade `vitest` / `jsdom` in routine maintenance |
| high | `@faker-js/faker` (`7.6.0`) | `>=10.5.0` | GHSA-qxc2-j82w-r537 | `packages/api-contract` (`@redocly/cli > @redocly/respect-core > @faker-js/faker`, `dev=true`) | No. OpenAPI dev tooling (`dev=true`); never shipped at runtime. | Upgrade `@redocly/cli` in routine maintenance |
| high | `zod` (`4.4.3`) | `>=4.6.6` | GHSA-mrhx-c7xc-m3w5 | `packages/eslint-config` (`dev=true`) | No. Lint configuration dependency only (`dev=true`). | Upgrade ESLint dependencies in routine maintenance |

### 5.3 Backend Gradle Dependency-Check (`apps/backend`)

- `CVE-2026-53914` (`org.jetbrains.kotlin:kotlin-stdlib` / `kotlin-reflect`, pulled transitively by `openai-java` in `apps/backend/services/assistant`): suppressed in `apps/backend/gradle/dependency-check-suppressions.xml` as a false positive for our runtime JARs (the advisory affects Kotlin KAPT compiler build cache `apt-cache.bin` / `java-cache.bin`, which is not used at runtime).

## 6. How to use it in a PR

A PR that touches security (auth, API input, headers, CORS, secrets, dependencies, webhooks,
outbound calls) names the OWASP risk it affects in its description and keeps this table and
Confluence 7.2 up to date when the status of a control changes.
