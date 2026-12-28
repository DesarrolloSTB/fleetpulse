import { useEffect, useState, type RefObject } from "react";

/**
 * After a longer time without a position, the movement is not drawn at its real speed. The GPS of a truck sends each 30
 * seconds on a straight road (FTW-356).
 */
const MAX_STEP_MS = 45_000;
const SHORT_MS = 250;
/** Between two steps nothing changes on the screen, and each drawing uses battery (FTW-327). */
const STEPS_PER_PIXEL = 2;
const STEPS_PER_SECOND = 60;

/** The parts of a Leaflet marker that are used here: this package does not need Leaflet. */
export interface Movable {
  getElement(): Element | null | undefined;
  getTooltip(): { getElement(): Element | null | undefined } | null | undefined;
  setLatLng(place: [number, number]): unknown;
}

/**
 * Milliseconds that the movement to a new place takes: the time between the last two positions, and 10 % more, so the
 * vehicle does not stop between them. It is 0 when the place is the same.
 */
export function stepTime() {
  let last = { place: "", at: 0 };
  return ([lat, lng]: [number, number], recordedAt = "") => {
    const next = { place: `${lat},${lng}`, at: Date.parse(recordedAt) };
    const passed = next.at - last.at;
    const moved = next.place !== last.place;
    last = next;
    if (!moved) return 0;
    return passed > 0 && passed < MAX_STEP_MS ? passed * 1.1 : SHORT_MS;
  };
}

/** Steps of half a pixel, and never more than the eye needs. */
export function stepsOf(x: number, y: number, duration: number) {
  return Math.ceil(Math.min(Math.hypot(x, y) * STEPS_PER_PIXEL, (duration / 1000) * STEPS_PER_SECOND)) || 1;
}

export const findSlide = (part: Element) => part.getAnimations().find((animation) => animation.id === "slide");

/** Draws the way of each part from where it is seen to its new place. The browser does it: no code runs in each frame. */
export function slide(parts: (Element | null | undefined)[], duration: number, move: () => unknown) {
  const seen = parts.filter((part) => !!part).map((part) => ({ part, before: part.getBoundingClientRect() }));
  move();
  for (const { part, before } of seen) {
    findSlide(part)?.cancel();
    const now = part.getBoundingClientRect();
    const [x, y] = [before.x - now.x, before.y - now.y];
    const easing = `steps(${stepsOf(x, y, duration)})`;
    part.animate({ translate: [`${x}px ${y}px`, "0px 0px"] }, { id: "slide", duration, easing });
  }
}

/** Moves the marker to each new place without jumps (FTW-223). */
export function useSlide(layer: RefObject<Movable | null>, [lat, lng]: [number, number], recordedAt?: string) {
  const [step] = useState(stepTime);
  useEffect(() => {
    const marker = layer.current;
    const duration = step([lat, lng], recordedAt);
    if (!marker || duration === 0) return;
    slide([marker.getElement(), marker.getTooltip()?.getElement()], duration, () => marker.setLatLng([lat, lng]));
  }, [layer, step, lat, lng, recordedAt]);
}
