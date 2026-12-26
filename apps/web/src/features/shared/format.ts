import type { Place } from "../../model/trips";
import type { PlaceAddress } from "../../services/addressService";

// The customer page uses the same format, so it lives in the shared package (FTW-286).
export { clockLabel, hourLabel, timeAgo, timeLabel } from "@fleetpulse/ui";

export const placeLabel = (place: Place | null) =>
  place ? (place.name ?? `${place.lat.toFixed(5)}, ${place.lon.toFixed(5)}`) : "Not set";

/** "Avenida Amazonas · Near Parque El Ejido". Empty when nothing is known (FTW-306). */
export const addressLabel = (address?: PlaceAddress) =>
  [address?.street, address?.nearPlace && `Near ${address.nearPlace}`].filter(Boolean).join(" · ") || address?.city || "";

/** Letters of the avatar: "Ana Pérez" -> "AP". */
export const initials = (name = "") =>
  name
    .split(" ")
    .map((word) => word.charAt(0))
    .join("")
    .slice(0, 2)
    .toUpperCase();
