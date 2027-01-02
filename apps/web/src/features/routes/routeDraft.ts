import type { CalculationType, Place, SavedRoute, SavedRouteInput } from "../../model/trips";
import type { PlaceAddress } from "../../services/addressService";
import type { FoundPlace } from "../../services/placeService";
import { placeLabel } from "../shared/format";

export type End = "origin" | "destination";
export type Point = { lat: number; lon: number };

/** An end of a route. Without a name it has the one of its address. */
export interface RoutePlace extends Point {
  name?: string | null;
  city?: string;
  /** It came from the search, so the map has to go there. */
  found?: boolean;
}

/** A place that the system knows, and why a trip can start there (FTW-357). */
export interface KnownStart {
  why: string;
  place: RoutePlace;
}

/** What the person already chose of a route. Without a name, the route has the one of its two places. */
export interface RouteDraft {
  name: string | null;
  origin: RoutePlace | null;
  destination: RoutePlace | null;
  type: CalculationType;
}

export const EMPTY_DRAFT: RouteDraft = { name: null, origin: null, destination: null, type: "TRUCK" };

export const draftOf = ({ name, origin, destination, calculationType }: SavedRoute): RouteDraft => ({
  name,
  origin,
  destination,
  type: calculationType,
});

/** The names of the services can be long, and the server takes 80 letters. */
const joined = (...parts: (string | undefined)[]) => [...new Set(parts.filter(Boolean))].join(", ").slice(0, 80);

/** "Avenida Amazonas, Quito". The province only says which place it is in the list. */
export const placeOf = ({ name, city, lat, lon }: FoundPlace): RoutePlace => ({
  name: joined(name, city),
  city: city ?? name,
  lat,
  lon,
  found: true,
});

/** An end with the name that the person reads: the chosen one, or the street and the city of its address. */
export const named = (place: RoutePlace | null, address?: PlaceAddress): RoutePlace | null =>
  place && {
    ...place,
    name: place.name || joined(address?.street ?? address?.nearPlace, address?.city),
    city: place.city ?? address?.city,
  };

/** The end that the next tap on the map sets. Null when there is nothing left to set. */
export function nextEnd({ origin, destination }: RouteDraft, chosen: End | null): End | null {
  if (chosen) return chosen;
  if (!origin) return "origin";
  return destination ? null : "destination";
}

/** "Tulcán - Quito". Two places of the same city have their complete names. */
export function routeName(origin: RoutePlace | null, destination: RoutePlace | null): string {
  if (!origin?.name || !destination?.name) return "";
  const cities = origin.city && destination.city && origin.city !== destination.city;
  return (cities ? `${origin.city} - ${destination.city}` : `${origin.name} - ${destination.name}`).slice(0, 120);
}

/** Null while something is missing. The two places come with their names. */
export function toRouteInput({ name, origin, destination, type }: RouteDraft): SavedRouteInput | null {
  if (!origin || !destination) return null;
  const from = { name: origin.name?.trim() ?? "", lat: origin.lat, lon: origin.lon };
  const to = { name: destination.name?.trim() ?? "", lat: destination.lat, lon: destination.lon };
  if (!from.name || !to.name) return null;
  return {
    name: name?.trim() || routeName({ ...origin, ...from }, { ...destination, ...to }),
    origin: from,
    destination: to,
    calculationType: type,
  };
}

/** From where to where in a text. A screen draws it with RoutePath. */
export const pathLabel = ({ origin, destination }: Pick<SavedRoute, "origin" | "destination">) =>
  `${placeLabel(origin)} - ${placeLabel(destination)}`;

/** A name saved before FTW-378 has the arrow of the keyboard. */
export const savedName = (name: string) => name.replace(" → ", " - ");

/** The name of a route, when it says more than its two places. */
export const ownName = (route: SavedRoute) => (savedName(route.name) === pathLabel(route) ? "" : savedName(route.name));
