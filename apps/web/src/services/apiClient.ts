// Small fetch wrapper for the FleetPulse API (through the API gateway).
// The base URL ends in /api; callers pass paths like /v1/vehicles.

export class ApiError extends Error {
  constructor(
    readonly status: number,
    message = `API request failed with status ${status}`,
  ) {
    super(message);
    this.name = "ApiError";
  }
}

let baseUrl = "";

/** Called once at startup with the runtime config. */
export function setApiBaseUrl(url: string): void {
  baseUrl = url.replace(/\/+$/, "");
}

/** STOMP endpoint of FTW-60: same host as the API, with /ws instead of /api. */
export function liveUrl(): string {
  return baseUrl.replace(/^http/, "ws").replace(/\/api$/, "/ws");
}

export async function apiGet<T>(path: string, accessToken: string): Promise<T> {
  const url = `${baseUrl}${path}`;
  const response = await fetch(url, {
    headers: { Accept: "application/json", Authorization: `Bearer ${accessToken}` },
  });
  if (!response.ok) {
    // Never log the token.
    console.error(`[api] GET ${url} -> ${response.status}`);
    throw new ApiError(response.status);
  }
  return (await response.json()) as T;
}
