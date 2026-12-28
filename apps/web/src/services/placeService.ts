import type { components } from "@fleetpulse/api-contract";
import { apiGet } from "./apiClient";

export type FoundPlace = components["schemas"]["FoundPlace"];

/** GET /v1/places: the places of Ecuador with a name like the text, the best one first (FTW-342). */
export function searchPlaces(token: string, text: string): Promise<FoundPlace[]> {
  return apiGet<FoundPlace[]>(`/v1/places?q=${encodeURIComponent(text)}`, token);
}
