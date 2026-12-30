import type { Place, SavedRoute } from "../../model/trips";
import { pathLabel } from "./routeDraft";

export type RouteOrder = "used" | "recent" | "name";

/** From where to where. An empty city is any city. */
export interface RouteQuery {
  from: string;
  to: string;
}

export interface FoundRoute {
  route: SavedRoute;
  /** The route goes there in its other direction. */
  back: boolean;
}

export const ANY_CITY: RouteQuery = { from: "", to: "" };

/** "Quito", of "Avenida Amazonas, Quito". */
const cityOf = ({ name }: Place) => name?.split(", ").at(-1) ?? "";

const byName = (a: SavedRoute, b: SavedRoute) => pathLabel(a).localeCompare(pathLabel(b)) || a.name.localeCompare(b.name);
const byLastUse = (a: SavedRoute, b: SavedRoute) => (b.lastUsedAt ?? "").localeCompare(a.lastUsedAt ?? "") || byName(a, b);

const ORDERS: Record<RouteOrder, typeof byName> = {
  used: (a, b) => (b.trips ?? 0) - (a.trips ?? 0) || byLastUse(a, b),
  recent: byLastUse,
  name: byName,
};

/** The cities of the routes. With a city, only the ones at the other end of its routes. */
export function citiesOf(routes: SavedRoute[], other = ""): string[] {
  const cities = routes.flatMap(({ origin, destination }) => {
    const [start, end] = [cityOf(origin), cityOf(destination)];
    return [...(!other || start === other ? [end] : []), ...(!other || end === other ? [start] : [])];
  });
  return [...new Set(cities)].filter(Boolean).sort((a, b) => a.localeCompare(b));
}

/** A city without a route counts as any city, so a search always finds something. */
export function validQuery(routes: SavedRoute[], { from, to }: RouteQuery): RouteQuery {
  const start = citiesOf(routes).includes(from) ? from : "";
  return { from: start, to: citiesOf(routes, start).includes(to) ? to : "" };
}

/** A route also serves for the way back (FTW-360). */
export function findRoutes(routes: SavedRoute[], { from, to }: RouteQuery, order: RouteOrder = "used"): FoundRoute[] {
  const fits = (start: Place, end: Place) => (!from || cityOf(start) === from) && (!to || cityOf(end) === to);
  return [...routes]
    .sort(ORDERS[order])
    .map((route) => ({ route, back: !fits(route.origin, route.destination) }))
    .filter(({ route, back }) => !back || fits(route.destination, route.origin));
}
