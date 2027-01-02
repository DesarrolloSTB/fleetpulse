import type { Map, Point } from "leaflet";

/** Distance from the center of the marker to the card, and from the card to what is around, in pixels. */
const GAP = 30;
const MARGIN = 12;

type XY = Pick<Point, "x" | "y">;
type Area = Record<"left" | "top" | "right" | "bottom", number>;

const edge = (selector: string, side: "top" | "bottom" | "left", otherwise: number) =>
  document.querySelector(selector)?.getBoundingClientRect()[side] ?? otherwise;

/** Bottom of the glass bar at the top of the page, which floats over the map; 0 on a page without it. */
export const barBottom = () => edge(".fp-topbar", "bottom", 0);

/** Pixels of the map under that bar, or under the hint of a map window (FTW-342). The band of an SOS moves the map down. */
export const barHeight = (map: Map) =>
  Math.max(edge(".fp-map__hint", "bottom", barBottom()) - map.getContainer().getBoundingClientRect().top, 0);

/** Pixels of the map under the card of a phone. At its top it covers all: then, as in the middle (FTW-328). */
export const sheetHeight = () => Math.min(window.innerHeight - edge(".fp-sheet__panel", "top", window.innerHeight), window.innerHeight / 2);

/** The part of the map that no bar, panel or card of a phone covers, in pixels of the map. */
export function freeArea(map: Map): Area {
  const box = map.getContainer().getBoundingClientRect();
  return {
    left: 0,
    top: barHeight(map),
    right: Math.min(edge(".fp-vehicle-panel.fp-glass", "left", window.innerWidth), box.right) - box.left,
    bottom: Math.min(edge(".fp-tabbar", "top", window.innerHeight), window.innerHeight - sheetHeight(), box.bottom) - box.top,
  };
}

/** The center of the card closest to the wanted one that keeps it inside; in the middle when there is no space. */
function keepIn(center: number, from: number, to: number, size: number) {
  const half = size / 2 + MARGIN;
  if (to - from < 2 * half) return (from + to) / 2;
  return Math.max(from + half, Math.min(center, to - half));
}

/** How far from its marker the card goes: to the side with more space, and never out of the area. */
export function placeCard({ x, y }: XY, area: Area, { width, height }: { width: number; height: number }): XY {
  const across = width / 2 + GAP;
  const along = height / 2 + GAP;
  const sides = [
    { space: x - area.left - width, x: x - across, y },
    { space: area.right - x - width, x: x + across, y },
    { space: y - area.top - height, x, y: y - along },
    { space: area.bottom - y - height, x, y: y + along },
  ];
  const best = sides.reduce((most, side) => (side.space > most.space ? side : most), sides[0]!);
  return {
    x: keepIn(best.x, area.left, area.right, width) - x,
    y: keepIn(best.y, area.top, area.bottom, height) - y,
  };
}
