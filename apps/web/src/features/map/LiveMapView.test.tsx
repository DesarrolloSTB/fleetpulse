import { render, screen, fireEvent, cleanup } from "@testing-library/react";
import type { DivIcon } from "leaflet";
import type { ReactNode } from "react";
import { afterEach, describe, expect, it, vi } from "vitest";
import type { VehicleRow } from "../vehicles/vehicleRow";
import { LiveMapView } from "./LiveMapView";

const map = vi.hoisted(() => ({
  fitBounds: vi.fn(),
  flyTo: vi.fn(),
  project: ([lat, lng]: [number, number]) => ({ add: ([x, y]: [number, number]) => [lat + y, lng + x] }),
  unproject: (point: [number, number]) => point,
  getZoom: () => 12,
  getContainer: () => ({ scrollIntoView: vi.fn() }),
  once: vi.fn(),
  off: vi.fn(),
}));
const renders = vi.hoisted(() => new Map<string, number>());

vi.mock("./BaseMap", () => ({ BaseMap: ({ children }: { children?: ReactNode }) => <div>{children}</div> }));

// jsdom cannot draw Leaflet layers: the markers only show their icon and their children here.
vi.mock("react-leaflet", () => {
  interface MarkerProps { children?: ReactNode; eventHandlers: { click: () => void }; position: [number, number]; icon: DivIcon }
  const Marker = ({ children, eventHandlers, position, icon }: MarkerProps) => {
    const key = position.join(",");
    renders.set(key, (renders.get(key) ?? 0) + 1);
    return (
      <div onClick={eventHandlers.click} data-testid={key} data-icon={String(icon.options.html)}>
        {children}
      </div>
    );
  };
  const Tooltip = ({ children }: { children?: ReactNode }) => <div>{children}</div>;
  return { Marker, Tooltip, useMap: () => map, useMapEvent: vi.fn() };
});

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

describe("LiveMapView", () => {
  afterEach(() => {
    cleanup();
    vi.clearAllMocks();
    renders.clear();
  });

  it("draws a marker with its state for each vehicle that reported", () => {
    render(<LiveMapView connected={false} rows={[online, offline, parked, row("3", "PBC-9", "no-data", null)]} />);

    expect(screen.getByRole("status").textContent).toContain("Reconnecting");
    const state = (plate: string, name: string) => screen.getByText(plate).closest(".fp-marker__card")?.querySelector(`.fp-map-state--${name}`);
    expect(state("PBA-1234", "normal")).toBeTruthy();
    expect(state("PBB-5678", "no-signal")).toBeTruthy();
    expect(state("PDD-12", "parked")).toBeTruthy();
    expect(screen.queryByText("PBC-9")).toBeNull();
  });

  it("shows plate, speed and last update in the hover card of a marker", () => {
    render(<LiveMapView connected rows={[online]} />);

    const card = screen.getByText("PBA-1234").closest(".fp-marker__card");
    expect(card?.textContent).toContain("40 km/h");
    expect(card?.textContent).toContain("10/12/26, 10:05 AM");
  });

  it("shows both times in the stopped marker", () => {
    const stopped = { ...online, status: "stopped", stoppedAt: "10/12/26, 11:00 AM" } as const;
    render(<LiveMapView connected rows={[stopped]} />);
    const card = screen.getByText(online.plate).closest(".fp-marker__card");
    expect(card?.textContent).toContain(`Stopped ${stopped.stoppedAt}`);
    expect(card?.textContent).toContain(`Last position ${online.lastPosition}`);
  });

  it("shows no legend, and the name of the state under the vehicle that is selected (FTW-240)", () => {
    render(<LiveMapView connected rows={[online, parked]} selectedId="1" />);
    expect(screen.queryByText("Map legend")).toBeNull();
    expect(screen.getByText("Normal").closest(".fp-marker__state")?.className).toContain("fp-glass");
    expect(screen.getByText("Parked").closest(".fp-marker__card")).toBeTruthy();
  });

  it("selects the vehicle of the marker that is clicked", () => {
    const onSelect = vi.fn();
    render(<LiveMapView connected rows={[online]} selectedId={null} onSelect={onSelect} />);

    fireEvent.click(screen.getByText("PBA-1234"));

    expect(onSelect).toHaveBeenCalledWith("1");
  });

  it("draws the silhouette of the vehicle type and marks the selected one", () => {
    render(<LiveMapView connected rows={[{ ...online, type: "BUS" }, offline]} selectedId="1" />);

    const icon = (position: VehicleRow["position"]) => screen.getByTestId(String(position)).dataset.icon;
    expect(icon(online.position)).toContain("fp-vehicle-icon--bus");
    expect(icon(online.position)).toContain("fp-pin--normal fp-pin--selected");
    expect(icon(offline.position)).toContain("fp-vehicle-icon--pickup");
    expect(icon(offline.position)).not.toContain("fp-pin--selected");
  });

  it("shows every vehicle once, when the first positions arrive", () => {
    const { rerender } = render(<LiveMapView connected rows={[]} />);
    expect(map.fitBounds).not.toHaveBeenCalled();

    rerender(<LiveMapView connected rows={[online, offline]} />);
    rerender(<LiveMapView connected rows={[{ ...online, position: [-0.3, -78.6] }, offline]} />);

    expect(map.fitBounds).toHaveBeenCalledOnce();
    expect(map.fitBounds).toHaveBeenCalledWith([online.position, offline.position], expect.anything());
  });

  it("follows the selected vehicle", () => {
    render(<LiveMapView connected rows={[online, offline]} selectedId="2" />);

    expect(map.flyTo).toHaveBeenCalledWith([-0.21, -78.51], 16, expect.anything());
    expect(screen.getByRole("button", { name: "Follow PBB-5678" })).toBeTruthy();
  });

  it("does not render again a marker whose vehicle did not change", () => {
    const onSelect = vi.fn();
    const { rerender } = render(<LiveMapView connected rows={[online, offline]} onSelect={onSelect} />);
    const unchanged = String(offline.position);
    expect(renders.get(unchanged)).toBe(1);

    rerender(<LiveMapView connected rows={[{ ...online, speed: "45 km/h", position: [-0.25, -78.55] }, offline]} onSelect={onSelect} />);

    expect(renders.get(unchanged)).toBe(1);
    expect(renders.get("-0.25,-78.55")).toBe(1);
  });
});
