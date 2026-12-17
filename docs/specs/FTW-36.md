# FTW-36: SDD template and specs/ folder with one spec per task

The spec of the task that created the SDD template. It is written after PR #5, so it records
what PR #5 delivered and what this update completes.

| Field | Value |
| --- | --- |
| Jira | [FTW-36](https://brunosapedro123.atlassian.net/browse/FTW-36) |
| Owner | Daniel Tumbaco (Business Analyst) |
| Sprint | Sprint 1 – Discovery & Documentation |
| Spec status | Implemented |
| Course requirement | #23 Harness methodologies (SDD) (Confluence 1.3 Scope and technology checklist) |
| Product requirement | None (process task) |
| Branch | `feature/FTW-36-sdd-template` (PR #5, merged); `feature/FTW-36-sdd-sprint2-specs` (this update) |

## 1. Context

Course requirement #23 asks the team to work with SDD. Every task from Sprint 2 on needs a
written spec before its code (sequence FTW-4 → FTW-36 → every task from Sprint 2). PR #5 added
the template, the folder guide and the FTW-32 example, but two criteria of FTW-32 could not be
checked yet because the CI pipeline (FTW-42) did not exist, and four Sprint 2 tasks (FTW-41,
FTW-42, FTW-48, FTW-50) were merged before they had a spec. Confluence: 10.4 Spec-Driven
Development (SDD).

## 2. Requirement

- **Course requirement:** #23 SDD: the contract and the Given / When / Then criteria are agreed
  before the code; ODD: logs, metrics and Sentry errors are defined with the feature.
- **Product requirement:** none.
- **In scope:** `specs/_template.md`, `specs/README.md`, one spec per task (`specs/FTW-<n>.md`),
  the FTW-32 example, the **SDD Spec** line of the PR template, the Confluence page 10.4 and the
  Definition of Ready rule.
- **Out of scope:** writing the specs of tasks that have not started; each owner writes them.

## 3. Contract

| Area | Contract |
| --- | --- |
| Template | `specs/_template.md` with header, 1. Context, 2. Requirement (#1–#26), 3. Contract (API, event, UI or infrastructure), 4. Acceptance criteria (Given / When / Then), 5. Test plan, 6. Observability (ODD), 7. QA and production impact, 8. Risks and open points, 9. Links |
| File name | `specs/FTW-<n>.md`, one per Jira task, first commit of the task branch (`docs(FTW-<n>): add SDD spec`) |
| PR template | `.github/pull_request_template.md`, line **SDD Spec** |
| Rule | From Sprint 2 no task moves to In progress without its spec linked in Jira (Definition of Ready, Confluence 10.4 and 10.5) |
| Confluence | 10.4 Spec-Driven Development (SDD), space FleetPulseWeb |

## 4. Acceptance criteria

The three criteria of the Jira task, written as Given / When / Then. Checked on 2026-12-01
against `dev` at `f1f4bf2` and this branch.

| # | Given | When | Then | Status |
| --- | --- | --- | --- | --- |
| 1 | A team member | Looks for the template | It is in the repository and in Confluence | Met: `specs/_template.md` in `dev` (PR #5) and Confluence 10.4 |
| 2 | A Sprint 2 task | It moves to In progress | Its spec exists and is linked in Jira | In progress: rule published in 10.4, 10.5 and `specs/README.md`; retroactive specs for FTW-41, FTW-42, FTW-48 and FTW-50 in this branch; the links in Jira are added after the merge |
| 3 | A reviewer | Opens `specs/FTW-32.md` | Every section is filled with real evidence | Met: example from PR #5, updated in this branch with the CI evidence of PR #11 |

## 5. Test plan

| Level | What is tested | Tool | Where it runs |
| --- | --- | --- | --- |
| Manual | Every spec in `specs/` has the nine sections of the template | Review of the PR | GitHub PR to `dev` |
| Manual | Every PR fills the **SDD Spec** line | PR template | Every PR |
| Manual | No Sprint 2 task is In progress without a linked spec | Jira board filter | Daily stand-up |

No product test cases of 8.1 apply: the task has no user-facing behaviour.

## 6. Observability (ODD)

Not applicable: the task adds no runtime code. The signal is the PR review and the Jira board.

## 7. QA and production impact

- **Validation in QA:** after the merge to `test`, the `specs/` folder is in the QA branch; there
  is nothing to deploy.
- **Promotion to production:** with the weekly `test` → `main` PR approved by Thursday 18:00
  (Confluence 6.1).
- **Configuration per environment:** none.
- **Rollback:** revert the merge commit of the PR in `dev`.

## 8. Risks and open points

- **Meaning of SDD and ODD:** still to confirm with the professor (Confluence 9. Decisions).
- **Rule not followed:** four Sprint 2 tasks were merged without a spec. Reviewers check the
  **SDD Spec** line before approving a PR.

## 9. Links

- Jira: [FTW-36](https://brunosapedro123.atlassian.net/browse/FTW-36); blocks FTW-69
- Confluence: 10.4 Spec-Driven Development (SDD); 10.5 Documentation and backlog audit
  (Definition of Ready)
- Pull requests: #5 (`feature/FTW-36-sdd-template` → `dev`); this update
  (`feature/FTW-36-sdd-sprint2-specs` → `dev`)
