import { ApiError } from "../../services/apiClient";
import type { Trip, TripRoute } from "../../model/trips";
import { distanceMeters } from "../map/lines";
import { decimal } from "../shared/format";
import type { Language } from "../shared/language";
import { SHARED_TEXTS } from "../shared/texts";
import { TRIP_DIALOG_TEXTS } from "./dialogTexts";

const FAR_METERS = 200;

export function errorMessage(error: unknown, language: Language): string {
  const t = TRIP_DIALOG_TEXTS[language];
  switch (error instanceof ApiError ? error.code : undefined) {
    case "TRIP_NOT_FOUND":
      return t.tripNotFound;
    case "INVALID_TRIP_STATUS":
      return t.statusChanged;
    case "VEHICLE_HAS_ACTIVE_TRIP":
      return t.hasActiveTrip;
    case "ACCOUNT_READ_ONLY":
      return SHARED_TEXTS[language].readOnly;
    default:
      return t.notUpdated;
  }
}

/** The same 200 m of core-api. */
const isAt = (position: [number, number], place: { lat: number; lon: number }) =>
  distanceMeters(position, place) < FAR_METERS;

/** The ACTIVE trip of the vehicle, or else its earliest PLANNED trip. */
export function tripFor(trips: Trip[], vehicleId: string): Trip | undefined {
  const mine = trips.filter((trip) => trip.vehicleId === vehicleId);
  const byCreation = (a: Trip, b: Trip) => Date.parse(a.createdAt) - Date.parse(b.createdAt);
  return mine.find((trip) => trip.status === "ACTIVE") ?? mine.filter((trip) => trip.status === "PLANNED").sort(byCreation)[0];
}

/** Warning of a confirmation: more than 200 m from the start of the next route, or from the end of the current one. */
export function farWarning(route: TripRoute, position: [number, number] | null, language: Language = "en"): string | null {
  const { farFromStart, farFromDestination } = TRIP_DIALOG_TEXTS[language];
  const [place, warning] = route.status === "PLANNED" ? [route.origin, farFromStart] : [route.destination, farFromDestination];
  if (position === null || isAt(position, place)) return null;
  return warning(decimal(distanceMeters(position, place) / 1000, language));
}

const currentRoute = (trip: Trip) => trip.routes.find((route) => route.status === "ACTIVE");
const nextRoute = (trip: Trip) => trip.routes.find((route) => route.status === "PLANNED");

/** What the driver does now: arrive with the current trip, or start the next one. And what comes after. */
export function driverStep(trip: Trip) {
  const route = currentRoute(trip) ?? nextRoute(trip);
  if (!route) return undefined;
  const after = trip.routes.filter((other) => other.status === "PLANNED" && other !== route);
  const action = route.status === "ACTIVE" ? ("arrive" as const) : ("start" as const);
  return { route, after, action };
}
