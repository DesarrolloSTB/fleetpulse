import { useQuery } from "@tanstack/react-query";
import { fetchFleetSummary } from "../../services/fleetSummaryService";
import bellIcon from "../../assets/bell.svg";

interface FleetCountersProps {
  accessToken: string;
  onAlerts: () => void;
}

export function FleetCounters({ accessToken, onAlerts }: FleetCountersProps) {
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
        <strong>{summary.data?.vehicles ?? "—"}</strong> vehicles
      </span>
      <span className="fp-counter fp-counter--online">
        <strong>{summary.data?.online ?? "—"}</strong> online
      </span>
      <span className="fp-counter fp-counter--trip">
        <strong>{summary.data?.onTrip ?? "—"}</strong> on trip
      </span>
      <span className="fp-counter fp-counter--alert">
        <strong>{summary.data?.activeAlerts ?? "—"}</strong> alerts
      </span>
      <button type="button" className="fp-bell" aria-label="Notifications" onClick={onAlerts}>
        <span className="fp-icon" style={{ maskImage: `url("${bellIcon}")` }} aria-hidden="true" />
      </button>
    </>
  );
}
