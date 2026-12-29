// Small fetch wrapper for the FleetPulse API (through the API gateway).
// The base URL ends in /api; callers pass paths like /v1/vehicles. The assistant is beside it: /assistant/ask.

export class ApiError extends Error {
  constructor(
    readonly status: number,
    /** `code` and `details` of the API error body, for example IMEI_TAKEN or { maxVehicles: 25 }. */
    readonly code?: string,
    readonly details?: Record<string, unknown>,
  ) {
    super(`API request failed with status ${status}`);
    this.name = "ApiError";
  }
}

export const TIMEOUT_MILLIS = 10_000;

let baseUrl = "";
let wsUrl = "";

/** Called once at startup with the runtime config. Without a WebSocket address, it is the API one with /ws instead of /api. */
export function setApiBaseUrl(url: string, wsBaseUrl = ""): void {
  baseUrl = url.replace(/\/+$/, "");
  wsUrl = (wsBaseUrl || baseUrl.replace(/\/api$/, "/ws")).replace(/^http/, "ws");
}

export function getApiBaseUrl(): string {
  return baseUrl;
}

/** STOMP endpoint of FTW-60. */
export function liveUrl(): string {
  return wsUrl;
}

/** Full address of a customer page. The API answers only its path; the page is on the host of the WebSocket (FTW-210). */
export function publicUrl(path: string): string {
  return new URL(path, wsUrl.replace(/^ws/, "http")).href;
}

export function apiGet<T>(path: string, accessToken: string): Promise<T> {
  // On a phone network a read can stay without an answer forever: give up, so the screen offers "Try again" (FTW-230).
  return request<T>("GET", path, accessToken, undefined, TIMEOUT_MILLIS);
}

/** With a timeout only when the server accepts the same request twice. */
export function apiPost<T>(path: string, accessToken: string, body: unknown, timeout?: number): Promise<T> {
  return request<T>("POST", path, accessToken, body, timeout);
}

export function apiPut<T>(path: string, accessToken: string, body: unknown): Promise<T> {
  return request<T>("PUT", path, accessToken, body);
}

export function apiDelete<T>(path: string, accessToken: string): Promise<T> {
  return request<T>("DELETE", path, accessToken);
}

async function request<T>(method: string, path: string, accessToken: string, body?: unknown, timeout?: number): Promise<T> {
  const url = (path.startsWith("/assistant/") ? baseUrl.replace(/\/api$/, "") : baseUrl) + path;
  const headers: Record<string, string> = { Accept: "application/json" };
  // Public calls (sign-up) have no token.
  if (accessToken) headers.Authorization = `Bearer ${accessToken}`;
  const init: RequestInit = { headers };
  if (method !== "GET") init.method = method;
  if (timeout) init.signal = AbortSignal.timeout(timeout);
  if (body !== undefined) {
    headers["Content-Type"] = "application/json";
    init.body = JSON.stringify(body);
  }
  const response = await fetch(url, init);
  if (!response.ok) {
    // Never log the token.
    console.error(`[api] ${method} ${url} -> ${response.status}`);
    const error = (await response.json().catch(() => ({}))) as { code?: string; details?: Record<string, unknown> };
    throw new ApiError(response.status, error.code, error.details);
  }
  // 204 (delete) has no body to parse.
  if (response.status === 204) return undefined as T;
  return (await response.json()) as T;
}
