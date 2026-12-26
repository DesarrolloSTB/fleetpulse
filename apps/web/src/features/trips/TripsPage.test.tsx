import { afterEach, describe, expect, it, vi } from "vitest";
import { act, cleanup, fireEvent, render, screen, within } from "@testing-library/react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import type { Me } from "../../model/user";
import type { Customer } from "../../model/trips";
import { ApiError } from "../../services/apiClient";
import { fetchCustomers } from "../../services/customerService";
import { fetchRoutes } from "../../services/routeService";
import {
  arriveTrip, cancelTripRoute, changeTripRoutes, endTrip, fetchTripShareLinks, fetchTrips, planTrip, startTrip,
} from "../../services/tripService";
import { menuFor } from "../../shell/menu";
import { active, arrived, planned, savedRoutes } from "./tripFixtures";
import { TripsPage } from "./TripsPage";

vi.mock("../../services/tripService", () => ({
  fetchTrips: vi.fn(),
  planTrip: vi.fn(),
  changeTripRoutes: vi.fn(),
  cancelTripRoute: vi.fn(),
  startTrip: vi.fn(),
  arriveTrip: vi.fn(),
  endTrip: vi.fn(),
  fetchTripShareLinks: vi.fn(),
}));
vi.mock("../../services/customerService", () => ({ fetchCustomers: vi.fn() }));
vi.mock("../../services/routeService", () => ({ fetchRoutes: vi.fn() }));
vi.mock("../vehicles/useVehicleList", () => ({
  useVehicleList: () => ({ state: "ready", rows: [{ id: "v1", type: "TRUCK", position: [-0.28, -78.47] }], data: [{ id: "v1", plate: "PBA-1234" }], retry: vi.fn() }),
}));

const writeText = vi.fn().mockResolvedValue(undefined);
Object.defineProperty(navigator, "clipboard", { value: { writeText }, configurable: true });

const customer: Customer = { id: "c1", name: "Ana Torres" };

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <QueryClientProvider client={client}>
      <TripsPage accessToken="t" />
    </QueryClientProvider>,
  );
  return client;
}

const rowOf = (plate: string) => screen.getByText(plate).closest("article")!;
const dialogButton = (name: string) => within(screen.getByRole("dialog")).getByRole("button", { name });

describe("TripsPage", () => {
  afterEach(() => {
    cleanup();
    vi.clearAllMocks();
  });

  it("lists trips with route, times and arrivedFar, filters by status and plans a trip", async () => {
    vi.mocked(fetchTrips).mockResolvedValue([planned, active, arrived]);
    vi.mocked(fetchCustomers).mockResolvedValue([customer]);
    vi.mocked(fetchRoutes).mockResolvedValue(savedRoutes);
    vi.mocked(planTrip).mockResolvedValue(planned);
    renderPage();
    expect(screen.getByRole("status").textContent).toBe("Loading trips…");
    const plannedRow = within(await screen.findByRole("article", { name: /PBA-1234/ }));
    expect(plannedRow.getAllByText("Ana Torres")).toHaveLength(2);
    expect(plannedRow.getAllByRole("listitem").map((stop) => stop.textContent)).toEqual(["Quito", "GuayaquilPlannedAna Torres"]);
    expect(plannedRow.getByText(/^Created .+/).title).toBe("Dec 20, 2026, 5:00 AM");
    expect(screen.getByText("Far from the destination")).toBeTruthy();

    fireEvent.change(screen.getByLabelText("Status"), { target: { value: "Done" } });
    expect(screen.getAllByRole("article").map((trip) => trip.getAttribute("aria-label"))).toEqual(["Trip of PBC-9012"]);
    fireEvent.change(screen.getByLabelText("Status"), { target: { value: "In progress" } });
    expect(screen.getAllByRole("article").map((trip) => trip.getAttribute("aria-label"))).toEqual(["Trip of PBB-5678"]);

    fireEvent.click(screen.getByRole("button", { name: "Plan a trip" }));
    fireEvent.change(screen.getByLabelText("Customer"), { target: { value: "c1" } });
    fireEvent.click(screen.getByRole("button", { name: "Add route" }));
    fireEvent.change(screen.getAllByLabelText("Saved route")[1]!, { target: { value: "r2" } });
    fireEvent.click(screen.getByRole("button", { name: "Plan trip" }));
    await vi.waitFor(() => expect(planTrip).toHaveBeenCalledWith("t", { vehicleId: "v1", routes: [{ routeId: "r1", customerId: "c1", reverse: false }, { routeId: "r2", reverse: false }] }));
    await vi.waitFor(() => expect(screen.queryByRole("dialog", { name: "Plan a trip" })).toBeNull());
  });

  it("confirms once for start, arrive, cancel and end, and shares the link with a QR", async () => {
    vi.mocked(fetchTrips).mockResolvedValue([planned, active, arrived]);
    vi.mocked(fetchCustomers).mockResolvedValue([customer]);
    vi.mocked(fetchRoutes).mockResolvedValue(savedRoutes);
    vi.mocked(startTrip).mockResolvedValue(active);
    vi.mocked(arriveTrip).mockResolvedValue(arrived);
    vi.mocked(endTrip).mockResolvedValue(arrived);
    const link = { id: "l1", url: "https://fleet.ec/track/t1", kind: "TRIP" as const, token: "tok", expiresAt: "2027-01-01T00:00:00Z", revoked: false };
    vi.mocked(fetchTripShareLinks).mockResolvedValue([{ ...link, customerName: "Ana Torres" },
      { ...link, id: "l2", customerName: "Luis", url: "https://fleet.ec/track/t2" }]);
    renderPage();
    await screen.findByText("PBA-1234");

    fireEvent.click(within(rowOf("PBA-1234")).getByRole("button", { name: "Start trip" }));
    expect(screen.getByText("Start the route Quito → Guayaquil for PBA-1234? The vehicle is about 11.1 km from the start.")).toBeTruthy();
    expect(startTrip).not.toHaveBeenCalled();
    fireEvent.click(dialogButton("Start route"));
    await vi.waitFor(() => expect(startTrip).toHaveBeenCalledWith("t", "t1"));

    fireEvent.click(within(rowOf("PBB-5678")).getByRole("button", { name: "Mark as arrived" }));
    fireEvent.click(dialogButton("Mark as arrived"));
    await vi.waitFor(() => expect(arriveTrip).toHaveBeenCalledWith("t", "t2", active.routes.find((leg) => leg.status === "ACTIVE")!.id));

    fireEvent.click(within(rowOf("PBA-1234")).getByText("More"));
    fireEvent.click(within(rowOf("PBA-1234")).getByRole("button", { name: "Cancel trip" }));
    fireEvent.click(dialogButton("Cancel trip"));
    await vi.waitFor(() => expect(endTrip).toHaveBeenCalledWith("t", "t1"));

    fireEvent.click(within(rowOf("PBC-9012")).getByText("More"));
    fireEvent.click(within(rowOf("PBC-9012")).getByRole("button", { name: "End trip" }));
    fireEvent.click(dialogButton("End trip"));
    await vi.waitFor(() => expect(endTrip).toHaveBeenCalledWith("t", "t3"));

    fireEvent.click(within(rowOf("PBA-1234")).getByText("More"));
    fireEvent.click(within(rowOf("PBA-1234")).getByRole("button", { name: "Share link" }));
    expect(await screen.findByLabelText("QR code of the link to Ana Torres")).toBeTruthy();
    expect(within(screen.getByRole("dialog")).getByText("Ana Torres")).toBeTruthy();
    expect(within(screen.getByRole("dialog")).getByText("Luis")).toBeTruthy();
    fireEvent.click(screen.getAllByRole("button", { name: "Copy" })[0]!);
    await vi.waitFor(() => expect(writeText).toHaveBeenCalledWith("https://fleet.ec/track/t1"));
  });

  it("returns in reverse order and changes only pending routes", async () => {
    vi.mocked(fetchTrips).mockResolvedValue([arrived, active]);
    vi.mocked(fetchRoutes).mockResolvedValue(savedRoutes);
    vi.mocked(fetchCustomers).mockResolvedValue([customer]);
    renderPage();
    const finished = within(await screen.findByRole("article", { name: /PBC-9012/ }));
    fireEvent.click(finished.getByText("More"));
    fireEvent.click(finished.getByRole("button", { name: "Return trip" }));
    const form = within(screen.getByRole("dialog", { name: "Return trip" }));
    expect(form.getAllByLabelText<HTMLSelectElement>("Saved route").map(el => el.value)).toEqual(["r2", "r1"]);
    expect(form.getAllByLabelText<HTMLInputElement>("Opposite direction").map(el => el.checked)).toEqual([false, true]);
    fireEvent.click(form.getByRole("button", { name: "Cancel" }));
    const running = within(rowOf("PBB-5678"));
    fireEvent.click(running.getByText("More"));
    fireEvent.click(running.getByRole("button", { name: "Change routes" }));
    expect(screen.queryByLabelText("Vehicle")).toBeNull();
    fireEvent.click(screen.getByRole("button", { name: "Save changes" }));
    await vi.waitFor(() => expect(changeTripRoutes).toHaveBeenCalledWith("t", active.id,
      [{ routeId: "r2", customerId: null, reverse: true }]));
    await vi.waitFor(() => expect(screen.queryByRole("dialog")).toBeNull());
    fireEvent.click(running.getByText("More"));
    fireEvent.click(running.getByRole("button", { name: "Cancel route" }));
    expect(screen.getByText("Cancel the route Quito → Guayaquil for PBB-5678?")).toBeTruthy();
    expect(cancelTripRoute).not.toHaveBeenCalled();
    fireEvent.click(dialogButton("Cancel route"));
    await vi.waitFor(() => expect(cancelTripRoute).toHaveBeenCalledWith("t", active.id, active.routes.find((leg) => leg.status === "ACTIVE")!.id));
  });

  it("opens the form of another trip with its own routes, and a planned trip keeps one", async () => {
    vi.mocked(fetchTrips).mockResolvedValue([active, planned]);
    vi.mocked(fetchRoutes).mockResolvedValue(savedRoutes);
    vi.mocked(fetchCustomers).mockResolvedValue([customer]);
    renderPage();
    await screen.findByText("PBB-5678");
    fireEvent.click(within(rowOf("PBB-5678")).getByRole("button", { name: "Change routes" }));
    expect(screen.getByLabelText<HTMLSelectElement>("Saved route").value).toBe("r2");
    fireEvent.click(within(rowOf("PBA-1234")).getByRole("button", { name: "Change routes" }));
    expect(screen.getByLabelText<HTMLSelectElement>("Saved route").value).toBe("r1");
    fireEvent.click(screen.getByRole("button", { name: "Remove route 1" }));
    expect(screen.getByRole<HTMLButtonElement>("button", { name: "Save changes" }).disabled).toBe(true);

    act(() => screen.getByRole<HTMLDialogElement>("dialog").close());
    expect(await screen.findByRole("dialog", { name: "Discard changes?" })).toBeTruthy();
  });

  it("closes the question when the vehicle already changed its route", async () => {
    const next = { ...active, routes: [arrived.routes[0]!, { ...active.routes[1]!, status: "ACTIVE" as const }] };
    vi.mocked(fetchTrips).mockResolvedValueOnce([active]).mockResolvedValue([next]);
    vi.mocked(fetchRoutes).mockResolvedValue(savedRoutes);
    vi.mocked(fetchCustomers).mockResolvedValue([customer]);
    const client = renderPage();
    await screen.findByText("PBB-5678");
    fireEvent.click(within(rowOf("PBB-5678")).getByRole("button", { name: "Cancel route" }));
    expect(screen.getByRole("dialog")).toBeTruthy();
    await client.invalidateQueries({ queryKey: ["trips"] });
    await vi.waitFor(() => expect(screen.queryByRole("dialog")).toBeNull());
  });

  it("hints when there are no customers or routes yet", async () => {
    vi.mocked(fetchTrips).mockResolvedValue([]);
    vi.mocked(fetchCustomers).mockResolvedValue([]);
    vi.mocked(fetchRoutes).mockResolvedValue([]);
    renderPage();
    expect(await screen.findByText("No trips yet.")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Plan a trip" }));
    expect(screen.queryByText(/Add a customer/)).toBeNull();
    expect(screen.getByText("Save a route in Saved routes before planning a trip.")).toBeTruthy();
    expect((screen.getByRole("button", { name: "Plan trip" }) as HTMLButtonElement).disabled).toBe(true);
  });

  it("retries a server error and explains VEHICLE_HAS_ACTIVE_TRIP", async () => {
    vi.mocked(fetchTrips).mockRejectedValueOnce(new ApiError(500)).mockResolvedValue([planned]);
    vi.mocked(fetchCustomers).mockResolvedValue([customer]);
    vi.mocked(fetchRoutes).mockResolvedValue(savedRoutes);
    vi.mocked(startTrip).mockRejectedValue(new ApiError(409, "VEHICLE_HAS_ACTIVE_TRIP"));
    renderPage();
    expect((await screen.findByRole("alert")).textContent).toContain("Could not load the trips.");
    fireEvent.click(screen.getByRole("button", { name: "Try again" }));
    expect(await screen.findByText("PBA-1234")).toBeTruthy();

    fireEvent.click(within(rowOf("PBA-1234")).getByRole("button", { name: "Start trip" }));
    fireEvent.click(dialogButton("Start route"));
    expect((await screen.findByRole("alert")).textContent).toBe("This vehicle already has an active trip.");
  });

  it.each(["PERSONAL", "DRIVER"] as const)("does not give the Trips page to %s", (role) => {
    const me: Me = { userId: "u", accountId: "a1", name: "A", role: role === "DRIVER" ? role : "ACCOUNT_ADMIN", plan: role === "DRIVER" ? "FLEET" : "PERSONAL", accountStatus: "ACTIVE", canShareLinks: true };
    expect(menuFor(me).map((item) => item.label)).not.toContain("Trips");
  });
});
