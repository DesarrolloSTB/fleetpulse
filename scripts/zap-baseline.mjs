import { spawnSync } from 'node:child_process';
import { existsSync, mkdirSync, readFileSync } from 'node:fs';
import { relative, resolve, sep } from 'node:path';

const rootDir = resolve(import.meta.dirname, '..');
const envFile = resolve(rootDir, '.env.zap');

function loadEnvFile(filePath) {
  if (!existsSync(filePath)) {
    return;
  }
  const content = readFileSync(filePath, 'utf8');
  for (const rawLine of content.split(/\r?\n/)) {
    const line = rawLine.trim();
    if (!line || line.startsWith('#')) {
      continue;
    }
    const eqIndex = line.indexOf('=');
    if (eqIndex === -1) {
      continue;
    }
    const key = line.slice(0, eqIndex).trim();
    let value = line.slice(eqIndex + 1).trim();
    if (
      (value.startsWith('"') && value.endsWith('"')) ||
      (value.startsWith("'") && value.endsWith("'"))
    ) {
      value = value.slice(1, -1);
    }
    if (!(key in process.env)) {
      process.env[key] = value;
    }
  }
}

async function resolveBearerToken() {
  if (process.env.ZAP_AUTH_BEARER_TOKEN) {
    return process.env.ZAP_AUTH_BEARER_TOKEN;
  }
  const tokenUrl = process.env.ZAP_KEYCLOAK_TOKEN_URL;
  const clientId = process.env.ZAP_KEYCLOAK_CLIENT_ID;
  const username = process.env.ZAP_KEYCLOAK_USERNAME;
  const password = process.env.ZAP_KEYCLOAK_PASSWORD;

  if (!tokenUrl || !clientId || !username || !password) {
    return null;
  }

  const body = new URLSearchParams({
    grant_type: 'password',
    client_id: clientId,
    username,
    password,
  });

  const response = await fetch(tokenUrl, {
    method: 'POST',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body,
  });

  if (!response.ok) {
    throw new Error(`Keycloak token request failed (${response.status} ${response.statusText})`);
  }

  const data = await response.json();
  if (!data.access_token) {
    throw new Error('Keycloak token response did not include access_token');
  }
  return data.access_token;
}

loadEnvFile(envFile);

const targetUrl = process.env.ZAP_TARGET_URL;
if (!targetUrl) {
  console.error(
    'ZAP_TARGET_URL is not set. Copy .env.zap.example to .env.zap and configure ZAP_TARGET_URL.',
  );
  process.exit(1);
}

const zapDir = resolve(rootDir, '.zap');
const reportsDir = resolve(zapDir, 'reports');
mkdirSync(reportsDir, { recursive: true });

const openapiFile = process.env.ZAP_OPENAPI_FILE;
let containerOpenapi;
if (openapiFile) {
  const target = new URL(targetUrl);
  const localHosts = ['localhost', '127.0.0.1', 'host.docker.internal'];
  if (!localHosts.includes(target.hostname)) {
    console.error(
      `ZAP API mode refuses non-local target ${target.hostname}; use localhost or host.docker.internal.`,
    );
    process.exit(1);
  }
  const openapiPath = resolve(rootDir, openapiFile);
  if (!existsSync(openapiPath)) {
    console.error(`ZAP_OPENAPI_FILE does not exist: ${openapiPath}`);
    process.exit(1);
  }
  const relativeOpenapi = relative(zapDir, openapiPath);
  if (relativeOpenapi.startsWith('..') || relativeOpenapi.startsWith(sep)) {
    console.error('ZAP_OPENAPI_FILE must be inside .zap/ so the ZAP container can read it.');
    process.exit(1);
  }
  containerOpenapi = `/zap/wrk/${relativeOpenapi.split(sep).join('/')}`;
}

const token = await resolveBearerToken();

const zapArgs = [
  openapiFile ? 'zap-api-scan.py' : 'zap-baseline.py',
  ...(openapiFile ? ['-t', containerOpenapi, '-f', 'openapi', '-O', targetUrl] : ['-t', targetUrl]),
  '-c',
  'rules.tsv',
  '-r',
  'reports/zap-report.html',
  '-J',
  'reports/zap-report.json',
];

const zapOptions = [];
if (token) {
  zapOptions.push(
    '-config replacer.full_list(0).description=auth',
    '-config replacer.full_list(0).enabled=true',
    '-config replacer.full_list(0).matchtype=REQ_HEADER',
    '-config replacer.full_list(0).matchstr=Authorization',
    '-config replacer.full_list(0).regex=false',
    `-config replacer.full_list(0).replacement=Bearer\\ ${token}`,
  );
}
// -T of zap-api-scan.py does not cap the active scan. Limit it so the 5-minute token stays valid.
if (openapiFile && process.env.ZAP_MAX_SCAN_MINUTES) {
  zapOptions.push(`-config scanner.maxScanDurationInMins=${process.env.ZAP_MAX_SCAN_MINUTES}`);
}
if (zapOptions.length > 0) {
  zapArgs.push('-z', zapOptions.join(' '));
}

if (process.env.ZAP_EXTRA_ARGS) {
  zapArgs.push(...process.env.ZAP_EXTRA_ARGS.split(/\s+/).filter(Boolean));
}

const dockerArgs = [
  'run',
  '--rm',
  // Docker on Linux (GitHub Actions) does not know this name by itself.
  '--add-host=host.docker.internal:host-gateway',
  '-v',
  `${zapDir}:/zap/wrk:rw`,
  'ghcr.io/zaproxy/zaproxy:stable',
  ...zapArgs,
];

console.log(
  `Running OWASP ZAP ${openapiFile ? 'API scan' : 'baseline'} against ${targetUrl}...`,
);
const result = spawnSync('docker', dockerArgs, { stdio: 'inherit' });
if (result.error) {
  console.error(`Failed to run docker: ${result.error.message}`);
  process.exit(1);
}
// 2 = only warnings, which stay in the report. 1 = a FAIL rule of rules.tsv. 3 = ZAP could not scan.
if (result.status !== 0 && result.status !== 2) {
  process.exit(result.status ?? 1);
}

const report = JSON.parse(readFileSync(resolve(reportsDir, 'zap-report.json'), 'utf8'));
const alerts = report.site.flatMap((site) => site.alerts ?? []);
const high = alerts.filter((alert) => alert.riskcode === '3');
console.log(`ZAP report: ${alerts.length} alerts, ${high.length} high.`);
for (const alert of high) {
  console.error(`HIGH ${alert.pluginid} ${alert.name}`);
}
process.exit(high.length > 0 ? 1 : 0);
