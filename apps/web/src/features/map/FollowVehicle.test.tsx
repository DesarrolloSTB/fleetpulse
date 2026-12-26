import { act, cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, beforeEach, expect, it, vi } from "vitest";
import { FollowVehicle } from "./FollowVehicle";

const map = vi.hoisted(() => ({
  zoom: 12,
  top: 0,
  flyTo: vi.fn(),
  flyToBounds: vi.fn(),
  panTo: vi.fn(),
  listeners: new Map<string, () => void>(),
  getZoom: () => map.zoom,
  // One degree is one pixel, so the numbers of the tests are easy to read. The control covers 76 at the bottom: 38 more.
  project: ([lat, lng]: [number, number]) => ({ add: ([x, y]: [number, number]) => [lat + y, lng + x] }),
  unproject: (point: [number, number]) => point,
  getContainer: () => ({ getBoundingClientRect: () => ({ top: map.top }), addEventListener: vi.fn(), removeEventListener: vi.fn() }),
  pane: { animate: vi.fn(), getAnimations: () => [], getBoundingClientRect: () => ({ x: 0, y: 0 }) },
  getPane: () => map.pane,
  once: (event: string, listener: () => void) => map.listeners.set(event, listener),
  off: (event: string) => map.listeners.delete(event),
}));

vi.mock("react-leaflet", () => ({
  useMap: () => map,
  useMapEvent: (event: string, listener: () => void) => map.listeners.set(event, listener),
}));

const fire = (event: string) => act(() => map.listeners.get(event)?.());
const at = (lat: number, covered = 0, second = 0) => (
  <FollowVehicle position={[lat, -78.5]} recordedAt={`2026-12-25T10:00:0${second}Z`} covered={covered} />
);

beforeEach(() => {
  map.zoom = 12;
  map.listeners.clear();
  vi.clearAllMocks();
});
afterEach(cleanup);

it("flies to the vehicle with zoom and then moves with it", () => {
  const { rerender } = render(at(-0.2));
  expect(map.flyTo).toHaveBeenCalledWith([37.8, -78.5], 16, { duration: 1.2 });

  // It moved during the flight: the flight ends at the new position.
  rerender(at(-0.21));
  expect(map.flyTo).toHaveBeenLastCalledWith([37.79, -78.5], 16, { duration: 1.2 });
  expect(map.panTo).not.toHaveBeenCalled();

  fire("zoomend");
  rerender(at(-0.22, 0, 5));
  expect(map.flyTo).toHaveBeenCalledTimes(2);
  // As long as the marker takes to the same place, at the same speed (FTW-223).
  expect(map.panTo).toHaveBeenCalledWith([37.78, -78.5], { animate: false });
  expect(map.pane.animate).toHaveBeenCalledWith(expect.anything(), expect.objectContaining({ duration: 5_500 }));
});

it("leaves the vehicle beside the panel and not under it", () => {
  render(at(-0.2, 20));
  expect(map.flyTo).toHaveBeenCalledWith([37.8, -68.5], 16, { duration: 1.2 });
});

it("leaves the vehicle in the middle of the map under the top bar", () => {
  document.body.insertAdjacentHTML("beforeend", '<header class="fp-topbar"></header>');
  const bar = document.querySelector(".fp-topbar")!;
  vi.spyOn(bar, "getBoundingClientRect").mockReturnValue({ bottom: 76 } as DOMRect);
  render(at(-0.2));
  expect(map.flyTo).toHaveBeenCalledWith([-0.2, -78.5], 16, { duration: 1.2 });
  cleanup();

  // The band of an SOS moves the map down, and the bar covers the same part of it.
  map.top = 60;
  vi.spyOn(bar, "getBoundingClientRect").mockReturnValue({ bottom: 136 } as DOMRect);
  render(at(-0.2));
  expect(map.flyTo).toHaveBeenLastCalledWith([-0.2, -78.5], 16, { duration: 1.2 });
  map.top = 0;
  bar.remove();
});

it("leaves the vehicle above the card of a phone, also when the card covers all the map", () => {
  document.body.insertAdjacentHTML("beforeend", '<section class="fp-sheet__panel"></section>');
  const card = document.querySelector(".fp-sheet__panel")!;
  const top = vi.spyOn(card, "getBoundingClientRect").mockReturnValue({ top: window.innerHeight - 100 } as DOMRect);
  render(at(-0.2));
  expect(map.flyTo).toHaveBeenLastCalledWith([49.8, -78.5], 16, { duration: 1.2 });
  cleanup();
  top.mockReturnValue({ top: 0 } as DOMRect);
  render(at(-0.2));
  expect(map.flyTo).toHaveBeenLastCalledWith([window.innerHeight / 4 - 0.2, -78.5], 16, { duration: 1.2 });
  card.remove();
});

it("keeps a closer zoom", () => {
  map.zoom = 18;
  render(at(-0.2));
  expect(map.flyTo).toHaveBeenCalledWith([37.8, -78.5], 18, { duration: 1.2 });
});

it("stops when the user drags the map and follows again with the button", () => {
  const { rerender } = render(at(-0.2));
  fire("zoomend");
  fire("dragstart");
  rerender(at(-0.21));
  expect(map.panTo).not.toHaveBeenCalled();

  expect(screen.getByRole("button", { name: "Free map" }).getAttribute("aria-pressed")).toBe("true");
  fireEvent.click(screen.getByRole("button", { name: "Follow" }));
  expect(map.flyTo).toHaveBeenLastCalledWith([37.79, -78.5], 16, { duration: 1.2 });
  expect(screen.getByRole("button", { name: "Follow" }).getAttribute("aria-pressed")).toBe("true");
});

it("shows all the route first, and follows the vehicle when the user asks", () => {
  vi.stubGlobal("matchMedia", () => ({ matches: false }));
  const route: [number, number][] = [[-0.2, -78.5], [-2.9, -79]];
  const { rerender } = render(<FollowVehicle position={[-0.2, -78.5]} covered={300} route={route} />);
  expect(map.flyToBounds).toHaveBeenCalledWith(route, expect.objectContaining({ paddingBottomRight: [348, 124] }));
  expect(map.flyTo).not.toHaveBeenCalled();

  // The vehicle moves: the map does not.
  rerender(<FollowVehicle position={[-0.3, -78.5]} covered={300} route={route} />);
  expect(map.flyToBounds).toHaveBeenCalledTimes(1);

  fireEvent.click(screen.getByRole("button", { name: "Follow" }));
  expect(map.flyTo).toHaveBeenCalledOnce();

  // The trip ends while the map shows it.
  fireEvent.click(screen.getByRole("button", { name: "Route" }));
  rerender(<FollowVehicle position={[-0.3, -78.5]} covered={300} />);
  expect(screen.queryByRole("button", { name: "Route" })).toBeNull();
  expect(screen.getByRole("button", { name: "Follow" }).getAttribute("aria-pressed")).toBe("true");
});

it("shows the route when it arrives after the vehicle was selected, but not if the user already moved the map", () => {
  const route: [number, number][] = [[-0.2, -78.5], [-2.9, -79]];
  const late = (line?: [number, number][]) => <FollowVehicle position={[-0.2, -78.5]} covered={0} route={line} />;
  const { rerender } = render(late());
  rerender(late(route));
  expect(map.flyToBounds).toHaveBeenCalledTimes(1);
  expect(screen.getByRole("button", { name: "Route" }).getAttribute("aria-pressed")).toBe("true");
  cleanup();

  const moved = render(late());
  fire("dragstart");
  moved.rerender(late(route));
  expect(map.flyToBounds).toHaveBeenCalledTimes(1);
});
