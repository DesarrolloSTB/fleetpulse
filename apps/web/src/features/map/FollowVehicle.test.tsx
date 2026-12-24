import { act, cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, beforeEach, expect, it, vi } from "vitest";
import { FollowVehicle } from "./FollowVehicle";

const map = vi.hoisted(() => ({
  zoom: 12,
  flyTo: vi.fn(),
  panTo: vi.fn(),
  scrollIntoView: vi.fn(),
  listeners: new Map<string, () => void>(),
  getZoom: () => map.zoom,
  // One degree is one pixel, so the numbers of the tests are easy to read.
  project: ([lat, lng]: [number, number]) => ({ add: ([x, y]: [number, number]) => [lat + y, lng + x] }),
  unproject: (point: [number, number]) => point,
  getContainer: () => ({ scrollIntoView: map.scrollIntoView }),
  once: (event: string, listener: () => void) => map.listeners.set(event, listener),
  off: (event: string) => map.listeners.delete(event),
}));

vi.mock("react-leaflet", () => ({
  useMap: () => map,
  useMapEvent: (event: string, listener: () => void) => map.listeners.set(event, listener),
}));

const fire = (event: string) => act(() => map.listeners.get(event)?.());
const at = (lat: number, covered = 0) => <FollowVehicle plate="PBA-1234" position={[lat, -78.5]} covered={covered} />;

beforeEach(() => {
  map.zoom = 12;
  map.listeners.clear();
  vi.clearAllMocks();
});
afterEach(cleanup);

it("flies to the vehicle with zoom and then moves with it", () => {
  const { rerender } = render(at(-0.2));
  expect(map.scrollIntoView).toHaveBeenCalledOnce();
  expect(map.flyTo).toHaveBeenCalledWith([-0.2, -78.5], 16, { duration: 1.2 });

  // It moved during the flight: the flight ends at the new position.
  rerender(at(-0.21));
  expect(map.flyTo).toHaveBeenLastCalledWith([-0.21, -78.5], 16, { duration: 1.2 });
  expect(map.panTo).not.toHaveBeenCalled();

  fire("zoomend");
  rerender(at(-0.22));
  expect(map.flyTo).toHaveBeenCalledTimes(2);
  expect(map.panTo).toHaveBeenCalledWith([-0.22, -78.5]);
});

it("leaves the vehicle beside the panel and not under it", () => {
  render(at(-0.2, 20));
  expect(map.flyTo).toHaveBeenCalledWith([-0.2, -68.5], 16, { duration: 1.2 });
});

it("keeps a closer zoom", () => {
  map.zoom = 18;
  render(at(-0.2));
  expect(map.flyTo).toHaveBeenCalledWith([-0.2, -78.5], 18, { duration: 1.2 });
});

it("stops when the user drags the map and follows again with the button", () => {
  const { rerender } = render(at(-0.2));
  fire("zoomend");
  fire("dragstart");
  rerender(at(-0.21));
  expect(map.panTo).not.toHaveBeenCalled();

  expect(screen.getByRole("button", { name: "Free map" }).getAttribute("aria-pressed")).toBe("true");
  fireEvent.click(screen.getByRole("button", { name: "Follow PBA-1234" }));
  expect(map.flyTo).toHaveBeenLastCalledWith([-0.21, -78.5], 16, { duration: 1.2 });
  expect(screen.getByRole("button", { name: "Follow PBA-1234" }).getAttribute("aria-pressed")).toBe("true");
});
