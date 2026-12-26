import type { CalculationType, SavedRoute, SavedRouteInput } from "../../model/trips";
import { placeLabel } from "../shared/format";

type Point = { lat: number; lon: number };

/** What the person already wrote of a route, with things that can be missing. */
export interface RouteDraft {
  name: string;
  from: string;
  to: string;
  origin: Point | null;
  destination: Point | null;
  type: CalculationType;
}

export const EMPTY_DRAFT: RouteDraft = { name: "", from: "", to: "", origin: null, destination: null, type: "TRUCK" };

export const draftOf = ({ name, origin, destination, calculationType }: SavedRoute): RouteDraft => ({
  name,
  from: origin.name ?? "",
  to: destination.name ?? "",
  origin,
  destination,
  type: calculationType,
});

/** The first tap is the start and the second one the destination. Another one starts again. */
export function withPoint(draft: RouteDraft, point: Point): RouteDraft {
  if (draft.origin && !draft.destination) return { ...draft, destination: point };
  return { ...draft, from: "", to: "", origin: point, destination: null };
}

/** Null while something is missing. Without a name, the route has the names of its two places. */
export function toRouteInput({ name, from, to, origin, destination, type }: RouteDraft): SavedRouteInput | null {
  if (!origin || !destination || !from.trim() || !to.trim()) return null;
  return {
    name: (name.trim() || `${from.trim()} → ${to.trim()}`).slice(0, 120),
    origin: { name: from.trim(), lat: origin.lat, lon: origin.lon },
    destination: { name: to.trim(), lat: destination.lat, lon: destination.lon },
    calculationType: type,
  };
}

/** From where to where, for a route and for a trip. */
export const pathLabel = ({ origin, destination }: Pick<SavedRoute, "origin" | "destination">) =>
  `${placeLabel(origin)} → ${placeLabel(destination)}`;
