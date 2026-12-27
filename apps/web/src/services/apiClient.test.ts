import { describe, expect, it } from "vitest";
import { getApiBaseUrl, liveUrl, publicUrl, setApiBaseUrl } from "./apiClient";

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
