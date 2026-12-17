import { describe, expect, it, vi } from "vitest";
import { cmsConfigFromEnv, createCmsClient, CmsError } from "../src/lib/cms";

const ok = (data: unknown) => Response.json({ data });

describe("cmsConfigFromEnv", () => {
  it("uses safe defaults", () => {
    expect(cmsConfigFromEnv({})).toMatchObject({ baseUrl: "http://localhost:1337", cacheSeconds: 60, token: undefined });
  });

  it("reads CMS_URL, CMS_API_TOKEN and CMS_CACHE_SECONDS", () => {
    const c = cmsConfigFromEnv({ CMS_URL: "http://cms:1337/", CMS_API_TOKEN: "t", CMS_CACHE_SECONDS: "0" });
    expect(c).toMatchObject({ baseUrl: "http://cms:1337", token: "t", cacheSeconds: 0 });
  });

  it("ignores a wrong cache value", () => {
    expect(cmsConfigFromEnv({ CMS_CACHE_SECONDS: "abc" }).cacheSeconds).toBe(60);
  });
});

describe("createCmsClient", () => {
  it("returns the data field and sends the token", async () => {
    const fetchImpl = vi.fn(async () => ok({ title: "Hi" }));
    const cms = createCmsClient({ baseUrl: "http://cms", token: "abc", cacheSeconds: 60 }, fetchImpl);

    await expect(cms.get("/api/hero")).resolves.toEqual({ title: "Hi" });
    const [url, init] = fetchImpl.mock.calls[0] as unknown as [string, RequestInit];
    expect(url).toBe("http://cms/api/hero");
    expect((init.headers as Record<string, string>).Authorization).toBe("Bearer abc");
  });

  it("caches answers for cacheSeconds, then reads the CMS again", async () => {
    let now = 0;
    let n = 0;
    const fetchImpl = vi.fn(async () => ok({ n: ++n }));
    const cms = createCmsClient({ baseUrl: "http://cms", cacheSeconds: 60 }, fetchImpl, () => now);

    expect(await cms.get("/api/hero")).toEqual({ n: 1 });
    now = 59_000;
    expect(await cms.get("/api/hero")).toEqual({ n: 1 });
    now = 60_000;
    expect(await cms.get("/api/hero")).toEqual({ n: 2 }); // editor change visible without a deploy
    expect(fetchImpl).toHaveBeenCalledTimes(2);
  });

  it("does not cache when cacheSeconds is 0", async () => {
    const fetchImpl = vi.fn(async () => ok({}));
    const cms = createCmsClient({ baseUrl: "http://cms", cacheSeconds: 0 }, fetchImpl);
    await cms.get("/api/hero");
    await cms.get("/api/hero");
    expect(fetchImpl).toHaveBeenCalledTimes(2);
  });

  it("keeps the old answer when the CMS fails later (stale on error) and avoids retrying every visit", async () => {
    let now = 0;
    const fetchImpl = vi
      .fn<(url: string) => Promise<Response>>()
      .mockResolvedValueOnce(ok({ title: "old" }))
      .mockResolvedValueOnce(new Response("down", { status: 503 }));
    const cms = createCmsClient({ baseUrl: "http://cms", cacheSeconds: 10 }, fetchImpl, () => now);

    await cms.get("/api/hero");
    now = 15_000;
    await expect(cms.get("/api/hero")).resolves.toEqual({ title: "old" });
    now = 20_000;
    await expect(cms.get("/api/hero")).resolves.toEqual({ title: "old" });
    expect(fetchImpl).toHaveBeenCalledTimes(2);
  });

  it("evicts expired entries from the cache map", async () => {
    let now = 0;
    const fetchImpl = vi.fn(async () => ok({ ok: true }));
    const cms = createCmsClient({ baseUrl: "http://cms", cacheSeconds: 10 }, fetchImpl, () => now);

    await cms.get("/api/a");
    expect(cms.size()).toBe(1);
    now = 10_000;
    await cms.get("/api/b");
    expect(cms.size()).toBe(1);
  });

  it("throws CmsError when the CMS fails and nothing is cached", async () => {
    const down = createCmsClient({ baseUrl: "http://cms", cacheSeconds: 60 }, async () => new Response("", { status: 500 }));
    await expect(down.get("/api/hero")).rejects.toBeInstanceOf(CmsError);

    const offline = createCmsClient({ baseUrl: "http://cms", cacheSeconds: 60 }, async () => {
      throw new TypeError("fetch failed");
    });
    await expect(offline.get("/api/hero")).rejects.toThrow(/not reachable/);
  });
});
