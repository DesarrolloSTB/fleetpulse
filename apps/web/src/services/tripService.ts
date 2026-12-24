import type { ShareLink, Trip, TripInput, TripStatus } from "../model/trips";
import { apiGet, apiPost, apiPut, publicUrl } from "./apiClient";

// Trip lifecycle and customer link (FTW-199). Writes need ACCOUNT_ADMIN (or the vehicle's driver for start/arrive).

/** GET /api/v1/trips, optionally filtered by status. */
export function fetchTrips(accessToken: string, status?: TripStatus): Promise<Trip[]> {
  const path = status ? `/v1/trips?status=${status}` : "/v1/trips";
  return apiGet<Trip[]>(path, accessToken);
}

/** POST /api/v1/trips: creates a PLANNED trip and its share link together. */
export function planTrip(accessToken: string, input: TripInput): Promise<Trip> {
  return apiPost<Trip>("/v1/trips", accessToken, input);
}

/** PUT /api/v1/trips/{tripId}/start. */
export function startTrip(accessToken: string, id: string): Promise<Trip> {
  return apiPut<Trip>(`/v1/trips/${id}/start`, accessToken, undefined);
}

/** PUT /api/v1/trips/{tripId}/arrive. */
export function arriveTrip(accessToken: string, id: string): Promise<Trip> {
  return apiPut<Trip>(`/v1/trips/${id}/arrive`, accessToken, undefined);
}

/** PUT /api/v1/trips/{tripId}/end: also ends a PLANNED trip (cancellation). */
export function endTrip(accessToken: string, id: string): Promise<Trip> {
  return apiPut<Trip>(`/v1/trips/${id}/end`, accessToken, undefined);
}

/** GET /api/v1/trips/{tripId}/share: the full address the customer follows. */
export async function fetchTripShareLink(accessToken: string, id: string): Promise<ShareLink> {
  const link = await apiGet<ShareLink>(`/v1/trips/${id}/share`, accessToken);
  return { ...link, url: publicUrl(link.url) };
}
