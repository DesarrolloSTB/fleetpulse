import type { Place, Trip, TripRoute } from "../../model/trips";
import { placeLabel } from "../shared/format";
import { distanceMeters } from "../map/lines";
import { currentRoute, isAt, nextRoute } from "./tripCard";

type Position = [number, number] | null;

/** A place of the trip, written once (FTW-249). */
export interface TripStop {
  id: string;
  place: Place;
  /** Color of the stop and of the way to it. */
  state: Lowercase<TripRoute["status"]>;
  /** Way between two routes: the vehicle drives without a planned path, for example to load. */
  free?: boolean;
  /** The route that ends here. */
  route?: TripRoute;
  /** Number of the route that starts here, when the last one ended in another place. */
  starts?: number;
  /** The vehicle is on the way to this stop, or waits in it. */
  vehicle?: "moving" | "waiting";
}

const waitingRoute = (trip: Trip) => (trip.status === "ACTIVE" && !currentRoute(trip) ? nextRoute(trip) : undefined);

export function tripStops(trip: Trip, position: Position): TripStop[] {
  const next = waitingRoute(trip);
  const stops: TripStop[] = [];
  trip.routes.forEach((route, index) => {
    let start = stops.at(-1);
    if (!start || !isAt([start.place.lat, start.place.lon], route.origin)) {
      const free = start !== undefined;
      const passed = free ? route.startedAt : trip.startedAt;
      start = { id: `${route.id}-start`, place: route.origin, state: passed ? "arrived" : "planned", free, starts: free ? index + 1 : undefined };
      stops.push(start);
    }
    if (route === next) {
      const waits = (!start.free && start.state === "arrived") || (position !== null && isAt(position, route.origin));
      start.vehicle = waits ? "waiting" : "moving";
      if (start.free) start.state = waits ? "arrived" : "active";
    }
    const state = route.status.toLowerCase() as TripStop["state"];
    stops.push({ id: route.id, place: route.destination, state, route, vehicle: state === "active" ? "moving" : undefined });
  });
  return stops;
}

/** The first thing to read of a trip: where the vehicle goes now. */
export function tripSummary(trip: Trip, stops: TripStop[], position: Position) {
  const total = trip.routes.length;
  const routes = `${total} route${total === 1 ? "" : "s"}`;
  const current = currentRoute(trip);
  const next = waitingRoute(trip);
  if (current) {
    return {
      label: "On the way to",
      place: placeLabel(current.destination),
      customer: current.customerName,
      count: `Route ${trip.routes.indexOf(current) + 1} of ${total}`,
    };
  }
  if (next) {
    const number = trip.routes.indexOf(next) + 1;
    const waits = stops.some((stop) => stop.vehicle === "waiting");
    const away = !waits && position ? `About ${Math.round(distanceMeters(position, next.origin) / 1000)} km away. ` : "";
    return {
      label: waits ? "Waiting in" : `Going to the start of route ${number}`,
      place: placeLabel(next.origin),
      detail: `${away}The route starts alone when the vehicle leaves.`,
      count: `Route ${number} of ${total}`,
    };
  }
  const [first] = trip.routes;
  if (trip.status === "PLANNED" && first) {
    return { label: `From ${placeLabel(first.origin)} to`, place: placeLabel(first.destination), customer: first.customerName, count: routes };
  }
  const arrived = trip.routes.filter((route) => route.status === "ARRIVED");
  const last = arrived.at(-1);
  return { label: last ? "Finished in" : "Ended without arrivals", place: last && placeLabel(last.destination), count: `${arrived.length} of ${routes}` };
}
