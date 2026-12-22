import { useQuery } from "@tanstack/react-query";
import { ApiError } from "../../services/apiClient";
import { fetchAlerts } from "../../services/alertService";
import { fetchVehicles } from "../../services/vehicleService";
import type { Alert } from "../../model/alert";

export type AlertFilter = "open" | "all";
export type AlertListState = "loading" | "error" | "unauthorized" | "empty" | "ready";

const isUnauthorized = (error: unknown) => error instanceof ApiError && error.status === 401;

export function useAlerts(accessToken: string, filter: AlertFilter) {
  const active = filter === "open" ? true : undefined;
  const alerts = useQuery({
    queryKey: ["alerts", active],
    queryFn: () => fetchAlerts(accessToken, active),
    refetchInterval: 15_000,
    retry: (failures, error) => !isUnauthorized(error) && failures < 2,
  });
  const vehicles = useQuery({
    queryKey: ["vehicles"],
    queryFn: () => fetchVehicles(accessToken),
    retry: (failures, error) => !isUnauthorized(error) && failures < 2,
  });

  const error = alerts.error ?? vehicles.error;
  let state: AlertListState = "ready";
  if (alerts.isPending || vehicles.isPending) state = "loading";
  else if (isUnauthorized(error)) state = "unauthorized";
  else if (alerts.isLoadingError || vehicles.isLoadingError) state = "error";
  else if ((alerts.data ?? []).length === 0) state = "empty";

  const plates = new Map((vehicles.data ?? []).map((vehicle) => [vehicle.id, vehicle.plate]));
  const rows = [...(alerts.data ?? [])].sort((a, b) => {
    const closedOrder = Number(a.closedAt != null) - Number(b.closedAt != null);
    return closedOrder || Date.parse(b.startedAt) - Date.parse(a.startedAt);
  });
  return {
    state,
    rows,
    plateFor: (alert: Alert) => plates.get(alert.vehicleId) ?? "—",
    retry: () => {
      void alerts.refetch();
      void vehicles.refetch();
    },
  };
}
