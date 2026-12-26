import { afterEach, describe, expect, it, vi } from "vitest";
import { act, cleanup, fireEvent, render, screen, within } from "@testing-library/react";
import type { ReactNode } from "react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { menuFor } from "../../shell/menu";
import type { Me } from "../../model/user";
import type { SavedRoute } from "../../model/trips";
import { ApiError } from "../../services/apiClient";
import { calculateRoute, createRoute, deleteRoute, fetchRoutes } from "../../services/routeService";
import { RoutesPage } from "./RoutesPage";

vi.mock("../../services/routeService", () => ({
  fetchRoutes: vi.fn(),
  calculateRoute: vi.fn(),
  createRoute: vi.fn(),
  deleteRoute: vi.fn(),
}));

const leaflet = vi.hoisted(() => ({
  fitBounds: vi.fn(),
  click: null as null | ((event: { latlng: { lat: number; lng: number } }) => void),
}));

vi.mock("../map/BaseMap", () => ({ BaseMap: ({ children }: { children?: ReactNode }) => <div>{children}</div> }));
// jsdom cannot draw Leaflet: capture the map click and line from the mocked layers.
vi.mock("react-leaflet", () => {
  const Box = ({ children, className }: { children?: ReactNode; className?: string }) => <div className={className}>{children}</div>;
  return {
    CircleMarker: Box,
    Tooltip: Box,
    Polyline: ({ positions }: { positions: [number, number][] }) => <div data-testid="line" data-count={positions.length} />,
    useMap: () => ({ fitBounds: leaflet.fitBounds }),
    useMapEvents: (handlers: { click: (event: { latlng: { lat: number; lng: number } }) => void }) => {
      leaflet.click = handlers.click;
      return null;
    },
  };
});

const route: SavedRoute = {
  id: "r1",
  name: "Port to warehouse",
  calculationType: "TRUCK",
  origin: { name: "Port", lat: -0.2, lon: -78.5 },
  destination: { name: "Warehouse", lat: -0.25, lon: -78.4 },
  geometry: { type: "LineString", coordinates: [[-78.5, -0.2], [-78.4, -0.25]] },
};

function renderPage() {
  render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <RoutesPage accessToken="t" />
    </QueryClientProvider>,
  );
}

const tap = (lat: number, lon: number) => act(() => leaflet.click!({ latlng: { lat, lng: lon } }));

describe("RoutesPage", () => {
  afterEach(() => {
    cleanup();
    vi.clearAllMocks();
    leaflet.click = null;
  });

  it("picks two points, shows the calculation and fallback, and saves the route", async () => {
    vi.mocked(fetchRoutes).mockResolvedValue([route]);
    vi.mocked(calculateRoute).mockResolvedValue({
      geometry: { type: "LineString", coordinates: [[-78.5, -0.2], [-78.4, -0.25]] },
      distanceKm: 12.4,
      durationMin: 25,
      calculationType: "STRAIGHT_LINE",
    });
    vi.mocked(createRoute).mockResolvedValue(route);
    renderPage();
    expect(screen.getByRole("status").textContent).toBe("Loading saved routes…");
    expect(await screen.findByText("Port to warehouse")).toBeTruthy();
    expect(screen.getByText("Truck")).toBeTruthy();

    fireEvent.click(screen.getByRole("button", { name: "New route" }));
    tap(-0.2, -78.5);
    expect(screen.getByText("-0.20000, -78.50000").closest("p")?.textContent).toContain("Origin: -0.20000, -78.50000");
    tap(-0.25, -78.4);
    // Clearing origin also clears the destination so the order of taps stays clear.
    fireEvent.click(screen.getByRole("button", { name: "Clear origin" }));
    expect(screen.getAllByText("Not set")).toHaveLength(2);
    tap(-0.2, -78.5);
    tap(-0.25, -78.4);
    fireEvent.change(screen.getByLabelText("Calculation type"), { target: { value: "CAR" } });
    fireEvent.click(screen.getByRole("button", { name: "Calculate" }));
    expect(await screen.findByText("The server used Straight line instead of Car.")).toBeTruthy();
    expect(screen.getByText("12.4 km · 25 min")).toBeTruthy();
    expect(screen.getByText("Origin").className).toContain("fp-place--origin");
    expect(screen.getByText("Destination").className).toContain("fp-place--destination");
    expect(screen.getByTestId("line").getAttribute("data-count")).toBe("2");
    expect(leaflet.fitBounds).toHaveBeenCalledWith([[-0.2, -78.5], [-0.25, -78.4]], expect.anything());
    expect(calculateRoute).toHaveBeenCalledWith("t", {
      origin: { lat: -0.2, lon: -78.5 },
      destination: { lat: -0.25, lon: -78.4 },
      calculationType: "CAR",
    });

    fireEvent.change(screen.getByLabelText("Route name"), { target: { value: "Port to warehouse" } });
    fireEvent.click(screen.getByRole("button", { name: "Save route" }));
    await vi.waitFor(() => expect(screen.queryByRole("dialog", { name: "New route" })).toBeNull());
    expect(createRoute).toHaveBeenCalledWith("t", {
      name: "Port to warehouse",
      origin: { lat: -0.2, lon: -78.5 },
      destination: { lat: -0.25, lon: -78.4 },
      calculationType: "STRAIGHT_LINE",
    });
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
    fireEvent.click(await screen.findByRole("button", { name: "Delete" }));
    expect(deleteRoute).not.toHaveBeenCalled();
    fireEvent.click(within(screen.getByRole("dialog", { name: "Delete route" })).getByRole("button", { name: "Delete" }));
    await vi.waitFor(() => expect(deleteRoute).toHaveBeenCalledWith("t", "r1"));
  });

  it("says why the route of a planned trip is not deleted", async () => {
    vi.mocked(fetchRoutes).mockResolvedValue([route]);
    vi.mocked(deleteRoute).mockRejectedValue(new ApiError(409, "ROUTE_IN_USE"));
    renderPage();
    fireEvent.click(await screen.findByRole("button", { name: "Delete" }));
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
    expect(await screen.findByText("Port to warehouse")).toBeTruthy();

    fireEvent.click(screen.getByRole("button", { name: "New route" }));
    tap(-0.2, -78.5);
    tap(-0.25, -78.4);
    fireEvent.click(screen.getByRole("button", { name: "Calculate" }));
    expect((await screen.findByRole("alert")).textContent).toBe("There is no route between these places.");
  });

  it.each(["PERSONAL", "DRIVER"] as const)("does not give the Saved routes page to %s", (role) => {
    const me: Me = { userId: "u", accountId: "a1", name: "A", role: role === "DRIVER" ? role : "ACCOUNT_ADMIN", plan: role === "DRIVER" ? "FLEET" : "PERSONAL", accountStatus: "ACTIVE", canShareLinks: true };
    expect(menuFor(me).map((item) => item.label)).not.toContain("Saved routes");
  });
});
