import { useQuery } from "@tanstack/react-query";
import { fetchFleetSummary } from "../../services/fleetSummaryService";
import { useTexts } from "../shared/language";
import { MAP_TEXTS } from "./texts";

export function FleetCounters({ accessToken }: { accessToken: string }) {
  const t = useTexts(MAP_TEXTS).counters;
  // The four counters come from the GraphQL endpoint (FTW-44), refreshed about every 15 s
  // (the gateway allows 60 requests per minute). A failed refresh keeps the last numbers:
  // TanStack Query keeps the data of the query when the refetch fails.
  const summary = useQuery({
    queryKey: ["fleetSummary"],
    queryFn: () => fetchFleetSummary(accessToken),
    refetchInterval: 15_000,
  });
  return (
    <>
      <span className="fp-counter">
        <strong>{summary.data?.vehicles ?? "—"}</strong> {t.vehicles}
      </span>
      <span className="fp-counter fp-counter--online">
        <strong>{summary.data?.online ?? "—"}</strong> {t.online}
      </span>
      <span className="fp-counter fp-counter--trip">
        <strong>{summary.data?.onTrip ?? "—"}</strong> {t.onTrip}
      </span>
      <span className="fp-counter fp-counter--alert">
        <strong>{summary.data?.activeAlerts ?? "—"}</strong> {t.alerts}
      </span>
    </>
  );
}
