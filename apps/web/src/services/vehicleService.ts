import type { Vehicle, VehicleInput } from "../model/vehicle";
import { apiGet, apiPost } from "./apiClient";

/** GET /api/v1/vehicles: the vehicles the signed-in user can see. */
export function fetchVehicles(accessToken: string): Promise<Vehicle[]> {
  return apiGet<Vehicle[]>("/v1/vehicles", accessToken);
}

/** POST /api/v1/vehicles (FTW-175): only the account admin can register a vehicle. */
export function createVehicle(accessToken: string, input: VehicleInput): Promise<Vehicle> {
  return apiPost<Vehicle>("/v1/vehicles", accessToken, input);
}
