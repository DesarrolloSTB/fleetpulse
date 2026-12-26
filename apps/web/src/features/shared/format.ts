import type { Place } from "../../model/trips";

// The customer page uses the same format, so it lives in the shared package (FTW-286).
export { clockLabel, hourLabel, timeAgo, timeLabel } from "@fleetpulse/ui";

export const placeLabel = (place: Place | null) =>
  place ? (place.name ?? `${place.lat.toFixed(5)}, ${place.lon.toFixed(5)}`) : "Not set";
