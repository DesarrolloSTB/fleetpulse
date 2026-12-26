import { afterEach, describe, expect, it, vi } from "vitest";
import { setApiBaseUrl } from "./apiClient";
import { fetchAlerts, fetchAlertsBetween } from "./alertService";

describe("fetchAlerts", () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it("requests only open alerts when active is true", async () => {
    setApiBaseUrl("http://localhost:8081/api");
    const fetchMock = vi.fn().mockResolvedValue(new Response("[]"));
    vi.stubGlobal("fetch", fetchMock);

    await fetchAlerts("token", true);

    expect(fetchMock).toHaveBeenCalledWith("http://localhost:8081/api/v1/alerts?active=true", {
      headers: { Accept: "application/json", Authorization: "Bearer token" },
      signal: expect.any(AbortSignal),
    });
  });

  it("requests all alerts without an active filter", async () => {
    setApiBaseUrl("http://localhost:8081/api");
    const fetchMock = vi.fn().mockResolvedValue(new Response("[]"));
    vi.stubGlobal("fetch", fetchMock);

    await fetchAlerts("token");

    expect(fetchMock.mock.calls[0]?.[0]).toBe("http://localhost:8081/api/v1/alerts");
  });

  it("requests the alerts of a range of days", async () => {
    setApiBaseUrl("http://localhost:8081/api");
    const fetchMock = vi.fn().mockResolvedValue(new Response("[]"));
    vi.stubGlobal("fetch", fetchMock);

    await fetchAlertsBetween("token", "2026-12-01", "2026-12-25");

    expect(fetchMock.mock.calls[0]?.[0]).toBe("http://localhost:8081/api/v1/alerts?from=2026-12-01&to=2026-12-25");
  });
});
