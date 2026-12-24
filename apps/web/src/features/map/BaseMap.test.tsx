import { cleanup, render, screen } from "@testing-library/react";
import type { ReactNode } from "react";
import { afterEach, expect, it, vi } from "vitest";
import { BaseMap } from "./BaseMap";

const map = vi.hoisted(() => ({ invalidateSize: vi.fn(), getContainer: () => document.body }));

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
  let resize = () => {};
  const disconnect = vi.fn();
  vi.stubGlobal("ResizeObserver", class {
    constructor(callback: () => void) { resize = callback; }
    observe = vi.fn();
    disconnect = disconnect;
  });
  const { unmount } = render(<BaseMap center={[0, 0]} zoom={12}><p>marker</p></BaseMap>);

  resize();
  expect(screen.getByText("marker")).toBeTruthy();
  expect(map.invalidateSize).toHaveBeenCalledOnce();
  unmount();
  expect(disconnect).toHaveBeenCalledOnce();
});
