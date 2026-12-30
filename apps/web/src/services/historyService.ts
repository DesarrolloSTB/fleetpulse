import type { components } from "@fleetpulse/api-contract";
import { ApiError, apiGet } from "./apiClient";

export type Position = components["schemas"]["Position"];

const DAY_MS = 86_400_000;
const START_MS = 10 * 60_000;

async function read(token: string, vehicle: string, from: number, to: number): Promise<Position[]> {
  const params = new URLSearchParams({ from: new Date(from).toISOString(), to: new Date(to).toISOString() });
  try {
    return await apiGet<Position[]>(`/v1/vehicles/${encodeURIComponent(vehicle)}/history?${params}`, token);
  } catch (error) {
    if (!(error instanceof ApiError && error.code === "HISTORY_RANGE_TOO_LARGE") || to - from <= 1) throw error;
    const middle = Math.floor((from + to) / 2);
    return (await read(token, vehicle, from, middle)).concat(await read(token, vehicle, middle, to));
  }
}

export function fetchHistory(token: string, vehicle: string, day: string) {
  const start = Date.parse(day + "T00:00:00-05:00");
  return read(token, vehicle, start, start + DAY_MS);
}

/** Where the vehicle was when it started a trip: its first position of those ten minutes (FTW-361). */
export async function fetchStartPosition(token: string, vehicle: string, startedAt: string): Promise<Position | null> {
  const start = Date.parse(startedAt);
  return (await read(token, vehicle, start, start + START_MS))[0] ?? null;
}
