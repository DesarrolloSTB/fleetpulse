import { afterEach, describe, expect, it, vi } from "vitest";
import { ApiError, setApiBaseUrl } from "./apiClient";
import { createVehicle, fetchVehicles } from "./vehicleService";

function mockFetch(status: number, body: unknown) {
  const fetchMock = vi.fn().mockResolvedValue(
    new Response(JSON.stringify(body), { status, headers: { "Content-Type": "application/json" } }),
  );
  vi.stubGlobal("fetch", fetchMock);
  return fetchMock;
}

describe("fetchVehicles", () => {
  afterEach(() => {
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
  });

  it("calls GET /api/v1/vehicles with the bearer token", async () => {
    setApiBaseUrl("http://localhost:8081/api/");
    const fetchMock = mockFetch(200, []);

    await fetchVehicles("token-123");

    expect(fetchMock).toHaveBeenCalledWith("http://localhost:8081/api/v1/vehicles", {
      headers: { Accept: "application/json", Authorization: "Bearer token-123" },
    });
  });

  it("returns the vehicles of the response", async () => {
    setApiBaseUrl("http://localhost:8081/api");
    const vehicles = [{ id: "1", plate: "ABC-123", model: "Hilux", device: { imei: "1", type: "COBAN", ownership: "BOUGHT" } }];
    mockFetch(200, vehicles);

    await expect(fetchVehicles("t")).resolves.toEqual(vehicles);
  });

  it("throws an ApiError with the status when the API fails", async () => {
    setApiBaseUrl("http://localhost:8081/api");
    vi.spyOn(console, "error").mockImplementation(() => undefined);
    mockFetch(401, { code: "UNAUTHORIZED", message: "Missing or invalid token" });

    const error = await fetchVehicles("expired").catch((e: unknown) => e);

    expect(error).toBeInstanceOf(ApiError);
    expect((error as ApiError).status).toBe(401);
  });

  it("posts a new vehicle and keeps the API error code and details", async () => {
    setApiBaseUrl("http://localhost:8081/api");
    vi.spyOn(console, "error").mockImplementation(() => undefined);
    const input = { plate: "PBA-5678", model: "Hino 500", device: { imei: "8645", type: "COBAN", ownership: "BOUGHT" } } as const;
    const fetchMock = mockFetch(402, { code: "PLAN_LIMIT_REACHED", message: "Limit", details: { maxVehicles: 25 } });

    const error = (await createVehicle("t", input).catch((e: unknown) => e)) as ApiError;

    expect(fetchMock).toHaveBeenCalledWith("http://localhost:8081/api/v1/vehicles", {
      method: "POST",
      headers: { Accept: "application/json", Authorization: "Bearer t", "Content-Type": "application/json" },
      body: JSON.stringify(input),
    });
    expect(error).toMatchObject({ status: 402, code: "PLAN_LIMIT_REACHED", details: { maxVehicles: 25 } });
  });
});
