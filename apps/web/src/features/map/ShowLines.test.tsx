import { afterEach, expect, it, vi } from "vitest";
import { cleanup, render } from "@testing-library/react";
import { ShowLines } from "./ShowLines";
import { showPlaces } from "./showPlaces";

const map = vi.hoisted(() => {
  const listeners = new Set<() => void>();
  return {
    y: 0,
    getSize: () => ({ x: 390, y: map.y }),
    on: (_event: string, listener: () => void) => listeners.add(listener),
    off: (_event: string, listener: () => void) => listeners.delete(listener),
    resize(y: number) {
      map.y = y;
      listeners.forEach((listener) => listener());
    },
  };
});
vi.mock("react-leaflet", () => ({ useMap: () => map }));
vi.mock("./showPlaces");
vi.mock("@fleetpulse/ui", async (original) => ({ ...(await original<object>()), usePhone: () => true }));

afterEach(cleanup);

it("waits until the window has its size, and shows each view once", () => {
  const { rerender } = render(<ShowLines lines={[[[1, 2]]]} view="quito" />);
  expect(showPlaces).not.toHaveBeenCalled();

  map.resize(800);
  expect(showPlaces).toHaveBeenLastCalledWith(map, [[1, 2]], { small: true, below: 400, maxZoom: 14, animate: false });
  // The keyboard of a phone changes the size again: the map stays.
  map.resize(500);
  expect(showPlaces).toHaveBeenCalledTimes(1);

  rerender(<ShowLines lines={[[[3, 4]]]} view="cuenca" />);
  expect(showPlaces).toHaveBeenLastCalledWith(map, [[3, 4]], { small: true, below: 250, maxZoom: 14, animate: true });
});
