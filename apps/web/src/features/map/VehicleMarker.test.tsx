import { cleanup, render, waitFor } from "@testing-library/react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { MapContainer } from "react-leaflet";
import { afterEach, beforeAll, expect, it, vi } from "vitest";
import type { MapState } from "@fleetpulse/ui";
import { toVehicleRow, type VehicleRow } from "../vehicles/vehicleRow";
import { VehicleMarker } from "./VehicleMarker";

vi.mock("../../services/addressService", () => ({ fetchAddress: vi.fn(async () => ({ street: "Panamericana Sur", city: "Riobamba" })) }));

const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
const row = {
  ...toVehicleRow({ id: "v1", plate: "ABC-1234", model: "Hino", type: "TRUCK", device: { type: "GT06" } }),
  position: [-0.2, -78.5],
  status: "online",
  kmh: 71.4,
  movement: { moving: true },
} as VehicleRow & { position: [number, number] };

const onMap = (change: Partial<VehicleRow> = {}, state: MapState = "normal", selected = false) => (
  <QueryClientProvider client={client}>
    <MapContainer center={[-0.2, -78.5]} zoom={12}>
      <VehicleMarker accessToken="t" row={{ ...row, ...change, position: row.position }} state={state} selected={selected} onSelect={vi.fn()} />
    </MapContainer>
  </QueryClientProvider>
);
const corner = () => document.querySelector(".fp-pin__state")!;

// jsdom does not draw the movement of the marker.
beforeAll(() => {
  Element.prototype.getAnimations = () => [];
  Element.prototype.animate = vi.fn();
});
afterEach(() => {
  cleanup();
  client.clear();
});

it("shows the speed in the corner while it moves, and then its symbol again", () => {
  const { rerender } = render(onMap());
  const icon = corner();
  expect(icon.getAttribute("data-speed")).toBe("71");
  rerender(onMap({ kmh: 64 }));
  expect(icon.getAttribute("data-speed")).toBe("64");
  // The same element: a new one would start its waves again.
  expect(corner()).toBe(icon);
  rerender(onMap({ kmh: 0, movement: { moving: false } }));
  expect(corner().hasAttribute("data-speed")).toBe(false);
  expect(corner().textContent).toBe("●");
});

it("has no number when it is parked, without signal or with an SOS", () => {
  for (const state of ["parked", "no-signal", "sos"] as const) {
    render(onMap(state === "sos" ? {} : { movement: undefined }, state));
    expect(corner().hasAttribute("data-speed")).toBe(false);
    cleanup();
  }
});

it("shows the street and not the speed in the label of the selected vehicle", async () => {
  render(onMap({}, "normal", true));
  await waitFor(() => expect(document.querySelector(".fp-marker__state")?.textContent).toContain("Panamericana Sur"));
  expect(document.querySelector(".fp-marker__state")?.textContent).not.toContain("71 km/h");
});

it.each([
  ["no-signal", "No signal"],
  ["speeding", "Speeding"],
  ["sos", "SOS"],
] as const)("shows %s instead of the street", (state, text) => {
  client.setQueryData(["vehicle address", row.id], { address: { street: "Panamericana Sur" }, at: row.position });
  render(onMap({}, state, true));
  expect(document.querySelector(".fp-marker__state")?.textContent).toContain(text);
  expect(document.querySelector(".fp-marker__state")?.textContent).not.toContain("Panamericana Sur");
});
