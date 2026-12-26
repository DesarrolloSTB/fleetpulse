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
| **A06** Vulnerable and Outdated Components | Pinned versions changed only through a PR; `pnpm audit` in `security.yml`; OWASP Dependency-Check configured in Gradle (`dependencyCheckAnalyze`); image tags pinned by commit SHA | Repository, CI pipeline, Docker images | `pnpm audit`, OWASP Dependency-Check (local/Gradle), Trivy (pending) | FTW-101, FTW-42, FTW-47 |
| **A07** Identification and Authentication Failures | Login only through Keycloak (OIDC + PKCE `S256`, direct grants disabled); password policy of 8+ characters with history; brute-force protection (5 failures); 5-minute access tokens with refresh token rotation; scoped, revocable tracker credentials | Keycloak realm `fleetpulse`, Core API, GPS gateway | Keycloak 26, OAuth2 Resource Server | FTW-41, FTW-56, FTW-8, FTW-194 |
| **A08** Software and Data Integrity Failures | Stripe payment webhooks accepted only with valid HMAC signature, idempotently; immutable audit log in DynamoDB; protected branches with `CODEOWNERS` and `commitlint`; lockfiles committed; QA images promoted to PROD by digest | Core API, GitHub, DynamoDB, Docker Hub | Stripe signature check, `DynamoAuditAdapter`, GitHub Actions (`deploy.yml`) | FTW-77, FTW-42, FTW-84, FTW-86 |
| **A09** Security Logging and Monitoring Failures | Errors sent to Sentry with tracking PII scrubbing (`libs/sentry-privacy`); `X-Request-Id` at the gateway; immutable audit trail in DynamoDB; Site24x7 uptime checks (ADR-018) | All Spring services, web, customer, gateway, Keycloak | Sentry, `SentryPrivacy`, `RequestIdWebFilter`, DynamoDB, Site24x7 | FTW-63, FTW-98, FTW-50, FTW-86, FTW-121 |
| **A10** Server-Side Request Forgery | Backend clients (`KeycloakAdminAdapter`, `OsrmClient`, `ValhallaClient`, `PhotonClient`, `N8nWebhookClient`, `OpenAiChatModel`) call only fixed external hosts read from configuration; no endpoint fetches a user-supplied URL | Core API, assistant, AWS network | Configuration allow-list, AWS security groups, OWASP ZAP | FTW-98, FTW-101 |

## 2. Expected evidence by environment

Run the OWASP ZAP baseline locally before deploying to QA (`pnpm security:zap`, FTW-101).
Production is promoted through the weekly PR to `main` (6.1); until the FTW-101 scans stop
being report-only, the "0 high findings" gate is a manual review of the scan reports. Evidence
is kept as local reports, pipeline artifacts or screenshots with date, build and result (8.1).

| Risk | Evidence in QA | Evidence in production |
| --- | --- | --- |
| A01 | Permission tests for every row of the 7.1 matrix pass in CI; another account or a missing role gets 403; an expired or revoked link shows no location | A driver cannot open admin routes; a token from the QA realm is rejected |
| A02 | Local ZAP report without TLS or cookie findings; HSTS present; no secrets in the repository or images | Valid certificate and HSTS on the public domain; secrets only in Secrets Manager / SSM |
| A03 | Local ZAP baseline with 0 high injection findings; malformed input rejected with 400 | No injection errors in Sentry |
| A04 | Acceptance and safety tests pass; read-only account writes rejected with 403 | Every audited action has an entry with account, actor, time and target |
| A05 | Local ZAP scan confirms security headers (CSP, HSTS, `nosniff`, `X-Frame-Options`, `Referrer-Policy`, `Permissions-Policy`); disallowed CORS origin blocked | Header check on the public domain; only Caddy/ALB and the GPS port are public |
| A06 | `pnpm audit`, Dependency-Check and Trivy reports with 0 high findings, or each one documented/mitigated | Promoted images are the exact verified QA digests (`deploy.yml`) |
| A07 | 5 wrong passwords lock the account; an expired/forged token gets 401; realm export matches 7.1 | Production realm export matches 7.1; PKCE required on public clients |
| A08 | Invalid webhook signature rejected; repeated event applied once; direct push to protected branch refused | Branch protection active on `main`; payment events processed once |
| A09 | A test error reaches the Sentry QA project and alerts; logs carry `X-Request-Id`; Site24x7 monitors are Up | Sentry production alerts reach the team; uptime monitors active |
| A10 | No endpoint accepts a URL to fetch; outbound calls only to configured hosts | Security groups allow outbound traffic only to the configured services |

## 3. Status in the repository (`dev`, 2026-12-25)

What the code and workflows on `dev` show today for each control. **Done** = present and
verified in repository tests/config; **Partial** = part of the control exists; **Planned** =
proposed or waiting on deployment/task.

| Risk | Status | Evidence in the repository and workflows | Still missing |
| --- | --- | --- | --- |
| A01 | Done (CI) | JWT validation in `api-gateway/.../config/SecurityConfig.java`, `core-api/.../adapters/security/SecurityConfig.java`, and `assistant/.../adapters/security/SecurityConfig.java`; `ContractRoleTests.java` checks every `core-api` controller method against OpenAPI `x-roles`; `ApiSecurityTests.java`, `FleetGraphqlSecurityTests.java`, `TripRoleTests.java`, `JdbcVehicleCatalogAdapterPostgresTests.java`, `ShareLinkRevocationTests.java`, `TrackerPositionsTests.java`, `AssistantControllerTests.java`; roles in `infra/keycloak/realm-fleetpulse.json` | Live QA verification of role isolation and revoked share links |
| A02 | Partial | HSTS in `SecurityHeadersWebFilter.java` and `infra/Caddyfile`; ACM TLS in `infra/terraform/modules/alb/main.tf`; Cloudflare proxy IP allow-list in `infra/terraform/modules/network/cloudflare.tf`; RDS `storage_encrypted = true` (`infra/terraform/modules/environment/data.tf`); S3 KMS (`infra/terraform/bootstrap/main.tf`); SSM `SecureString` (`infra/terraform/modules/environment/ssm.tf`); Stripe Checkout (`StripePaymentGateway.java`, `SubscriptionApiTests.java`); `.env.example` has placeholders only | Live Cloudflare WAF/proxy check (`FTW-49`, `FTW-98`) and ZAP scan against QA (`FTW-101`) |
| A03 | Partial | Bean Validation (`@Valid` + `RequestValidationErrors.java` -> `400 VALIDATION_ERROR`); parameterized `JdbcClient` SQL across `Jdbc*Adapter` classes; GraphQL schema types (`FleetGraphqlController.java`); React JSX escaping; GT06 binary frame parser (`Gt06Frame.java`, `Gt06FrameTest.java`, `Gt06LocationTest.java`); OsmAnd validation (`OsmandTests.java`); local ZAP runner (`scripts/zap-baseline.mjs`, `.zap/rules.tsv`) | Run `pnpm security:zap` against QA (`FTW-101`) |
| A04 | Partial | `Plan.allowsAnotherVehicle()` (`RegisterVehicleUseCase`, `ArchiveVehicleUseCase`); `ReadOnlyAccountInterceptor` + `ReadOnlyAccountInterceptorTest.java` (`403 ACCOUNT_READ_ONLY` while allowing SOS/alerts); account isolation across `Jdbc*Adapter` queries; SDD specs in `docs/specs/` | Engine-stop command safety rules (`FTW-87`) and full QA acceptance run (`FTW-97`) |
| A05 | Partial | `SecurityHeadersWebFilter.java` + `ApiGatewayApplicationTests.java` (CSP, HSTS, `nosniff`, `X-Frame-Options: DENY`, `Referrer-Policy`, `Permissions-Policy`, removes `Server`); `infra/Caddyfile` (site-wide headers, per-route CSP, `/auth/*` 404); `CorsConfig.java` + `CorsTests.java` (rejects `*` / empty origins); `infra/compose.qa.yaml` / `compose.prod.yaml` (`expose` only on internal services); `cloudflare.tf` | Run `pnpm security:zap` against QA (`FTW-101`) and live QA header check |
| A06 | Partial | `.github/workflows/security.yml` runs `pnpm audit --audit-level=high` (`continue-on-error: true`, report only, uploads the `pnpm-audit.json` artifact); `apps/backend/build.gradle.kts` configures `org.owasp.dependencycheck` `13.0.0` (`failBuildOnCVSS = 9.0f`) for local `./gradlew dependencyCheckAnalyze`; `ci.yml` runs `pnpm install --frozen-lockfile` | Re-enable Dependency-Check in `security.yml` or schedule, add Trivy image scan (`FTW-47`), and make `pnpm audit` blocking |
| A07 | Done (config + CI) | `infra/keycloak/realm-fleetpulse.json`: `bruteForceProtected: true`, `failureFactor: 5`, password policy (`length(8)` + `passwordHistory(3)`), `accessTokenLifespan: 300`, `revokeRefreshToken: true`, PKCE `S256`, `directAccessGrantsEnabled: false`; OAuth2 Resource Server in `api-gateway`, `core-api` and `assistant`; scoped revocable tracker credentials (`JdbcTrackerTokenAdapter.java`, `JdbcTrackerTokenAdapterTests.java`, `TrackerPositionsTests.java`) | Manual lockout test in QA |
| A08 | Partial | Stripe webhook HMAC verification and idempotency (`StripeWebhookReader.java`, `PaymentWebhookTests.java`); immutable DynamoDB audit log (`DynamoAuditAdapter.java`, `DynamoAuditAdapterTests.java`, `AuditControllerTest.java`); `deploy.yml` commit-SHA tags and QA-to-PROD digest promotion; `commitlint.yml`; `.github/CODEOWNERS`; committed lockfiles | `n8n` flow promotion (`FTW-84`) and GitHub branch protection verification |
| A09 | Partial | `RequestIdWebFilter.java` + `ApiGatewayApplicationTests.java` (`X-Request-Id`); Sentry SDK in all Spring services (`fleetpulse.spring-service.gradle.kts`) with PII scrubbing (`SentryPrivacy.java`, `SentryPrivacyTest.java`); `@sentry/react` in `apps/web` and `apps/customer` (`sentry.test.ts`); DynamoDB audit log (`AuditController`); Site24x7 QA monitors (`docs/specs/FTW-121.md`, `docs/devops/6.2-infrastructure.md`) | Verify PROD Sentry alerts and CloudWatch log retention (`FTW-98`) |
| A10 | Partial | Verified in code that no endpoint fetches a user-supplied URL; outbound HTTP clients (`KeycloakAdminAdapter.java`, `OsrmClient.java`, `ValhallaClient.java`, `PhotonClient.java`, `N8nWebhookClient.java`, `AssistantConfiguration.java`) read fixed URLs from environment configuration | Outbound security-group egress audit and explicit SSRF negative tests (`FTW-98` or dedicated task) |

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
| `security.yml` currently runs `pnpm audit` only (`dependency-check` is configured in Gradle but not executed in CI) and uses `continue-on-error: true` | Review the audit results, re-enable Dependency-Check in `security.yml` (with NVD cache), and make the scan blocking (`FTW-101`) | Bruno |
| No Trivy container image scan in `.github/workflows/deploy.yml` | Add Trivy scan on built QA images before push/promotion (`FTW-47` follow-up) | Bruno |
| Raw TCP GT06 tracker channel (`gps-gateway` port `5023`) is unencrypted by device protocol design | Keep compensating controls: restricted `gps_cidr_blocks`, registered IMEI validation, rate limit (`FTW-98`), and hardware verification (`FTW-190`) | Bruno, Esteban |
| Local ZAP baseline (`pnpm security:zap`) has not been executed against QA yet | Run ZAP baseline against QA (`FTW-101`) | Bruno |

## 5. How to use it in a PR

A PR that touches security (auth, API input, headers, CORS, secrets, dependencies, webhooks,
outbound calls) names the OWASP risk it affects in its description and keeps this table and
Confluence 7.2 up to date when the status of a control changes.
