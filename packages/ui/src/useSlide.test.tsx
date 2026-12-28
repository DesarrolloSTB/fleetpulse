import { cleanup, render } from "@testing-library/react";
import { afterEach, expect, it, vi } from "vitest";
import { stepTime, stepsOf, useSlide, type Movable } from "./useSlide";

afterEach(cleanup);
const time = (seconds: number) => new Date(seconds * 1000).toISOString();

it("takes the time between two positions, and a short time after a long silence", () => {
  const step = stepTime();
  expect(step([0, 0], time(100))).toBe(250);
  expect(step([0, 1], time(110))).toBe(11_000);
  expect(step([0, 1], time(120))).toBe(0);
  expect(step([0, 2], time(125))).toBe(5_500);
  expect(step([0, 3], time(161))).toBeCloseTo(39_600);
  expect(step([0, 5], time(206))).toBe(250);
  expect(step([0, 4])).toBe(250);
});

it("draws one step for each half pixel, and 60 per second at most", () => {
  expect(stepsOf(24, 32, 10_000)).toBe(80);
  expect(stepsOf(900, 0, 5_000)).toBe(300);
  expect(stepsOf(0, 0, 5_000)).toBe(1);
});

it("moves the marker and its label from where they are seen to the new place", () => {
  const place = { x: 100, y: 50 };
  const part = () => {
    const element = document.createElement("div");
    element.getBoundingClientRect = () => ({ ...place }) as DOMRect;
    element.animate = vi.fn();
    element.getAnimations = () => [old];
    return element;
  };
  const old = { id: "slide", cancel: vi.fn() } as unknown as Animation;
  const [pin, label] = [part(), part()];
  const marker: Movable = {
    getElement: () => pin,
    getTooltip: () => ({ getElement: () => label }),
    setLatLng: vi.fn(() => Object.assign(place, { x: 130, y: 40 })),
  };
  const Marker = ({ at, seconds }: { at: [number, number]; seconds: number }) => {
    useSlide({ current: marker }, at, time(seconds));
    return null;
  };
  const { rerender } = render(<Marker at={[0, 0]} seconds={100} />);
  Object.assign(place, { x: 100, y: 50 });
  rerender(<Marker at={[1, 1]} seconds={105} />);

  expect(marker.setLatLng).toHaveBeenLastCalledWith([1, 1]);
  expect(old.cancel).toHaveBeenCalled();
  for (const element of [pin, label]) {
    expect(element.animate).toHaveBeenLastCalledWith(
      { translate: ["-30px 10px", "0px 0px"] },
      { id: "slide", duration: 5_500, easing: "steps(64)" },
    );
  }
});
