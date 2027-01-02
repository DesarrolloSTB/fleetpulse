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

/** The street, or what is near, and then the rest: "Panamericana Sur" and "Calpi, Riobamba, Chimborazo" (FTW-366). */
export function addressLines({ street, nearPlace, area, city, province }: PlaceAddress, language: Language): [string, string] {
  const first = street ?? (nearPlace && SHARED_TEXTS[language].near(nearPlace)) ?? city ?? "";
  const rest = new Set([area, city, province].filter((part) => part && part !== first));
  return [first, [...rest].join(", ")];
}

/** "Panamericana Sur, Riobamba". */
export function shortAddress(address: PlaceAddress, language: Language): string {
  const [first] = addressLines(address, language);
  return address.city && address.city !== first ? `${first}, ${address.city}` : first;
}

/** "12.4", or "12,4" in Spanish. */
export const decimal = (value: number, language: Language = "en") =>
  value.toLocaleString(LOCALES[language], { minimumFractionDigits: 1, maximumFractionDigits: 1 });
