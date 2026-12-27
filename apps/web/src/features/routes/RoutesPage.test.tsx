import { afterEach, describe, expect, it, vi } from "vitest";
import { act, cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import type { ReactNode } from "react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { menuFor } from "../../shell/menu";
import type { Me } from "../../model/user";
import type { SavedRoute } from "../../model/trips";
import { ApiError } from "../../services/apiClient";
import { calculateRoute, createRoute, deleteRoute, deleteRouteWay, fetchRoutes, fetchRouteWays, updateRoute } from "../../services/routeService";
import { RoutesPage } from "./RoutesPage";
import { LanguageProvider } from "../shared/language";

vi.mock("../../services/routeService", () => ({
  fetchRoutes: vi.fn(),
  calculateRoute: vi.fn(),
  createRoute: vi.fn(),
  updateRoute: vi.fn(),
  deleteRoute: vi.fn(),
  fetchRouteWays: vi.fn(async () => []),
  deleteRouteWay: vi.fn(),
}));

const leaflet = vi.hoisted(() => ({
  fitBounds: vi.fn(),
  flyToBounds: vi.fn(),
  click: null as null | ((event: { latlng: { lat: number; lng: number } }) => void),
}));

vi.mock("../map/BaseMap", () => ({ BaseMap: ({ children }: { children?: ReactNode }) => <div>{children}</div> }));
// jsdom cannot draw Leaflet: capture the map click and line from the mocked layers.
vi.mock("react-leaflet", () => {
  const Box = ({ children, className }: { children?: ReactNode; className?: string }) => <div className={className}>{children}</div>;
  return {
    CircleMarker: Box,
    Marker: ({ title }: { title: string }) => <i title={title} />,
    Tooltip: Box,
    Polyline: ({ positions }: { positions: [number, number][] }) => <div data-testid="line" data-count={positions.length} />,
    useMap: () => ({ fitBounds: leaflet.fitBounds, flyToBounds: leaflet.flyToBounds, getSize: () => ({ x: 1200, y: 800 }), getContainer: () => document.body }),
    useMapEvents: (handlers: { click: (event: { latlng: { lat: number; lng: number } }) => void }) => {
      leaflet.click = handlers.click;
      return null;
    },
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

function renderPage() {
  render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <LanguageProvider>
        <RoutesPage accessToken="t" />
      </LanguageProvider>
    </QueryClientProvider>,
  );
}

const tap = (lat: number, lon: number) => act(() => leaflet.click!({ latlng: { lat, lng: lon } }));

describe("RoutesPage", () => {
  afterEach(() => {
    cleanup();
    localStorage.clear();
    vi.clearAllMocks();
    leaflet.click = null;
  });

  it("draws a route with two taps, asks for the names of the places and saves it", async () => {
    vi.mocked(fetchRoutes).mockResolvedValue([route]);
    vi.mocked(calculateRoute).mockResolvedValue({
      geometry: route.geometry!,
      distanceKm: 12.4,
      durationMin: 25,
      calculationType: "STRAIGHT_LINE",
    });
    vi.mocked(createRoute).mockResolvedValue(route);
    renderPage();
    expect(screen.getByRole("status").textContent).toBe("Loading saved routes…");
    fireEvent.click(await screen.findByRole("button", { name: "New route" }));
    const form = within(screen.getByRole("dialog", { name: "New route" }));
    expect(form.getByRole("status").textContent).toBe("Tap the start on the map.");
    tap(-0.2, -78.5);
    expect(form.getByRole("status").textContent).toBe("Now tap the destination.");
    tap(-0.25, -78.4);
    expect(await form.findByText("12 km · 25 min · Straight line")).toBeTruthy();
    expect(form.getByText(/only a straight line/)).toBeTruthy();
    expect(calculateRoute).toHaveBeenCalledExactlyOnceWith("t", {
      origin: { lat: -0.2, lon: -78.5 },
      destination: { lat: -0.25, lon: -78.4 },
      calculationType: "TRUCK",
    });

    const save = form.getByRole<HTMLButtonElement>("button", { name: "Save route" });
    expect(save.disabled).toBe(true);
    fireEvent.change(form.getByLabelText("From"), { target: { value: "Port" } });
    fireEvent.change(form.getByLabelText("To"), { target: { value: "Warehouse" } });
    fireEvent.click(save);
    await vi.waitFor(() => expect(screen.queryByRole("dialog")).toBeNull());
    expect(createRoute).toHaveBeenCalledWith("t", {
      name: "Port → Warehouse",
      origin: { name: "Port", lat: -0.2, lon: -78.5 },
      destination: { name: "Warehouse", lat: -0.25, lon: -78.4 },
      calculationType: "TRUCK",
      listed: true,
    });
  });

  it("shows a route on the map, and changes its name", async () => {
    vi.mocked(fetchRoutes).mockResolvedValue([route]);
    vi.mocked(updateRoute).mockResolvedValue(route);
    renderPage();
    const card = await screen.findByRole("button", { name: /Port → Warehouse/ });
    expect(card.textContent).toContain("12 km · For trucks");
    expect(screen.queryByTitle("Destination")).toBeNull();
    fireEvent.click(card);
    expect(screen.getByTitle("Destination")).toBeTruthy();

    fireEvent.click(screen.getByRole("button", { name: "Change" }));
    fireEvent.change(screen.getByLabelText("Name (optional)"), { target: { value: "By the bridge" } });
    fireEvent.click(screen.getByRole("button", { name: "Save route" }));
    await vi.waitFor(() => expect(updateRoute).toHaveBeenCalledWith("t", "r1", {
      name: "By the bridge",
      origin: route.origin,
      destination: route.destination,
      calculationType: "TRUCK",
    }));
  });

  it("asks before it loses a place of the map", async () => {
    vi.mocked(fetchRoutes).mockResolvedValue([route]);
    renderPage();
    fireEvent.click(await screen.findByRole("button", { name: "New route" }));
    tap(-0.2, -78.5);

    act(() => screen.getByRole<HTMLDialogElement>("dialog").close());

    expect(await screen.findByRole("dialog", { name: "Discard changes?" })).toBeTruthy();
  });

  it("deletes a route with one confirmation", async () => {
    vi.mocked(fetchRoutes).mockResolvedValue([route]);
    vi.mocked(deleteRoute).mockResolvedValue(undefined);
    renderPage();
    fireEvent.click(await screen.findByRole("button", { name: /Port → Warehouse/ }));
    fireEvent.click(screen.getByRole("button", { name: "Delete" }));
    expect(deleteRoute).not.toHaveBeenCalled();
    fireEvent.click(within(screen.getByRole("dialog", { name: "Delete route" })).getByRole("button", { name: "Delete" }));
    await vi.waitFor(() => expect(deleteRoute).toHaveBeenCalledWith("t", "r1"));
  });

  it("says why the route of a planned trip is not deleted", async () => {
    vi.mocked(fetchRoutes).mockResolvedValue([route]);
    vi.mocked(deleteRoute).mockRejectedValue(new ApiError(409, "ROUTE_IN_USE"));
    renderPage();
    fireEvent.click(await screen.findByRole("button", { name: /Port → Warehouse/ }));
    fireEvent.click(screen.getByRole("button", { name: "Delete" }));
    fireEvent.click(within(screen.getByRole("dialog", { name: "Delete route" })).getByRole("button", { name: "Delete" }));
    expect((await screen.findByRole("alert")).textContent).toBe("A planned trip still uses this route.");
  });

  it("shows the empty state", async () => {
    vi.mocked(fetchRoutes).mockResolvedValue([]);
    renderPage();
    expect(await screen.findByText("No saved routes yet.")).toBeTruthy();
  });

  it("retries a server error and shows calculation errors", async () => {
    vi.mocked(fetchRoutes).mockRejectedValueOnce(new ApiError(500)).mockResolvedValue([route]);
    vi.mocked(calculateRoute).mockRejectedValue(new ApiError(422));
    renderPage();
    expect((await screen.findByRole("alert")).textContent).toContain("Could not load the saved routes.");
    fireEvent.click(screen.getByRole("button", { name: "Try again" }));
    expect(await screen.findByText("By the river")).toBeTruthy();

    fireEvent.click(screen.getByRole("button", { name: "New route" }));
    tap(-0.2, -78.5);
    tap(-0.25, -78.4);
    expect((await screen.findByRole("alert")).textContent).toBe("There is no route between these places.");
  });

  it.each(["PERSONAL", "DRIVER"] as const)("does not give the Saved routes page to %s", (role) => {
    const me: Me = { userId: "u", accountId: "a1", name: "A", role: role === "DRIVER" ? role : "ACCOUNT_ADMIN", plan: role === "DRIVER" ? "FLEET" : "PERSONAL", accountStatus: "ACTIVE", canShareLinks: true };
    expect(menuFor(me).map((item) => item.label)).not.toContain("Saved routes");
  });

  it("shows the other ways of the selected route and deletes one", async () => {
    vi.mocked(fetchRoutes).mockResolvedValue([route]);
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

  it("speaks Spanish (FTW-315)", async () => {
    localStorage.setItem("fleetpulse-language", "es");
    vi.mocked(fetchRoutes).mockResolvedValue([route]);
    vi.mocked(calculateRoute).mockResolvedValue({ distanceKm: 88, durationMin: 125, calculationType: "CAR", geometry: route.geometry });
    renderPage();
    expect((await screen.findByText("Port → Warehouse")).closest("li")!.textContent).toContain("Para camiones");
    fireEvent.click(screen.getByRole("button", { name: "Nueva ruta" }));
    expect(screen.getByText("Toca la salida en el mapa.")).toBeTruthy();
    tap(-0.2, -78.5);
    tap(-0.25, -78.4);
    expect(await screen.findByText("88 km · 2 h 5 min · Para autos")).toBeTruthy();
    expect(screen.getByText(/El servicio de camiones no respondió/)).toBeTruthy();
  });
});
