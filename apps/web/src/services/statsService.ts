import type { components } from "@fleetpulse/api-contract";
import { apiGet } from "./apiClient";

export type DailyStats = components["schemas"]["VehicleDailyStats"];

/** GET /v1/vehicles/{vehicleId}/stats: both days included. The answer leaves out the days without data. */
export function fetchStats(token: string, vehicleId: string, from: string, to: string): Promise<DailyStats[]> {
  return apiGet<DailyStats[]>(`/v1/vehicles/${encodeURIComponent(vehicleId)}/stats?${new URLSearchParams({ from, to })}`, token);
}
