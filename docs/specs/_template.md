<!--
SDD spec template (FTW-36). Copy this file to docs/specs/FTW-<n>.md before the task moves to
In progress, fill every section and link the spec in the Jira task and in the PR template
("SDD Spec"). Write in English (Confluence 10.2 Working agreement). Delete these comments.
-->

# FTW-<n>: <task title>

| Field | Value |
| --- | --- |
| Jira | [FTW-<n>](https://brunosapedro123.atlassian.net/browse/FTW-<n>) |
| Owner | <name> (<role>) |
| Sprint | Sprint <n> |
| Spec status | Draft / Approved / Implemented |
| Course requirement | #<1-26> <name> (Confluence 1.3 Scope and technology checklist) |
| Product requirement | US-xx / FR-xx / NFR-xx (Confluence 2.1 and 1.2), or "none" |
| Branch | `feature/FTW-<n>-<short-name>` |

## 1. Context

What problem this task solves, for whom, and what exists today. Link the Confluence pages
and ADRs it depends on (for example 4.1, 4.9, ADR-016).

## 2. Requirement

- **Course requirement:** #<n> <name>: how this task helps meet it.
- **Product requirement:** the user story or functional requirement it implements, if any.
- **In scope:** what this task delivers.
- **Out of scope:** what it does not do, and which task does it.

## 3. Contract

Write the contract before the code. Use the part that applies and delete the rest.

- **API (REST or GraphQL):** endpoint or query, request, response and errors. The source of
  truth is `packages/api-contract/openapi.yaml` (Confluence 4.6) or the GraphQL schema (4.8).
- **Event (WebSocket, webhook, n8n):** channel or URL, payload, who sends it and who receives
  it (Confluence 4.7 and 4.8).
- **UI:** screen or component, Figma link (Confluence 3.x) and the states it shows.
- **Infrastructure or tooling:** folders, files, commands, environment variables or images
  that change.

## 4. Acceptance criteria

Given / When / Then. Reuse the criteria of 2.1 when the task implements a user story.

| # | Given | When | Then |
| --- | --- | --- | --- |
| 1 | | | |
| 2 | | | |

## 5. Test plan

Levels and tools from Confluence 8.1 QA test plan (ADR-021). Keep the rows that apply.

| Level | What is tested | Tool | Where it runs |
| --- | --- | --- | --- |
| Unit | | JUnit 5 / Vitest and Testing Library | CI on every PR |
| Integration | | Testcontainers | CI on every PR |
| API contract | | Contract tests against `openapi.yaml` | Merge to `test` |
| End to end | | Playwright | QA environment |
| Load | | k6 | QA environment |
| Manual | | Checklist of 8.1 | Web, desktop, Android, phone browser |

Test case IDs from 8.1 (TC-USxx-yy) covered by this task:

## 6. Observability (ODD)

Logs, metrics and errors defined with the feature (Confluence 9. Decisions, open point on
ODD): what is logged, which metric or check shows it works, and what is reported to Sentry.
Write "not applicable" if the task has no runtime code.

## 7. QA and production impact

- **Validation in QA:** how the change is checked after the merge to `test` (QA environment):
  steps, data and expected result.
- **Promotion to production:** when it goes to `main`: in the weekly `test` → `main` PR
  approved by Thursday 18:00, after the QA validation above passes (Confluence 6.1).
- **Configuration per environment:** variables, secrets or infrastructure that change in QA
  and in production (never commit secrets; see `.env.example`).
- **Rollback:** how to undo it if it fails in production.

## 8. Risks and open points

## 9. Links

- Jira: FTW-<n>
- Confluence: <pages>
- Pull request: <link when opened>
