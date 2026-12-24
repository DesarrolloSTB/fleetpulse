import type { components } from "@fleetpulse/api-contract";
import { ApiError, apiGet } from "./apiClient";

export type Position = components["schemas"]["Position"];

export function fetchHistory(token: string, vehicle: string, day: string) {
  const start = Date.parse(day + "T00:00:00-05:00");
  async function read(from: number, to: number): Promise<Position[]> {
    const params = new URLSearchParams({ from: new Date(from).toISOString(), to: new Date(to).toISOString() });
    try {
      return await apiGet<Position[]>(`/v1/vehicles/${encodeURIComponent(vehicle)}/history?${params}`, token);
    } catch (error) {
      if (!(error instanceof ApiError && error.code === "HISTORY_RANGE_TOO_LARGE") || to - from <= 1) throw error;
      const middle = Math.floor((from + to) / 2);
      return (await read(from, middle)).concat(await read(middle, to));
    }
  }
  return read(start, start + 86_400_000);
}
