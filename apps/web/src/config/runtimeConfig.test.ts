import { afterEach, describe, expect, it, vi } from "vitest";
import { loadConfig, resolveConfig } from "./runtimeConfig";

const ORIGIN = "https://qa.fleetpulse.example.com";

describe("resolveConfig", () => {
  afterEach(() => vi.restoreAllMocks());

  it("uses same-origin defaults when nothing is set", () => {
    expect(resolveConfig({}, {}, ORIGIN)).toEqual({
      apiBaseUrl: `${ORIGIN}/api`,
      wsBaseUrl: "",
      keycloakUrl: `${ORIGIN}/auth`,
      keycloakRealm: "fleetpulse",
      keycloakClientId: "fleetpulse-web",
      sentryDsn: "",
      sentryEnvironment: "local",
    });
  });

  it("uses VITE_* values over the defaults", () => {
    const config = resolveConfig(
      {},
      { apiBaseUrl: "http://localhost:8081/api", keycloakUrl: "http://localhost:8080" },
      ORIGIN,
    );
    expect(config.apiBaseUrl).toBe("http://localhost:8081/api");
    expect(config.keycloakUrl).toBe("http://localhost:8080");
  });

  it("uses config.json values over VITE_* values", () => {
    const config = resolveConfig(
      { apiBaseUrl: "https://prod.example.com/api", keycloakRealm: "other" },
      { apiBaseUrl: "http://localhost:8081/api", keycloakRealm: "fleetpulse" },
      ORIGIN,
    );
    expect(config.apiBaseUrl).toBe("https://prod.example.com/api");
    expect(config.keycloakRealm).toBe("other");
  });

  it("reads the WebSocket address from config.json, then from VITE_*", () => {
    const env = { wsBaseUrl: "wss://env.example.com/ws/" };
    expect(resolveConfig({ wsBaseUrl: "wss://qa.example.com/ws" }, env, ORIGIN).wsBaseUrl).toBe("wss://qa.example.com/ws");
    expect(resolveConfig({ wsBaseUrl: "" }, env, ORIGIN).wsBaseUrl).toBe("wss://env.example.com/ws");
  });

  it("skips empty values, like an unset PUBLIC_* variable in the image", () => {
    const config = resolveConfig({ apiBaseUrl: "", keycloakUrl: "  " }, { apiBaseUrl: "http://localhost:8081/api" }, ORIGIN);
    expect(config.apiBaseUrl).toBe("http://localhost:8081/api");
    expect(config.keycloakUrl).toBe(`${ORIGIN}/auth`);
  });

  it("skips URLs that are not absolute and warns", () => {
    const warn = vi.spyOn(console, "warn").mockImplementation(() => undefined);
    const config = resolveConfig({ apiBaseUrl: "/api" }, {}, ORIGIN);
    expect(config.apiBaseUrl).toBe(`${ORIGIN}/api`);
    expect(warn).toHaveBeenCalledOnce();
  });

  it("removes a trailing slash from the URLs", () => {
    const config = resolveConfig({ apiBaseUrl: "https://x.example.com/api/" }, {}, ORIGIN);
    expect(config.apiBaseUrl).toBe("https://x.example.com/api");
  });
});

describe("loadConfig", () => {
  afterEach(() => {
    vi.restoreAllMocks();
    vi.unstubAllGlobals();
  });

  it("reads config.json over the defaults", async () => {
    const fetchMock = vi.fn().mockResolvedValue(Response.json({ keycloakRealm: "qa" }));
    vi.stubGlobal("fetch", fetchMock);
    const config = await loadConfig();
    expect(fetchMock).toHaveBeenCalledWith("/app/config.json", { cache: "no-store" });
    expect(config.keycloakRealm).toBe("qa");
  });

  it.each([
    ["the file is missing", () => Promise.resolve(new Response("", { status: 404 }))],
    ["the file is not an object", () => Promise.resolve(Response.json([1]))],
    ["the request fails", () => Promise.reject(new Error("offline"))],
  ])("uses the defaults when %s", async (_case, response) => {
    vi.spyOn(console, "warn").mockImplementation(() => undefined);
    vi.stubGlobal("fetch", vi.fn(response));
    expect((await loadConfig()).keycloakRealm).toBe("fleetpulse");
  });
});
