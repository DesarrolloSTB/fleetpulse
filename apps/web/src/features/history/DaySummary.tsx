import { useQuery } from "@tanstack/react-query";
import { Loader, usePhone } from "@fleetpulse/ui";
import routeIcon from "../../assets/route.svg";
import type { Position } from "../../services/historyService";
import { fetchStats } from "../../services/statsService";
import { dayLine } from "../map/dayLine";
import { duration, fillWeek } from "../map/lastWeek";
import "../map/todayTab.css";
import { decimal, hourLabel } from "../shared/format";
import { useLanguage } from "../shared/language";
import { ErrorState } from "../shared/ListStates";
import { HISTORY_TEXTS } from "./texts";

export interface DaySummaryProps {
  token: string;
  vehicle: string;
  day: string;
  points: Position[];
}

// View: what the vehicle did in the day, beside the map (FTW-281). On a phone the stops open with a touch.
export function DaySummary({ token, vehicle, day, points }: DaySummaryProps) {
  const [language] = useLanguage();
  const t = HISTORY_TEXTS[language];
  const phone = usePhone();
  const stats = useQuery({
    queryKey: ["day-stats", vehicle, day],
    queryFn: async () => fillWeek([day], await fetchStats(token, vehicle, day, day))[0]!,
  });
  const line = dayLine(points);
  const stops = line?.waiting ? [...line.stops, line.waiting] : (line?.stops ?? []);
  const list = line && (
    <ol className="fp-today__line">
      <li><b>{hourLabel(line.start, language)}</b> {t.start}</li>
      {stops.map(({ recordedAt, minutes }) => (
        <li key={recordedAt}><b>{hourLabel(recordedAt, language)}</b> {t.stopped} {duration(minutes)}</li>
      ))}
      {!line.waiting && <li><b>{hourLabel(points.at(-1)!.recordedAt, language)}</b> {t.end}</li>}
    </ol>
  );

  return (
    <section className="fp-day" aria-label={t.summary}>
      {stats.isPending && <Loader label={t.loadingSummary} />}
      {stats.isError && <ErrorState message={t.summaryNotLoaded} onRetry={() => void stats.refetch()} />}
      {stats.data && (
        <dl>
          <div className="fp-day__distance">
            <span className="fp-icon" style={{ maskImage: `url("${routeIcon}")` }} aria-hidden="true" />
            <dt>{t.distance}</dt>
            <dd><b>{decimal(stats.data.distanceKm, language)}</b> km</dd>
          </div>
          <div>
            <dt>{t.moving}</dt>
            <dd><b>{duration(stats.data.movingMinutes)}</b></dd>
          </div>
          {stats.data.idleMinutes != null && (
            <div>
              <dt>{t.idle}</dt>
              <dd><b>{duration(stats.data.idleMinutes)}</b></dd>
            </div>
          )}
          <div>
            <dt>{t.topSpeed}</dt>
            <dd><b>{Math.round(stats.data.maxSpeedKmh)}</b> km/h</dd>
          </div>
          <div>
            <dt>{t.alerts}</dt>
            <dd><b>{stats.data.alertCount}</b></dd>
          </div>
        </dl>
      )}
      {phone && stops.length > 0 ? (
        <details>
          <summary>{t.seeStops(stops.length)}</summary>
          {list}
        </details>
      ) : (
        !phone && list
      )}
    </section>
  );
}
