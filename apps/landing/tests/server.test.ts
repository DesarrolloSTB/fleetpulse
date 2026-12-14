import { afterEach, describe, expect, it, vi } from "vitest";
import { runtimeEnv } from "../src/lib/env";
import { ICONS, iconSvg } from "../src/lib/icons";
import { getCms } from "../src/lib/server";
import { GET } from "../src/pages/healthz";

afterEach(() => vi.unstubAllEnvs());

describe("runtimeEnv", () => {
  it("reads the real environment of the process", () => {
    vi.stubEnv("CMS_URL", "http://cms:1337");
    expect(runtimeEnv().CMS_URL).toBe("http://cms:1337");
  });
});

describe("iconSvg", () => {
  it("returns the icon by name and falls back to the circle", () => {
    expect(iconSvg("map")).toBe(ICONS.map);
    expect(iconSvg("unknown")).toBe(ICONS.circle);
    expect(iconSvg(null)).toBe(ICONS.circle);
  });
});

describe("getCms", () => {
  it("shares one CMS client per server process", () => {
    expect(getCms()).toBe(getCms());
  });
});

describe("GET /healthz", () => {
  it("answers UP without calling the CMS and is never cached", async () => {
    const response = await GET({} as Parameters<typeof GET>[0]);
    expect(response.status).toBe(200);
    expect(response.headers.get("Cache-Control")).toBe("no-store");
    expect(await response.json()).toEqual({ status: "UP" });
  });
});
