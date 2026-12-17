# OWASP Top 10 (2021) control matrix

Repository copy of Confluence *FleetPulseWeb > 7. Security > 7.2 OWASP Top 10 (2021)*
(Jira [FTW-37](https://brunosapedro123.atlassian.net/browse/FTW-37), course requirement #26).
Confluence is the main page; this file keeps the matrix next to the code so reviewers can
check a PR against it. Spec: [`docs/specs/FTW-37.md`](../specs/FTW-37.md).

Sources of the controls: 7.1 Keycloak, roles and permission matrix (FTW-8), 6.1 Containers,
CI/CD and PR workflow, 6.2 AWS cloud infrastructure, 4.6 to 4.8 APIs, 5.x Data and the ADRs in
[`docs/adr`](../adr/README.md). The scans that fill the evidence are FTW-101.

## 1. Control matrix

| Risk | Control | Component | Tool | Jira |
| --- | --- | --- | --- | --- |
| **A01** Broken Access Control | RBAC with the Keycloak roles `ACCOUNT_ADMIN`, `VEHICLE_OWNER` and `DRIVER`; the API checks role, plan and vehicle ownership on every request (7.1 matrix); public links show only their trip or vehicle and expire or can be revoked; tracker credentials have no user privileges | Keycloak, API gateway, Core API | Spring Security (`@PreAuthorize`), spring-security-test | FTW-94, FTW-56, FTW-41, FTW-73 |
| **A02** Cryptographic Failures | HTTPS and WSS from the edge to the services; TLS at Cloudflare and the ALB; JWTs signed with RS256; secrets in AWS Secrets Manager, never in the repository; card data stays in the payment gateway checkout; databases encrypted at rest | Cloudflare, ALB, Secrets Manager, RDS, MongoDB Atlas | Cloudflare, AWS Certificate Manager, AWS Secrets Manager | FTW-49, FTW-48, FTW-77 |
| **A03** Injection | Input validation on every request (Bean Validation); parameterized queries (Spring Data JPA, typed MongoDB queries); GraphQL schema validation; React escapes output; strict parser for GPS103 messages | Core API, GPS gateway, fleet app | Jakarta Bean Validation, Spring Data, OWASP ZAP | FTW-55, FTW-44, FTW-101 |
| **A04** Insecure Design | Engine stop with reason, two confirmations, Pending until safe parked conditions and device confirmation (4.5, US-12, US-13); account isolation; read-only account after a failed payment; one SDD spec per task | Core API, fleet app, specs | SDD specs, 8.1 acceptance tests | FTW-87, FTW-97, FTW-36 |
| **A05** Security Misconfiguration | Security headers (CSP, HSTS, X-Content-Type-Options, X-Frame-Options) at the gateway; CORS per environment; Spring profiles `qa` and `prod`; no default credentials outside local development; database and internal ports private | API gateway, Core API, AWS network | Spring Cloud Gateway, Spring profiles, OWASP ZAP | FTW-50, FTW-56, FTW-101, FTW-48 |
| **A06** Vulnerable and Outdated Components | Pinned versions changed only through a PR; dependency scan of Gradle, pnpm and Docker images on every deploy to QA; supported framework versions (ADR-002) | Repository, CI pipeline, Docker images | OWASP Dependency-Check, `pnpm audit`, Trivy | FTW-101, FTW-42, FTW-47 |
| **A07** Identification and Authentication Failures | Login only through Keycloak (OIDC + PKCE); password policy of 8+ characters with history; brute-force protection (5 failures); 5-minute access tokens with refresh token rotation; temporary passwords changed at first login; scoped, revocable tracker credentials | Keycloak realm `fleetpulse`, Core API | Keycloak 26, OAuth2 Resource Server | FTW-41, FTW-56, FTW-8 |
| **A08** Software and Data Integrity Failures | Payment webhooks accepted only with a valid signature, once; n8n flows versioned and promoted from QA; protected branches with one approval and green CI; lockfiles committed; images tagged with the commit; command history that cannot be changed | Core API, GitHub, n8n, audit store | Stripe signature check, GitHub branch protection, Docker Hub | FTW-77, FTW-42, FTW-84, FTW-86 |
| **A09** Security Logging and Monitoring Failures | Errors sent to Sentry with alerts per environment; logs on AWS with `X-Request-Id` from the gateway; Keycloak login events; every engine and door command audited; uptime checks (ADR-018) | All services, gateway, Keycloak | Sentry, CloudWatch, Site24x7 | FTW-63, FTW-98, FTW-50, FTW-86 |
| **A10** Server-Side Request Forgery | The backend calls only fixed external hosts read from configuration (routing, LLM, payments, CMS, n8n); it never fetches a URL sent by a user; the assistant uses only predefined read-only MCP tools; outbound traffic limited by security groups | Core API, assistant, AWS network | Configuration allow-list, AWS security groups, OWASP ZAP | FTW-98, FTW-101 (dedicated task proposed, see section 4) |

## 2. Expected evidence by environment

Run the OWASP ZAP baseline locally before deploying to QA (FTW-101). Production is promoted
through the weekly PR to `main` (6.1); until the FTW-101 scans stop being report-only, the
"0 high findings" gate is a manual check of their reports. Evidence is kept as local reports,
pipeline artifacts or screenshots with date, build and result (8.1).

| Risk | Evidence in QA | Evidence in production |
| --- | --- | --- |
| A01 | Permission tests for every row of the 7.1 matrix pass in CI; another account or a missing role gets 403; an expired or revoked link shows no location | A driver cannot open admin routes; a token from the QA realm is rejected |
| A02 | Local ZAP report without TLS or cookie findings; HSTS present; no secrets in the repository or images | Valid certificate and HSTS on the public domain; secrets only in Secrets Manager |
| A03 | Local ZAP baseline with 0 high injection findings; malformed input rejected with 400 | No injection errors in Sentry |
| A04 | TC-US12 and TC-US13 of 8.1 pass | Every command has its audit entry with user, time, reason and result |
| A05 | Local ZAP scan finds the security headers (CSP, HSTS, `nosniff`, `X-Frame-Options`, `Referrer-Policy`, `Permissions-Policy`); a request from another origin gets 403 | Header check on the public domain; only the gateway and the GPS port are public |
| A06 | Dependency-Check, `pnpm audit` and Trivy reports with 0 high findings, or each one justified | Promoted images are the same scanned images (same commit tag) |
| A07 | 5 wrong passwords lock the account; an expired token gets 401; realm export matches 7.1 | Production realm export matches 7.1; PKCE required on public clients |
| A08 | Invalid webhook signature rejected; repeated event applied once; direct push to a protected branch refused | Branch protection active on `main`; payment events processed once |
| A09 | A test error reaches the Sentry QA project and alerts; logs carry the request ID | Sentry production alerts reach the team; uptime monitor active |
| A10 | No endpoint accepts a URL to fetch; outbound calls only to configured hosts | Security groups allow outbound traffic only to the configured services |

## 3. Status in the repository (`dev`, 2026-12-10)

What the code on `dev` already shows for each control. **Done** = present in the repository;
**Partial** = part of the control exists; **Planned** = only the Jira task exists.

| Risk | Status | Evidence in the repository | Still missing (task) |
| --- | --- | --- | --- |
| A01 | Partial | The gateway and the Core API validate the Keycloak JWT (OAuth2 Resource Server in `api-gateway/.../config/SecurityConfig.java` and `core-api/.../adapters/security/SecurityConfig.java`); each user sees only the vehicles of the account their role allows (`JdbcVehicleCatalogAdapter`); the account of an admin action comes from the token, never from the request (`ManageUsersUseCase`); public links answer 410 once revoked or expired (`ShareLink.unavailableAt()`); roles defined in `infra/keycloak/realm-fleetpulse.json` | Permission tests for every endpoint (FTW-94) |
| A02 | Partial | HSTS in `SecurityHeadersWebFilter.java` and `infra/Caddyfile`; QA and PROD secrets as SSM Parameter Store `SecureString` (`infra/terraform/modules/environment`, `ssm.tf` and `mongo.tf`); `.env.example` holds no real secrets | Cloudflare TLS and WAF (FTW-49); Stripe Checkout (FTW-77) |
| A03 | Partial | Request bodies validated with Bean Validation from the contract: the generated interfaces carry `@Valid` and `RequestValidationErrors` answers `400 VALIDATION_ERROR` (FTW-158); SQL with bound parameters (`JdbcClient` in the `Jdbc*Adapter` classes); React escapes output | ZAP active scan (FTW-101) |
| A04 | Partial | Plan limits checked before a vehicle is added (`Plan.allowsAnotherVehicle()` in `RegisterVehicleUseCase`); writes blocked for a read-only or canceled account with `403 ACCOUNT_READ_ONLY` (`ReadOnlyAccountInterceptor`, FTW-116); SDD specs in `docs/specs/` | Engine stop safety rules (FTW-87, Sprint 5); acceptance tests (FTW-97) |
| A05 | Partial | `SecurityHeadersWebFilter.java` sets CSP, HSTS, `nosniff`, `X-Frame-Options: DENY`, `Referrer-Policy`, `Permissions-Policy` and removes `Server`; `infra/Caddyfile` sends the same headers plus the page CSP to the landing and `/app/*`; CORS per environment in the Core API (`CorsConfig`, `fleetpulse.cors.allowed-origins`) and in `infra/compose.qa.yaml` and `infra/compose.prod.yaml` | Run the ZAP baseline against QA (FTW-101) |
| A06 | Partial | `security.yml` runs OWASP Dependency-Check (HTML + SARIF, CVSS >= 9 blocks) and `pnpm audit --audit-level=high` (report only) on PRs, weekly and on demand; `pnpm install --frozen-lockfile` and Gradle build in `.github/workflows/ci.yml` | Trivy image scan (FTW-47); raise the thresholds and make the jobs required once the backlog is clean (FTW-101) |
| A07 | Done (config) | `realm-fleetpulse.json`: `bruteForceProtected`, `failureFactor: 5`, password policy `length(8)` + `passwordHistory(3)`, `accessTokenLifespan: 300`, `revokeRefreshToken: true`, PKCE `S256`; the Core API is an OAuth2 Resource Server | Lockout test in QA |
| A08 | Partial | Images tagged with `github.sha` in `.github/workflows/deploy.yml`; `CODEOWNERS`; commitlint workflow; lockfiles committed | Signed webhook (FTW-77); n8n promotion (FTW-84); command history (FTW-86) |
| A09 | Partial | `RequestIdWebFilter.java` adds `X-Request-Id` at the gateway; Sentry DSN variables in `.env.example` and compose files | Sentry SDK and alerts (FTW-63); AWS logs and uptime (FTW-98) |
| A10 | Planned | No endpoint on `dev` takes a URL to fetch | Allow-list and SSRF tests (dedicated task, see section 4) |

## 4. Gaps and follow-ups

| Gap | Proposal | Owner |
| --- | --- | --- |
| A10 has no dedicated Jira task; the FTW-98 checklist covers rate limits but not SSRF | Create "Outbound allow-list and SSRF tests" or add it to the checklist of FTW-98 | Bruno |
| Site24x7 uptime (A09) has no task; FTW-63 covers Sentry only | Add Site24x7 to FTW-63 or FTW-98 | Bruno |
| The security scans are report-only (`failBuildOnCVSS = 9`, `pnpm audit` non-blocking, `fail_action: false`) | Clean the current advisories, then lower the threshold, make `pnpm audit` blocking and turn `fail_action` on (FTW-101) | Bruno |
| No Trivy scan of the published images | Add it to FTW-47 or the `deploy.yml` follow-up | Bruno |
| The GPS103 TCP channel (port 5001) is not encrypted (7.1) | Keep the compensating controls: restricted ingress, registered devices, rate limit (FTW-98), field test (FTW-99) | Bruno, Esteban |
| FTW-50 says `apps/gateway`; the repository uses `apps/backend/services/api-gateway` | Update the path in FTW-50 | Bruno |

## 5. How to use it in a PR

A PR that touches security (auth, API input, headers, CORS, secrets, dependencies, webhooks,
outbound calls) names the OWASP risk it affects in its description and keeps this table and
Confluence 7.2 up to date when the status of a control changes.
