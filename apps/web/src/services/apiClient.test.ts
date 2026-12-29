import { afterEach, describe, expect, it, vi } from "vitest";
import { apiPost, getApiBaseUrl, liveUrl, publicUrl, setApiBaseUrl } from "./apiClient";

describe("setApiBaseUrl", () => {
  it("gets the WebSocket address from the API one when it is not set", () => {
    setApiBaseUrl("https://qa.example.com/api/");
    expect(liveUrl()).toBe("wss://qa.example.com/ws");
    expect(publicUrl("/track/tok")).toBe("https://qa.example.com/track/tok");
  });

  it("uses the WebSocket address when the API is on another host", () => {
    setApiBaseUrl("https://api.qa.example.com/api", "wss://qa.example.com/ws");
    expect(getApiBaseUrl()).toBe("https://api.qa.example.com/api");
    expect(liveUrl()).toBe("wss://qa.example.com/ws");
  });

  it("builds the customer links with the web host, not with the API one", () => {
    setApiBaseUrl("https://api.qa.example.com/api", "wss://qa.example.com/ws");
    expect(publicUrl("/track/tok")).toBe("https://qa.example.com/track/tok");
  });
});

describe("apiPost", () => {
  afterEach(() => vi.unstubAllGlobals());

  it("calls the assistant beside /api, on the host of the API (FTW-235)", async () => {
    const fetchMock = vi.fn(() => Promise.resolve(Response.json({})));
    vi.stubGlobal("fetch", fetchMock);
    setApiBaseUrl("https://api.qa.example.com/api", "wss://qa.example.com/ws");
    await apiPost("/assistant/ask", "t", { question: "Hi" });
    await apiPost("/v1/customers", "t", {});
    expect(fetchMock.mock.calls.map(([url]: unknown[]) => url)).toEqual([
      "https://api.qa.example.com/assistant/ask",
      "https://api.qa.example.com/api/v1/customers",
    ]);
  });
});
