import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { afterEach, beforeEach, expect, it, vi } from "vitest";
import { fetchStats } from "../../services/statsService";
import { StatsDialog } from "./StatsDialog";

vi.mock("../../services/statsService", () => ({ fetchStats: vi.fn() }));
const api = vi.mocked(fetchStats);

beforeEach(() => {
  // 21:00 of December 24 in Ecuador, when it is already December 25 in UTC.
  vi.spyOn(Date, "now").mockReturnValue(Date.parse("2026-12-25T02:00:00Z"));
});
afterEach(() => {
  cleanup();
  vi.restoreAllMocks();
  api.mockReset();
});

function open() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <QueryClientProvider client={client}>
      <StatsDialog vehicleId="1" plate="PBA-1234" accessToken="t" onClose={vi.fn()} />
    </QueryClientProvider>,
  );
}

const fact = (name: string) => screen.getByText(name).nextElementSibling?.textContent;

it("shows today and the numbers of the day that the user picks", async () => {
  api.mockResolvedValue([
    { date: "2026-12-23", distanceKm: 312.44, movingMinutes: 312, idleMinutes: 25, maxSpeedKmh: 88.4, alertCount: 2 },
    { date: "2026-12-24", distanceKm: 10, movingMinutes: 59.6, maxSpeedKmh: 40, alertCount: 0 },
  ]);
  open();

  await screen.findByRole("heading", { name: "Today" });
  expect(api).toHaveBeenCalledWith("t", "1", "2026-12-18", "2026-12-24");
  expect(fact("Distance")).toBe("10.0 km");
  expect(fact("Time moving")).toBe("1 h 0 min");
  expect(screen.getByText("Distance of the last 7 days: 322.4 km")).toBeTruthy();

  fireEvent.click(screen.getByRole("button", { name: "23 Wednesday: 312.4 km" }));
  expect(screen.getByRole("heading", { name: "Wednesday, Dec 23" })).toBeTruthy();
  expect(fact("Time moving")).toBe("5 h 12 min");
  expect(fact("Idling")).toBe("25 min");
  expect(fact("Top speed")).toBe("88 km/h");
  expect(fact("Alerts")).toBe("2");
});

it("shows zeros for the days without data", async () => {
  api.mockResolvedValue([]);
  open();
  await screen.findByRole("heading", { name: "Today" });
  expect(fact("Distance")).toBe("0.0 km");
  expect(fact("Time moving")).toBe("0 min");
  expect(screen.getAllByRole("button", { name: /: 0\.0 km$/ })).toHaveLength(7);
});

it("lets the user try again after an error", async () => {
  api.mockRejectedValueOnce(new Error("down")).mockResolvedValue([]);
  open();
  fireEvent.click(await screen.findByRole("button", { name: "Try again" }));
  expect(await screen.findByRole("heading", { name: "Today" })).toBeTruthy();
});
