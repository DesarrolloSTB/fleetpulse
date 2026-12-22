import type { Vehicle, VehicleInput, VehicleUpdateInput } from "../model/vehicle";
import { apiGet, apiPost, apiPut } from "./apiClient";

/** GET /api/v1/vehicles: the vehicles the signed-in user can see. */
export function fetchVehicles(accessToken: string): Promise<Vehicle[]> {
  return apiGet<Vehicle[]>("/v1/vehicles", accessToken);
}

/** POST /api/v1/vehicles (FTW-175): only the account admin can register a vehicle. */
export function createVehicle(accessToken: string, input: VehicleInput): Promise<Vehicle> {
  return apiPost<Vehicle>("/v1/vehicles", accessToken, input);
}

/** PUT /api/v1/vehicles/{id} (FTW-193): only the account admin; it replaces every field, driver and owner too. */
export function updateVehicle(accessToken: string, id: string, input: VehicleUpdateInput): Promise<Vehicle> {
  return apiPut<Vehicle>(`/v1/vehicles/${id}`, accessToken, input);
}
