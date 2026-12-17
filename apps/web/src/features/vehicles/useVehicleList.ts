import { useMemo } from "react";
import { useQuery } from "@tanstack/react-query";
import { ApiError } from "../../services/apiClient";
import { fetchVehicles } from "../../services/vehicleService";
import { toVehicleRow, type VehicleRow } from "./vehicleRow";

export type VehicleListState = "loading" | "error" | "unauthorized" | "empty" | "ready";

export interface VehicleList {
  state: VehicleListState;
  rows: VehicleRow[];
  retry: () => void;
}

const isUnauthorized = (error: unknown) => error instanceof ApiError && error.status === 401;

// View model of the vehicle list: TanStack Query does the fetching and caching.
export function useVehicleList(accessToken: string | null): VehicleList {
  const query = useQuery({
    queryKey: ["vehicles"],
    queryFn: () => fetchVehicles(accessToken ?? ""),
    enabled: accessToken !== null,
    // A 401 will not fix itself: do not retry it.
    retry: (failures, error) => !isUnauthorized(error) && failures < 2,
  });

  const rows = useMemo(() => (query.data ?? []).map((vehicle) => toVehicleRow(vehicle)), [query.data]);

  let state: VehicleListState = "ready";
  if (query.isPending) state = "loading";
  else if (query.isError) state = isUnauthorized(query.error) ? "unauthorized" : "error";
  else if (rows.length === 0) state = "empty";

  return { state, rows, retry: () => void query.refetch() };
}
