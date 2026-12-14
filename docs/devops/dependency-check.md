# Local Security Scans (Dependency-Check & pnpm audit)

OWASP Dependency-Check runs in CI only after merge (`push` to `dev` and `test`), on schedule, and on manual dispatch ([`.github/workflows/security.yml`](../../.github/workflows/security.yml)). On pull requests, only `pnpm audit` runs automatically; developers run Dependency-Check locally before opening a PR.

## 1. Request an NVD API key (one-time)

Without an API key, the NVD API throttles requests and the download can take 20+ minutes or fail with HTTP 503.

1. Request a free key at https://nvd.nist.gov/developers/request-an-api-key (sent by email in seconds).
2. Store it outside the repository. Note that `NVD_API_KEY` in GitHub Secrets cannot be read back once saved; each developer uses their own local key.

## 2. Configure Gradle user home

Create or edit `%USERPROFILE%\.gradle\gradle.properties` (Windows) or `~/.gradle/gradle.properties` (Linux/macOS):

```properties
nvdApiKey=<key>
org.gradle.jvmargs=-Xmx4g -XX:MaxMetaspaceSize=512m
```

- `nvdApiKey` is read by `apps/backend/build.gradle.kts` as a fallback after the `NVD_API_KEY` environment variable (CI uses `NVD_API_KEY`).
- `org.gradle.jvmargs` is optional; setting it here avoids passing `-Dorg.gradle.jvmargs=-Xmx4g` on every command. The NVD updater loads 2000-CVE pages in memory and can hit `OutOfMemoryError` with Gradle's default 512 MiB heap.

**Security rules:**
- **Never** pass `-PnvdApiKey=...` on the command line (it lands in shell history and `--scan`).
- **Never** put `nvdApiKey` in the repository's `gradle.properties`.
- **Never** share `--info` or `--debug` logs of `dependencyCheckAnalyze` (they can echo request settings).

## 3. Run the scans

From `apps/backend` (PowerShell):

```powershell
# All backend services (omit -Dorg.gradle.jvmargs if set in gradle.properties)
.\gradlew dependencyCheckAnalyze --no-daemon "-Dorg.gradle.jvmargs=-Xmx4g"

# Quick check for a single service
.\gradlew :services:core-api:dependencyCheckAnalyze --no-daemon
```

From the repository root (PowerShell):

```powershell
# Frontend dependencies
pnpm audit --audit-level=high
```

- The first `dependencyCheckAnalyze` run takes **5–10 minutes** to download the NVD database into `apps/backend/build/dependency-check-data/`.
- Subsequent runs take **1–2 minutes**, and `nvd.validForHours = 24` skips the NVD download when the local data is less than 24 hours old.
- `.\gradlew clean` does **not** delete `apps/backend/build/dependency-check-data/` (the root project applies no `base` plugin), so your local NVD cache survives cleans.

## 4. Reports and suppressions

- HTML and SARIF reports are written to `apps/backend/services/<service>/build/reports/dependency-check/`.
- `failBuildOnCVSS = 9.0f` in `apps/backend/build.gradle.kts`: only critical advisories (CVSS >= 9) fail the task.
- Documented false positives go in `apps/backend/gradle/dependency-check-suppressions.xml`.
