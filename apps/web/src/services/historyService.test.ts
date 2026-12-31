import { expect, it, vi } from "vitest";
import { apiGet, ApiError } from "./apiClient";
import { fetchHistory, fetchStartPosition } from "./historyService";

vi.mock("./apiClient", async (original) => ({ ...await original<typeof import("./apiClient")>(), apiGet: vi.fn() }));

it("splits a busy local day into adjacent intervals in time order", async () => {
  const get = vi.mocked(apiGet);
  get.mockRejectedValueOnce(new ApiError(400, "HISTORY_RANGE_TOO_LARGE"))
    .mockResolvedValueOnce(["first"]).mockResolvedValueOnce(["last"]);
  await expect(fetchHistory("token", "v", "2026-12-31")).resolves.toEqual(["first", "last"]);
  const intervals = get.mock.calls.map(([path, token]) => {
    const url = new URL(path, "https://example.test");
    expect([url.pathname, token]).toEqual(["/v1/vehicles/v/history", "token"]);
    return [url.searchParams.get("from"), url.searchParams.get("to")];
  });
  const start = "2026-12-31T05:00:00.000Z";
  const noon = "2026-12-31T17:00:00.000Z";
  const end = "2027-01-01T05:00:00.000Z";
  expect(intervals).toEqual([[start, end], [start, noon], [noon, end]]);
});

it("keeps the plan error", async () => {
  const error = new ApiError(403, "HISTORY_OUTSIDE_PLAN");
  vi.mocked(apiGet).mockRejectedValueOnce(error);
  await expect(fetchHistory("t", "v", "2026-01-01")).rejects.toBe(error);
});

it("finds where the vehicle was when a trip started", async () => {
  const get = vi.mocked(apiGet).mockResolvedValueOnce(["first", "last"]).mockResolvedValueOnce([]);
  await expect(fetchStartPosition("t", "v", "2026-12-29T16:38:00Z")).resolves.toBe("first");
  expect(get.mock.lastCall![0]).toBe("/v1/vehicles/v/history?from=2026-12-29T16%3A38%3A00.000Z&to=2026-12-29T16%3A48%3A00.000Z");
  await expect(fetchStartPosition("t", "v", "2026-12-29T16:38:00Z")).resolves.toBeNull();
});
