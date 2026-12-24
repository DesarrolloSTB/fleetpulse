import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { setApiBaseUrl } from "./apiClient";
import { arriveTrip, fetchTripShareLink, fetchTrips, startTrip } from "./tripService";

const auth = { Accept: "application/json", Authorization: "Bearer t" };
const trip = { id: "t1", vehicleId: "v1", status: "PLANNED" };

function mockFetch(body: unknown) {
  const fetchMock = vi.fn().mockResolvedValue(new Response(JSON.stringify(body), { status: 200 }));
  vi.stubGlobal("fetch", fetchMock);
  return fetchMock;
}

describe("tripService", () => {
  beforeEach(() => setApiBaseUrl("http://localhost:8000/api"));
  afterEach(() => {
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
  });

  it("lists the trips of the account", async () => {
    const fetchMock = mockFetch([trip]);
    await expect(fetchTrips("t")).resolves.toEqual([trip]);
    expect(fetchMock).toHaveBeenCalledWith("http://localhost:8000/api/v1/trips", { headers: auth, signal: expect.any(AbortSignal) });
  });

  it("starts a planned trip with PUT and no body", async () => {
    const fetchMock = mockFetch(trip);
    await startTrip("t", "t1");
    expect(fetchMock).toHaveBeenCalledWith("http://localhost:8000/api/v1/trips/t1/start", { method: "PUT", headers: auth });
  });

  it("reports arrival with PUT and no body", async () => {
    const fetchMock = mockFetch(trip);
    await arriveTrip("t", "t1");
    expect(fetchMock).toHaveBeenCalledWith("http://localhost:8000/api/v1/trips/t1/arrive", { method: "PUT", headers: auth });
  });

  it("gives the customer link with its full address", async () => {
    mockFetch({ id: "l1", url: "/track/tok" });
    await expect(fetchTripShareLink("t", "t1")).resolves.toMatchObject({ url: "http://localhost:8000/track/tok" });
  });
});
