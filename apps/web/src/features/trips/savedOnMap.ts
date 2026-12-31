import type { SavedRoute } from "../../model/trips";
import { lineKm, toLine } from "../map/lines";
import { ROUTE_TEXTS } from "../routes/texts";
import type { Language } from "../shared/language";

/** The two ends of a saved route, in the order that the vehicle drives them. */
export const endsOf = (route: SavedRoute, reverse: boolean) =>
  reverse ? { origin: route.destination, destination: route.origin } : { origin: route.origin, destination: route.destination };

/** A saved route on the map of the form. */
export function savedOnMap(route: SavedRoute, reverse: boolean, language: Language) {
  const line = toLine(route.geometry);
  return { ...endsOf(route, reverse), line, hint: `${lineKm(line).toFixed(0)} km · ${ROUTE_TEXTS[language].paths[route.calculationType]}` };
}
