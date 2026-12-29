import type { ShareLink, Trip, TripInput, TripLine, TripRouteCorrection, TripRouteInput } from "../model/trips";
import { apiGet, apiPost, apiPut, publicUrl } from "./apiClient";

// Trip lifecycle and customer link (FTW-199). Writes need ACCOUNT_ADMIN (or the vehicle's driver for start/arrive).

/** GET /api/v1/trips. */
export function fetchTrips(accessToken: string): Promise<Trip[]> {
  return apiGet<Trip[]>("/v1/trips", accessToken);
}

/** Every trip that started on those days of Ecuador, both included (FTW-282). */
export function fetchTripsBetween(accessToken: string, from: string, to: string): Promise<Trip[]> {
  return apiGet<Trip[]>(`/v1/trips?${new URLSearchParams({ from, to })}`, accessToken);
}

/** GET /api/v1/trip-lines: the planned lines, to draw them on a map (FTW-330). At most this many points for each one. */
export function fetchTripLines(accessToken: string, ids: string[], points: number): Promise<TripLine[]> {
  const query = new URLSearchParams([...ids.map((id) => ["tripRouteId", id]), ["points", String(points)]]);
  return apiGet<TripLine[]>(`/v1/trip-lines?${query}`, accessToken);
}

/** POST /api/v1/trips: adds trips to the end of what the vehicle has to do. */
export function planTrip(accessToken: string, input: TripInput): Promise<Trip> {
  return apiPost<Trip>("/v1/trips", accessToken, input);
}

/** PUT /api/v1/trips/{tripId}/start. */
export function startTrip(accessToken: string, id: string): Promise<Trip> {
  return apiPut<Trip>(`/v1/trips/${id}/start`, accessToken, undefined);
}

/** PUT /api/v1/trips/{tripId}/arrive: only for the route that the person saw (FTW-254). */
export function arriveTrip(accessToken: string, id: string, tripRouteId: string): Promise<Trip> {
  return apiPut<Trip>(`/v1/trips/${id}/arrive?tripRouteId=${tripRouteId}`, accessToken, undefined);
}

/** PUT /api/v1/trips/{tripId}/routes: replaces the routes that did not start. */
export function changeTripRoutes(accessToken: string, id: string, routes: TripRouteInput[]): Promise<Trip> {
  return apiPut<Trip>(`/v1/trips/${id}/routes`, accessToken, { routes });
}

/** PUT /api/v1/trips/{tripId}/routes/{tripRouteId}: the right path and customer. Its times stay (FTW-361). */
export function correctTripRoute(accessToken: string, id: string, tripRouteId: string, right: TripRouteCorrection): Promise<Trip> {
  return apiPut<Trip>(`/v1/trips/${id}/routes/${tripRouteId}`, accessToken, right);
}

/** PUT /api/v1/trips/{tripId}/cancel-route: the current one, or one that waits. The others stay. */
export function cancelTripRoute(accessToken: string, id: string, tripRouteId: string): Promise<Trip> {
  return apiPut<Trip>(`/v1/trips/${id}/cancel-route?tripRouteId=${tripRouteId}`, accessToken, undefined);
}

/** GET /api/v1/trips/{tripId}/share: the full address of each customer. */
export async function fetchTripShareLinks(accessToken: string, id: string): Promise<ShareLink[]> {
  const links = await apiGet<ShareLink[]>(`/v1/trips/${id}/share`, accessToken);
  return links.map((link) => ({ ...link, url: publicUrl(link.url) }));
}

/** POST /api/v1/trips/{tripId}/share/email: sends the link to the customer of one trip (FTW-347). */
export function emailTripLink(accessToken: string, id: string, tripRouteId: string): Promise<void> {
  return apiPost<void>(`/v1/trips/${id}/share/email?tripRouteId=${tripRouteId}`, accessToken, undefined);
}
