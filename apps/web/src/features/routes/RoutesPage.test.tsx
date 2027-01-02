import { afterEach, describe, expect, it, vi } from "vitest";
import { cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import type { ReactNode } from "react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { menuFor } from "../../shell/menu";
import type { Me } from "../../model/user";
import type { SavedRoute } from "../../model/trips";
import { ApiError } from "../../services/apiClient";
import { deleteRoute, deleteRouteWay, fetchRoutes, fetchRouteWays, keepRoute, updateRoute } from "../../services/routeService";
import { RoutesPage } from "./RoutesPage";
import { LanguageProvider } from "../shared/language";

vi.mock("../../services/routeService", () => ({
  fetchRoutes: vi.fn(),
  calculateRoute: vi.fn(async () => ({ distanceKm: 12, durationMin: 25, calculationType: "TRUCK" })),
  createRoute: vi.fn(),
  updateRoute: vi.fn(),
  keepRoute: vi.fn(),
  deleteRoute: vi.fn(),
  fetchRouteWays: vi.fn(async () => []),
  deleteRouteWay: vi.fn(),
}));

const leaflet = vi.hoisted(() => ({
  fitBounds: vi.fn(),
  flyToBounds: vi.fn(),
}));

vi.mock("../map/BaseMap", () => ({ BaseMap: ({ children }: { children?: ReactNode }) => <div>{children}</div> }));
// jsdom cannot draw Leaflet: capture the map click and line from the mocked layers.
vi.mock("react-leaflet", () => {
  return {
    Marker: ({ title }: { title: string }) => <i title={title} />,
    Polyline: ({ positions }: { positions: [number, number][] }) => <div data-testid="line" data-count={positions.length} />,
    useMap: () => ({ fitBounds: leaflet.fitBounds, flyToBounds: leaflet.flyToBounds, getSize: () => ({ x: 1200, y: 800 }), getContainer: () => document.body, on: vi.fn(), off: vi.fn() }),
    useMapEvents: () => null,
  };
});

const route: SavedRoute = {
  id: "r1",
  name: "By the river",
  calculationType: "TRUCK",
  origin: { name: "Port", lat: -0.2, lon: -78.5 },
  destination: { name: "Warehouse", lat: -0.25, lon: -78.4 },
  geometry: { type: "LineString", coordinates: [[-78.5, -0.2], [-78.4, -0.25]] },
};

/** What the server has: the saved routes, and the ones that were drawn for one trip. */
const answer = (routes: SavedRoute[], singles: SavedRoute[] = []) =>
  vi.mocked(fetchRoutes).mockImplementation(async (_token, listed = true) => (listed ? routes : singles));

function renderPage() {
  render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <LanguageProvider>
        <RoutesPage accessToken="t" />
      </LanguageProvider>
    </QueryClientProvider>,
  );
}

describe("RoutesPage", () => {
  afterEach(() => {
    cleanup();
    localStorage.clear();
    vi.clearAllMocks();
  });

  it("shows a route on the map, and changes its name", async () => {
    answer([route]);
    vi.mocked(updateRoute).mockResolvedValue(route);
    renderPage();
    const card = await screen.findByRole("button", { name: /Port to Warehouse/ });
    expect(card.textContent).toContain("12 km · For trucks");
    expect(screen.queryByTitle("Destination")).toBeNull();
    fireEvent.click(card);
    expect(screen.getByTitle("Destination")).toBeTruthy();

    fireEvent.click(screen.getByRole("button", { name: "Change" }));
    fireEvent.change(screen.getByLabelText("Name of the route"), { target: { value: "By the bridge" } });
    fireEvent.click(screen.getByRole("button", { name: "Save route" }));
    await vi.waitFor(() => expect(updateRoute).toHaveBeenCalledWith("t", "r1", {
      name: "By the bridge",
      origin: route.origin,
      destination: route.destination,
      calculationType: "TRUCK",
    }));
  });

  it("deletes a route with one confirmation", async () => {
    answer([route]);
    vi.mocked(deleteRoute).mockResolvedValue(undefined);
    renderPage();
    fireEvent.click(await screen.findByRole("button", { name: /Port to Warehouse/ }));
    fireEvent.click(screen.getByRole("button", { name: "Delete" }));
    expect(deleteRoute).not.toHaveBeenCalled();
    fireEvent.click(within(screen.getByRole("dialog", { name: "Delete route" })).getByRole("button", { name: "Delete" }));
    await vi.waitFor(() => expect(deleteRoute).toHaveBeenCalledWith("t", "r1"));
  });

  it("says why the route of a planned trip is not deleted", async () => {
    answer([route]);
    vi.mocked(deleteRoute).mockRejectedValue(new ApiError(409, "ROUTE_IN_USE"));
    renderPage();
    fireEvent.click(await screen.findByRole("button", { name: /Port to Warehouse/ }));
    fireEvent.click(screen.getByRole("button", { name: "Delete" }));
    fireEvent.click(within(screen.getByRole("dialog", { name: "Delete route" })).getByRole("button", { name: "Delete" }));
    expect((await screen.findByRole("alert")).textContent).toBe("A planned trip still uses this route.");
  });

  it("shows the empty state", async () => {
    answer([]);
    renderPage();
    expect(await screen.findByText("No saved routes yet.")).toBeTruthy();
  });

  it("tries again after a server error", async () => {
    answer([route]);
    vi.mocked(fetchRoutes).mockRejectedValueOnce(new ApiError(500));
    renderPage();
    expect((await screen.findByRole("alert")).textContent).toContain("Could not load the saved routes.");
    fireEvent.click(screen.getByRole("button", { name: "Try again" }));
    expect(await screen.findByText("By the river")).toBeTruthy();
  });

  it.each(["PERSONAL", "DRIVER"] as const)("does not give the Saved routes page to %s", (role) => {
    const me: Me = { userId: "u", accountId: "a1", name: "A", role: role === "DRIVER" ? role : "ACCOUNT_ADMIN", plan: role === "DRIVER" ? "FLEET" : "PERSONAL", accountStatus: "ACTIVE", canShareLinks: true };
    expect(menuFor(me).map((item) => item.label)).not.toContain("Saved routes");
  });

  it("shows the other ways of the selected route and deletes one", async () => {
    answer([route]);
    const way = { id: "w1", routeId: "r1", name: "By the coast", geometry: route.geometry, distanceKm: 567 };
    vi.mocked(fetchRouteWays).mockResolvedValueOnce([way, { ...way, id: "w2", name: null }, { ...way, id: "w3", routeId: "r2" }]).mockResolvedValue([]);
    renderPage();
    const card = (await screen.findByText(/2 ways/)).closest("li")!;
    fireEvent.click(within(card).getAllByRole("button")[0]!);
    expect(screen.getByRole("list", { name: "Other ways" }).textContent).toContain("By the coast567 km");
    expect(screen.getByTitle("Way 2")).toBeTruthy();
    expect(screen.queryByTitle("Way 3")).toBeNull();

    fireEvent.click(screen.getByRole("button", { name: "Delete By the coast" }));
    fireEvent.click(within(screen.getByRole("dialog")).getByRole("button", { name: "Delete" }));
    await waitFor(() => expect(screen.queryByRole("list", { name: "Other ways" })).toBeNull());
    expect(deleteRouteWay).toHaveBeenCalledWith("t", "w1");
    expect(screen.queryByRole("dialog")).toBeNull();
  });

  it("finds a route by its cities, and uses it for the way back (FTW-360)", async () => {
    const south = { ...route, id: "r2", name: "South", trips: 14, lastUsedAt: "2026-12-01T10:00:00Z", origin: { ...route.origin, name: "Terminal, Quito" }, destination: { ...route.destination, name: "Cuenca" } };
    answer([route, south]);
    renderPage();
    const cards = () => within(screen.getByRole("region", { name: "Saved routes" })).getAllByRole("listitem").map((card) => card.textContent);
    expect((await screen.findByText("2 routes")).textContent).toBeTruthy();
    expect(cards()[0]).toContain("14 trips");
    expect(cards()[1]).toContain("Not used yet");
    fireEvent.change(screen.getByLabelText("Order"), { target: { value: "name" } });
    expect(cards()[0]).toContain("Port to Warehouse");

    fireEvent.change(screen.getByLabelText("From"), { target: { value: "Quito" } });
    expect(within(screen.getByLabelText("To")).getAllByRole("option").map(({ textContent }) => textContent)).toEqual(["Any city", "Cuenca"]);
    expect(screen.queryByText("For the way back")).toBeNull();
    fireEvent.click(screen.getByRole("button", { name: "Change the direction" }));
    expect(cards()).toHaveLength(1);
    expect(screen.getByText("For the way back")).toBeTruthy();
    expect(screen.getAllByTestId("line")).toHaveLength(1);
  });

  it("keeps the route of one trip with a name (FTW-360)", async () => {
    answer([route], [{ ...route, id: "once", name: "Port to Market", destination: { ...route.destination, name: "Market" }, trips: 1 }]);
    vi.mocked(keepRoute).mockRejectedValueOnce(new ApiError(500)).mockResolvedValue(undefined);
    renderPage();
    expect(await screen.findByText("Only for one trip (1)")).toBeTruthy();
    expect(screen.getAllByTestId("line")).toHaveLength(1);
    fireEvent.click(screen.getByRole("button", { name: /Port to Market/ }));
    expect(screen.getByTitle("Destination")).toBeTruthy();
    fireEvent.change(screen.getByLabelText("Name of the route"), { target: { value: " By the market " } });
    fireEvent.click(screen.getByRole("button", { name: "Save route" }));
    expect((await screen.findByRole("alert")).textContent).toBe("Could not save the route. Try again.");
    answer([route, { ...route, id: "once", name: "By the market" }]);
    fireEvent.click(screen.getByRole("button", { name: "Save route" }));
    expect(await screen.findByText("By the market")).toBeTruthy();
    expect(keepRoute).toHaveBeenLastCalledWith("t", "once", "By the market");
    expect(screen.queryByText(/Only for one trip/)).toBeNull();
  });

  it("speaks Spanish (FTW-315)", async () => {
    localStorage.setItem("fleetpulse-language", "es");
    answer([route]);
    renderPage();
    const card = await screen.findByRole("button", { name: /Port a Warehouse/ });
    expect(card.textContent).toContain("Para camiones");
    fireEvent.click(screen.getByRole("button", { name: "Nueva ruta" }));
    expect(screen.getByText("Toca la salida en el mapa")).toBeTruthy();
  });
});
