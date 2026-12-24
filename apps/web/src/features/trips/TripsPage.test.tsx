import { afterEach, describe, expect, it, vi } from "vitest";
import { cleanup, fireEvent, render, screen, within } from "@testing-library/react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import type { Me } from "../../model/user";
import type { Customer, SavedRoute, Trip } from "../../model/trips";
import { ApiError } from "../../services/apiClient";
import { fetchCustomers } from "../../services/customerService";
import { fetchRoutes } from "../../services/routeService";
import {
  arriveTrip, endTrip, fetchTripShareLink, fetchTrips, planTrip, startTrip,
} from "../../services/tripService";
import { menuFor } from "../../shell/AppShell";
import { TripsPage } from "./TripsPage";

vi.mock("../../services/tripService", () => ({
  fetchTrips: vi.fn(),
  planTrip: vi.fn(),
  startTrip: vi.fn(),
  arriveTrip: vi.fn(),
  endTrip: vi.fn(),
  fetchTripShareLink: vi.fn(),
}));
vi.mock("../../services/customerService", () => ({ fetchCustomers: vi.fn() }));
vi.mock("../../services/routeService", () => ({ fetchRoutes: vi.fn() }));
vi.mock("../vehicles/useVehicleList", () => ({
  useVehicleList: () => ({ state: "ready", rows: [], data: [{ id: "v1", plate: "PBA-1234" }], retry: vi.fn() }),
}));

const planned: Trip = {
  id: "t1", vehicleId: "v1", vehiclePlate: "PBA-1234", customerId: "c1", customerName: "Ana Pérez",
  origin: { name: "Port", lat: -0.2, lon: -78.5 }, destination: { name: "Warehouse", lat: -0.25, lon: -78.4 },
  plannedGeometry: { type: "LineString", coordinates: [[-78.5, -0.2], [-78.4, -0.25]] },
  status: "PLANNED", createdAt: "2026-12-20T10:00:00Z", arrivedFar: false,
};
const active: Trip = { ...planned, id: "t2", vehiclePlate: "PBB-5678", status: "ACTIVE", startedAt: "2026-12-20T11:00:00Z" };
const arrived: Trip = { ...active, id: "t3", vehiclePlate: "PBC-9012", status: "ARRIVED", arrivedAt: "2026-12-20T12:00:00Z", arrivedFar: true };
const writeText = vi.fn().mockResolvedValue(undefined);
Object.defineProperty(navigator, "clipboard", { value: { writeText }, configurable: true });

const customer: Customer = { id: "c1", name: "Ana Pérez" };
const savedRoute: SavedRoute = { id: "r1", name: "Port to warehouse", calculationType: "TRUCK", origin: planned.origin, destination: planned.destination, geometry: planned.plannedGeometry };

function renderPage() {
  render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <TripsPage accessToken="t" />
    </QueryClientProvider>,
  );
}

const rowOf = (plate: string) => screen.getByText(plate).closest("tr")!;
const dialogButton = (name: string) => within(screen.getByRole("dialog")).getByRole("button", { name });

describe("TripsPage", () => {
  afterEach(() => {
    cleanup();
    vi.clearAllMocks();
  });

  it("lists trips with route, times and arrivedFar, filters by status and plans a trip", async () => {
    vi.mocked(fetchTrips).mockResolvedValue([planned, active, arrived]);
    vi.mocked(fetchCustomers).mockResolvedValue([customer]);
    vi.mocked(fetchRoutes).mockResolvedValue([savedRoute]);
    vi.mocked(planTrip).mockResolvedValue(planned);
    renderPage();
    expect(screen.getByRole("status").textContent).toBe("Loading trips…");
    const plannedRow = within(await screen.findByRole("row", { name: /PBA-1234/ }));
    expect(plannedRow.getByText("Ana Pérez")).toBeTruthy();
    expect(plannedRow.getByText("Port → Warehouse")).toBeTruthy();
    expect(plannedRow.getByText(/Created/)).toBeTruthy();
    expect(screen.getByText("Far from the destination")).toBeTruthy();

    fireEvent.change(screen.getByLabelText("Status"), { target: { value: "ACTIVE" } });
    await vi.waitFor(() => expect(fetchTrips).toHaveBeenCalledWith("t", "ACTIVE"));

    fireEvent.click(screen.getByRole("button", { name: "Plan a trip" }));
    fireEvent.click(screen.getByRole("button", { name: "Plan trip" }));
    await vi.waitFor(() => expect(planTrip).toHaveBeenCalledWith("t", { vehicleId: "v1", customerId: "c1", routeId: "r1" }));
    await vi.waitFor(() => expect(screen.queryByRole("form", { name: "Plan a trip" })).toBeNull());
  });

  it("confirms once for start, arrive, cancel and end, and shares the link with a QR", async () => {
    vi.mocked(fetchTrips).mockResolvedValue([planned, active, arrived]);
    vi.mocked(fetchCustomers).mockResolvedValue([customer]);
    vi.mocked(fetchRoutes).mockResolvedValue([savedRoute]);
    vi.mocked(startTrip).mockResolvedValue(active);
    vi.mocked(arriveTrip).mockResolvedValue(arrived);
    vi.mocked(endTrip).mockResolvedValue(arrived);
    vi.mocked(fetchTripShareLink).mockResolvedValue({ id: "l1", url: "https://fleet.ec/track/t1", kind: "TRIP", token: "tok", expiresAt: "2027-01-01T00:00:00Z", revoked: false });
    renderPage();
    await screen.findByText("PBA-1234");

    fireEvent.click(within(rowOf("PBA-1234")).getByRole("button", { name: "Start trip" }));
    expect(startTrip).not.toHaveBeenCalled();
    fireEvent.click(dialogButton("Start trip"));
    await vi.waitFor(() => expect(startTrip).toHaveBeenCalledWith("t", "t1"));

    fireEvent.click(within(rowOf("PBB-5678")).getByRole("button", { name: "Mark as arrived" }));
    fireEvent.click(dialogButton("Mark as arrived"));
    await vi.waitFor(() => expect(arriveTrip).toHaveBeenCalledWith("t", "t2"));

    fireEvent.click(within(rowOf("PBA-1234")).getByRole("button", { name: "Cancel trip" }));
    fireEvent.click(dialogButton("Cancel trip"));
    await vi.waitFor(() => expect(endTrip).toHaveBeenCalledWith("t", "t1"));

    fireEvent.click(within(rowOf("PBC-9012")).getByRole("button", { name: "End trip" }));
    fireEvent.click(dialogButton("End trip"));
    await vi.waitFor(() => expect(endTrip).toHaveBeenCalledWith("t", "t3"));

    fireEvent.click(within(rowOf("PBA-1234")).getByRole("button", { name: "Share link" }));
    expect(await screen.findByText("https://fleet.ec/track/t1")).toBeTruthy();
    expect(screen.getByLabelText("QR code of the link to PBA-1234")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Copy" }));
    await vi.waitFor(() => expect(writeText).toHaveBeenCalledWith("https://fleet.ec/track/t1"));
  });

  it("hints when there are no customers or routes yet", async () => {
    vi.mocked(fetchTrips).mockResolvedValue([]);
    vi.mocked(fetchCustomers).mockResolvedValue([]);
    vi.mocked(fetchRoutes).mockResolvedValue([]);
    renderPage();
    expect(await screen.findByText("No trips yet.")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Plan a trip" }));
    expect(screen.getByText("Add a customer in Customers before planning a trip.")).toBeTruthy();
    expect(screen.getByText("Save a route in Saved routes before planning a trip.")).toBeTruthy();
    expect((screen.getByRole("button", { name: "Plan trip" }) as HTMLButtonElement).disabled).toBe(true);
  });

  it("retries a server error and explains VEHICLE_HAS_ACTIVE_TRIP", async () => {
    vi.mocked(fetchTrips).mockRejectedValueOnce(new ApiError(500)).mockResolvedValue([planned]);
    vi.mocked(fetchCustomers).mockResolvedValue([customer]);
    vi.mocked(fetchRoutes).mockResolvedValue([savedRoute]);
    vi.mocked(startTrip).mockRejectedValue(new ApiError(409, "VEHICLE_HAS_ACTIVE_TRIP"));
    renderPage();
    expect((await screen.findByRole("alert")).textContent).toContain("Could not load the trips.");
    fireEvent.click(screen.getByRole("button", { name: "Retry" }));
    expect(await screen.findByText("PBA-1234")).toBeTruthy();

    fireEvent.click(within(rowOf("PBA-1234")).getByRole("button", { name: "Start trip" }));
    fireEvent.click(dialogButton("Start trip"));
    expect((await screen.findByRole("alert")).textContent).toBe("This vehicle already has an active trip.");
  });

  it.each(["PERSONAL", "DRIVER"] as const)("does not give the Trips page to %s", (role) => {
    const me: Me = { userId: "u", name: "A", role: role === "DRIVER" ? role : "ACCOUNT_ADMIN", plan: role === "DRIVER" ? "FLEET" : "PERSONAL", accountStatus: "ACTIVE", canShareLinks: true };
    expect(menuFor(me).map((item) => item.label)).not.toContain("Trips");
  });
});
