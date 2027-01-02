import { cleanup, render, screen } from "@testing-library/react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { fetchTripLines, fetchTrips } from "../../services/tripService";
import type { VehicleRow } from "../vehicles/vehicleRow";
import { DrivingCard } from "./DrivingCard";
import { active, route } from "./tripFixtures";

vi.mock("../../services/tripService", () => ({ fetchTrips: vi.fn(), fetchTripLines: vi.fn(), arriveTrip: vi.fn() }));

const row = { id: "v1", plate: "ABC-1234", kmh: 70, speedLimit: 90, battery: "87%", position: [0, -77] } as VehicleRow;

function renderCard(changes: Partial<VehicleRow> = {}) {
  render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <DrivingCard accessToken="t" row={{ ...row, ...changes }} />
    </QueryClientProvider>,
  );
}

describe("DrivingCard", () => {
  beforeEach(() => {
    const expectedArrival = new Date(Date.now() + 225 * 60_000).toISOString();
    vi.mocked(fetchTrips).mockResolvedValue([{ ...active, routes: [{ ...route, status: "ACTIVE", expectedArrival }] }]);
    vi.mocked(fetchTripLines).mockResolvedValue([
      { tripRouteId: "leg1", geometry: { type: "LineString", coordinates: [[-78, 0], [-77, 0], [-76, 0]] } },
    ]);
  });
  afterEach(cleanup);

  it("has the speed with its limit, where it goes, what is left and the slide of the arrival", async () => {
    renderCard();
    expect(screen.getByText("70")).toBeTruthy();
    expect(screen.getByRole("img", { name: "Limit 90 km/h" })).toBeTruthy();
    expect(await screen.findByText("111 km")).toBeTruthy();
    expect(screen.getByText(/3 h 45 min/)).toBeTruthy();
    expect(screen.getByRole("heading", { name: "Guayaquil" })).toBeTruthy();
    expect(screen.queryByText(/Battery/)).toBeNull();
    expect(screen.queryByRole("img", { name: "Over the limit" })).toBeNull();
  });

  it("warns over the limit with an icon, not only with a color", () => {
    renderCard({ kmh: 96 });
    expect(screen.getByRole("img", { name: "Over the limit" })).toBeTruthy();
  });

  it("does not say 0 when the device sends no speed", () => {
    renderCard({ kmh: undefined });
    expect(screen.getByText("—")).toBeTruthy();
    expect(screen.queryByText("0")).toBeNull();
  });

  it("shows the battery only when it is a problem", () => {
    renderCard({ battery: "9%" });
    expect(screen.getByText("Battery: 9%")).toBeTruthy();
  });

  it("has only the speed without a trip", async () => {
    vi.mocked(fetchTrips).mockResolvedValue([]);
    renderCard();
    await vi.waitFor(() => expect(fetchTrips).toHaveBeenCalled());
    expect(screen.queryByRole("heading")).toBeNull();
    expect(screen.getByText("70")).toBeTruthy();
  });
});
