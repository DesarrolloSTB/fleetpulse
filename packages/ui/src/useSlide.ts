import { useEffect, useState, type RefObject } from "react";

/** After a longer time without a position, the movement is not drawn at its real speed. */
const MAX_STEP_MS = 20_000;
const SHORT_MS = 250;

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

/** Moves the marker to each new place without jumps (FTW-223). The browser draws it, so nothing runs in each frame. */
export function useSlide(layer: RefObject<Movable | null>, [lat, lng]: [number, number], recordedAt?: string) {
  const [step] = useState(stepTime);
  useEffect(() => {
    const marker = layer.current;
    const duration = step([lat, lng], recordedAt);
    if (!marker || duration === 0) return;
    const parts = [marker.getElement(), marker.getTooltip()?.getElement()]
      .filter((part) => !!part)
      .map((part) => ({ part, before: part.getBoundingClientRect() }));
    marker.setLatLng([lat, lng]);
    for (const { part, before } of parts) {
      part.getAnimations().find((old) => old.id === "slide")?.cancel();
      const now = part.getBoundingClientRect();
      const from = `${before.x - now.x}px ${before.y - now.y}px`;
      part.animate({ translate: [from, "0px 0px"] }, { id: "slide", duration });
    }
  }, [layer, step, lat, lng, recordedAt]);
}
