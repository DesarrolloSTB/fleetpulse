import type { components } from "@fleetpulse/api-contract";
import type { Alert } from "../model/alert";
import { apiPost, apiPut, TIMEOUT_MILLIS } from "./apiClient";

type SosInput = Pick<components["schemas"]["SosInput"], "clientId" | "sentAt">;

/** POST /v1/vehicles/{id}/sos. The server adds the last position, and the same clientId never opens a second SOS. */
export function sendSos(accessToken: string, vehicleId: string, sos: SosInput): Promise<Alert> {
  return apiPost<Alert>(`/v1/vehicles/${vehicleId}/sos`, accessToken, sos, TIMEOUT_MILLIS);
}

/** POST /v1/sos/{id}/attend: closes the SOS. Only an admin can. */
export function attendSos(accessToken: string, alertId: string, note: string): Promise<Alert> {
  return apiPost<Alert>(`/v1/sos/${alertId}/attend`, accessToken, { note });
}

/** PUT /v1/me/phones/{id}: this phone rings with the SOS of the user. */
export function registerPhone(accessToken: string, phoneId: string): Promise<void> {
  return apiPut(`/v1/me/phones/${phoneId}`, accessToken, undefined);
}
