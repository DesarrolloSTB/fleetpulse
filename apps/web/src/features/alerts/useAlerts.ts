import { useQuery } from "@tanstack/react-query";
import { ApiError } from "../../services/apiClient";
import { fetchAlerts, fetchAlertsBetween } from "../../services/alertService";
import { fetchVehicles } from "../../services/vehicleService";
import { useTexts } from "../shared/language";
import { matchesFilters, type AlertFilters } from "./alertList";
import { ALERT_TEXTS } from "./texts";

const isUnauthorized = (error: unknown) => error instanceof ApiError && error.status === 401;
const retry = (failures: number, error: Error) => !isUnauthorized(error) && failures < 2;

function messageOf(error: Error, t: typeof ALERT_TEXTS.en) {
  if (isUnauthorized(error)) return t.sessionExpired;
  if (error instanceof ApiError && error.code === "HISTORY_OUTSIDE_PLAN") return t.outsidePlan;
  return t.notLoaded;
}

/** The alerts of the filters. "All" has the last 200; with a day, the server gives every alert of that day. */
export function useAlerts(accessToken: string, filters: AlertFilters) {
  const { open, day } = filters;
  const t = useTexts(ALERT_TEXTS);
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
    error: error && { text: messageOf(error, t), expired: isUnauthorized(error) },
    rows: (alerts.data ?? []).filter((alert) => matchesFilters(alert, filters)),
    vehicles: vehicles.data ?? [],
    retry: () => {
      void alerts.refetch();
      void vehicles.refetch();
    },
  };
}
