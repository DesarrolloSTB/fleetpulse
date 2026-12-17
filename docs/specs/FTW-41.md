# FTW-41: Prepare the Keycloak realm for production and add the Tauri client

Retroactive spec (SDD template, `specs/_template.md`), required by FTW-36. The task was merged
before its spec existed, so this file is written from the merged code and records what is
still open. Nothing here was invented: a point without evidence in the repository is marked
**To confirm**.

| Field | Value |
| --- | --- |
| Jira | [FTW-41](https://brunosapedro123.atlassian.net/browse/FTW-41) |
| Owner | Bruno Sampedro (DevOps/SRE) |
| Sprint | Sprint 2 – Platform Foundation |
| Spec status | Implemented (retroactive) |
| Course requirement | #3 and #5 (Jira labels `req-03`, `req-05`; Confluence 1.3 Scope and technology checklist) |
| Product requirement | None directly; supports the login of every user story in Confluence 2.1 |
| Branch | `feature/FTW-41-keycloak-prod` (merged into `dev` with PR #9) |

## 1. Context

The prototype realm had development secrets, the default `admin123` password, only the
`fleetpulse-web` and `fleetpulse-backend` clients and the roles `ADMIN` and `DRIVER`. The final
design (Confluence 7.1 Keycloak, roles and permission matrix, FTW-8) uses `ACCOUNT_ADMIN`,
`VEHICLE_OWNER` and `DRIVER`, and the desktop and Android apps are built with Tauri (ADR-001,
ADR-023). Depends on FTW-8 and FTW-40; FTW-89 depends on it.

## 2. Requirement

- **Course requirement:** #3 and #5 (see Confluence 1.3): identity with Keycloak, safe for QA
  and production.
- **Product requirement:** none directly.
- **In scope:** realm export without users or secrets, the three roles, the public client for
  the Tauri app, HTTPS redirect URIs per environment, password and token rules, and the secret
  rotation guide.
- **Out of scope:** creating the AWS environments (FTW-40, FTW-48), the Resource Server and
  CORS in the backend (FTW-56), the Tauri app itself (FTW-89).

## 3. Contract

Infrastructure and configuration contract:

| Area | Contract |
| --- | --- |
| Realm file | `infra/keycloak/realm-fleetpulse.json`, realm `fleetpulse`, no `users` block |
| Roles | `ACCOUNT_ADMIN`, `VEHICLE_OWNER`, `DRIVER`; driver attribute `can_stop_engine_directly` mapped into the tokens |
| Clients | `fleetpulse-web` (public, PKCE `S256`), `fleetpulse-app` (public, PKCE `S256`, `tauri://localhost`, `http://localhost:1420/callback`, `fleetpulse://auth/callback`), `fleetpulse-backend` (confidential, secret from `${env.KEYCLOAK_BACKEND_SECRET}`) |
| Redirect URIs | `https://qa.${FLEETPULSE_DOMAIN}/callback` and `https://${FLEETPULSE_DOMAIN}/callback` |
| Security rules | Password policy (8 characters, upper, lower, digit, not username, history 3); brute force (5 failures, progressive lockout up to 15 min); access token 300 s; refresh token rotation |
| Compose | Local: `start-dev --import-realm`; QA and production (`infra/compose.qa.yaml`, `infra/compose.prod.yaml`): `start --import-realm --health-enabled=true` |
| Variables | `KEYCLOAK_ADMIN`, `KEYCLOAK_ADMIN_PASSWORD`, `KEYCLOAK_BACKEND_SECRET`, `KEYCLOAK_PUBLIC_URL`, `FLEETPULSE_DOMAIN` in `.env.example` (placeholders only) |
| Operations | `docs/devops/keycloak.md`: rotation of secrets and clean realm export (`--users skip`) |

## 4. Acceptance criteria

The checklist of the Jira task, written as Given / When / Then. Checked on 2026-12-01 against
`dev` at `f1f4bf2`.

| # | Given | When | Then | Status |
| --- | --- | --- | --- | --- |
| 1 | The repository | A reviewer looks for development secrets | `ADMIN_PASSWORD`, `KEYCLOAK_ADMIN_PASSWORD` and `KEYCLOAK_BACKEND_SECRET` have no real value | Partly met: the new block of `.env.example` uses `change-me`, but an older `# Keycloak 26` block lower in the same file still has `admin_dev_password` and `fleetpulse_dev_backend_secret`, and a later definition normally overrides the earlier one (section 8) |
| 2 | The realm export | A reviewer searches for `admin123` | It does not exist | Met: no `users` block in the realm; `admin123` appears only in `docs/devops/keycloak.md` as "not used" |
| 3 | The Tauri desktop or Android app | It starts the login | Keycloak accepts the public client with PKCE | Met in configuration (`fleetpulse-app`); the login from a real Tauri build is FTW-89 |
| 4 | QA and production | A user logs in | The redirect goes to the HTTPS domain of that environment | Met in configuration (redirect URIs with `${FLEETPULSE_DOMAIN}`) |
| 5 | A change made in the Keycloak console | The realm is exported | `infra/keycloak/realm-fleetpulse.json` is updated without users or secrets | Met: file and export command in `docs/devops/keycloak.md`. The Jira text says `keycloak/realm-fleetpulse.json`; the monorepo path is `infra/keycloak/` |
| 6 | Production with the new secrets (Definition of done) | A user logs in | The login works | **To confirm:** there is no production environment yet (FTW-40, FTW-48 not applied), so this cannot be checked from the repository |

## 5. Test plan

| Level | What is tested | Tool | Where it runs |
| --- | --- | --- | --- |
| Configuration | The realm file is valid JSON and imports | `kc.sh import` at container start (`--import-realm`) | Local (`infra/compose.yaml`), QA |
| Manual | Login with each role, lockout after 5 wrong passwords, expired token rejected | Keycloak console and the fleet app | QA environment |
| Manual | Tauri client login with PKCE | Tauri build (FTW-89) | Desktop and Android |

No automated test was added by this task. Test cases of Confluence 8.1 that depend on it: the
login and role checks of US-01 to US-03. **To confirm** the exact TC-USxx-yy IDs with the QA
plan.

## 6. Observability (ODD)

Keycloak login events (successful and failed logins, lockouts) are the signal; Confluence 7.2
(A07, A09) expects them in the logs. Not configured by this task: **To confirm** in FTW-63
(Sentry) or FTW-98.

## 7. QA and production impact

- **Validation in QA:** after the merge to `test`, the `keycloak` service of
  `infra/compose.qa.yaml` starts with `start --import-realm`; check the OIDC discovery URL
  (`/realms/fleetpulse/.well-known/openid-configuration`), log in with each role and confirm the
  lockout after 5 wrong passwords.
- **Promotion to production:** in the weekly `test` → `main` PR approved by Thursday 18:00
  (Confluence 6.1), after the QA checks pass.
- **Configuration per environment:** real `KEYCLOAK_ADMIN_PASSWORD` and
  `KEYCLOAK_BACKEND_SECRET` in AWS Secrets Manager or the host `.env` (mode 600), never in Git;
  `FLEETPULSE_DOMAIN` per environment.
- **Rollback:** revert the merge commit of PR #9 in `dev` and re-import the previous realm file.

## 8. Risks and open points

- **Duplicated Keycloak block in `.env.example`:** two `# Keycloak 26` blocks define
  `KEYCLOAK_ADMIN_PASSWORD` and `KEYCLOAK_BACKEND_SECRET`; the later one keeps development
  values. Proposal: delete the older block so only `change-me` placeholders remain. Owner: Bruno.
- **Login in production not verified:** depends on FTW-40 and FTW-48 being applied.
- **No automated test of the realm:** a CI step that imports the realm in a Keycloak container
  would catch a broken export.

## 9. Links

- Jira: [FTW-41](https://brunosapedro123.atlassian.net/browse/FTW-41); depends on FTW-8,
  FTW-40; blocks FTW-89
- Confluence: 7.1 Keycloak, roles and permission matrix; 7.2 OWASP Top 10 (A01, A07); 6.2 AWS
  cloud infrastructure
- Commits: `9715706` realm, Tauri client and rotation docs; `0aa9052` FTW-8 realm docs
- Pull request: #9 (`feature/FTW-41-keycloak-prod` → `dev`)
