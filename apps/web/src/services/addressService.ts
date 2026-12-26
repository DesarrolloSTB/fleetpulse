import type { components } from "@fleetpulse/api-contract";
import { apiGet } from "./apiClient";

export type PlaceAddress = components["schemas"]["Address"];

/** GET /v1/addresses: the street and the near place of a position. Without data it is empty (FTW-306). */
export function fetchAddress(token: string, lat: number, lon: number): Promise<PlaceAddress> {
  return apiGet<PlaceAddress>(`/v1/addresses?lat=${lat}&lon=${lon}`, token);
}
