import type { Vehicle, VehicleInput, VehicleState, VehicleUpdateInput } from "../model/vehicle";
import { apiDelete, apiGet, apiPost, apiPut } from "./apiClient";

/** GET /api/v1/vehicles: the vehicles the signed-in user can see. */
export function fetchVehicles(accessToken: string, state: VehicleState = "ACTIVE"): Promise<Vehicle[]> {
  const path = state === "ARCHIVED" ? "/v1/vehicles?state=ARCHIVED" : "/v1/vehicles";
  return apiGet<Vehicle[]>(path, accessToken);
}

/** POST /api/v1/vehicles (FTW-175): only the account admin can register a vehicle. */
export function createVehicle(accessToken: string, input: VehicleInput): Promise<Vehicle> {
  return apiPost<Vehicle>("/v1/vehicles", accessToken, input);
}

/** PUT /api/v1/vehicles/{id} (FTW-193): only the account admin; it replaces every field, driver and owner too. */
export function updateVehicle(accessToken: string, id: string, input: VehicleUpdateInput): Promise<Vehicle> {
  return apiPut<Vehicle>(`/v1/vehicles/${id}`, accessToken, input);
}

/** PUT and DELETE /api/v1/vehicles/{id}/watch (FTW-313): the admin and the owner of the vehicle. */
export function watchVehicle(accessToken: string, id: string): Promise<void> {
  return apiPut(`/v1/vehicles/${id}/watch`, accessToken, undefined);
}

export function unwatchVehicle(accessToken: string, id: string): Promise<void> {
  return apiDelete(`/v1/vehicles/${id}/watch`, accessToken);
}

/** GET /api/v1/vehicles/{id}/phone (FTW-344): the person whose phone is linked to the vehicle, if there is one. */
export function fetchPhoneLink(accessToken: string, id: string): Promise<{ linkedBy?: string | null }> {
  return apiGet(`/v1/vehicles/${id}/phone`, accessToken);
}

/** DELETE /api/v1/vehicles/{id} (FTW-203): archives the vehicle instead of deleting it. */
export function archiveVehicle(accessToken: string, id: string): Promise<void> {
  return apiDelete(`/v1/vehicles/${id}`, accessToken);
}

/** POST /api/v1/vehicles/{id}/restore (FTW-203): restores an archived vehicle when the plan has room. */
export function restoreVehicle(accessToken: string, id: string): Promise<Vehicle> {
  return apiPost<Vehicle>(`/v1/vehicles/${id}/restore`, accessToken, undefined);
}
