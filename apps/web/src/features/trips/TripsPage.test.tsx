import { afterEach, describe, expect, it, vi } from "vitest";
import { cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import type { Me } from "../../model/user";
import type { Trip } from "../../model/trips";
import { ApiError } from "../../services/apiClient";
import { deleteRouteWay, fetchRouteWays, saveRouteWay } from "../../services/routeService";
import {
  arriveTrip, cancelTripRoute, changeTripRoutes, fetchTripLines, fetchTrips, fetchTripsBetween, fetchTripShareLinks, startTrip,
} from "../../services/tripService";
import { menuFor } from "../../shell/menu";
import { slide } from "../shared/slideFixture";
import { active, arrived, planned, route, second } from "./tripFixtures";
import { TripsPage } from "./TripsPage";
import { LanguageProvider } from "../shared/language";

vi.mock("../../services/tripService");
vi.mock("../../services/routeService");
vi.mock("../map/useLivePositions", () => ({ useLivePositions: () => true }));
vi.mock("../vehicles/useVehicleList", () => ({
  useVehicleList: () => ({ rows: [{ id: "v1", position: [-0.28, -78.47] }, { id: "v2", position: null }], data: [] }),
}));
// The form and the map have their own tests.
vi.mock("./TripForm", () => ({ TripForm: ({ start }: { start: object }) => <p data-testid="form">{JSON.stringify(start)}</p> }));
vi.mock("./TripsMap", () => ({
  TripsMap: ({ trips }: { trips: { step: { trip: { id: string } } }[] }) => <p data-testid="map">{trips.map(({ step }) => step.trip.id).join()}</p>,
}));

const waiting: Trip = { ...planned, id: "t9", vehicleId: "v2", vehiclePlate: "PBC-9012", routes: [{ ...route, id: "w1" }, { ...second, id: "w2" }] };

const admin: Me = { userId: "u1", accountId: "a1", name: "Ana", role: "ACCOUNT_ADMIN", plan: "FLEET", accountStatus: "ACTIVE", canShareLinks: true, canAddTrips: false, accountName: "Fleet" };
const driver: Me = { ...admin, role: "DRIVER", canShareLinks: false, canAddTrips: true };
const owner: Me = { ...driver, role: "VEHICLE_OWNER" };

function renderPage(lists: Trip[] = [active, waiting], error?: Error, me = admin) {
  vi.mocked(fetchTrips).mockResolvedValue(lists);
  if (error) vi.mocked(fetchTrips).mockRejectedValueOnce(error);
  vi.mocked(fetchTripLines).mockResolvedValue([]);
  vi.mocked(fetchRouteWays).mockResolvedValue([]);
  render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <LanguageProvider>
        <TripsPage accessToken="t" me={me} />
      </LanguageProvider>
    </QueryClientProvider>,
  );
}

const press = (name: string | RegExp, inside: HTMLElement = document.body) => fireEvent.click(within(inside).getByRole("button", { name }));
const open = async (plate: string) => fireEvent.click((await screen.findByText(plate)).closest("button")!);
const confirm = (name: string) => press(name, screen.getByRole("dialog"));

describe("TripsPage", () => {
  afterEach(() => {
    cleanup();
    localStorage.clear();
    vi.clearAllMocks();
  });

  it("shows what each vehicle does now, and its next trips when it is selected", async () => {
    renderPage();
    const card = (await screen.findByText("PBB-5678")).closest("li")!;
    expect(card.textContent).toContain("Quito to Guayaquil");
    expect(card.textContent).toContain("Ana Torres");
    expect(screen.queryByText("PBC-9012")).toBeNull();
    expect(screen.getByTestId("map").textContent).toBe("leg1");

    await open("PBB-5678");
    expect(within(card).getByRole("list").textContent).toContain("Without customer");
    expect(screen.getByTestId("map").textContent).toBe("leg1,leg2");
    slide("Slide on arrival", 1);
    expect(screen.getByRole("dialog", { name: "Already in Guayaquil?" }).textContent).toContain("The vehicle is about");
    confirm("Yes, it arrived");
    await waitFor(() => expect(arriveTrip).toHaveBeenCalledWith("t", "t2", "leg1"));
  });

  it("starts, orders and cancels the trips that wait", async () => {
    renderPage();
    press("Planned");
    await open("PBC-9012");
    const [first, last] = within(screen.getByRole("list", { name: "Next trips of PBC-9012" })).getAllByRole("listitem");
    expect(within(last!).queryByRole("button", { name: "Start trip" })).toBeNull();
    press("Do it before", last);
    await waitFor(() => expect(changeTripRoutes).toHaveBeenCalledWith("t", "t9", [
      { tripRouteId: "w2", reverse: false },
      { tripRouteId: "w1", reverse: false },
    ]));

    press("Cancel trip", last);
    expect(cancelTripRoute).not.toHaveBeenCalled();
    expect(screen.getByRole("dialog").textContent).toContain("Its other trips stay.");
    confirm("Cancel trip");
    await waitFor(() => expect(cancelTripRoute).toHaveBeenCalledWith("t", "t9", "w2"));
    await waitFor(() => expect(screen.queryByRole("dialog")).toBeNull());

    vi.mocked(startTrip).mockRejectedValue(new ApiError(409, "VEHICLE_HAS_ACTIVE_TRIP"));
    press("Start trip", first);
    confirm("Start trip");
    expect((await screen.findByRole("alert")).textContent).toBe("This vehicle already has an active trip.");
  });

  it("shares only the link of the customer of that trip", async () => {
    const link = { id: "l1", kind: "TRIP" as const, token: "tok", expiresAt: "2027-01-01T00:00:00Z", revoked: false };
    vi.mocked(fetchTripShareLinks).mockResolvedValue([
      { ...link, customerId: "c1", customerName: "Ana Torres", url: "https://fleet.ec/track/t1" },
      { ...link, id: "l2", customerId: "c2", customerName: "Luis", url: "https://fleet.ec/track/t2" },
    ]);
    renderPage();
    await open("PBB-5678");
    fireEvent.click(screen.getByRole("button", { name: "Share link" }));
    expect(await screen.findByLabelText("QR code of the link to Ana Torres")).toBeTruthy();
    expect(screen.queryByText("Luis")).toBeNull();
  });

  it("opens the window to change the trip of now, one that waits, or a done one (FTW-361)", async () => {
    renderPage();
    const opened = () => JSON.parse(screen.getByTestId("form").textContent);
    await open("PBB-5678");
    for (const [index, id] of ["leg1", "leg2"].entries()) {
      fireEvent.click(screen.getAllByText("Change trip")[index]!);
      expect(opened()).toMatchObject({ title: "Change trip", vehicleId: "v1", change: { trip: { id } } });
    }
    vi.mocked(fetchTripsBetween).mockResolvedValue([{ ...arrived, routes: [arrived.routes[0]!] }]);
    press("Done");
    await open("PBC-9012");
    fireEvent.click(screen.getByText("Change trip"));
    expect(opened()).toMatchObject({ customerId: "c1", change: { list: { id: "t3" } } });
  });

  it("plans the same trip again, or the way back", async () => {
    vi.mocked(fetchTripsBetween).mockResolvedValue([
      { ...arrived, routes: [{ ...arrived.routes[0]!, startedAt: "2026-12-26T10:00:00Z", distanceKm: 420, movingMinutes: 500, driverName: "Carlos" }] },
    ]);
    renderPage();
    press("Done");
    const card = (await screen.findByText("PBC-9012")).closest("li")!;
    expect(card.textContent).toContain("420 km · 8 h 20 min moving · Carlos");
    expect(card.textContent).toContain("It arrived far from the destination");
    await open("PBC-9012");
    const start = () => JSON.parse(screen.getByTestId("form").textContent!);
    press("Repeat");
    expect(start()).toEqual({ title: "Repeat trip", vehicleId: "v1", routeId: "r1", reverse: false, customerId: "c1" });
    press("Return trip");
    expect(start()).toEqual({ title: "Return trip", vehicleId: "v1", routeId: "r1", reverse: true });
  });

  it("says when there is nothing, and tries again after an error", async () => {
    renderPage([], new ApiError(500));
    expect(screen.getByRole("status").textContent).toBe("Loading trips…");
    expect((await screen.findByRole("alert")).textContent).toContain("Could not load the trips.");
    press("Try again");
    expect(await screen.findByText("No vehicle is on a trip now.")).toBeTruthy();
    press("Plan a trip");
    expect(screen.getByTestId("form").textContent).toBe('{"title":"New trip"}');
  });

  it.each(["PERSONAL", "DRIVER"] as const)("does not give the Trips page to %s", (role) => {
    const me: Me = { userId: "u", accountId: "a1", name: "A", role: role === "DRIVER" ? role : "ACCOUNT_ADMIN", plan: role === "DRIVER" ? "FLEET" : "PERSONAL", accountStatus: "ACTIVE", canShareLinks: true };
    expect(menuFor(me).map((item) => item.label)).not.toContain("Trips");
  });

  describe("a trip that took another way", () => {
    const way = { id: "w1", routeId: "r1", tripRouteId: "leg1", name: null, geometry: { type: "LineString" as const, coordinates: [] }, distanceKm: 567 };

    async function openDone() {
      vi.mocked(fetchTripsBetween).mockResolvedValue([{ ...arrived, routes: [arrived.routes[0]!] }]);
      renderPage();
      vi.mocked(fetchRouteWays).mockResolvedValueOnce([way, { ...way, id: "w0", tripRouteId: null, name: "By the coast" }]);
      press("Done");
      fireEvent.click((await screen.findByText("It took another way")).closest("button")!);
    }

    it("keeps the way with a name", async () => {
      await openDone();
      expect(screen.getByText("567 km")).toBeTruthy();
      const name = screen.getByLabelText<HTMLInputElement>("Name of this way");
      expect(name.value).toBe("Way 3");
      fireEvent.change(name, { target: { value: " By the hills " } });
      vi.mocked(fetchRouteWays).mockResolvedValue([{ ...way, name: "By the hills" }]);
      press("Save this way");
      expect(await screen.findByText("It took: By the hills")).toBeTruthy();
      expect(saveRouteWay).toHaveBeenCalledWith("t", "w1", "By the hills");
      expect(screen.queryByLabelText("Name of this way")).toBeNull();
    });

    it("forgets it when it was only that time, and says when it could not", async () => {
      await openDone();
      vi.mocked(deleteRouteWay).mockRejectedValueOnce(new Error());
      press("Only this time");
      expect((await screen.findByRole("alert")).textContent).toContain("Try again");
      press("Only this time");
      await waitFor(() => expect(screen.queryByText("It took another way")).toBeNull());
      expect(deleteRouteWay).toHaveBeenLastCalledWith("t", "w1");
    });
  });

  describe("of a driver (FTW-343)", () => {
    it("has all that is left to do in one open card, without the customers of the account", async () => {
      renderPage([active], undefined, driver);
      expect(await screen.findByRole("button", { name: "Slide on arrival" })).toBeTruthy();
      expect(screen.getByRole("list", { name: "Next trips of PBB-5678" }).textContent).toContain("Without customer");
      expect(screen.getByTestId("map").textContent).toBe("leg1,leg2");
      expect(screen.queryByRole("button", { name: "Planned" })).toBeNull();
      expect(screen.queryByRole("button", { name: "Share link" })).toBeNull();
      expect(fetchRouteWays).not.toHaveBeenCalled();
      await open("PBB-5678");
      expect(screen.queryByRole("button", { name: "Slide on arrival" })).toBeNull();
    });

    it("adds, orders and cancels", async () => {
      renderPage([waiting], undefined, driver);
      fireEvent.click(await screen.findByRole("button", { name: "Add a trip" }));
      expect(screen.getByTestId("form").textContent).toContain("v2");
      press("Do it later");
      await waitFor(() => expect(changeTripRoutes).toHaveBeenCalled());
      fireEvent.click(screen.getAllByRole("button", { name: "Cancel trip" })[0]!);
      confirm("Cancel trip");
      await waitFor(() => expect(cancelTripRoute).toHaveBeenCalledWith("t", "t9", "w1"));
    });

    it("sees the trips that ended, only to read them", async () => {
      vi.mocked(fetchTripsBetween).mockResolvedValue([arrived]);
      renderPage([], undefined, driver);
      expect(await screen.findByText("No trips to do.")).toBeTruthy();
      press("Done");
      fireEvent.click((await screen.findAllByText(arrived.vehiclePlate))[0]!.closest("button")!);
      expect(screen.queryByRole("button", { name: "Repeat" })).toBeNull();
    });
  });

  it("does not let a driver change a trip (FTW-361)", async () => {
    renderPage([active], undefined, driver);
    expect(await screen.findAllByText("Cancel trip")).toHaveLength(2);
    expect(screen.queryByText("Change trip")).toBeNull();
  });

  it("only shows the trips to the vehicle owner (FTW-343)", async () => {
    renderPage([active, waiting], undefined, owner);
    await open("PBB-5678");
    expect(screen.getByRole("list", { name: "Next trips of PBB-5678" }).textContent).toContain("Without customer");
    press("Planned");
    await open("PBC-9012");
    const buttons = screen.getAllByRole("button").map((button) => button.textContent);
    for (const name of ["New trip", "Add a trip", "Start trip", "Slide on arrival", "Cancel trip", "Do it later", "Share link"]) expect(buttons).not.toContain(name);
    expect(fetchRouteWays).not.toHaveBeenCalled();
  });

  it("speaks Spanish (FTW-315)", async () => {
    localStorage.setItem("fleetpulse-language", "es");
    renderPage();
    await open("PBB-5678");
    slide("Desliza al llegar", 1);
    expect(screen.getByRole("dialog", { name: "¿Ya llegó a Guayaquil?" }).textContent).toMatch(/El vehículo está a unos \d+,\d km del destino, en línea recta\./);
    press("Seguir en viaje");
    fireEvent.click(screen.getByText("Planificados"));
    expect((await screen.findByText("PBC-9012")).closest("li")!.textContent).toContain("Después: ");
  });
});
