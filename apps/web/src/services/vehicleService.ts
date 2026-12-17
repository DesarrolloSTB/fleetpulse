import type { Vehicle } from "../model/vehicle";
import { apiGet } from "./apiClient";

/** GET /api/v1/vehicles: the vehicles the signed-in user can see. */
export function fetchVehicles(accessToken: string): Promise<Vehicle[]> {
  return apiGet<Vehicle[]>("/v1/vehicles", accessToken);
}
