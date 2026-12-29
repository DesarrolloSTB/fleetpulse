import { afterEach, beforeEach, expect, it, vi } from "vitest";
import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { ApiError } from "../../services/apiClient";
import { fetchStartPosition } from "../../services/historyService";
import { calculateRoute, createRoute, fetchRoutes } from "../../services/routeService";
import { correctTripRoute, fetchTripLines, fetchTrips, planTrip } from "../../services/tripService";
import type { RoutePlanMapProps } from "../routes/RoutePlanMap";
import { TripForm } from "./TripForm";
import { active, arrived, savedRoute, savedRoutes } from "./tripFixtures";
import { changeStart } from "./tripStart";
import type { TripStep } from "./vehicleTrips";

vi.mock("../../services/tripService");
vi.mock("../../services/routeService");
vi.mock("../../services/historyService");
vi.mock("../../services/customerService", () => ({ fetchCustomers: async () => [{ id: "c1", name: "Ana Torres" }, { id: "c2", name: "Luis Paz" }] }));
vi.mock("../../services/addressService", () => ({ fetchAddress: async () => ({ street: "Olmedo", city: "Cayambe" }) }));
vi.mock("../vehicles/useVehicleList", () => ({
  useVehicleList: () => ({ data: [{ id: "v1", plate: "PBA-1234", type: "TRUCK" }], rows: [{ id: "v1", position: [1, -78], status: "online" }] }),
}));
vi.mock("../routes/RoutePlanMap", () => ({ RoutePlanMap: ({ hint }: RoutePlanMapProps) => <p>{hint}</p> }));

const now: TripStep = { list: active, trip: { ...active.routes[0]!, startedAt: "2026-12-29T16:38:00Z" } };
const onClose = vi.fn();
const field = (name: string) => screen.getByLabelText<HTMLInputElement>(name);
const press = (name: string | RegExp) => fireEvent.click(screen.getByRole("button", { name }));

function change(step = now) {
  render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <TripForm accessToken="t" start={changeStart("Change trip", step)} onClose={onClose} />
    </QueryClientProvider>,
  );
}

beforeEach(() => {
  vi.mocked(fetchTrips).mockResolvedValue([active]);
  vi.mocked(fetchTripLines).mockResolvedValue([{ tripRouteId: "leg1", geometry: savedRoute.geometry! }]);
  vi.mocked(fetchRoutes).mockResolvedValue(savedRoutes);
  vi.mocked(createRoute).mockResolvedValue({ ...savedRoute, id: "new" });
  vi.mocked(correctTripRoute).mockResolvedValue(active);
  vi.mocked(calculateRoute).mockResolvedValue({ geometry: savedRoute.geometry!, distanceKm: 274, durationMin: 300, calculationType: "TRUCK" });
  vi.mocked(fetchStartPosition).mockResolvedValue({ lat: 0.04, lon: -78.14, recordedAt: "2026-12-29T16:38:05Z" });
});
afterEach(() => {
  cleanup();
  vi.clearAllMocks();
});

it("changes only the customer, and the trip keeps its path", async () => {
  change();
  expect(field("Start").value).toBe("Quito");
  expect(field("Destination").value).toBe("Guayaquil");
  expect(screen.getByText("PBB-5678 · The trip does not stop.")).toBeTruthy();
  expect(await screen.findByText("274 km")).toBeTruthy();
  expect(screen.queryByLabelText("Vehicle")).toBeNull();
  expect(screen.queryByText("Plan another trip after this one")).toBeNull();

  await screen.findByRole("option", { name: "Luis Paz" });
  fireEvent.change(field("Customer"), { target: { value: "c2" } });
  press("Save changes");
  await waitFor(() => expect(onClose).toHaveBeenCalled());
  expect(correctTripRoute).toHaveBeenCalledWith("t", "t2", "leg1", { routeId: undefined, reverse: false, customerId: "c2" });
  expect(createRoute).not.toHaveBeenCalled();
  expect(planTrip).not.toHaveBeenCalled();
});

it("offers the place where the vehicle started, for a wrong start", async () => {
  change();
  press("Remove: Start");
  expect(screen.getByRole("button", { name: /Where the vehicle is now/ })).toBeTruthy();
  await screen.findByRole("button", { name: /Where the vehicle started/ });
  press(/Where the vehicle started/);
  await waitFor(() => expect(field("Start").value).toBe("Olmedo, Cayambe"));
  press("Save changes");
  await waitFor(() => expect(correctTripRoute).toHaveBeenCalledWith("t", "t2", "leg1", { routeId: "new", reverse: false, customerId: "c1" }));
  expect(createRoute).toHaveBeenCalledWith("t", expect.objectContaining({ origin: { name: "Olmedo, Cayambe", lat: 0.04, lon: -78.14 }, listed: false }));
  expect(fetchStartPosition).toHaveBeenCalledWith("t", "v1", "2026-12-29T16:38:00Z");
});

it("uses a saved route in the other direction", async () => {
  change({ list: arrived, trip: { ...arrived.routes[0]!, startedAt: "2026-12-28T10:00:00Z" } });
  expect(screen.getByText("PBC-9012 · Its times and its kilometers stay.")).toBeTruthy();
  fireEvent.click(await screen.findByRole("button", { name: "Saved route" }));
  fireEvent.click(await screen.findByRole("radio", { name: /Second/ }));
  fireEvent.click(field("Opposite direction"));
  press("Save changes");
  await waitFor(() => expect(correctTripRoute).toHaveBeenCalledWith("t", "t3", "leg1", { routeId: "r2", reverse: true, customerId: "c1" }));
});

it("says why the trip did not change, and stays open", async () => {
  change();
  vi.mocked(correctTripRoute).mockRejectedValueOnce(new ApiError(409, "INVALID_TRIP_STATUS")).mockRejectedValueOnce(new Error("offline"));
  press("Save changes");
  await waitFor(() => expect(screen.getByRole("alert").textContent).toBe("The trip status changed. Refresh and try again."));
  press("Save changes");
  await waitFor(() => expect(screen.getByRole("alert").textContent).toBe("Could not change the trip. Try again."));
  expect(onClose).not.toHaveBeenCalled();
});
