import { render, screen, fireEvent, cleanup } from "@testing-library/react";
import type { ReactNode } from "react";
import { afterEach, describe, expect, it, vi } from "vitest";
import type { VehicleRow } from "../vehicles/vehicleRow";
import { LiveMapView } from "./LiveMapView";

const leaflet = vi.hoisted(() => ({ setView: vi.fn(), renders: new Map<string, number>() }));

// jsdom cannot draw Leaflet SVG layers: the map pieces only render their children here.
vi.mock("react-leaflet", () => {
  const Box = ({ children, eventHandlers }: { children?: ReactNode; eventHandlers?: { click?: () => void } }) => (
    <div onClick={eventHandlers?.click}>{children}</div>
  );
  const Marker = ({ children, eventHandlers, center }: { children?: ReactNode; eventHandlers?: { click?: () => void }; center: [number, number] }) => {
    const key = center.join(",");
    leaflet.renders.set(key, (leaflet.renders.get(key) ?? 0) + 1);
    return <div onClick={eventHandlers?.click}>{children}</div>;
  };
  return { MapContainer: Box, CircleMarker: Marker, Tooltip: Box, TileLayer: () => null, useMap: () => leaflet };
});

const row = (id: string, plate: string, status: VehicleRow["status"], position: VehicleRow["position"]): VehicleRow => ({
  id,
  plate,
  model: "Hilux",
  deviceType: "OSMAND",
  status,
  speed: "40 km/h",
  lastPosition: "10/12/26, 10:05 AM",
  position,
  ignition: null,
});

const online = row("1", "PBA-1234", "online", [-0.2, -78.5]);
const offline = row("2", "PBB-5678", "offline", [-0.21, -78.51]);
const parked = row("4", "PDD-12", "parked", [-0.22, -78.52]);

describe("LiveMapView", () => {
  afterEach(() => {
    cleanup();
    leaflet.setView.mockClear();
    leaflet.renders.clear();
  });

  it("draws a marker with its state for each vehicle that reported", () => {
    render(<LiveMapView connected={false} rows={[online, offline, parked, row("3", "PBC-9", "no-data", null)]} />);

    expect(screen.getByRole("status").textContent).toContain("Reconnecting");
    expect(screen.getByText("PBA-1234").closest(".fp-map-state--normal")).not.toBeNull();
    expect(screen.getByText("PBB-5678").closest(".fp-map-state--no-signal")).not.toBeNull();
    expect(screen.getByText("PDD-12").closest(".fp-map-state--parked")).not.toBeNull();
    expect(screen.queryByText("PBC-9")).toBeNull();
  });

  it("shows plate, speed and last update in the hover card of a marker", () => {
    render(<LiveMapView connected rows={[online]} />);

    const card = screen.getByText("PBA-1234").closest(".fp-marker__card");
    expect(card?.textContent).toContain("40 km/h");
    expect(card?.textContent).toContain("10/12/26, 10:05 AM");
  });

  it("shows both times in the stopped marker and includes the state in the legend", () => {
    const stopped = { ...online, status: "stopped", stoppedAt: "10/12/26, 11:00 AM" } as const;
    render(<LiveMapView connected rows={[stopped]} />);
    const marker = screen.getByText(online.plate).closest(".fp-map-state--stopped");
    const card = marker?.closest(".fp-marker__card");
    expect(card?.textContent).toContain(`Tracking stopped · ${stopped.stoppedAt}`);
    expect(card?.textContent).toContain(`Last position · ${online.lastPosition}`);
    expect(screen.getByText("Tracking stopped").closest("li")).not.toBeNull();
  });

  it("selects the vehicle of the marker that is clicked", () => {
    const onSelect = vi.fn();
    render(<LiveMapView connected rows={[online]} selectedId={null} onSelect={onSelect} />);

    fireEvent.click(screen.getByText("PBA-1234"));

    expect(onSelect).toHaveBeenCalledWith("1");
  });

  it("centers the map on the selected vehicle", () => {
    render(<LiveMapView connected rows={[online, offline]} selectedId="2" />);

    expect(leaflet.setView).toHaveBeenCalledWith([-0.21, -78.51]);
  });

  it("centers the map only when the selected coordinates change", () => {
    const { rerender } = render(<LiveMapView connected rows={[online, offline]} selectedId="2" />);
    expect(leaflet.setView).toHaveBeenCalledTimes(1);

    rerender(<LiveMapView connected rows={[online, { ...offline, speed: "50 km/h" }]} selectedId="2" />);
    expect(leaflet.setView).toHaveBeenCalledTimes(1);

    rerender(<LiveMapView connected rows={[online, { ...offline, position: [-0.22, -78.52] }]} selectedId="2" />);
    expect(leaflet.setView).toHaveBeenCalledTimes(2);
    expect(leaflet.setView).toHaveBeenLastCalledWith([-0.22, -78.52]);
  });

  it("does not render again a marker whose vehicle did not change", () => {
    const onSelect = vi.fn();
    const { rerender } = render(<LiveMapView connected rows={[online, offline]} onSelect={onSelect} />);
    const unchanged = String(offline.position);
    expect(leaflet.renders.get(unchanged)).toBe(1);

    rerender(<LiveMapView connected rows={[{ ...online, speed: "45 km/h", position: [-0.25, -78.55] }, offline]} onSelect={onSelect} />);

    expect(leaflet.renders.get(unchanged)).toBe(1);
    expect(leaflet.renders.get("-0.25,-78.55")).toBe(1);
  });
});
