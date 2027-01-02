import { act, render, screen, fireEvent, cleanup } from "@testing-library/react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import type { DivIcon } from "leaflet";
import type { ReactNode } from "react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import type { VehicleRow } from "../vehicles/vehicleRow";
import { LiveMapView, type LiveMapViewProps } from "./LiveMapView";

vi.mock("../../services/addressService", () => ({ fetchAddress: vi.fn(async () => ({})) }));

const map = vi.hoisted(() => ({
  fitBounds: vi.fn(),
  flyTo: vi.fn(),
  project: ([lat, lng]: [number, number]) => ({ add: ([x, y]: [number, number]) => [lat + y, lng + x] }),
  unproject: (point: [number, number]) => point,
  getZoom: () => 12,
  getSize: () => ({ x: 800, y: 600 }),
  latLngToContainerPoint: () => ({ x: 400, y: 300 }),
  getContainer: () => ({ scrollIntoView: vi.fn(), addEventListener: vi.fn(), removeEventListener: vi.fn(), getBoundingClientRect: () => ({ top: 0, left: 0, right: 800, bottom: 600 }) }),
  once: vi.fn(),
  fire: vi.fn(),
  off: vi.fn(),
}));
const renders = vi.hoisted(() => new Map<string, number>());

vi.mock("./BaseMap", () => ({ BaseMap: ({ children }: { children?: ReactNode }) => <div>{children}</div> }));

// jsdom cannot draw Leaflet layers: the markers only show their icon and their children here.
vi.mock("react-leaflet", () => {
  interface MarkerProps { children?: ReactNode; eventHandlers: Record<"click" | "mouseover" | "mouseout" | "contextmenu", () => void>; position: [number, number]; icon: DivIcon }
  const Marker = ({ children, eventHandlers, position, icon }: MarkerProps) => {
    const key = position.join(",");
    renders.set(key, (renders.get(key) ?? 0) + 1);
    return (
      <div
        onClick={eventHandlers.click}
        onMouseOver={eventHandlers.mouseover}
        onMouseOut={eventHandlers.mouseout}
        onContextMenu={eventHandlers.contextmenu}
        data-testid={key}
        data-icon={String(icon.options.html)}
      >
        {children}
      </div>
    );
  };
  const Tooltip = ({ children }: { children?: ReactNode }) => <div>{children}</div>;
  return { Marker, Tooltip, useMap: () => map, useMapEvent: vi.fn() };
});

const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
const row = (id: string, plate: string, status: VehicleRow["status"], position: VehicleRow["position"]): VehicleRow => ({
  id,
  plate,
  model: "Hilux",
  type: "PICKUP",
  deviceType: "OSMAND",
  status,
  speed: "40 km/h",
  lastPosition: "10/12/26, 10:05 AM",
  position,
  ignition: null,
  battery: "—",
});

const online = row("1", "PBA-1234", "online", [-0.2, -78.5]);
const offline = row("2", "PBB-5678", "offline", [-0.21, -78.51]);
const parked = row("4", "PDD-12", "parked", [-0.22, -78.52]);

const marker = ({ position }: VehicleRow) => screen.getByTestId(String(position));
function TestMapView(props: Omit<LiveMapViewProps, "accessToken">) {
  return <LiveMapView {...props} accessToken="t" />;
}
const renderMap = (props: Omit<LiveMapViewProps, "accessToken">) =>
  render(
    <QueryClientProvider client={queryClient}>
      <TestMapView {...props} />
    </QueryClientProvider>,
  );
/** The card that opens with the mouse over the marker of a vehicle. */
const cardOf = (vehicle: VehicleRow) => {
  fireEvent.mouseOver(marker(vehicle));
  return screen.getByText(vehicle.plate).closest(".fp-marker__card");
};
const device = (mouse: boolean) =>
  vi.stubGlobal("matchMedia", (query: string) => ({
    matches: mouse && query.includes("hover"),
    addEventListener: vi.fn(),
    removeEventListener: vi.fn(),
  }));

describe("LiveMapView", () => {
  beforeEach(() => device(true));
  afterEach(() => {
    cleanup();
    vi.clearAllMocks();
    queryClient.clear();
    renders.clear();
  });

  it("draws a marker with its state for each vehicle that reported", () => {
    renderMap({ connected: false, rows: [online, offline, parked, row("3", "PBC-9", "no-data", null)] });

    expect(screen.getByRole("status").textContent).toContain("Reconnecting");
    expect(cardOf(online)?.querySelector(".fp-map-state--normal")).toBeTruthy();
    expect(cardOf(offline)?.querySelector(".fp-map-state--no-signal")).toBeTruthy();
    expect(cardOf(parked)?.querySelector(".fp-map-state--parked")).toBeTruthy();
    expect(screen.queryByText("PBC-9")).toBeNull();
  });

  it("shows the plate and model, but no speed or date, in the hover card", () => {
    renderMap({ connected: true, rows: [{ ...online, recordedAt: new Date().toISOString() }] });

    const card = cardOf(online);
    expect(card?.textContent).toContain("PBA-1234");
    expect(card?.textContent).toContain("Hilux");
    expect(card?.textContent).not.toContain("km/h");
    expect(card?.textContent).not.toContain("Engine");
    expect(card?.textContent).not.toContain("10/12/26, 10:05 AM");
  });

  it("shows the ring in the card without a healthy battery or engine (FTW-243)", () => {
    const recordedAt = new Date(Date.now() - 5 * 60_000).toISOString();
    renderMap({ connected: true, rows: [{ ...online, kmh: 60, battery: "80%", ignition: true, recordedAt }] });
    const card = cardOf(online);
    expect(card?.className).toContain("fp-glass");
    expect(card?.textContent).not.toContain("Battery");
    expect(card?.textContent).not.toContain("Engine");
    expect(card?.querySelector<HTMLElement>(".fp-speed-ring")?.style.getPropertyValue("--part")).toBe("0.5");
  });

  it("shows the stopped state in its marker card", () => {
    const stopped = { ...online, status: "stopped", stoppedAt: "10/12/26, 11:00 AM" } as const;
    renderMap({ connected: true, rows: [stopped] });
    const card = cardOf(online);
    expect(card?.textContent).toContain("Tracking stopped");
    expect(card?.textContent).not.toContain("Last position");
  });

  it("shows no legend, and the name of the state under the vehicle that is selected (FTW-240)", () => {
    renderMap({ connected: true, rows: [online, parked], selectedId: "1" });
    expect(screen.queryByText("Map legend")).toBeNull();
    expect(screen.getByText("Online").closest(".fp-marker__state")?.className).toContain("fp-glass");
    expect(screen.queryByText("Parked")).toBeNull();
    cleanup();
    renderMap({ connected: true, rows: [{ ...online, movement: { moving: true } }], selectedId: online.id });
    expect(document.querySelector(".fp-marker__state")?.textContent).toContain("Moving");
  });

  it("selects the vehicle of the marker that is clicked", () => {
    const onSelect = vi.fn();
    renderMap({ connected: true, rows: [online], selectedId: null, onSelect });

    fireEvent.click(marker(online));

    expect(onSelect).toHaveBeenCalledWith("1");
  });

  it("closes the card when the mouse leaves the marker (FTW-243)", () => {
    renderMap({ connected: true, rows: [online] });
    expect(cardOf(online)).toBeTruthy();
    fireEvent.mouseOut(marker(online));
    expect(screen.queryByText("PBA-1234")).toBeNull();
  });

  it("opens the card on a phone only with a long press, until the next touch of the map or another card (FTW-243, FTW-266)", () => {
    device(false);
    const onSelect = vi.fn();
    renderMap({ connected: true, rows: [online], onSelect });

    // The browser of a phone sends this one after a tap.
    fireEvent.mouseOver(marker(online));
    expect(screen.queryByText("PBA-1234")).toBeNull();

    fireEvent.contextMenu(marker(online));
    expect(screen.getByText("PBA-1234").closest(".fp-marker__card")).toBeTruthy();
    expect(onSelect).not.toHaveBeenCalled();

    const [events, close] = map.once.mock.calls.at(-1)!;
    // Another vehicle that opens its card closes this one.
    expect(events).toBe("click dragstart cardopen");
    expect(map.fire).toHaveBeenCalledWith("cardopen");
    act(() => close());
    expect(screen.queryByText("PBA-1234")).toBeNull();
  });

  it("draws the silhouette of the vehicle type and marks the selected one", () => {
    renderMap({ connected: true, rows: [{ ...online, type: "BUS" }, offline], selectedId: "1" });

    const icon = (position: VehicleRow["position"]) => screen.getByTestId(String(position)).dataset.icon;
    expect(icon(online.position)).toContain("fp-vehicle-icon--bus");
    expect(icon(online.position)).toContain("fp-pin--normal fp-pin--selected");
    expect(icon(offline.position)).toContain("fp-vehicle-icon--pickup");
    expect(icon(offline.position)).not.toContain("fp-pin--selected");
  });

  it("draws the vehicle with an open SOS in red (FTW-187)", () => {
    renderMap({ connected: true, rows: [{ ...online, sos: true }] });
    expect(screen.getByTestId(String(online.position)).dataset.icon).toContain("fp-pin--sos");
  });

  it("shows every vehicle once, when the first positions arrive", () => {
    const { rerender } = renderMap({ connected: true, rows: [] });
    expect(map.fitBounds).not.toHaveBeenCalled();

    rerender(<QueryClientProvider client={queryClient}><TestMapView connected rows={[online, offline]} /></QueryClientProvider>);
    rerender(<QueryClientProvider client={queryClient}><TestMapView connected rows={[{ ...online, position: [-0.3, -78.6] }, offline]} /></QueryClientProvider>);

    expect(map.fitBounds).toHaveBeenCalledOnce();
    expect(map.fitBounds).toHaveBeenCalledWith([online.position, offline.position], expect.anything());
  });

  it("follows the selected vehicle", () => {
    renderMap({ connected: true, rows: [online, offline], selectedId: "2" });

    // 38 pixels lower: the control covers the 76 pixels at the bottom of the map.
    expect(map.flyTo).toHaveBeenCalledWith([-0.21 + 38, -78.51], 16, expect.anything());
    expect(screen.getByRole("button", { name: "Follow" })).toBeTruthy();
  });

  it("does not render again a marker whose vehicle did not change", () => {
    const onSelect = vi.fn();
    const { rerender } = renderMap({ connected: true, rows: [online, offline], onSelect });
    const unchanged = String(offline.position);
    expect(renders.get(unchanged)).toBe(1);

    rerender(<QueryClientProvider client={queryClient}><TestMapView connected rows={[{ ...online, speed: "45 km/h", position: [-0.25, -78.55] }, offline]} onSelect={onSelect} /></QueryClientProvider>);

    expect(renders.get(unchanged)).toBe(1);
    // React keeps the first place of the marker: useSlide moves it from there (FTW-223).
    expect(renders.get(String(online.position))).toBe(2);
  });
});
