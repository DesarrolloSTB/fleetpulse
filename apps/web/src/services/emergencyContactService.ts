import type { components } from "@fleetpulse/api-contract";
import { ApiError, apiGet, apiPut } from "./apiClient";

export type EmergencyContact = components["schemas"]["EmergencyContact"];
const PATH = "/v1/account/emergency-contact";

/** GET /api/v1/account/emergency-contact (FTW-186): null while the Personal account has none. */
export async function fetchEmergencyContact(accessToken: string): Promise<EmergencyContact | null> {
  try {
    return await apiGet<EmergencyContact>(PATH, accessToken);
  } catch (error) {
    if (error instanceof ApiError && error.status === 404) return null;
    throw error;
  }
}

/** PUT /api/v1/account/emergency-contact: creates it or changes it. */
export function saveEmergencyContact(accessToken: string, contact: EmergencyContact): Promise<EmergencyContact> {
  return apiPut<EmergencyContact>(PATH, accessToken, contact);
}
