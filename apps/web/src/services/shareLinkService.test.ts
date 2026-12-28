import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import type { ShareLink } from "../model/vehicle";
import { setApiBaseUrl } from "./apiClient";
import { createShareLink, fetchShareLinks, revokeShareLink } from "./shareLinkService";

const link: ShareLink = {
  id: "l1",
  token: "tok",
  kind: "VEHICLE",
  url: "/track/tok",
  expiresAt: "2026-12-18T10:00:00Z",
  revoked: false,
  customerId: null,
  arrivalPlace: null,
  createdByName: "Admin A",
  mine: true,
};

function mockFetch(status: number, body: unknown) {
  const fetchMock = vi.fn().mockResolvedValue(
    status === 204 ? new Response(null, { status }) : new Response(JSON.stringify(body), { status, headers: { "Content-Type": "application/json" } }),
  );
  vi.stubGlobal("fetch", fetchMock);
  return fetchMock;
}

const shown = { ...link, url: "http://localhost:8081/track/tok" };

describe("shareLinkService", () => {
  beforeEach(() => {
    setApiBaseUrl("http://localhost:8081/api");
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
  });

  it("lists the active links of a vehicle with their full address", async () => {
    const fetchMock = mockFetch(200, [link]);

    await expect(fetchShareLinks("t", "v1")).resolves.toEqual([shown]);
    expect(fetchMock).toHaveBeenCalledWith("http://localhost:8081/api/v1/vehicles/v1/share-links", {
      headers: { Accept: "application/json", Authorization: "Bearer t" },
      signal: expect.any(AbortSignal),
    });
  });

  it("creates a link with the chosen expiry", async () => {
    const fetchMock = mockFetch(201, link);

    await expect(createShareLink("t", "v1", { expiresAt: "2026-12-18T10:00:00Z" })).resolves.toEqual(shown);
    expect(fetchMock).toHaveBeenCalledWith("http://localhost:8081/api/v1/vehicles/v1/share-links", {
      method: "POST",
      headers: { Accept: "application/json", Authorization: "Bearer t", "Content-Type": "application/json" },
      body: JSON.stringify({ expiresAt: "2026-12-18T10:00:00Z" }),
    });
  });

  it("revokes a link and resolves without a body on 204", async () => {
    const fetchMock = mockFetch(204, undefined);

    await expect(revokeShareLink("t", "v1", "l1")).resolves.toBeUndefined();
    expect(fetchMock).toHaveBeenCalledWith("http://localhost:8081/api/v1/vehicles/v1/share-links/l1", {
      method: "DELETE",
      headers: { Accept: "application/json", Authorization: "Bearer t" },
    });
  });
});