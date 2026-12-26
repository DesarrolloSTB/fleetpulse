import type { LatLngTuple, Map } from "leaflet";
import { freeArea } from "./placeCard";

const EDGE = 40;
/** What the list of a map page covers on a computer, in pixels. */
const LIST = 424;

export interface CoveredMap {
  /** A phone: the list is a card under the map. */
  small: boolean;
  /** Pixels that something covers at the right and at the bottom. */
  right?: number;
  below?: number;
  maxZoom?: number;
  animate: boolean;
}

/** Puts the places in the part of the map that the bar, the list and the rest leave free (FTW-279). */
export function showPlaces(map: Map, places: LatLngTuple[], { small, right = 0, below = 0, maxZoom, animate }: CoveredMap) {
  const top = freeArea(map).top + EDGE;
  const size = map.getSize();
  // On a small computer what is at the right hides the list.
  const left = small || size.x < LIST + right + 4 * EDGE ? 0 : LIST;
  map.flyToBounds(places, {
    paddingTopLeft: [left + EDGE, top],
    // On a small screen some map must stay.
    paddingBottomRight: [right + EDGE, Math.max(0, Math.min(below, size.y - top - 2 * EDGE)) + EDGE],
    maxZoom,
    duration: 0.9,
    animate: animate && !window.matchMedia("(prefers-reduced-motion: reduce)").matches,
  });
}
