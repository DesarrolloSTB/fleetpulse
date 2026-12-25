import { useMemo } from "react";
import { useQuery } from "@tanstack/react-query";
import { ApiError } from "../../services/apiClient";
import type { Vehicle, VehicleState } from "../../model/vehicle";
import { fetchVehicles } from "../../services/vehicleService";
import { toVehicleRow, type VehicleRow } from "./vehicleRow";

export type VehicleListState = "loading" | "error" | "unauthorized" | "empty" | "ready";

export interface VehicleList {
  state: VehicleListState;
  rows: VehicleRow[];
  /** The vehicles as the API sends them, for the forms (FTW-193). */
  data: Vehicle[];
  retry: () => void;
}

const isUnauthorized = (error: unknown) => error instanceof ApiError && error.status === 401;

// Unchanged Vehicle objects keep their row object, so memoized markers do not render again (FTW-223).
const rowsByVehicle = new WeakMap<Vehicle, VehicleRow>();

function cachedRow(vehicle: Vehicle): VehicleRow {
  let row = rowsByVehicle.get(vehicle);
  if (row === undefined) {
    row = toVehicleRow(vehicle);
    rowsByVehicle.set(vehicle, row);
  }
  return row;
}

// View model of the vehicle list: TanStack Query does the fetching and caching.
export function useVehicleList(accessToken: string | null, stateFilter: VehicleState = "ACTIVE"): VehicleList {
  const query = useQuery({
    queryKey: stateFilter === "ACTIVE" ? ["vehicles"] : ["vehicles", stateFilter],
    queryFn: () => fetchVehicles(accessToken ?? "", stateFilter),
    enabled: accessToken !== null,
    // A 401 will not fix itself: do not retry it.
    retry: (failures, error) => !isUnauthorized(error) && failures < 2,
  });

  const rows = useMemo(() => (query.data ?? []).map(cachedRow), [query.data]);

  let state: VehicleListState = "ready";
  if (query.isPending) state = "loading";
  else if (isUnauthorized(query.error)) state = "unauthorized";
  // Only when the first load fails: a later failed refetch keeps the vehicles on screen.
  else if (query.isLoadingError) state = "error";
  else if (rows.length === 0) state = "empty";

  return { state, rows, data: query.data ?? [], retry: () => void query.refetch() };
}
