import { useMemo } from "react";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import type { Alert } from "../../model/alert";
import type { Me } from "../../model/user";
import type { Vehicle } from "../../model/vehicle";
import { fetchAlerts } from "../../services/alertService";
import { useLiveTopics } from "../shared/useLiveTopics";

/** The same cache as the open alerts of the Alerts screen. */
const OPEN = ["alerts", true];

/** The open SOS that the user can see. Only the red band sets "every": the others read the same cache. */
export function useOpenSos(accessToken: string, every?: number): Alert[] {
  const { data } = useQuery({ queryKey: OPEN, queryFn: () => fetchAlerts(accessToken, true), refetchInterval: every });
  return useMemo(() => (data ?? []).filter((alert) => alert.type === "SOS"), [data]);
}

/** Puts each alert in that cache when it opens, and takes it out when it closes. */
export function useLiveAlerts(accessToken: string, me: Me, vehicles: Vehicle[]): void {
  const queryClient = useQueryClient();
  const topics = me.role === "ACCOUNT_ADMIN" ? [`account.${me.accountId}.alerts`] : vehicles.map(({ id }) => `vehicle.${id}.alerts`);
  useLiveTopics<Alert>(accessToken, topics, {
    onConnect: () => void queryClient.invalidateQueries({ queryKey: OPEN }),
    onMessage: (alert) => {
      queryClient.setQueryData<Alert[]>(OPEN, (open = []) => {
        const others = open.filter(({ id }) => id !== alert.id);
        return alert.closedAt ? others : [alert, ...others];
      });
      // A new question cancels the one on its way: its answer can be older than this message.
      if (alert.type === "SOS") void queryClient.invalidateQueries({ queryKey: OPEN });
    },
  });
}
