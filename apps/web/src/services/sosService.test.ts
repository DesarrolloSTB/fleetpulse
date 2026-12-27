import { afterEach, describe, expect, it, vi } from "vitest";
import { setApiBaseUrl } from "./apiClient";
import { attendSos, registerPhone, sendSos } from "./sosService";

describe("sosService", () => {
  afterEach(() => vi.unstubAllGlobals());

  const answer = () => {
    setApiBaseUrl("https://example.com/api");
    const fetchMock = vi.fn().mockResolvedValue(new Response('{"id":"a1"}', { status: 201 }));
    vi.stubGlobal("fetch", fetchMock);
    return fetchMock;
  };

  it("sends the SOS of a vehicle with its clientId, and gives up when the network does not answer", async () => {
    const fetchMock = answer();
    await sendSos("t", "v1", { clientId: "c1", sentAt: "2026-12-26T10:00:00.000Z" });
    const [url, init] = fetchMock.mock.calls[0] as [string, RequestInit];
    expect(url).toBe("https://example.com/api/v1/vehicles/v1/sos");
    expect(init.method).toBe("POST");
    expect(JSON.parse(init.body as string)).toEqual({ clientId: "c1", sentAt: "2026-12-26T10:00:00.000Z" });
    // Without it, a phone with bad signal would wait for ever and never try again.
    expect(init.signal).toBeInstanceOf(AbortSignal);
  });

  it("attends an SOS with the note", async () => {
    const fetchMock = answer();
    await attendSos("t", "a1", "The driver is fine");
    const [url, init] = fetchMock.mock.calls[0] as [string, RequestInit];
    expect(url).toBe("https://example.com/api/v1/sos/a1/attend");
    expect(JSON.parse(init.body as string)).toEqual({ note: "The driver is fine" });
  });

  it("gives the phone of the user to the server", async () => {
    const fetchMock = answer();
    fetchMock.mockResolvedValue(new Response(null, { status: 204 }));
    await registerPhone("t", "the-phone");
    const [url, init] = fetchMock.mock.calls[0] as [string, RequestInit];
    expect(url).toBe("https://example.com/api/v1/me/phones/the-phone");
    expect(init.method).toBe("PUT");
  });
});
