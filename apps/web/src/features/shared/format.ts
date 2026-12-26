import type { Place } from "../../model/trips";

// The customer page uses the same format, so it lives in the shared package (FTW-286).
export { clockLabel, hourLabel, timeAgo, timeLabel } from "@fleetpulse/ui";

export const placeLabel = (place: Place | null) =>
  place ? (place.name ?? `${place.lat.toFixed(5)}, ${place.lon.toFixed(5)}`) : "Not set";

/** Letters of the avatar: "Ana Pérez" -> "AP". */
export const initials = (name = "") =>
  name
    .split(" ")
    .map((word) => word.charAt(0))
    .join("")
    .slice(0, 2)
    .toUpperCase();
