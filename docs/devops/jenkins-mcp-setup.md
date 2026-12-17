# Jenkins Multibranch + MCP Setup Guide

Step-by-step guide to reproduce the local **Jenkins Multibranch** pipeline (`http://localhost:8080`) and the **Antigravity MCP** integration for this repository.

---

## 1. Prerequisites

- **Docker** installed and running (Jenkins runs the builds inside containers through the host Docker socket).
  - **Docker socket permissions:** the `jenkins` user inside the container must be able to use the host Docker socket (`/var/run/docker.sock`, typically `root:root` `660`). Run the container with `--group-add 0`, or run `docker exec -u root jk usermod -aG root jenkins` and `docker restart jk`.
- **Jenkins** running on `http://localhost:8080` with these plugins:
  - *Pipeline* and *Pipeline: Multibranch*
  - *Docker Pipeline*
  - *GitHub Branch Source*
  - *MCP Server* (to connect Antigravity through MCP)
- **Note on port `8080`:** the backend services (`api-gateway`, `gps-gateway`, `assistant`) also use port `8080` inside their containers. Unit tests and mocked Playwright do not clash, but if you start `infra/compose.yaml` on the same machine, do not publish port `8080` to the host while Jenkins uses it.

---

## 2. What the repository `Jenkinsfile` does

The [Jenkinsfile](../../Jenkinsfile) at the project root runs the CI checks for every branch that contains it:

1. **Docker agent:** uses `mcr.microsoft.com/playwright:v1.65.2-noble` with `args '-u root'`.
2. **Setup Toolchain:** installs `openjdk-21-jdk-headless` (if missing) and `pnpm@11.25.0` with `npm install -g pnpm@11.25.0` (`corepack` is not included in that image).
3. **Install Dependencies:** runs `pnpm install --frozen-lockfile` and `pnpm --filter @fleetpulse/e2e exec playwright install chromium`.
4. **Build, Lint, Typecheck & Test:** runs:
   ```bash
   pnpm turbo run build lint check-types test --env-mode=loose --concurrency=2
   ```
   - `--env-mode=loose` keeps the `PLAYWRIGHT_BROWSERS_PATH` of the Docker image inside Turborepo.
   - `--concurrency=2` avoids memory peaks in `esbuild` when `@fleetpulse/cms` builds together with the rest of the monorepo.
5. **SonarQube:** runs `npx -y @sonar/scan` with the `sonar_token` credential and the backend JaCoCo XML reports (`-Dsonar.qualitygate.wait=true`). If the `sonar_token` credential does not exist in Jenkins yet, the stage is skipped without failing the build.
6. **Post Actions:** archives the reports in `apps/e2e/playwright-report/**` and `apps/backend/**/build/reports/**`.

---

## 3. Jenkins credentials

In `http://localhost:8080/manage/credentials` (store *System* → *Global credentials*):

| ID | Type | Use |
| --- | --- | --- |
| `github-token` | *Username with password* (GitHub user + Personal Access Token) | Clone the repository and report the build status to GitHub |
| `sonar_token` | *Secret text* (SonarCloud or SonarQube token) | Authenticate `npx @sonar/scan` in the `SonarQube` stage |

> **Optional (local SonarQube):** if you use a local SonarQube server in Docker instead of SonarCloud (`https://sonarcloud.io`), add the global environment variable `SONAR_HOST_URL` (for example `http://host.docker.internal:9000`) in **Manage Jenkins → System → Global properties → Environment variables**.
> Also remember that the SonarCloud Free Plan only allows `push` analysis on the `main` branch (other branches get `403` and only Pull Requests are analyzed).

---

## 4. Create the Multibranch Pipeline in Jenkins

1. On `http://localhost:8080`, click **New Item** in the left menu *(not "New View")*.
2. Name: `fleetpulse-multibranch` → select **Multibranch Pipeline** → **OK**.
3. In **Branch Sources → Add source → GitHub**:
   - **Credentials:** select `github-token`.
   - **Repository HTTPS URL:** paste the full repository URL (for example `https://github.com/sampedro2002/fleetpulse.git`). *If it is empty, Jenkins shows `Repository URL must not be empty` on save.*
4. In **Build Configuration**:
   - **Mode:** `by Jenkinsfile`
   - **Script Path:** `Jenkinsfile`
5. In **Scan Multibranch Pipeline Triggers**:
   - Check **Periodically if not otherwise run** and choose `1 minute` or `5 minutes` (on `localhost:8080`, GitHub cannot send webhooks without a tunnel).
6. Click **Save**. Jenkins scans every branch that contains a `Jenkinsfile`.

---

## 5. Connect Antigravity to Jenkins through MCP

1. In Jenkins, open your user profile (top right) → **Security** → **Add new Token**, generate an API token and copy it.
2. In PowerShell, build the Base64 value of `YOUR_USER:YOUR_API_TOKEN`:
   ```powershell
   [Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes("YOUR_USER:YOUR_API_TOKEN"))
   ```
3. Add the `jenkins` server to `C:\Users\<YOUR_USER>\.gemini\config\mcp_config.json` with `mcp-remote` (needed to send the `Authorization` header):
   ```json
   {
     "mcpServers": {
       "jenkins": {
         "command": "npx",
         "args": [
           "-y",
           "mcp-remote",
           "http://localhost:8080/mcp-server/mcp",
           "--header",
           "Authorization: Basic ${AUTH_TOKEN}"
         ],
         "env": {
           "AUTH_TOKEN": "<PASTE_THE_BASE64_HERE>"
         }
       }
     }
   }
   ```
4. Open a **new session or conversation** in Antigravity so it loads the `jenkins` MCP tools.

---

## 6. Daily flow with several branches

1. Create your branch from `refactor`:
   ```powershell
   git checkout -b feature/FTW-xxx-my-change origin/refactor
   ```
2. Commit with Conventional Commits (`<type>(FTW-<n>): ...`) and push your branch with `git push -u origin feature/FTW-xxx-my-change`.
3. Jenkins finds the branch in `fleetpulse-multibranch` and runs the full pipeline in an isolated workspace.
4. Once Jenkins (and GitHub Actions) is green, open the Pull Request to `refactor`.
