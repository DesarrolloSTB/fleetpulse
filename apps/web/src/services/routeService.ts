import type { NewRouteInput, RouteCalculation, RouteRequest, RouteWay, SavedRoute, SavedRouteInput } from "../model/trips";
import { apiDelete, apiGet, apiPost, apiPut } from "./apiClient";

// Saved routes and route calculation (FTW-199, ADR-013). Only the account admin can call them.

/** GET /api/v1/routes. Not listed: the ones that were drawn for one trip (FTW-360). */
export function fetchRoutes(accessToken: string, listed = true): Promise<SavedRoute[]> {
  return apiGet<SavedRoute[]>(`/v1/routes?listed=${listed}`, accessToken);
}

/** POST /api/v1/routes/calculate: returns the geometry, distance, duration and type actually used. */
export function calculateRoute(accessToken: string, request: RouteRequest): Promise<RouteCalculation> {
  return apiPost<RouteCalculation>("/v1/routes/calculate", accessToken, request);
}

/** POST /api/v1/routes: the server calculates and stores the geometry. */
export function createRoute(accessToken: string, input: NewRouteInput): Promise<SavedRoute> {
  return apiPost<SavedRoute>("/v1/routes", accessToken, input);
}

/** PUT /api/v1/routes/{routeId}. The trips that already have it keep their copy. */
export function updateRoute(accessToken: string, id: string, input: SavedRouteInput): Promise<SavedRoute> {
  return apiPut<SavedRoute>(`/v1/routes/${id}`, accessToken, input);
}

/** PUT /api/v1/routes/{routeId}/saved: the route of one trip goes to Saved routes, with its path. */
export function keepRoute(accessToken: string, id: string, name: string): Promise<void> {
  return apiPut<void>(`/v1/routes/${id}/saved`, accessToken, { name });
}

/** DELETE /api/v1/routes/{routeId}. */
export function deleteRoute(accessToken: string, id: string): Promise<void> {
  return apiDelete<void>(`/v1/routes/${id}`, accessToken);
}

/** GET /api/v1/routes/ways: the other ways of the saved routes (FTW-335). */
export function fetchRouteWays(accessToken: string): Promise<RouteWay[]> {
  return apiGet<RouteWay[]>("/v1/routes/ways", accessToken);
}

/** PUT /api/v1/routes/ways/{wayId}: from then on, a vehicle on this way is not off route. */
export function saveRouteWay(accessToken: string, id: string, name: string): Promise<void> {
  return apiPut<void>(`/v1/routes/ways/${id}`, accessToken, { name });
}

/** DELETE /api/v1/routes/ways/{wayId}. */
export function deleteRouteWay(accessToken: string, id: string): Promise<void> {
  return apiDelete<void>(`/v1/routes/ways/${id}`, accessToken);
}
