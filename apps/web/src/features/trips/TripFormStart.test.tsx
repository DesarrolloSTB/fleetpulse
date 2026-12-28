import { afterEach, beforeEach, expect, it, vi } from "vitest";
import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import type { Trip } from "../../model/trips";
import { calculateRoute, createRoute, fetchRoutes } from "../../services/routeService";
import { fetchTrips, fetchTripsBetween, planTrip } from "../../services/tripService";
import type { RoutePlanMapProps } from "../routes/RoutePlanMap";
import { active, arrived, planned, savedRoute } from "./tripFixtures";
import { TripForm } from "./TripForm";

const at = (id: string, lat: number, status = "online") => ({ id, position: [lat, -78], status, recordedAt: new Date(Date.now() - 40 * 60_000).toISOString() });
let rows: object[];

vi.mock("../../services/tripService");
vi.mock("../../services/customerService", () => ({ fetchCustomers: async () => [] }));
vi.mock("../../services/routeService");
vi.mock("../vehicles/useVehicleList", () => ({
  useVehicleList: () => ({ data: [{ id: "v1", plate: "PBA-1234", type: "TRUCK" }, { id: "v2", plate: "PBB-5678", type: "CAR" }], rows }),
}));
vi.mock("../../services/addressService", () => ({
  fetchAddress: async (_token: string, lat: number) => ({ street: `Street ${lat}`, city: "Quito" }),
}));
vi.mock("../routes/RoutePlanMap", () => ({
  RoutePlanMap: ({ hint, onPick }: RoutePlanMapProps) => <button type="button" title={hint} onClick={() => onPick?.({ lat: 9, lon: -78 })}>Tap</button>,
}));

const form = () => (
  <QueryClientProvider client={client}>
    <TripForm accessToken="t" start={{ title: "New trip" }} onClose={vi.fn()} />
  </QueryClientProvider>
);
let client: QueryClient;

function open(trips: Trip[] = [], done: Trip[] = []) {
  vi.mocked(fetchTrips).mockResolvedValue(trips);
  vi.mocked(fetchTripsBetween).mockResolvedValue(done);
  return render(form());
}

const press = (name: string | RegExp) => fireEvent.click(screen.getByRole("button", { name }));
const start = () => screen.getByLabelText<HTMLInputElement>("Start").value;
const startIs = (name: string) => waitFor(() => expect(start()).toBe(name));

beforeEach(() => {
  client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  rows = [at("v1", 1), at("v2", 2)];
  vi.mocked(fetchRoutes).mockResolvedValue([]);
  vi.mocked(createRoute).mockResolvedValue({ ...savedRoute, id: "new" });
  vi.mocked(planTrip).mockResolvedValue(planned);
  vi.mocked(calculateRoute).mockResolvedValue({ geometry: savedRoute.geometry!, distanceKm: 9, durationMin: 15, calculationType: "TRUCK" });
});
afterEach(() => {
  cleanup();
  vi.clearAllMocks();
});

it("starts where the vehicle is, and only asks for the destination", async () => {
  open();
  await startIs("Street 1, Quito");
  expect(screen.getByText("Where the vehicle is now")).toBeTruthy();
  expect(screen.getByTitle("Now tap the destination")).toBeTruthy();

  press("Tap");
  await waitFor(() => expect(screen.getByRole<HTMLButtonElement>("button", { name: "Add trip" }).disabled).toBe(false));
  press("Add trip");
  await waitFor(() => expect(planTrip).toHaveBeenCalled());
  expect(createRoute).toHaveBeenCalledWith("t", expect.objectContaining({ origin: { name: "Street 1, Quito", lat: 1, lon: -78 }, listed: false }));
});

it("starts where the last open trip of the vehicle ends", async () => {
  open([active]);
  await startIs("Guayaquil");
  expect(screen.getByText("Where its last trip ends")).toBeTruthy();
});

it("says how old the place is when the vehicle has no signal", async () => {
  rows = [at("v1", 1, "offline")];
  open();
  expect(await screen.findByText("Where the vehicle was 40 min ago")).toBeTruthy();
});

it("leaves the start empty when nothing is known", async () => {
  rows = [{ ...at("v1", 1), position: null }];
  open();
  await waitFor(() => expect(fetchTripsBetween).toHaveBeenCalled());
  expect(start()).toBe("");
  expect(screen.getByTitle("Tap the start on the map")).toBeTruthy();
});

it("offers the known places when the start is removed", async () => {
  open([], [{ ...arrived, vehicleId: "v1" }]);
  await startIs("Street 1, Quito");
  press("Remove: Start");
  expect(start()).toBe("");
  press(/Where its last trip ended/);
  await startIs("Guayaquil");
  press("Remove: Start");
  press("Tap");
  await startIs("Street 9, Quito");
  expect(screen.queryByText(/Where/)).toBeNull();
});

it("does not move the start with the vehicle", async () => {
  const { rerender } = open();
  await startIs("Street 1, Quito");
  rows = [at("v1", 1.5)];
  rerender(form());
  expect(start()).toBe("Street 1, Quito");
});

it("changes the start with the vehicle, but not the one that the person marked", async () => {
  open();
  await startIs("Street 1, Quito");
  const choose = (value: string) => fireEvent.change(screen.getByLabelText("Vehicle"), { target: { value } });
  press("Remove: Start");
  press(/Where the vehicle is now/);
  choose("v2");
  await startIs("Street 2, Quito");
  press("Remove: Start");
  press("Tap");
  choose("v1");
  await startIs("Street 9, Quito");
});
