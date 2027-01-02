import { afterEach, expect, it, vi } from "vitest";
import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { ApiError } from "../../services/apiClient";
import { fetchCustomers } from "../../services/customerService";
import { calculateRoute, createRoute, fetchRoutes } from "../../services/routeService";
import { fetchTrips, fetchTripsBetween, planTrip } from "../../services/tripService";
import type { RoutePlanMapProps } from "../routes/RoutePlanMap";
import { active, planned, savedRoute, savedRoutes } from "./tripFixtures";
import { TripForm } from "./TripForm";
import type { TripStart } from "./tripStart";

vi.mock("../../services/tripService");
vi.mock("../../services/customerService");
vi.mock("../../services/routeService");
vi.mock("../vehicles/useVehicleList", () => ({
  useVehicleList: () => ({ data: [{ id: "v1", plate: "PBA-1234", type: "TRUCK" }, { id: "v2", plate: "PBB-5678", type: "CAR" }], rows: [] }),
}));
vi.mock("../../services/addressService", () => ({
  fetchAddress: vi.fn(async (_token: string, lat: number) => ({ street: "Olmedo", city: lat > 0 ? "Tulcán" : "Quito" })),
}));
// Drawing on the map has its own tests: here each click is a tap on the next place.
vi.mock("../routes/RoutePlanMap", () => ({
  RoutePlanMap: ({ origin, hint, onPick }: RoutePlanMapProps) => (
    <button type="button" title={hint} onClick={() => onPick?.(origin ? { lat: -0.2, lon: -78.5 } : { lat: 0.8, lon: -77.7 })}>
      Tap
    </button>
  ),
}));

const onClose = vi.fn();

function renderForm(start: Partial<TripStart> = {}, routes = savedRoutes, byDriver = false) {
  vi.mocked(fetchTrips).mockResolvedValue([active]);
  vi.mocked(fetchTripsBetween).mockResolvedValue([]);
  vi.mocked(fetchCustomers).mockResolvedValue([{ id: "c1", name: "Ana Torres" }]);
  vi.mocked(fetchRoutes).mockResolvedValue(routes);
  vi.mocked(planTrip).mockResolvedValue(planned);
  vi.mocked(calculateRoute).mockResolvedValue({ geometry: savedRoute.geometry!, distanceKm: 274, durationMin: 300, calculationType: "TRUCK" });
  vi.mocked(createRoute).mockResolvedValue({ ...savedRoute, id: "new" });
  render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <TripForm accessToken="t" start={{ title: "New trip", ...start }} byDriver={byDriver} onClose={onClose} />
    </QueryClientProvider>,
  );
}

const saved = async () => fireEvent.click(await screen.findByRole("button", { name: "Saved route" }));
const option = (name: RegExp) => screen.getByRole<HTMLInputElement>("radio", { name });
const draw = async () => {
  press("Tap");
  press("Tap");
  await waitFor(() => expect(screen.getByRole<HTMLButtonElement>("button", { name: "Add trip" }).disabled).toBe(false));
};
const press = (name: string) => fireEvent.click(screen.getByRole("button", { name }));

afterEach(() => {
  cleanup();
  vi.clearAllMocks();
});

it("adds one trip on a saved route, after the ones of the vehicle", async () => {
  renderForm();
  await saved();
  expect(option(/^Quito to Guayaquil First/).checked).toBe(true);
  expect(screen.getByTitle("274 km · For trucks")).toBeTruthy();
  expect(await screen.findByText("It goes after Quito - Guayaquil.")).toBeTruthy();
  fireEvent.click(screen.getByLabelText("Opposite direction"));
  expect(option(/^Guayaquil to Quito First/).checked).toBe(true);
  fireEvent.change(await screen.findByLabelText("Customer"), { target: { value: "c1" } });
  press("Add trip");
  await waitFor(() => expect(onClose).toHaveBeenCalled());
  expect(planTrip).toHaveBeenCalledWith("t", { vehicleId: "v1", routes: [{ routeId: "r1", reverse: true, customerId: "c1" }] });
  expect(createRoute).not.toHaveBeenCalled();
});

it("draws a new route for one trip only, without keeping it in Saved routes", async () => {
  renderForm({ vehicleId: "v2" });
  expect(screen.getByText("The driver starts it with a button.")).toBeTruthy();
  await draw();
  expect(screen.getByLabelText<HTMLInputElement>("Start").value).toBe("Olmedo, Tulcán");
  expect(screen.getByLabelText<HTMLInputElement>("Name of the route").value).toBe("Tulcán - Quito");
  fireEvent.click(screen.getByLabelText("Save it to use it again"));
  press("Add trip");
  await waitFor(() => expect(onClose).toHaveBeenCalled());
  expect(createRoute).toHaveBeenCalledWith("t", expect.objectContaining({ name: "Tulcán - Quito", calculationType: "CAR", listed: false }));
  expect(planTrip).toHaveBeenCalledWith("t", { vehicleId: "v2", routes: [{ routeId: "new", reverse: false, customerId: null }] });
});

it("gives a truck a path for trucks, and warns when the route is for cars", async () => {
  const forCars = { ...savedRoute, id: "car", name: "By the coast", calculationType: "CAR" as const };
  renderForm({}, [forCars, ...savedRoutes]);
  await saved();
  expect(option(/First/).checked).toBe(true);
  expect(screen.queryByText(/not for trucks/)).toBeNull();
  fireEvent.click(option(/By the coast/));
  expect(screen.getByText(/not for trucks/)).toBeTruthy();

  press("Make the truck path");
  press("Add trip");
  await waitFor(() => expect(createRoute).toHaveBeenCalledWith("t", {
    name: "Quito - Guayaquil",
    origin: savedRoute.origin,
    destination: savedRoute.destination,
    calculationType: "TRUCK",
    listed: true,
  }));
});

it("lets a car use any path", async () => {
  renderForm({ vehicleId: "v2", routeId: "r1" });
  await screen.findByRole("radio", { name: /First/ });
  expect(screen.queryByText(/not for trucks/)).toBeNull();
});

it("starts with a drawing when the account has no routes", async () => {
  renderForm({}, []);
  await waitFor(() => expect(fetchRoutes).toHaveBeenCalled());
  expect(screen.getByLabelText("Start")).toBeTruthy();
  expect(screen.queryByRole("button", { name: "Saved route" })).toBeNull();
  expect(screen.getByRole<HTMLButtonElement>("button", { name: "Add trip" }).disabled).toBe(true);
});

it("stays open to plan another one of the same vehicle", async () => {
  renderForm({ vehicleId: "v2", routeId: "r1", customerId: "c1" });
  await screen.findByRole("radio", { name: /First/ });
  fireEvent.click(screen.getByLabelText("Plan another trip after this one"));
  press("Add trip");
  expect((await screen.findByRole("status")).textContent).toBe("Added: Quito - Guayaquil.");
  expect((screen.getByLabelText("Vehicle") as HTMLSelectElement).value).toBe("v2");
  expect((screen.getByLabelText("Customer") as HTMLSelectElement).value).toBe("");
  expect((screen.getByLabelText("Plan another trip after this one") as HTMLInputElement).checked).toBe(true);
  expect(onClose).not.toHaveBeenCalled();
});

it("closes with Cancel, which a phone without a Back button needs", () => {
  renderForm();
  press("Cancel");
  expect(onClose).toHaveBeenCalled();
  expect(planTrip).not.toHaveBeenCalled();
});

it("says why the trip was not added", async () => {
  renderForm({ routeId: "r1" });
  await screen.findByRole("radio", { name: /First/ });
  vi.mocked(planTrip).mockRejectedValue(new ApiError(403, "PLAN_NOT_ALLOWED"));
  press("Add trip");
  expect((await screen.findByRole("alert")).textContent).toBe("Your account cannot plan trips.");
});

it("lets a driver add a trip to their own vehicle, without the customers", async () => {
  renderForm({ vehicleId: "v1" }, savedRoutes, true);
  expect(screen.queryByLabelText("Vehicle")).toBeNull();
  expect(screen.queryByLabelText("Customer")).toBeNull();
  expect(fetchCustomers).not.toHaveBeenCalled();
  expect(screen.queryByLabelText("Save it to use it again")).toBeNull();
  await draw();
  press("Add trip");
  await waitFor(() => expect(onClose).toHaveBeenCalled());
  expect(createRoute).toHaveBeenCalledWith("t", expect.objectContaining({ listed: false }));
  expect(planTrip).toHaveBeenCalledWith("t", { vehicleId: "v1", routes: [{ routeId: "new", reverse: false, customerId: null }] });
});

it("tells the driver when the admin turned the option off", async () => {
  renderForm({ vehicleId: "v1", routeId: "r1" }, savedRoutes, true);
  vi.mocked(planTrip).mockRejectedValue(new ApiError(403, "ROLE_NOT_ALLOWED"));
  await screen.findByRole("radio", { name: /First/ });
  press("Add trip");
  expect((await screen.findByRole("alert")).textContent).toBe("Your account admin does not let you add trips now.");
});

it("finds the saved route by its two cities, also for the way back", async () => {
  const cities = (id: string, from: string, to: string) => ({ ...savedRoute, id, name: id, origin: { ...savedRoute.origin, name: from }, destination: { ...savedRoute.destination, name: to } });
  renderForm({}, [...savedRoutes, ...["Ibarra", "Loja", "Manta", "Tulcán"].map((city) => cities(`To ${city}`, "Quito", city))]);
  await saved();
  expect(screen.getAllByRole("radio")).toHaveLength(4);
  press("See the 6 routes");
  expect(screen.getAllByRole("radio")).toHaveLength(6);
  expect(screen.getByLabelText("Opposite direction")).toBeTruthy();

  fireEvent.change(screen.getByLabelText("From"), { target: { value: "Tulcán" } });
  expect(screen.getAllByRole("radio")).toHaveLength(1);
  expect(option(/^Tulcán to Quito To Tulcán/).checked).toBe(true);
  expect(screen.queryByLabelText("Opposite direction")).toBeNull();
  press("Add trip");
  await waitFor(() => expect(planTrip).toHaveBeenCalledWith("t", { vehicleId: "v1", routes: [{ routeId: "To Tulcán", reverse: true, customerId: null }] }));
});
