import { cleanup, render, screen } from "@testing-library/react";
import type { ReactNode } from "react";
import { afterEach, expect, it, vi } from "vitest";
import { BaseMap } from "./BaseMap";

const zoom = vi.hoisted(() => document.createElement("div"));
const map = vi.hoisted(() => ({
  invalidateSize: vi.fn(),
  getContainer: () => document.body,
  zoomControl: { getContainer: () => zoom },
}));

vi.mock("react-leaflet", () => ({
  MapContainer: ({ children }: { children?: ReactNode }) => <div>{children}</div>,
  TileLayer: () => null,
  useMap: () => map,
}));

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

it("tells Leaflet when a side panel changes the size of the map", () => {
  // The glass of the zoom buttons has its own observer.
  const resizes: (() => void)[] = [];
  const disconnect = vi.fn();
  vi.stubGlobal("ResizeObserver", class {
    constructor(callback: () => void) { resizes.push(callback); }
    observe = vi.fn();
    disconnect = disconnect;
  });
  const { unmount } = render(<BaseMap center={[0, 0]} zoom={12}><p>marker</p></BaseMap>);

  resizes.forEach((resize) => resize());
  expect(screen.getByText("marker")).toBeTruthy();
  expect(map.invalidateSize).toHaveBeenCalledOnce();
  unmount();
  expect(disconnect).toHaveBeenCalledTimes(resizes.length);
});

it("gives the glass to the zoom buttons of Leaflet (FTW-240)", () => {
  vi.stubGlobal("ResizeObserver", class {
    observe = vi.fn();
    disconnect = vi.fn();
  });
  render(<BaseMap center={[0, 0]} zoom={12}>{null}</BaseMap>);
  expect(zoom.className).toBe("fp-glass");
});
