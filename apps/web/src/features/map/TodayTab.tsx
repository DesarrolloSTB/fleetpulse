import { useQuery } from "@tanstack/react-query";
import { fetchHistory } from "../../services/historyService";
import { fetchStats } from "../../services/statsService";
import { fetchTripsBetween } from "../../services/tripService";
import { decimal, hourLabel } from "../shared/format";
import { useLanguage } from "../shared/language";
import { ErrorState } from "../shared/ListStates";
import { reportsNow, type VehicleRow } from "../vehicles/vehicleRow";
import { dayLine } from "./dayLine";
import { duration, localDay } from "./lastWeek";
import { MAP_TEXTS } from "./texts";
import "./todayTab.css";

export interface TodayTabProps {
  row: VehicleRow;
  /** The Personal plan has no trips. */
  hasTrips: boolean;
  accessToken: string;
}

async function fetchDay(token: string, vehicleId: string, day: string, hasTrips: boolean) {
  const [stats, points, trips] = await Promise.all([
    fetchStats(token, vehicleId, day, day),
    fetchHistory(token, vehicleId, day),
    hasTrips ? fetchTripsBetween(token, day, day) : [],
  ]);
  const started = trips
    .filter((trip) => trip.vehicleId === vehicleId)
    .flatMap((trip) => trip.routes)
    .filter((route) => route.startedAt && localDay.format(new Date(route.startedAt)) === day);
  return { line: dayLine(points), trips: started.length, km: stats[0]?.distanceKm ?? 0, moving: stats[0]?.movingMinutes ?? 0, idle: stats[0]?.idleMinutes };
}

const clock = (minutes: number) => `${Math.floor(minutes / 60)}:${String(Math.round(minutes) % 60).padStart(2, "0")}`;

/** What the vehicle did today (FTW-312). It is asked when the tab opens, and kept for one minute. */
export function TodayTab({ row, hasTrips, accessToken }: TodayTabProps) {
  const [language] = useLanguage();
  const t = MAP_TEXTS[language];
  const today = localDay.format(new Date());
  const day = useQuery({
    queryKey: ["vehicle-day", row.id, today],
    queryFn: () => fetchDay(accessToken, row.id, today, hasTrips),
    staleTime: 60_000,
  });
  if (day.isPending) return <p role="status">{t.loadingToday}</p>;
  if (day.isError) return <ErrorState message={t.todayNotLoaded} onRetry={() => void day.refetch()} />;

  const { line, trips, km, moving, idle } = day.data;
  if (!line) return <p>{t.notMoved}</p>;
  return (
    <>
      <dl className="fp-vehicle-panel__tiles fp-today__totals">
        {hasTrips && <div><dt>{t.trips(trips)}</dt><dd>{trips}</dd></div>}
        <div><dt>km</dt><dd>{decimal(km, language)}</dd></div>
        <div><dt>{t.moving}</dt><dd>{clock(moving)}</dd></div>
        {idle != null && <div><dt>{t.idle}</dt><dd>{clock(idle)}</dd></div>}
      </dl>
      <ol className="fp-today__line">
        <li><b>{hourLabel(line.start, language)}</b> {t.start}</li>
        {line.stops.map(({ recordedAt, minutes }) => (
          <li key={recordedAt}><b>{hourLabel(recordedAt, language)}</b> {t.stopped} {duration(minutes)}</li>
        ))}
        <li className="fp-today__now">
          <b>{reportsNow(row) || !row.recordedAt ? t.now : hourLabel(row.recordedAt, language)}</b>{" "}
          {line.waiting && !row.kmh ? t.stoppedSince(hourLabel(line.waiting.recordedAt, language)) : row.speed}
        </li>
      </ol>
    </>
  );
}
