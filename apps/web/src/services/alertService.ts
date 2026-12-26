import type { Alert } from "../model/alert";
import { apiGet } from "./apiClient";

/** GET /v1/alerts: alerts visible to the signed-in user. */
export function fetchAlerts(accessToken: string, active?: boolean): Promise<Alert[]> {
  const query = active === undefined ? "" : `?active=${active}`;
  return apiGet<Alert[]>(`/v1/alerts${query}`, accessToken);
}

/** Every alert that started on those days of Ecuador, both included (FTW-282). */
export function fetchAlertsBetween(accessToken: string, from: string, to: string): Promise<Alert[]> {
  return apiGet<Alert[]>(`/v1/alerts?${new URLSearchParams({ from, to })}`, accessToken);
}
