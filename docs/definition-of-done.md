# Definition of Done (DoD)

A pull request or story is considered **Done** when all of the following criteria are met:

1. **Peer Review:** Approved by at least 1 teammate.
2. **CI Green:** All automated build, lint, and test checks pass in CI.
3. **Jira Traceability:** Jira key (`FTW-xx`) is present in the branch name, PR title, and commit messages.
4. **Documentation Updated:** Relevant READMEs, OpenAPI contracts (`packages/api-contract/openapi.yaml`), SDD specs (`docs/specs/`), or Confluence pages are updated.
5. **No Secrets Committed:** No API keys, tokens, passwords, or `.env` files are included in the diff.
6. **Security Scans:** When dependencies change, Dependency-Check and `pnpm audit` were run locally with no CVSS >= 9 finding ([docs/devops/ci-cd.md](devops/ci-cd.md)).
