// Runtime configuration (FTW-46 reads it, FTW-47 serves it).
//
// Before the first render the app fetches `${BASE_URL}config.json` (`/app/config.json`).
// The file is optional. Each field is resolved in this order:
//   1. a non-empty value in config.json (URLs must be absolute)
//   2. the matching VITE_* variable
//   3. a same-origin default

export interface FleetConfig {
  apiBaseUrl: string;
  /** Empty: the API client gets it from apiBaseUrl. FTW-210. */
  wsBaseUrl: string;
  keycloakUrl: string;
  keycloakRealm: string;
  keycloakClientId: string;
  /** Empty: Sentry is off (local, tests, or an environment without a project). FTW-63. */
  sentryDsn: string;
  sentryEnvironment: string;
}

export type ConfigSource = Partial<Record<keyof FleetConfig, unknown>>;

const URL_FIELDS: ReadonlyArray<keyof FleetConfig> = ["apiBaseUrl", "wsBaseUrl", "keycloakUrl", "sentryDsn"];

function isAbsoluteUrl(value: string): boolean {
  try {
    new URL(value);
    return true;
  } catch {
    return false;
  }
}

function pick(field: keyof FleetConfig, ...candidates: unknown[]): string | undefined {
  for (const candidate of candidates) {
    if (typeof candidate !== "string" || candidate.trim() === "") continue;
    const value = candidate.trim();
    if (URL_FIELDS.includes(field) && !isAbsoluteUrl(value)) {
      console.warn(`[config] ignoring ${field}: "${value}" is not an absolute URL`);
      continue;
    }
    return value;
  }
  return undefined;
}

const withoutTrailingSlash = (value: string) => value.replace(/\/+$/, "");

/** Pure resolution, easy to test: file value, then env value, then default. */
export function resolveConfig(file: ConfigSource, env: ConfigSource, origin: string): FleetConfig {
  return {
    apiBaseUrl: withoutTrailingSlash(pick("apiBaseUrl", file.apiBaseUrl, env.apiBaseUrl) ?? `${origin}/api`),
    wsBaseUrl: withoutTrailingSlash(pick("wsBaseUrl", file.wsBaseUrl, env.wsBaseUrl) ?? ""),
    keycloakUrl: withoutTrailingSlash(pick("keycloakUrl", file.keycloakUrl, env.keycloakUrl) ?? `${origin}/auth`),
    keycloakRealm: pick("keycloakRealm", file.keycloakRealm, env.keycloakRealm) ?? "fleetpulse",
    keycloakClientId: pick("keycloakClientId", file.keycloakClientId, env.keycloakClientId) ?? "fleetpulse-web",
    sentryDsn: pick("sentryDsn", file.sentryDsn, env.sentryDsn) ?? "",
    sentryEnvironment: pick("sentryEnvironment", file.sentryEnvironment, env.sentryEnvironment) ?? "local",
  };
}

function envSource(): ConfigSource {
  return {
    apiBaseUrl: import.meta.env.VITE_API_BASE_URL,
    wsBaseUrl: import.meta.env.VITE_WS_BASE_URL,
    keycloakUrl: import.meta.env.VITE_KEYCLOAK_URL,
    keycloakRealm: import.meta.env.VITE_KEYCLOAK_REALM,
    keycloakClientId: import.meta.env.VITE_KEYCLOAK_CLIENT_ID,
    sentryDsn: import.meta.env.VITE_SENTRY_DSN,
    sentryEnvironment: import.meta.env.VITE_SENTRY_ENVIRONMENT,
  };
}

async function fetchConfigFile(): Promise<ConfigSource> {
  try {
    const response = await fetch(`${import.meta.env.BASE_URL}config.json`, { cache: "no-store" });
    if (!response.ok) return {};
    const json: unknown = await response.json();
    return json !== null && typeof json === "object" && !Array.isArray(json) ? (json as ConfigSource) : {};
  } catch (error) {
    // In local dev there is no config.json (Vite answers index.html), so VITE_* is used.
    console.warn("[config] config.json not loaded, using VITE_* values or defaults", error);
    return {};
  }
}

export async function loadConfig(): Promise<FleetConfig> {
  return resolveConfig(await fetchConfigFile(), envSource(), window.location.origin);
}
