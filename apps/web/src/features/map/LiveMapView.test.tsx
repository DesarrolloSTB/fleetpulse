import { render, screen } from "@testing-library/react";
import type { ReactNode } from "react";
import { describe, expect, it, vi } from "vitest";
import type { VehicleRow } from "../vehicles/vehicleRow";
import { LiveMapView } from "./LiveMapView";

// jsdom cannot draw Leaflet SVG layers: the map pieces only render their children here.
vi.mock("react-leaflet", () => {
  const Box = ({ children }: { children?: ReactNode }) => <div>{children}</div>;
  return { MapContainer: Box, CircleMarker: Box, Tooltip: Box, TileLayer: () => null };
});

const row = (id: string, plate: string, status: VehicleRow["status"], position: VehicleRow["position"]): VehicleRow => ({
  id,
  plate,
  model: "Hilux",
  deviceType: "OSMAND",
  status,
  speed: "???",
  lastPosition: "???",
  position,
});

describe("LiveMapView", () => {
  it("draws a marker with its state for each vehicle that reported", () => {
    render(
      <LiveMapView
        connected={false}
        rows={[row("1", "PBA-1234", "online", [-0.2, -78.5]), row("2", "PBB-5678", "offline", [-0.21, -78.51]), row("3", "PBC-9", "no-data", null)]}
      />,
    );

    expect(screen.getByRole("status").textContent).toContain("Reconnecting");
    expect(screen.getByText("PBA-1234").closest(".fp-map-state--normal")).not.toBeNull();
    expect(screen.getByText("PBB-5678").closest(".fp-map-state--no-signal")).not.toBeNull();
    expect(screen.queryByText("PBC-9")).toBeNull();
  });
});
