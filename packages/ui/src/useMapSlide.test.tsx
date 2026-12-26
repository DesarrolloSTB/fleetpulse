import { cleanup, renderHook } from "@testing-library/react";
import { afterEach, expect, it, vi } from "vitest";
import { useMapSlide } from "./useMapSlide";

afterEach(cleanup);

/** A map with its pane at 100, 50. The slide of the pane adds 20 pixels until it is canceled. */
function mapAt() {
  const container = document.createElement("div");
  const pane = document.createElement("div");
  const place = { x: 100, y: 50 };
  const sliding = { id: "slide", cancel: vi.fn(() => (place.x -= 20)) } as unknown as Animation;
  let animations: Animation[] = [];
  pane.getBoundingClientRect = () => ({ ...place }) as DOMRect;
  pane.getAnimations = () => animations;
  pane.animate = vi.fn(() => {
    place.x += 20;
    animations = [sliding];
    return sliding;
  });
  const map = {
    getContainer: () => container,
    getPane: () => pane,
    panTo: vi.fn((_place: string) => (place.x -= 30)),
    panBy: vi.fn(),
  };
  return { map, pane, container, sliding };
}

it("moves the map in steps, without the animation of Leaflet", () => {
  const { map, pane } = mapAt();
  const { result } = renderHook(() => useMapSlide(map));
  result.current("the vehicle", 5_500);
  expect(map.panTo).toHaveBeenCalledWith("the vehicle", { animate: false });
  expect(pane.animate).toHaveBeenCalledWith(
    { translate: ["30px 0px", "0px 0px"] },
    { id: "slide", duration: 5_500, easing: "steps(60)" },
  );
});

it("stops where it is seen when a finger touches the map", () => {
  const { map, container, sliding } = mapAt();
  const { result, unmount } = renderHook(() => useMapSlide(map));
  container.dispatchEvent(new Event("pointerdown"));
  expect(map.panBy).not.toHaveBeenCalled();

  result.current("the vehicle", 5_500);
  container.dispatchEvent(new Event("pointerdown"));
  expect(sliding.cancel).toHaveBeenCalledOnce();
  expect(map.panBy).toHaveBeenCalledWith([-20, 0], { animate: false });

  unmount();
  container.dispatchEvent(new Event("pointerdown"));
  expect(map.panBy).toHaveBeenCalledOnce();
});
