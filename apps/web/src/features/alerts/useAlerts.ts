import { useQuery } from "@tanstack/react-query";
import { ApiError } from "../../services/apiClient";
import { fetchAlerts, fetchAlertsBetween } from "../../services/alertService";
import { fetchVehicles } from "../../services/vehicleService";
import { matchesFilters, type AlertFilters } from "./alertList";

const isUnauthorized = (error: unknown) => error instanceof ApiError && error.status === 401;
const retry = (failures: number, error: Error) => !isUnauthorized(error) && failures < 2;

function messageOf(error: Error) {
  if (isUnauthorized(error)) return "Your session has expired.";
  if (error instanceof ApiError && error.code === "HISTORY_OUTSIDE_PLAN") return "This data is no longer available.";
  return "Could not load alerts.";
}

/** The alerts of the filters. "All" has the last 200; with a day, the server gives every alert of that day. */
export function useAlerts(accessToken: string, filters: AlertFilters) {
  const { open, day } = filters;
  const alerts = useQuery({
    queryKey: ["alerts", open || day],
    queryFn: () => (open || !day ? fetchAlerts(accessToken, open || undefined) : fetchAlertsBetween(accessToken, day, day)),
    refetchInterval: 15_000,
    retry,
  });
  const vehicles = useQuery({ queryKey: ["vehicles"], queryFn: () => fetchVehicles(accessToken), retry });
  const error = alerts.isLoadingError ? alerts.error : vehicles.isLoadingError ? vehicles.error : null;
  return {
    loading: !error && (alerts.isPending || vehicles.isPending),
    error: error && { text: messageOf(error), expired: isUnauthorized(error) },
    rows: (alerts.data ?? []).filter((alert) => matchesFilters(alert, filters)),
    vehicles: vehicles.data ?? [],
    retry: () => {
      void alerts.refetch();
      void vehicles.refetch();
    },
  };
}
