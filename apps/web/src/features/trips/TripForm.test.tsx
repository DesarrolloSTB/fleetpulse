import { afterEach, expect, it, vi } from "vitest";
import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { ApiError } from "../../services/apiClient";
import { fetchCustomers } from "../../services/customerService";
import { createRoute, fetchRoutes } from "../../services/routeService";
import { fetchTrips, planTrip } from "../../services/tripService";
import type { RouteDraft } from "../routes/routeDraft";
import { active, planned, savedRoute, savedRoutes } from "./tripFixtures";
import { TripForm, type TripStart } from "./TripForm";

vi.mock("../../services/tripService");
vi.mock("../../services/customerService");
vi.mock("../../services/routeService");
vi.mock("../vehicles/useVehicleList", () => ({
  useVehicleList: () => ({ data: [{ id: "v1", plate: "PBA-1234", type: "TRUCK" }, { id: "v2", plate: "PBB-5678", type: "CAR" }] }),
}));
// Drawing on the map has its own tests: this draws one route with one click.
vi.mock("../routes/RouteFields", () => ({
  RouteFields: ({ draft, onChange }: { draft: RouteDraft; onChange: (draft: RouteDraft) => void }) => (
    <button type="button" onClick={() => onChange({ ...draft, from: "Tulcán", to: "Quito", origin: { lat: 0.8, lon: -77.7 }, destination: { lat: -0.2, lon: -78.5 } })}>
      Draw
    </button>
  ),
}));

const onClose = vi.fn();

function renderForm(start: Partial<TripStart> = {}, routes = savedRoutes, byDriver = false) {
  vi.mocked(fetchTrips).mockResolvedValue([active]);
  vi.mocked(fetchCustomers).mockResolvedValue([{ id: "c1", name: "Ana Torres" }]);
  vi.mocked(fetchRoutes).mockResolvedValue(routes);
  vi.mocked(planTrip).mockResolvedValue(planned);
  vi.mocked(createRoute).mockResolvedValue({ ...savedRoute, id: "new" });
  render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <TripForm accessToken="t" start={{ title: "New trip", ...start }} byDriver={byDriver} onClose={onClose} />
    </QueryClientProvider>,
  );
}

const press = (name: string) => fireEvent.click(screen.getByRole("button", { name }));

afterEach(() => {
  cleanup();
  vi.clearAllMocks();
});

it("adds one trip on a saved route, after the ones of the vehicle", async () => {
  renderForm();
  expect(await screen.findByText("Quito → Guayaquil")).toBeTruthy();
  expect(await screen.findByText("It goes after Quito → Guayaquil.")).toBeTruthy();
  fireEvent.click(screen.getByLabelText("Opposite direction"));
  expect(screen.getByText("Guayaquil → Quito")).toBeTruthy();
  fireEvent.change(await screen.findByLabelText("Customer"), { target: { value: "c1" } });
  press("Add trip");
  await waitFor(() => expect(onClose).toHaveBeenCalled());
  expect(planTrip).toHaveBeenCalledWith("t", { vehicleId: "v1", routes: [{ routeId: "r1", reverse: true, customerId: "c1" }] });
  expect(createRoute).not.toHaveBeenCalled();
});

it("draws a new route for one trip only, without keeping it in Saved routes", async () => {
  renderForm({ vehicleId: "v2" });
  await screen.findByText("Quito → Guayaquil");
  expect(screen.getByText("The driver starts it with a button.")).toBeTruthy();
  press("Draw a new route");
  press("Draw");
  fireEvent.click(screen.getByLabelText("Save it to use it again"));
  press("Add trip");
  await waitFor(() => expect(onClose).toHaveBeenCalled());
  expect(createRoute).toHaveBeenCalledWith("t", expect.objectContaining({ name: "Tulcán → Quito", calculationType: "CAR", listed: false }));
  expect(planTrip).toHaveBeenCalledWith("t", { vehicleId: "v2", routes: [{ routeId: "new", reverse: false, customerId: null }] });
});

it("gives a truck a path for trucks, and warns when the route is for cars", async () => {
  const forCars = { ...savedRoute, id: "car", name: "By the coast", calculationType: "CAR" as const };
  renderForm({}, [forCars, ...savedRoutes]);
  await screen.findByText("Quito → Guayaquil");
  expect(screen.getByLabelText<HTMLSelectElement>("Saved route").value).toBe("r1");
  expect(screen.queryByText(/not for trucks/)).toBeNull();
  fireEvent.change(screen.getByLabelText("Saved route"), { target: { value: "car" } });
  expect(screen.getByText(/not for trucks/)).toBeTruthy();

  press("Make the truck path");
  press("Add trip");
  await waitFor(() => expect(createRoute).toHaveBeenCalledWith("t", {
    name: "Quito → Guayaquil",
    origin: savedRoute.origin,
    destination: savedRoute.destination,
    calculationType: "TRUCK",
    listed: true,
  }));
});

it("lets a car use any path", async () => {
  renderForm({ vehicleId: "v2", routeId: "r1" });
  await screen.findByText("Quito → Guayaquil");
  expect(screen.queryByText(/not for trucks/)).toBeNull();
});

it("starts with a drawing when the account has no routes", async () => {
  renderForm({}, []);
  expect(await screen.findByRole("group", { name: "New route" })).toBeTruthy();
  expect(screen.queryByRole("button", { name: "Use a saved route" })).toBeNull();
  expect(screen.getByRole<HTMLButtonElement>("button", { name: "Add trip" }).disabled).toBe(true);
});

it("stays open to plan another one of the same vehicle", async () => {
  renderForm({ vehicleId: "v2", customerId: "c1" });
  await screen.findByText("Quito → Guayaquil");
  fireEvent.click(screen.getByLabelText("Plan another trip after this one"));
  press("Add trip");
  expect((await screen.findByRole("status")).textContent).toBe("Added: Quito → Guayaquil.");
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
  renderForm();
  await screen.findByText("Quito → Guayaquil");
  vi.mocked(planTrip).mockRejectedValue(new ApiError(403, "PLAN_NOT_ALLOWED"));
  press("Add trip");
  expect((await screen.findByRole("alert")).textContent).toBe("Your account cannot plan trips.");
});

it("lets a driver add a trip to their own vehicle, without the customers", async () => {
  renderForm({ vehicleId: "v1" }, savedRoutes, true);
  expect(await screen.findByText("Quito → Guayaquil")).toBeTruthy();
  expect(screen.queryByLabelText("Vehicle")).toBeNull();
  expect(screen.queryByLabelText("Customer")).toBeNull();
  expect(fetchCustomers).not.toHaveBeenCalled();
  press("Draw a new route");
  expect(screen.queryByLabelText("Save it to use it again")).toBeNull();
  press("Draw");
  press("Add trip");
  await waitFor(() => expect(onClose).toHaveBeenCalled());
  expect(createRoute).toHaveBeenCalledWith("t", expect.objectContaining({ listed: false }));
  expect(planTrip).toHaveBeenCalledWith("t", { vehicleId: "v1", routes: [{ routeId: "new", reverse: false, customerId: null }] });
});

it("tells the driver when the admin turned the option off", async () => {
  renderForm({ vehicleId: "v1" }, savedRoutes, true);
  vi.mocked(planTrip).mockRejectedValue(new ApiError(403, "ROLE_NOT_ALLOWED"));
  await screen.findByText("Quito → Guayaquil");
  press("Add trip");
  expect((await screen.findByRole("alert")).textContent).toBe("Your account admin does not let you add trips now.");
});
