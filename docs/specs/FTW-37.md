# FTW-37: OWASP Top 10 (2021) control matrix

| Field | Value |
| --- | --- |
| Jira | [FTW-37](https://brunosapedro123.atlassian.net/browse/FTW-37) |
| Owner | Daniel Tumbaco (Architect) |
| Sprint | Sprint 1 - Discovery & Documentation |
| Spec status | Implemented (waiting for the Security review of Bruno) |
| Course requirement | #26 OWASP security (Confluence 1.3 Scope and technology checklist) |
| Product requirement | none (cross-cutting, applies to every US and NFR) |
| Branch | `feature/FTW-37-owasp-matrix` |

## 1. Context

FleetPulse is multi-tenant, controls real vehicles (engine stop) and handles personal data
(positions, routes, customer emails) and payments. The course asks for the OWASP Top 10 (2021)
to be covered. Before this task the controls were spread over several pages (7.1 Keycloak,
6.1 CI/CD, 6.2 AWS, 4.x APIs, ADR-015, ADR-017, ADR-018) with no single place that shows each
risk, its control and how it is proved.

Depends on: FTW-8 (Confluence 7.1 Keycloak, roles and permission matrix).
Next task: FTW-101 (Dependency-Check, pnpm audit, local ZAP and security headers).

## 2. Requirement

- **Course requirement:** #26 OWASP security: one control per risk A01 to A10, with the
  component, the tool, the expected evidence and the Jira task that builds it.
- **Product requirement:** none directly; the matrix protects all user stories.
- **In scope:** Confluence page 7.2 OWASP Top 10 (2021); repository copy in
  `docs/security/owasp-top-10.md` with the current status of each control on `dev`.
- **Out of scope:** running the scans (FTW-101); building the controls (the tasks linked in
  the matrix, for example FTW-94, FTW-56, FTW-63, FTW-77).

## 3. Contract

Documentation and tooling only.

- **Confluence:** page `7.2 OWASP Top 10 (2021)` (space FleetPulse1) with these sections:
  control matrix, expected evidence by environment (QA and production), status in the
  repository, justification of each control, gaps and follow-ups, done when.
- **Repository:** `docs/security/owasp-top-10.md` (same matrix, evidence, status and gaps) and
  this spec. No code, configuration or environment variable changes.

## 4. Acceptance criteria

| # | Given | When | Then |
| --- | --- | --- | --- |
| 1 | The 10 risks of OWASP Top 10 (2021) | A reviewer reads 7.2 or `docs/security/owasp-top-10.md` | Each risk A01 to A10 has a control, component, tool and at least one linked Jira task |
| 2 | The matrix | A reviewer reads the "Justification" section of 7.2 | Each control has a written reason that fits FleetPulse |
| 3 | The QA and production environments | A reviewer reads "Expected evidence by environment" | Each risk has separate evidence for QA and for production |
| 4 | The code on `dev` | A reviewer reads "Status in the repository" | Each risk says Done, Partial or Planned, with the file that proves it or the task that is missing |
| 5 | A risk without a dedicated task (A10) | A reviewer reads "Gaps and follow-ups" | The gap has a proposal and an owner |

## 5. Test plan

| Level | What is tested | Tool | Where it runs |
| --- | --- | --- | --- |
| Manual | Every file path in section 3 of `docs/security/owasp-top-10.md` exists on `dev` | Review of the PR | PR to `dev` |
| Manual | Every Jira key in the matrix exists in project FTW | Jira search | Before the review |
| Security scan | The evidence of A02, A03, A05, A06 and A10 | OWASP ZAP, Dependency-Check, `pnpm audit`, Trivy | Local validation and CI (FTW-101) |

Test case IDs from 8.1 covered by this task: none directly (A04 refers to TC-US12 and TC-US13).

## 6. Observability (ODD)

Not applicable: the task has no runtime code. The A09 row defines the observability controls
(Sentry, `X-Request-Id`, Keycloak events, audit history, uptime).

## 7. QA and production impact

- **Validation in QA:** none for this PR. From FTW-101, each deploy to `test` attaches the scan
  reports listed in "Expected evidence in QA".
- **Promotion to production:** the documentation reaches `main` in the weekly `test` → `main`
  PR. The matrix sets the rule that production is promoted only with 0 high findings.
- **Configuration per environment:** none.

## 8. Evidence

| Criterion | Evidence |
| --- | --- |
| 1 | Confluence 7.2 "Control matrix"; `docs/security/owasp-top-10.md` section 1 |
| 2 | Confluence 7.2 "Justification of each control" |
| 3 | Confluence 7.2 "Expected evidence by environment"; repository section 2 |
| 4 | Repository section 3; Confluence 7.2 "Status in the repository" |
| 5 | Confluence 7.2 "Gaps and follow-ups"; repository section 4. **To confirm:** Bruno (Security) reviews the page and creates or assigns the A10 task |
