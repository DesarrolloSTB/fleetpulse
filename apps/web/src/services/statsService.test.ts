import { expect, it, vi } from "vitest";
import { apiGet } from "./apiClient";
import { fetchStats } from "./statsService";

vi.mock("./apiClient", () => ({ apiGet: vi.fn() }));

it("asks for the statistics of the days", async () => {
  await fetchStats("t", "v/1", "2026-12-18", "2026-12-24");
  expect(apiGet).toHaveBeenCalledWith("/v1/vehicles/v%2F1/stats?from=2026-12-18&to=2026-12-24", "t");
});
