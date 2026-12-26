import { useQuery } from "@tanstack/react-query";
import { Loader } from "@fleetpulse/ui";
import routeIcon from "../../assets/route.svg";
import type { Position } from "../../services/historyService";
import { fetchStats } from "../../services/statsService";
import { usePhone } from "../../shell/usePhone";
import { dayLine } from "../map/dayLine";
import { duration, fillWeek } from "../map/lastWeek";
import "../map/todayTab.css";
import { hourLabel } from "../shared/format";
import { ErrorState } from "../shared/ListStates";

export interface DaySummaryProps {
  token: string;
  vehicle: string;
  day: string;
  points: Position[];
}

// View: what the vehicle did in the day, beside the map (FTW-281). On a phone the stops open with a touch.
export function DaySummary({ token, vehicle, day, points }: DaySummaryProps) {
  const phone = usePhone();
  const stats = useQuery({
    queryKey: ["day-stats", vehicle, day],
    queryFn: async () => fillWeek([day], await fetchStats(token, vehicle, day, day))[0]!,
  });
  const line = dayLine(points);
  const stops = line?.waiting ? [...line.stops, line.waiting] : (line?.stops ?? []);
  const list = line && (
    <ol className="fp-today__line">
      <li><b>{hourLabel(line.start)}</b> Start</li>
      {stops.map(({ recordedAt, minutes }) => (
        <li key={recordedAt}><b>{hourLabel(recordedAt)}</b> Stopped {duration(minutes)}</li>
      ))}
      {!line.waiting && <li><b>{hourLabel(points.at(-1)!.recordedAt)}</b> End</li>}
    </ol>
  );

  return (
    <section className="fp-day" aria-label="Summary of the day">
      {stats.isPending && <Loader label="Loading summary…" />}
      {stats.isError && <ErrorState message="Could not load the summary." onRetry={() => void stats.refetch()} />}
      {stats.data && (
        <dl>
          <div className="fp-day__distance">
            <span className="fp-icon" style={{ maskImage: `url("${routeIcon}")` }} aria-hidden="true" />
            <dt>Distance</dt>
            <dd><b>{stats.data.distanceKm.toFixed(1)}</b> km</dd>
          </div>
          <div>
            <dt>Moving</dt>
            <dd><b>{duration(stats.data.movingMinutes)}</b></dd>
          </div>
          <div>
            <dt>Top speed</dt>
            <dd><b>{Math.round(stats.data.maxSpeedKmh)}</b> km/h</dd>
          </div>
          <div>
            <dt>Alerts</dt>
            <dd><b>{stats.data.alertCount}</b></dd>
          </div>
        </dl>
      )}
      {phone && stops.length > 0 ? (
        <details>
          <summary>{stops.length === 1 ? "See the stop" : `See the ${stops.length} stops`}</summary>
          {list}
        </details>
      ) : (
        !phone && list
      )}
    </section>
  );
}
