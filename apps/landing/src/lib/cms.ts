// Small read-only client for the Strapi 5 REST API (CMS of FTW-58).
//
// - Reads are public (the Strapi public role can only `find`/`findOne`), so the token is optional.
// - Answers are kept in memory for `cacheSeconds`, so the CMS is not called on every visit
//   but an editor's change is visible after at most that time, without a new deploy.
// - If the CMS fails and an older answer is in memory, the older answer is used (stale on error).

import { runtimeEnv } from "./env";

export type CmsConfig = {
  baseUrl: string;
  token?: string;
  cacheSeconds: number;
  timeoutMs?: number;
};

export type FetchLike = (input: string, init?: RequestInit) => Promise<Response>;

type CacheEntry = { value: unknown; storedAt: number };

export class CmsError extends Error {
  constructor(
    message: string,
    readonly path: string,
  ) {
    super(message);
    this.name = "CmsError";
  }
}

/** Reads the CMS settings from the environment at runtime (not at build time). */
export function cmsConfigFromEnv(env: Record<string, string | undefined> = runtimeEnv()): CmsConfig {
  const seconds = Number(env.CMS_CACHE_SECONDS ?? "60");
  return {
    baseUrl: (env.CMS_URL || "http://localhost:1337").replace(/\/+$/, ""),
    token: env.CMS_API_TOKEN || undefined,
    cacheSeconds: Number.isFinite(seconds) && seconds >= 0 ? seconds : 60,
    timeoutMs: 5000,
  };
}

export function createCmsClient(config: CmsConfig, fetchImpl: FetchLike = fetch, now: () => number = Date.now) {
  const cache = new Map<string, CacheEntry>();

  async function fetchJson(path: string): Promise<unknown> {
    const headers: Record<string, string> = { Accept: "application/json" };
    if (config.token) headers.Authorization = `Bearer ${config.token}`;

    let res: Response;
    try {
      res = await fetchImpl(`${config.baseUrl}${path}`, {
        headers,
        signal: AbortSignal.timeout(config.timeoutMs ?? 5000),
      });
    } catch (err) {
      throw new CmsError(`CMS not reachable: ${(err as Error).message}`, path);
    }
    if (!res.ok) throw new CmsError(`CMS answered ${res.status}`, path);
    const body = (await res.json()) as { data?: unknown };
    return body.data ?? null;
  }

  /** GET a Strapi path (for example `/api/hero?populate=*`) and return its `data`. */
  async function get<T>(path: string): Promise<T> {
    const hit = cache.get(path);
    const ttlMs = config.cacheSeconds * 1000;
    const t = now();
    if (hit && t - hit.storedAt < ttlMs) return hit.value as T;

    for (const [key, entry] of cache) {
      if (t - entry.storedAt >= ttlMs) cache.delete(key);
    }

    try {
      const value = await fetchJson(path);
      if (config.cacheSeconds > 0) cache.set(path, { value, storedAt: now() });
      return value as T;
    } catch (err) {
      if (hit) {
        if (config.cacheSeconds > 0) cache.set(path, { value: hit.value, storedAt: now() });
        return hit.value as T; // stale on error
      }
      throw err;
    }
  }

  return { get, clear: () => cache.clear(), size: () => cache.size };
}

export type CmsClient = ReturnType<typeof createCmsClient>;
