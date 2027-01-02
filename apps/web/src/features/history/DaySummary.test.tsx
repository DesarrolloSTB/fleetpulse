import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, expect, it, vi } from "vitest";
import { fetchStats } from "../../services/statsService";
import { DaySummary } from "./DaySummary";

vi.mock("../../services/statsService");
const phone = vi.hoisted(() => ({ on: false }));
vi.mock("@fleetpulse/ui", async (original) => ({ ...(await original<object>()), usePhone: () => phone.on }));

const DAY = "2026-12-01";
const at = (time: string, lat: number) => ({ lat, lon: -78.5, recordedAt: `${DAY}T${time}:00-05:00` });
const points = [at("08:10", -0.2), at("08:52", -0.25), at("09:30", -0.25), at("09:31", -0.26), at("11:59", -0.4)];
const stats = [{ date: DAY, distanceKm: 42.83, movingMinutes: 95, maxSpeedKmh: 80.4, alertCount: 2 }];

function open() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(<QueryClientProvider client={client}><DaySummary token="t" vehicle="v" day={DAY} points={points} /></QueryClientProvider>);
}
const facts = async () => (await screen.findAllByRole("definition")).map((dd) => `${dd.previousElementSibling?.textContent} ${dd.textContent}`);
afterEach(() => { cleanup(); phone.on = false; });

it("shows the numbers of the day and its stops", async () => {
  vi.mocked(fetchStats).mockResolvedValue(stats);
  open();
  expect(await facts()).toEqual(["Distance 42.8 km", "Moving 1 h 35 min", "Top speed 80 km/h", "Alerts 2"]);
  expect(fetchStats).toHaveBeenCalledExactlyOnceWith("t", "v", DAY, DAY);
  const [start, stop] = screen.getAllByRole("listitem").map((item) => item.textContent);
  expect(start).toMatch(/8:10.AM Start/);
  expect(stop).toMatch(/8:52.AM Stopped 38 min/);
});

it("shows the time idling when the GPS reports the engine", async () => {
  vi.mocked(fetchStats).mockResolvedValue([{ ...stats[0]!, idleMinutes: 62 }]);
  open();
  expect(await facts()).toContain("Idling 1 h 2 min");
});

it("opens the stops with a touch on a phone", async () => {
  phone.on = true;
  vi.mocked(fetchStats).mockResolvedValue(stats);
  open();
  expect(screen.getByText(/See the/).closest("details")?.open).toBe(false);
  expect(await facts()).toHaveLength(4);
});

it("keeps the stops when the numbers do not load, and tries again", async () => {
  vi.mocked(fetchStats).mockRejectedValueOnce(new Error("down")).mockResolvedValue(stats);
  open();
  expect((await screen.findByRole("alert")).textContent).toContain("Could not load the summary.");
  expect(screen.getByText(/Start/)).toBeTruthy();
  fireEvent.click(screen.getByRole("button", { name: "Try again" }));
  expect(await facts()).toHaveLength(4);
});
