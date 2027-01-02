import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import type { Trip } from "../../model/trips";
import { fetchHistory } from "../../services/historyService";
import { fetchStats } from "../../services/statsService";
import { fetchTripsBetween } from "../../services/tripService";
import type { VehicleRow } from "../vehicles/vehicleRow";
import { TodayTab } from "./TodayTab";

vi.mock("../../services/historyService", () => ({ fetchHistory: vi.fn() }));
vi.mock("../../services/statsService", () => ({ fetchStats: vi.fn() }));
vi.mock("../../services/tripService", () => ({ fetchTripsBetween: vi.fn() }));

const DAY = "2026-12-26";
const at = (time: string, lat: number) => ({ lat, lon: -78.5, recordedAt: `${DAY}T${time}:00-05:00` });
const route = (startedAt?: string) => ({ startedAt });
const trip = (vehicleId: string, ...routes: object[]) => ({ vehicleId, routes }) as Trip;
const row = { id: "1", plate: "ABC-1234", status: "online", speed: "45 km/h", kmh: 45, recordedAt: `${DAY}T12:00:00-05:00` } as VehicleRow;

function open(over: Partial<VehicleRow> = {}, hasTrips = true) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <QueryClientProvider client={client}>
      <TodayTab row={{ ...row, ...over }} hasTrips={hasTrips} accessToken="t" />
    </QueryClientProvider>,
  );
}

const lines = async () => (await screen.findAllByRole("listitem")).map((item) => item.textContent?.replace(/\s+/g, " "));
const totals = () => screen.getAllByRole("definition").map((dd) => `${dd.textContent} ${dd.previousElementSibling?.textContent}`);

describe("TodayTab", () => {
  beforeEach(() => {
    vi.useFakeTimers({ now: Date.parse(`${DAY}T12:00:00-05:00`), toFake: ["Date"] });
    vi.mocked(fetchHistory).mockResolvedValue([at("08:10", -0.2), at("08:52", -0.25), at("09:30", -0.25), at("09:31", -0.26), at("11:59", -0.4)]);
    vi.mocked(fetchStats).mockResolvedValue([{ date: DAY, distanceKm: 42.83, movingMinutes: 95, maxSpeedKmh: 80, alertCount: 0 }]);
    vi.mocked(fetchTripsBetween).mockResolvedValue([
      trip("1", route(`${DAY}T08:10:00-05:00`), route(`${DAY}T09:31:00-05:00`), route()),
      trip("2", route(`${DAY}T08:00:00-05:00`)),
    ]);
  });
  afterEach(() => {
    cleanup();
    vi.useRealTimers();
    vi.clearAllMocks();
  });

  it("shows the totals and the line of the day", async () => {
    open();
    expect(await lines()).toEqual(["8:10 AM Start", "8:52 AM Stopped 38 min", "Now 45 km/h"]);
    expect(totals()).toEqual(["2 trips", "42.8 km", "1:35 moving"]);
    expect(fetchHistory).toHaveBeenCalledWith("t", "1", DAY);
  });

  it("shows the minutes idling only when the GPS reports the engine (FTW-379)", async () => {
    vi.mocked(fetchStats).mockResolvedValue([{ date: DAY, distanceKm: 42.83, movingMinutes: 95, idleMinutes: 12, maxSpeedKmh: 80, alertCount: 0 }]);
    open({}, false);
    await lines();
    expect(totals()).toEqual(["42.8 km", "1:35 moving", "0:12 idling"]);
  });

  it("says since when the vehicle waits", async () => {
    vi.mocked(fetchHistory).mockResolvedValue([at("08:10", -0.2), at("08:52", -0.25), at("11:59", -0.25)]);
    open({ kmh: 0, speed: "0 km/h" });
    expect((await lines()).at(-1)).toBe("Now Stopped since 8:52 AM");
  });

  it("ends with the last position of a vehicle without signal", async () => {
    open({ status: "offline", speed: "Last 45 km/h", recordedAt: `${DAY}T11:59:00-05:00` });
    expect((await lines()).at(-1)).toBe("11:59 AM Last 45 km/h");
  });

  it("says that the vehicle has not moved", async () => {
    vi.mocked(fetchHistory).mockResolvedValue([at("00:05", -0.2), at("11:55", -0.2)]);
    open();
    expect(await screen.findByText("This vehicle has not moved today.")).toBeTruthy();
  });

  it("does not ask for the trips in a plan without them", async () => {
    open({}, false);
    await lines();
    expect(totals()).toEqual(["42.8 km", "1:35 moving"]);
    expect(fetchTripsBetween).not.toHaveBeenCalled();
  });

  it("offers to try again after an error", async () => {
    vi.mocked(fetchStats).mockRejectedValueOnce(new Error("down"));
    open();
    fireEvent.click(await screen.findByRole("button", { name: /try again|retry/i }));
    expect(await lines()).toHaveLength(3);
  });
});
