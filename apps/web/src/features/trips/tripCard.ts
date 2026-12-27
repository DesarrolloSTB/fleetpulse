import { ApiError } from "../../services/apiClient";
import type { TripRoute } from "../../model/trips";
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

/** Warning of a confirmation: more than 200 m from the start of the next route, or from the end of the current one. */
export function farWarning(route: TripRoute, position: [number, number] | null, language: Language = "en"): string | null {
  const { farFromStart, farFromDestination } = TRIP_DIALOG_TEXTS[language];
  const [place, warning] = route.status === "PLANNED" ? [route.origin, farFromStart] : [route.destination, farFromDestination];
  if (position === null || isAt(position, place)) return null;
  return warning(decimal(distanceMeters(position, place) / 1000, language));
}
