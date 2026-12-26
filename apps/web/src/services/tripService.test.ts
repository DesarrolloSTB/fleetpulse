import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { setApiBaseUrl } from "./apiClient";
import { arriveTrip, cancelTripRoute, changeTripRoutes, fetchTripShareLinks, fetchTrips, fetchTripsBetween, planTrip, startTrip } from "./tripService";

const auth = { Accept: "application/json", Authorization: "Bearer t" };
const trip = { id: "t1", vehicleId: "v1", status: "PLANNED" };

function mockFetch(body: unknown) {
  const fetchMock = vi.fn(async () => new Response(JSON.stringify(body), { status: 200 }));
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
    await arriveTrip("t", "t1", "leg1");
    expect(fetchMock).toHaveBeenCalledWith("http://localhost:8000/api/v1/trips/t1/arrive?tripRouteId=leg1", { method: "PUT", headers: auth });
  });

  it("plans ordered routes and replaces pending routes, including with an empty list", async () => {
    const fetchMock = mockFetch(trip);
    const input = { vehicleId: "v1", routes: [{ routeId: "r1", reverse: false }, { routeId: "r2", customerId: "c1", reverse: true }] };
    const headers = { ...auth, "Content-Type": "application/json" };
    await planTrip("t", input);
    expect(fetchMock).toHaveBeenCalledWith("http://localhost:8000/api/v1/trips", { method: "POST", headers, body: JSON.stringify(input) });
    await changeTripRoutes("t", "t1", []);
    expect(fetchMock).toHaveBeenCalledWith("http://localhost:8000/api/v1/trips/t1/routes", { method: "PUT", headers, body: '{"routes":[]}' });
  });

  it("cancels the current route", async () => {
    const fetchMock = mockFetch(trip);
    await cancelTripRoute("t", "t1", "leg1");
    expect(fetchMock).toHaveBeenCalledWith("http://localhost:8000/api/v1/trips/t1/cancel-route?tripRouteId=leg1", { method: "PUT", headers: auth });
  });

  it("gives the customer link with its full address", async () => {
    mockFetch([{ id: "l1", url: "/track/tok" }, { id: "l2", url: "/track/two" }]);
    await expect(fetchTripShareLinks("t", "t1")).resolves.toMatchObject([{ url: "http://localhost:8000/track/tok" }, { url: "http://localhost:8000/track/two" }]);
  });

  it("lists the trips of a range of days", async () => {
    const fetchMock = mockFetch([trip]);
    await expect(fetchTripsBetween("t", "2026-12-01", "2026-12-25")).resolves.toEqual([trip]);
    expect(fetchMock).toHaveBeenCalledWith("http://localhost:8000/api/v1/trips?from=2026-12-01&to=2026-12-25", expect.anything());
  });
});
