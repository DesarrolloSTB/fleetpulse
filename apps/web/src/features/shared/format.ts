import { LOCALES, type Language } from "@fleetpulse/ui";
import type { Place } from "../../model/trips";
import type { PlaceAddress } from "../../services/addressService";
import { SHARED_TEXTS } from "./texts";

// The customer page uses the same format, so it lives in the shared package (FTW-286).
export { clockLabel, hourLabel, initials, timeAgo, timeLabel } from "@fleetpulse/ui";

export const placeLabel = (place: Place) => place.name ?? `${place.lat.toFixed(5)}, ${place.lon.toFixed(5)}`;

/** "Avenida Amazonas · Near Parque El Ejido". Empty when nothing is known (FTW-306). */
export const addressLabel = (address?: PlaceAddress, language: Language = "en") =>
  [address?.street, address?.nearPlace && SHARED_TEXTS[language].near(address.nearPlace)].filter(Boolean).join(" · ") || address?.city || "";

/** "12.4", or "12,4" in Spanish. */
export const decimal = (value: number, language: Language = "en") =>
  value.toLocaleString(LOCALES[language], { minimumFractionDigits: 1, maximumFractionDigits: 1 });
